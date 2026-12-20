// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.CancellationException
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class Release110Test {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-rev10").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    @Test fun unicodeScopeCountsCodePoints(){
        val scope="/storage/Photos/📷/"
        assertEquals(18,SearchScope.characters(scope))
        assertEquals(scope.length-1,SearchScope.characters(scope))
        assertEquals("/storage/Résumé/".length,SearchScope.characters("/storage/Résumé/"))
    }
    @Test fun restorationDistinguishesDottedDirectoryAndFile(){
        File(root,"project.docs").mkdir()
        val content=File(root,"content").apply{mkdir()}
        assertEquals("project.docs (1)",FileOps.restoreDestination(root,"project.docs",content).name)
        val file=File(root,"document.txt").apply{writeText("one")}
        assertEquals("document (1).txt",FileOps.restoreDestination(root,"document.txt",file).name)
    }
    @Test fun manualOpenEncodingHandlesBomlessUtf16(){
        val text="Torus\nRésumé\n"
        val f=File(root,"legacy.txt").apply{writeBytes(text.toByteArray(Charsets.UTF_16LE))}
        val decoded=TextDocuments.read(f,Charsets.UTF_16LE)
        assertEquals(text,decoded.text);assertTrue(decoded.bom.isEmpty())
        val out=File(root,"copy.txt")
        TextDocuments.save(out,decoded,decoded.text,false)
        assertArrayEquals(f.readBytes(),out.readBytes())
    }
    @Test fun invalidExplicitEncodingLeavesSourceUntouched(){
        val bytes=byteArrayOf(0xC3.toByte(),0x28)
        val f=File(root,"legacy.txt").apply{writeBytes(bytes)}
        assertThrows(IllegalArgumentException::class.java){TextDocuments.read(f,Charsets.UTF_8)}
        assertArrayEquals(bytes,f.readBytes())
    }
    @Test fun providerJournalDoesNotCutUnicodePreview(){
        val journal=ProviderJournal(root);val id=UUID.randomUUID().toString()
        journal.append(id,"event")
        val file=journal.reports().single()
        file.writeBytes(ByteArray(128*1024-1){'a'.code.toByte()}+"📷\n".toByteArray())
        val preview=journal.preview(file)
        assertFalse(preview.contains('\uFFFD'));assertTrue(preview.contains("Export for full recovery evidence"))
        assertTrue(file.readText().endsWith("📷\n"))
    }
    @Test fun longProviderLineDisclosesShortening(){
        val journal=ProviderJournal(root);val id=UUID.randomUUID().toString()
        journal.append(id,"a".repeat(8190)+"📷"+"more")
        val text=journal.preview(journal.reports().single())
        assertTrue(text.contains("[line shortened]"));assertFalse(text.contains('\uFFFD'))
        assertTrue(text.length<=8193)
    }
    @Test fun olderProviderReportsRemainAccessibleAndClearIsReported(){
        val journal=ProviderJournal(root)
        repeat(103){journal.append(UUID.randomUUID().toString(),"Item $it")}
        assertEquals(103,journal.count())
        assertEquals(100,journal.reports().size);assertEquals(3,journal.reports(1).size)
        assertTrue(journal.reports().intersect(journal.reports(1).toSet()).isEmpty())
        assertTrue(journal.preview(journal.reports(1).first()).startsWith("Item "))
        assertEquals(0,journal.clear());assertEquals(0,journal.count())
    }
    @Test fun indexedThumbnailChecksSecondPrecision(){
        assertTrue(ThumbnailPolicy.indexedTimestampMatches(987654321L,987654))
        assertFalse(ThumbnailPolicy.indexedTimestampMatches(987654321L,987650))
        assertTrue(ThumbnailPolicy.indexedTimestampMatches(987654321L,null))
        assertTrue(ThumbnailPolicy.indexedTimestampMatches(0L,987654))
    }
    @Test fun ordinaryVerifiedCopyReportsVerificationBytesSeparately(){
        val source=File(root,"source.bin").apply{writeBytes(ByteArray(4096){it.toByte()})}
        val dest=File(root,"copy.bin")
        val stages=mutableListOf<String>();var transferred=0L
        FileOps.copy(source,dest,progress={transferred+=it},status={stages.add(it)})
        assertEquals(4096L,transferred)
        assertTrue(stages.any{it.startsWith("Verifying source · ")&&it.contains("/")})
        assertTrue(stages.any{it.startsWith("Verifying staged output · ")&&it.contains("/")})
        assertArrayEquals(source.readBytes(),dest.readBytes())
    }
    @Test fun normalArchiveVirtualNavigationCanBeCancelled(){
        var calls=0
        assertThrows(CancellationException::class.java){ArchiveOps.browseEntries(listOf("a/a.txt","b/b.txt")){if(++calls==2)throw CancellationException("Stop")}}
    }
    @Test fun verifiedVaultBackupReturnsIntegritySummary(){
        val vault=Vault(File(root,"vault"))
        vault.unlock("ordinary test passphrase".toCharArray())
        try{
            val source=File(root,"letter.txt").apply{writeText("test")}
            vault.add(source)
            var report:Vault.Integrity?=null
            val out=vault.backupWithReport(File(root,"backup.zip"),onReport={health,_->report=health})
            assertTrue(out.isFile);assertEquals(Vault.Integrity(1,0,0),report)
        }finally{vault.lock()}
    }
}
