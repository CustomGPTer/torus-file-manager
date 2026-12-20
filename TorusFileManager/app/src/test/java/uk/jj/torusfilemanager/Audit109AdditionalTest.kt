// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.UUID
import java.util.concurrent.CancellationException
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Independent, ordinary disposable file-operation regression tests. */
class Audit109AdditionalTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-audit109").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun file(name:String,text:String="ordinary")=File(root,name).apply{parentFile!!.mkdirs();writeText(text)}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}
    @Test fun virtualArchiveListingEnforcesItsTotalEntryLimit(){
        val actual=ArrayList<String>(100000)
        actual.add("reports/January.txt")
        for(i in 1 until 100000)actual.add("file-$i.txt")
        assertThrows(IllegalArgumentException::class.java){ArchiveOps.browseEntries(actual)}
    }
    @Test fun virtualArchiveListingDoesNotDuplicateExplicitParents(){
        val actual=listOf("reports/","reports/January.txt","reports/sub/note.txt")
        assertEquals(listOf("reports/","reports/January.txt","reports/sub/","reports/sub/note.txt"),ArchiveOps.browseEntries(actual))
    }
    @Test fun cancelDuringCrossStoreRemovalVerificationPreservesCancellationType(){
        val mount=File("/dev/shm")
        org.junit.Assume.assumeTrue(mount.isDirectory&&mount.canWrite()&&Files.getFileStore(root.toPath())!=Files.getFileStore(mount.toPath()))
        val second=Files.createTempDirectory(mount.toPath(),"torus-audit109-").toFile()
        try{
            val source=file("note.txt");val target=File(second,"note.txt")
            var removal=false;var removalChecks=0
            val result=runCatching{
                FileOps.move(source,target,check={if(removal&&++removalChecks==2)throw CancellationException("cancel")},phase={if(it=="removing-source")removal=true})
            }
            assertEquals(source.readText(),target.readText())
            assertTrue("Expected cancellation, got ${result.exceptionOrNull()?.javaClass?.simpleName}",result.exceptionOrNull() is CancellationException)
        }finally{second.deleteRecursively()}
    }
    @Test fun incompleteOrdinaryStreamImportNeverPublishes(){
        val registry=StageRegistry(dir("journal"));FileOps.stageRegistry=registry
        val out=File(root,"document.txt")
        assertThrows(IllegalArgumentException::class.java){FileOps.importStream(out,ByteArrayInputStream("short".toByteArray()),expected=30)}
        assertFalse(out.exists());assertTrue(registry.pending().isEmpty())
    }
    @Test fun completeStreamImportReturnsActualBytesAndClearsJournal(){
        val registry=StageRegistry(dir("journal"));FileOps.stageRegistry=registry
        val data="ordinary import".toByteArray();val out=File(root,"document.txt")
        assertEquals(data.size.toLong(),FileOps.importStream(out,ByteArrayInputStream(data),expected=data.size.toLong()))
        assertArrayEquals(data,out.readBytes());assertTrue(registry.pending().isEmpty())
    }
    @Test fun explicitUtf16BeConversionCanBeReopenedWithItsBom(){
        val source=file("note.txt","alpha\nβeta\n")
        val out=File(root,"converted.txt")
        TextDocuments.save(out,TextDocuments.read(source),"alpha\nβeta\n",false,encoding=Charsets.UTF_16BE)
        val snapshot=TextDocuments.read(out)
        assertEquals("UTF-16BE",snapshot.charset.name());assertEquals("alpha\nβeta\n",snapshot.text)
        assertArrayEquals(byteArrayOf(0xFE.toByte(),0xFF.toByte()),snapshot.bom)
    }
    @Test fun unchangedSaveAsRetainsMixedLineEndingsAndUtf8Bom(){
        val original=byteArrayOf(0xEF.toByte(),0xBB.toByte(),0xBF.toByte())+"a\r\nb\nc\r".toByteArray()
        val source=File(root,"mixed.txt").apply{writeBytes(original)};val snapshot=TextDocuments.read(source)
        val out=File(root,"copy.txt");TextDocuments.save(out,snapshot,snapshot.text,false)
        assertArrayEquals(original,out.readBytes())
    }
    @Test fun ordinaryEncryptedZipFullVerificationIncludesEmptyFile(){
        val source=dir("documents");File(source,"empty.txt").createNewFile();File(source,"note.txt").writeText("ordinary")
        val archive=File(root,"documents.zip");ArchiveOps.create(listOf(source),archive,"a test passphrase")
        val result=ArchiveOps.verify(archive,"a test passphrase")
        assertEquals(3,result.entries);assertEquals(8L,result.bytes)
    }
    @Test fun providerJournalPreviewIsBoundedButStoredReportRemainsComplete(){
        val journal=ProviderJournal(dir("provider"));val id=UUID.randomUUID().toString()
        repeat(30){journal.append(id,"event-$it "+ "x".repeat(6000))}
        val report=journal.reports().single();assertTrue(report.length()>128L*1024)
        assertTrue(journal.preview(report).contains("Export for full recovery evidence"))
        assertTrue(report.readText().contains("event-29"))
    }
    @Test fun ordinaryStageReservationCanBeReleasedWithoutCreatingOutput(){
        val journal=StageRegistry(dir("journal"));val stage=File(root,".torus-${UUID.randomUUID()}.part")
        journal.record(stage);assertTrue(journal.pending().isEmpty())
        journal.finish(stage);assertTrue(journal.pending().isEmpty())
        assertTrue(File(root,"journal").listFiles().orEmpty().isEmpty())
    }
    @Test fun previewAttemptDoesNotInvokeFollowingMethodsAfterSuccess(){
        var after=false
        val result=PreviewAttempts.run(listOf(PreviewAttempts.Step("first"){"frame"},PreviewAttempts.Step("second"){after=true;"other"}))
        assertEquals("first",result.method);assertEquals("frame",result.value);assertFalse(after)
    }
    @Test fun cancellationBetweenFailedPreviewAttemptsStopsFallback(){
        var cancel=false;var following=false
        assertThrows(CancellationException::class.java){
            PreviewAttempts.run(listOf(PreviewAttempts.Step<String>("first"){cancel=true;null},PreviewAttempts.Step("second"){following=true;"frame"}),checkpoint={if(cancel)throw CancellationException()})
        }
        assertFalse(following)
    }
}
