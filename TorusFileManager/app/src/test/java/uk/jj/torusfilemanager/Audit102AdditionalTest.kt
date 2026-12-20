// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Disposable, ordinary files only. No user storage is touched. */
class Audit102AdditionalTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-audit-102").toFile()}
    @After fun cleanup(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}
    private fun file(name:String,payload:String="Ordinary local document")=File(root,name).apply{parentFile.mkdirs();writeText(payload)}
    @Test fun verifiedFolderCopyDetectsNewChildDuringCopy(){
        val source=dir("source");File(source,"first.txt").writeText("Original")
        val dest=File(root,"destination");var changed=false
        val result=runCatching{FileOps.copy(source,dest,true,progress={if(!changed){changed=true;File(source,"new.txt").writeText("Added during copy")}})}
        assertTrue("A concurrently changed folder should not be silently reported as a complete verified copy",result.isFailure||File(dest,"new.txt").isFile)
    }
    @Test fun archiveCreationDetectsNewChildDuringCreation(){
        val source=dir("source");File(source,"first.txt").writeText("Original")
        val output=File(root,"output.zip");var changed=false
        val result=runCatching{ArchiveOps.create(listOf(source),output,progress={if(!changed){changed=true;File(source,"new.txt").writeText("Added during compression")}})}
        assertTrue("A changed folder should be refused or all current files included",result.isFailure||ArchiveOps.entries(output).any{it.endsWith("new.txt")})
    }
    @Test fun sameLengthVaultSourceEditIsNotReportedAsCurrentSnapshot(){
        val source=file("note.txt","old!");val v=Vault(dir("vault"))
        v.unlock("local-audit-password".toCharArray());var changed=false
        val result=runCatching{v.add(source,progress={if(!changed&&it>0){changed=true;source.writeText("new!")}})}
        assertTrue("Import must detect a source edited during encryption or contain the final contents",
            result.isFailure||v.export(v.list().single(),dir("out")).readText()==source.readText())
    }
    @Test fun editedMixedEndingsRetainExistingLineSeparatorsAfterInsertion(){
        val f=file("mixed.txt","one\r\ntwo\nthree\r")
        val snapshot=TextDocuments.read(f)
        TextDocuments.save(f,snapshot,"new\none\ntwo\nthree\n",true)
        assertTrue("Existing two/three line-ending relationship should survive insertion",f.readText().contains("one\r\ntwo\nthree\r"))
    }
    @Test fun zipRoundTripPreservesFileModificationDate(){
        val source=file("note.txt");val stamp=1_600_000_000_000L
        assertTrue(source.setLastModified(stamp))
        val archive=File(root,"ordinary.zip");ArchiveOps.create(listOf(source),archive)
        val out=File(root,"extracted");ArchiveOps.extract(archive,out)
        assertTrue("ZIP extraction should preserve meaningful modification dates",kotlin.math.abs(File(out,source.name).lastModified()-stamp)<=2000)
    }
    @Test fun emptyVaultBackupRestoresSuccessfully(){
        val first=Vault(dir("vault"));first.unlock("local-audit-password".toCharArray())
        val backup=first.backup(File(root,"empty.zip"))
        val second=Vault(dir("restore"));second.restoreBackup(backup,"local-audit-password".toCharArray())
        second.unlock("local-audit-password".toCharArray());assertTrue(second.list().isEmpty())
    }
    @Test fun incorrectBackupPasswordLeavesDestinationEmpty(){
        val first=Vault(dir("vault"));first.unlock("local-audit-password".toCharArray());first.add(file("note.txt"))
        val backup=first.backup(File(root,"backup.zip"));val target=dir("restore");val second=Vault(target)
        assertThrows(IllegalArgumentException::class.java){second.restoreBackup(backup,"different-password".toCharArray())}
        assertFalse(second.configured);assertTrue(target.listFiles().orEmpty().isEmpty())
    }
    @Test fun restoreNeverReplacesConfiguredVault(){
        val first=Vault(dir("vault"));first.unlock("local-audit-password".toCharArray());first.add(file("first.txt"))
        val backup=first.backup(File(root,"backup.zip"))
        val second=Vault(dir("other"));second.unlock("different-password".toCharArray());second.add(file("keep.txt"))
        assertThrows(IllegalArgumentException::class.java){second.restoreBackup(backup,"local-audit-password".toCharArray())}
        assertEquals("keep.txt",second.list().single().name)
    }
    @Test fun cancelledBackupDoesNotPublish(){
        val first=Vault(dir("vault"));first.unlock("local-audit-password".toCharArray());first.add(file("first.txt"))
        val backup=File(root,"backup.zip")
        assertThrows(CancellationException::class.java){first.backup(backup){throw CancellationException("Test cancellation")}}
        assertFalse(backup.exists());assertEquals(1,first.verifyIntegrity().first)
    }
    @Test fun originalTextSaveAsPreservesMixedEndingBytes(){
        val f=file("mixed.txt","one\r\ntwo\nthree\r");val snapshot=TextDocuments.read(f);val output=File(root,"copy.txt")
        TextDocuments.save(output,snapshot,snapshot.text,false)
        assertArrayEquals(f.readBytes(),output.readBytes())
    }
    @Test fun cancelledFolderCopyClearsRegisteredStage(){
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val source=dir("source");File(source,"note.txt").writeText("Document")
        val out=File(root,"out")
        assertThrows(CancellationException::class.java){FileOps.copy(source,out,true,progress={throw CancellationException("stop")})}
        assertFalse(out.exists());assertTrue(registry.pending().isEmpty())
    }
    @Test fun multipleUnicodeArchiveFormatsRetainEmptyFilesAndFolders(){
        val folder=dir("βλέπουμε");File(folder,"空").mkdir();File(folder,"empty").createNewFile()
        for(ext in listOf("zip","tar","7z")){
            val archive=File(root,"archive.$ext");ArchiveOps.create(listOf(folder),archive)
            val dest=File(root,"out-$ext");ArchiveOps.extract(archive,dest)
            assertTrue(File(dest,"βλέπουμε/空").isDirectory);assertEquals(0,File(dest,"βλέπουμε/empty").length());assertTrue(File(dest,"βλέπουμε/empty").isFile)
        }
    }
}
