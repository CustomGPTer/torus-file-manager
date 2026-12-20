// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Test
import org.junit.Assert.*

class Release103Test {
    @Test fun treeFingerprintIncludesDescendantContent(){
        val root=Files.createTempDirectory("torus-tree-test").toFile()
        try{val f=File(root,"child.txt").apply{writeText("one")};val first=FileOps.treeFingerprint(root);f.writeText("two");assertNotEquals(first,FileOps.treeFingerprint(root))}finally{root.deleteRecursively()}
    }
    @Test fun unclaimedStagingIsRetainedForManualReview(){
        val root=Files.createTempDirectory("torus-stage-review").toFile()
        try{val registry=StageRegistry(File(root,"records"));val stage=File(root,".torus-${UUID.randomUUID()}.part");registry.record(stage);stage.writeText("Unconfirmed");assertTrue(stage in registry.pending());assertFalse(registry.canClean(stage));assertFalse(registry.clean(stage));assertEquals("Unconfirmed",stage.readText())}finally{root.deleteRecursively()}
    }
    @Test fun explicitlyConvertedTextUsesRequestedEncodingAndSeparators(){
        val root=Files.createTempDirectory("torus-encoding").toFile()
        try{val f=File(root,"text.txt").apply{writeText("Alpha\r\nΩ\r")};val out=File(root,"converted.txt");val snapshot=TextDocuments.read(f);TextDocuments.save(out,snapshot,snapshot.text,false,encoding=Charsets.UTF_16LE,delimiter="\n");val bytes=out.readBytes();assertEquals(0xFF.toByte(),bytes[0]);assertEquals(0xFE.toByte(),bytes[1]);assertEquals("Alpha\nΩ\n",bytes.copyOfRange(2,bytes.size).toString(Charsets.UTF_16LE))}finally{root.deleteRecursively()}
    }
    @Test fun archiveErrorsOnlyIdentifyActualPasswordCategories(){
        assertFalse(ArchiveOps.passwordRequired(java.io.IOException("Format unavailable")))
        assertFalse(ArchiveOps.passwordRequired(java.util.concurrent.CancellationException("Cancelled")))
        assertTrue(ArchiveOps.passwordRequired(net.lingala.zip4j.exception.ZipException("Wrong password",net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD)))
    }
    @Test fun lockedVaultRecoveryCopyContainsOnlyEncryptedRecordFiles(){
        val root=Files.createTempDirectory("torus-recovery-copy").toFile()
        try{val f=File(root,"note.txt").apply{writeText("Ordinary private content")};val vault=Vault(File(root,"vault"));vault.unlock("local-test-password".toCharArray());vault.add(f);vault.lock();val zip=vault.recoveryCopy(File(root,"recovery.zip"));val names=ArchiveOps.entries(zip);assertTrue("identity" in names);assertTrue(names.any{it.endsWith(".data")});assertTrue(names.any{it.endsWith(".meta")});assertFalse(names.any{it=="note.txt"});assertFalse(vault.unlocked)}finally{root.deleteRecursively()}
    }
}
