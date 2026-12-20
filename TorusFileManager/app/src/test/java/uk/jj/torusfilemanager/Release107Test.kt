// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class Release107Test {
    @Test fun walkthroughHasNineUniqueCompletePages(){
        val pages=HelpContent.pages
        assertEquals(9,pages.size);assertEquals(pages.size,pages.map{it.id}.distinct().size)
        assertTrue(pages.all{it.title.isNotBlank()&&it.intro.isNotBlank()&&it.tips.size>=3&&it.takeaway.isNotBlank()})
        assertEquals("welcome",HelpContent.page(-1).id);assertEquals("ready",HelpContent.page(100).id)
    }
    @Test fun navigationHelpDistinguishesTabsAndCurrentPath(){
        val page=HelpContent.page(HelpContent.index("navigation"))
        assertTrue(page.tips.any{it.label.contains("Active tab")})
        assertTrue(page.tips.any{it.label.contains("New tab")&&it.explanation.contains("independent")})
        assertTrue(page.tips.any{it.label.contains("Parent folder")})
        assertTrue(page.tips.any{it.label=="Folder path"})
    }
    @Test fun helpExplainsEmptyPrivateWorkspaceAndAllMainControls(){
        val storage=HelpContent.page(HelpContent.index("storage"))
        assertTrue(storage.intro.contains("empty workspace",ignoreCase=true))
        assertTrue(storage.tips.any{it.label=="Internal storage"})
        val controls=HelpContent.page(HelpContent.index("controls")).tips.map{it.label}.toSet()
        assertTrue(controls.containsAll(setOf("Search","⋮ More","New","Sort","Split")))
    }
    @Test fun securityInformationMatchesVaultParametersAndAvoidsAbsoluteGuarantees(){
        assertEquals(256,VaultSecurityInfo.KEY_BITS);assertEquals(128,VaultSecurityInfo.TAG_BITS)
        assertEquals(65536,VaultSecurityInfo.KDF_CHOICES.first().memoryKb);assertEquals(12,VaultSecurityInfo.IV_BYTES)
        assertEquals("Argon2id",VaultSecurityInfo.KDF_NAME)
        assertEquals("AES/GCM/NoPadding",VaultSecurityInfo.CIPHER_NAME)
        val explanation=VaultSecurityInfo.sections.joinToString(" "){it.explanation}
        assertTrue(explanation.contains("Argon2id with 64 MB"));assertTrue(explanation.contains("weak or reused password"))
        assertTrue(explanation.contains("No encryption should be described as unbreakable"))
        assertTrue(explanation.contains("original file"));assertTrue(explanation.contains("ordinary file"))
    }
    @Test fun vaultStillRoundTripsAfterSharedSecurityParameterRefactor(){
        val root=Files.createTempDirectory("torus-release107").toFile()
        try{
            val source=File(root,"document.txt").apply{writeText("Local private document")}
            val vault=Vault(File(root,"vault"));val password="a long test passphrase"
            vault.unlock(password.toCharArray());val item=vault.add(source)
            vault.lock();vault.unlock(password.toCharArray())
            val out=File(root,"out").apply{mkdirs()}
            assertEquals(source.readText(),vault.export(vault.list().single(),out).readText())
            assertTrue(source.isFile);vault.lock()
        }finally{root.deleteRecursively()}
    }
}
