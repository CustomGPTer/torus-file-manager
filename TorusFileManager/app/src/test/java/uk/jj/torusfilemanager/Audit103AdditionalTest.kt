// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.GZIPOutputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Everyday file operations on disposable fixtures, independent of user storage. */
class Audit103AdditionalTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-audit-103").toFile()}
    @After fun cleanup(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}
    private fun file(name:String,payload:String="Ordinary local document")=File(root,name).apply{parentFile!!.mkdirs();writeText(payload)}
    @Test fun cancellingSingleFileCopyRemovesItsRegisteredTemporaryFile(){
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val source=file("source.txt");val targetDir=dir("output");val dest=File(targetDir,"copy.txt")
        assertThrows(CancellationException::class.java){FileOps.copy(source,dest,true,progress={throw CancellationException("Test cancellation")})}
        assertFalse(dest.exists());assertTrue("A cancelled ordinary file copy must clean its staged output",targetDir.listFiles().orEmpty().isEmpty())
        assertTrue(registry.pending().isEmpty());assertEquals("Ordinary local document",source.readText())
    }
    @Test fun changedSingleFileCopyRemovesStagingBeforeReturningError(){
        val source=file("source.txt","original");val targetDir=dir("output");val dest=File(targetDir,"copy.txt")
        var changed=false
        assertThrows(IllegalArgumentException::class.java){FileOps.copy(source,dest,true,progress={if(!changed){changed=true;source.writeText("modified")}})}
        assertFalse(dest.exists());assertTrue("Failed ordinary copy should not retain a temporary copy",targetDir.listFiles().orEmpty().isEmpty());assertEquals("modified",source.readText())
    }
    @Test fun gzipPreviewRejectsOrdinaryTextWithWrongExtension(){
        val invalid=file("notes.gz","This is an ordinary text file, not a GZIP archive.")
        assertTrue("A non-GZIP file must not be presented as a successfully parsed archive",runCatching{ArchiveOps.entries(invalid)}.isFailure)
    }
    @Test fun tarPreviewRejectsOrdinaryTextWithWrongExtension(){
        val invalid=file("notes.tar","This is an ordinary text file, not a TAR archive.")
        assertTrue("A non-TAR file must not be presented as an empty valid archive",runCatching{ArchiveOps.entries(invalid)}.isFailure)
    }
    @Test fun editingOneMixedEndingLineDoesNotChangeItsUntouchedNewline(){
        val f=file("mixed.txt","first\r\nsecond\nthird\r\n")
        val original=TextDocuments.read(f)
        TextDocuments.save(f,original,"first\nsecond edited\nthird\n",true)
        assertEquals("first\r\nsecond edited\nthird\r\n",f.readText())
    }
    @Test fun ordinaryTarWithHistoricalTimestampCanBeExtracted(){
        val archive=File(root,"historical.tar");val timestamp=-86400000L
        TarArchiveOutputStream(archive.outputStream()).use{tar->
            tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
            val payload="Historical document".toByteArray();val entry=TarArchiveEntry("old.txt")
            entry.size=payload.size.toLong();entry.modTime=java.util.Date(timestamp)
            tar.putArchiveEntry(entry);tar.write(payload);tar.closeArchiveEntry()
        }
        val out=File(root,"output");ArchiveOps.extract(archive,out)
        assertEquals("Historical document",File(out,"old.txt").readText())
        assertEquals(timestamp,Files.getLastModifiedTime(File(out,"old.txt").toPath()).toMillis())
    }
    @Test fun successfulSingleFileCopyClearsRegistrationAndPreservesContent(){
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val f=file("source.txt");val parent=dir("out");val out=File(parent,"copy.txt")
        FileOps.copy(f,out,true);assertEquals(f.readText(),out.readText());assertTrue(registry.pending().isEmpty());assertEquals(listOf(out),parent.listFiles().orEmpty().toList())
    }
    @Test fun nestedDirectoryTimestampsSurviveNormalArchiveRoundTrips(){
        val source=dir("folder");val child=File(source,"child").apply{mkdir()};val f=File(child,"note.txt").apply{writeText("Ordinary document")}
        val stamp=1600000000000L;assertTrue(f.setLastModified(stamp));assertTrue(child.setLastModified(stamp));assertTrue(source.setLastModified(stamp))
        for(ext in listOf("zip","tar","7z")){
            val archive=File(root,"ordinary.$ext");val out=File(root,"out-$ext")
            ArchiveOps.create(listOf(source),archive);ArchiveOps.extract(archive,out)
            for(path in listOf("folder","folder/child","folder/child/note.txt"))assertTrue(kotlin.math.abs(File(out,path).lastModified()-stamp)<=2000)
        }
    }
    @Test fun normalEmptyGzipCanBeListedAndExtracted(){
        val archive=File(root,"empty.gz");GZIPOutputStream(archive.outputStream()).use{}
        assertEquals(listOf("empty"),ArchiveOps.entries(archive));val out=File(root,"output");ArchiveOps.extract(archive,out)
        assertTrue(File(out,"empty").isFile);assertEquals(0L,File(out,"empty").length())
    }
    @Test fun validEmptyTarIsAnEmptyArchive(){
        val archive=File(root,"empty.tar");TarArchiveOutputStream(archive.outputStream()).use{}
        assertTrue(ArchiveOps.entries(archive).isEmpty());val out=File(root,"output");ArchiveOps.extract(archive,out)
        assertTrue(out.isDirectory);assertTrue(out.listFiles().orEmpty().isEmpty())
    }
    @Test fun unchangedUtf32SaveAsRetainsExactBytes(){
        val data=byteArrayOf(0,0,0xFE.toByte(),0xFF.toByte())+"Unicode Ω\r\n".toByteArray(Charsets.UTF_32BE)
        val f=File(root,"source.txt").apply{writeBytes(data)};val out=File(root,"copy.txt")
        val snapshot=TextDocuments.read(f);TextDocuments.save(out,snapshot,snapshot.text,false)
        assertArrayEquals(data,out.readBytes())
    }
    @Test fun recoveryCopyOfHealthyLockedVaultCanBeReadWithOriginalPassword(){
        val original=Vault(dir("vault"));val f=file("source.txt")
        original.unlock("ordinary-local-password".toCharArray());original.add(f);original.lock()
        val backup=original.recoveryCopy(File(root,"recovery.zip"));val restored=Vault(dir("restored"))
        restored.restoreBackup(backup,"ordinary-local-password".toCharArray());restored.unlock("ordinary-local-password".toCharArray())
        assertEquals(f.readText(),restored.export(restored.list().single(),dir("out")).readText())
    }
}
