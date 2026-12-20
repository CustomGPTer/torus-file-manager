// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Test
import org.junit.Assert.*

class Release104Test {
    @Test fun batchRenamePrecommitFailureRestoresEarlierNames(){
        val root=Files.createTempDirectory("torus-batch-before").toFile()
        try{val first=File(root,"first.txt").apply{writeText("One")};val second=File(root,"second.txt").apply{writeText("Two")};val a=File(root,"renamed-first.txt");val b=File(root,"renamed-second.txt");assertThrows(java.io.IOException::class.java){FileOps.batchRename(listOf(first to a,second to b)){source->if(source==second)error("Second source changed")}};assertEquals("One",first.readText());assertEquals("Two",second.readText());assertFalse(a.exists());assertFalse(b.exists())}finally{root.deleteRecursively()}
    }
    @Test fun nonTarFileIsNotPublishedAsAnEmptyFolder(){
        val root=Files.createTempDirectory("torus-archive-format").toFile()
        try{val f=File(root,"note.tar").apply{writeText("Ordinary text")};val out=File(root,"out");assertThrows(IllegalArgumentException::class.java){ArchiveOps.extract(f,out)};assertFalse(out.exists())}finally{root.deleteRecursively()}
    }
    @Test fun directoryRecoveryRequiresEveryActualMemberToBeClaimed(){
        val root=Files.createTempDirectory("torus-stage-members").toFile()
        try{
            val registry=StageRegistry(File(root,"records"));val stage=File(root,".torus-${UUID.randomUUID()}.part")
            registry.record(stage);assertTrue(stage.mkdir());registry.claim(stage)
            val child=File(stage,"temporary.txt").apply{writeText("Disposable copy")};registry.claimChild(stage,child)
            assertTrue(registry.canClean(stage))
            val unrelated=File(stage,"unconfirmed.txt").apply{writeText("Retain for review")}
            assertFalse(registry.canClean(stage));assertFalse(registry.clean(stage));assertEquals("Retain for review",unrelated.readText())
        }finally{root.deleteRecursively()}
    }
    @Test fun editorRefusesOversizeOutputWithoutChangingOriginal(){
        val root=Files.createTempDirectory("torus-editor-limit").toFile()
        try{val f=File(root,"note.txt").apply{writeText("Original")};val snapshot=TextDocuments.read(f);assertThrows(IllegalArgumentException::class.java){TextDocuments.save(f,snapshot,"x".repeat(3*1024*1024+1),true)};assertEquals("Original",f.readText())}finally{root.deleteRecursively()}
    }
    @Test fun configuredVaultRestoreClearsSuppliedPassword(){
        val root=Files.createTempDirectory("torus-restore-password").toFile()
        try{val v=Vault(File(root,"vault"));v.unlock("local-audit-password".toCharArray());val pass="different-local-password".toCharArray();assertThrows(IllegalArgumentException::class.java){v.restoreBackup(File(root,"unused.zip"),pass)};assertTrue(pass.all{it=='\u0000'});assertTrue(v.unlocked)}finally{root.deleteRecursively()}
    }
    @Test fun copyPreservesHistoricalModificationTime(){
        val root=Files.createTempDirectory("torus-historical-copy").toFile()
        try{val f=File(root,"old.txt").apply{writeText("Historical")};val stamp=-86400000L;Files.setLastModifiedTime(f.toPath(),java.nio.file.attribute.FileTime.fromMillis(stamp));val out=File(root,"copy.txt");assertTrue(FileOps.copy(f,out).isEmpty());assertEquals(stamp,Files.getLastModifiedTime(out.toPath()).toMillis());assertEquals(f.readText(),out.readText())}finally{root.deleteRecursively()}
    }
}
