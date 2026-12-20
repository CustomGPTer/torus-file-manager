// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.concurrent.CancellationException
import java.util.UUID
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Disposable, ordinary file-operation regression fixtures. */
class Audit105AdditionalTest {
    private lateinit var root: File
    @Before fun init(){root=Files.createTempDirectory("torus-audit105").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun file(name:String,contents:String="Ordinary local document")=File(root,name).apply{parentFile!!.mkdirs();writeText(contents)}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}

    @Test fun cancelRequestedAtCopyPublicationCheckpointIsHonoured(){
        val source=file("note.txt");val target=File(root,"copy.txt")
        val registry=StageRegistry(dir("journal"));FileOps.stageRegistry=registry
        var cancelled=false
        assertThrows(CancellationException::class.java){
            FileOps.copy(source,target,check={if(cancelled)throw CancellationException("Cancel")},status={if(it=="Publishing verified copy")cancelled=true})
        }
        assertFalse(target.exists());assertTrue(source.isFile);assertTrue(registry.pending().isEmpty())
    }

    @Test fun cancelRequestedAtArchivePublicationCheckpointIsHonoured(){
        val source=file("note.txt");val target=File(root,"archive.tar")
        val registry=StageRegistry(dir("journal"));FileOps.stageRegistry=registry
        var cancelled=false
        assertThrows(CancellationException::class.java){
            ArchiveOps.create(listOf(source),target,check={if(cancelled)throw CancellationException("Cancel")},status={if(it=="Publishing verified archive")cancelled=true})
        }
        assertFalse(target.exists());assertTrue(source.isFile);assertTrue(registry.pending().isEmpty())
    }

    @Test fun listingRecoveryDuringOrdinaryStageAllocationDoesNotLoseRegistration(){
        val registry=StageRegistry(dir("journal"));val stage=File(root,".torus-${UUID.randomUUID()}.part")
        registry.record(stage)
        registry.pending() // A separate recovery listing while an operation is being prepared.
        assertTrue(stage.createNewFile())
        registry.claim(stage)
        assertTrue(registry.canClean(stage));assertTrue(registry.clean(stage))
    }

    @Test fun independentZipWithImplicitParentDirectoriesAndSelectedFolder(){
        val archive=File(root,"external.zip")
        ZipOutputStream(archive.outputStream()).use{zip->
            for(name in listOf("reports/January.txt","reports/sub/February.txt","other.txt")){
                zip.putNextEntry(ZipEntry(name));zip.write(name.toByteArray());zip.closeEntry()
            }
        }
        val dest=File(root,"selected")
        ArchiveOps.extract(archive,dest,selected="reports")
        assertEquals("reports/January.txt",File(dest,"reports/January.txt").readText())
        assertEquals("reports/sub/February.txt",File(dest,"reports/sub/February.txt").readText())
        assertFalse(File(dest,"other.txt").exists())
    }

    @Test fun concatenatedOrdinaryGzipMembersDecompressInOrder(){
        val archive=File(root,"letters.gz")
        for(s in listOf("first ","second"))GZIPOutputStream(java.io.FileOutputStream(archive,true)).use{it.write(s.toByteArray())}
        val dest=File(root,"unpacked");ArchiveOps.extract(archive,dest)
        assertEquals("first second",File(dest,"letters").readText())
    }

    @Test fun sevenZipDirectoryAndFileTimestampsArePreserved(){
        val folder=dir("documents");val child=File(folder,"note.txt").apply{writeText("note")};val empty=File(folder,"empty").apply{mkdir()}
        val times=listOf(1600000000000L,1610000000000L,1620000000000L)
        listOf(child,empty,folder).zip(times).forEach{(f,t)->Files.setLastModifiedTime(f.toPath(),FileTime.fromMillis(t))}
        val archive=File(root,"archive.7z");val warnings=ArchiveOps.create(listOf(folder),archive)
        val out=File(root,"unpacked");ArchiveOps.extract(archive,out)
        assertEquals("note",File(out,"documents/note.txt").readText());assertTrue(File(out,"documents/empty").isDirectory)
        assertTrue(warnings.isEmpty());listOf("documents/note.txt","documents/empty","documents").zip(times).forEach{(p,t)->assertEquals(t,File(out,p).lastModified())}
    }

