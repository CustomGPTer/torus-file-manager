// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Test
import org.junit.Assert.*

class Release102Test {
    @Test fun staleAuthorizationCannotUnlockNextSession() {
        val gate=SessionAuthorization()
        gate.enter()
        val old=gate.ticket()
        assertTrue(gate.accept(old))
        gate.leave()
        gate.enter()
        assertFalse(gate.accept(old))
        assertFalse(gate.allows(true))
        assertTrue(gate.accept(gate.ticket()))
    }

    @Test fun stagingRecoveryDoesNotRemoveUnregisteredFiles() {
        val root=Files.createTempDirectory("torus-stage-test").toFile()
        try {
            val records=File(root,"records")
            val registry=StageRegistry(records)
            val tracked=File(root,".torus-${UUID.randomUUID()}.part")
            val unrelated=File(root,".torus-${UUID.randomUUID()}.part").apply{writeText("Keep")}
            registry.record(tracked)
            tracked.writeText("Interrupted");registry.claim(tracked)
            val reopened=StageRegistry(records)
            assertEquals(listOf(tracked),reopened.pending())
            assertFalse(reopened.clean(unrelated))
            assertTrue(reopened.clean(tracked))
            assertEquals("Keep",unrelated.readText())
            assertTrue(reopened.pending().isEmpty())
        } finally {root.deleteRecursively()}
    }

    @Test fun encryptedBackupRoundTripPreservesContents() {
        val root=Files.createTempDirectory("torus-backup-test").toFile()
        try {
            val source=File(root,"document.txt").apply{writeText("Private test document")}
            val first=Vault(File(root,"first"))
            first.unlock("local-test-password".toCharArray())
            first.add(source)
            val backup=first.backup(File(root,"backup.zip"))
            val restored=Vault(File(root,"restored"))
            restored.restoreBackup(backup,"local-test-password".toCharArray())
            restored.unlock("local-test-password".toCharArray())
            assertEquals(Pair(1,0),restored.verifyIntegrity())
            val out=File(root,"export").apply{mkdir()}
            assertEquals(source.readText(),restored.export(restored.list().single(),out).readText())
        } finally {root.deleteRecursively()}
    }
}