    @Test fun ordinaryExternalZipWithDirectoryEntryAfterFilePreservesTime(){
        val archive=File(root,"external.zip")
        val date=1600000000000L
        ZipOutputStream(archive.outputStream()).use{zip->
            zip.putNextEntry(ZipEntry("folder/note.txt"));zip.write("note".toByteArray());zip.closeEntry()
            zip.putNextEntry(ZipEntry("folder/").apply{time=date});zip.closeEntry()
        }
        val out=File(root,"unpacked");ArchiveOps.extract(archive,out)
        assertEquals("note",File(out,"folder/note.txt").readText());assertEquals(date,File(out,"folder").lastModified())
    }

    @Test fun sameStoreMoveReportsCommittedAndRetainsTree(){
        val source=dir("source");File(source,"empty").mkdir();File(source,"note.txt").writeText("data")
        val out=File(root,"moved");val phases=mutableListOf<String>();var bytes=0L
        assertTrue(FileOps.move(source,out,progress={bytes+=it},phase={phases.add(it)}).isEmpty())
        assertFalse(source.exists());assertEquals("data",File(out,"note.txt").readText());assertTrue(File(out,"empty").isDirectory)
        assertEquals(listOf("planned","committed"),phases);assertEquals(4L,bytes)
    }

    @Test fun deepCopyPreservesEmptyFoldersAndMixedUnicodeNamesWithRegistry(){
        val source=dir("source");var folder=source
        repeat(30){folder=File(folder,"d").apply{mkdir()}}
        File(folder,"Résumé.txt").writeText("document");File(folder,"empty").mkdir()
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val out=File(root,"copied");assertTrue(FileOps.copy(source,out).isEmpty())
        assertTrue(FileOps.sameContents(FileOps.snapshot(source),FileOps.snapshot(out)))
        assertTrue(registry.pending().isEmpty())
    }

    @Test fun encryptedZipWithRegularEmptyFileAndNestedFolderRoundTrips(){
        val source=dir("documents");File(source,"empty.txt").createNewFile();File(source,"note.txt").writeText("document")
        val archive=File(root,"encrypted.zip");val password="local-test-password"
        ArchiveOps.create(listOf(source),archive,password)
        val out=File(root,"unpacked");ArchiveOps.extract(archive,out,password)
        assertEquals(0L,File(out,"documents/empty.txt").length());assertTrue(File(out,"documents/empty.txt").isFile)
        assertEquals("document",File(out,"documents/note.txt").readText())
    }

    // On a Linux host these exercise two genuinely distinct file stores.
    private fun withSecondStore(work:(File)->Unit){
        val mount=File("/dev/shm")
        org.junit.Assume.assumeTrue(mount.isDirectory&&mount.canWrite()&&Files.getFileStore(root.toPath())!=Files.getFileStore(mount.toPath()))
        val second=Files.createTempDirectory(mount.toPath(),"torus-audit105-").toFile()
        try{work(second)}finally{second.deleteRecursively()}
    }

    @Test fun crossStoreMoveVerifiesOriginalDataAndEmptyFolders(){
        withSecondStore{second->
            val source=dir("source");File(source,"empty").mkdir();File(source,"note.txt").writeText("ordinary data")
            val target=File(second,"moved");val phases=mutableListOf<String>()
            FileOps.move(source,target,phase={phases.add(it)})
            assertFalse(source.exists());assertEquals("ordinary data",File(target,"note.txt").readText());assertTrue(File(target,"empty").isDirectory)
            assertEquals(listOf("planned","verified-copy","removing-source","committed"),phases)
        }
    }

    @Test fun crossStoreCancelAfterVerifiedCopyRetainsBothDocuments(){
        withSecondStore{second->
            val source=file("note.txt");val target=File(second,"copied.txt");var cancelled=false
            assertThrows(CancellationException::class.java){
                FileOps.move(source,target,check={if(cancelled)throw CancellationException("Cancel")},phase={if(it=="verified-copy")cancelled=true})
            }
            assertEquals(source.readText(),target.readText())
        }
    }

    @Test fun crossStoreMoveRetainsNewDocumentAddedDuringSourceRemoval(){
        withSecondStore{second->
            val source=dir("source");File(source,"old.txt").writeText("original")
            val target=File(second,"moved")
            assertThrows(IllegalArgumentException::class.java){
                FileOps.move(source,target,phase={if(it=="removing-source")File(source,"new.txt").writeText("new document")})
            }
            assertEquals("original",File(target,"old.txt").readText())
            assertEquals("new document",File(source,"new.txt").readText())
            assertFalse(File(target,"new.txt").exists())
        }
    }
}
