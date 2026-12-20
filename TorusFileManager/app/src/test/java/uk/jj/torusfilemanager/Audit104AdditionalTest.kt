// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Ordinary, disposable data-integrity and compatibility checks. */
class Audit104AdditionalTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-audit-104").toFile()}
    @After fun cleanup(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}
    private fun file(name:String,payload:String="Ordinary local document")=File(root,name).apply{parentFile!!.mkdirs();writeText(payload)}

    @Test fun historicalDocumentCanBeCompressedIntoTarWithoutLosingDate(){
        val source=file("historical.txt","Ordinary historical document")
        val time=-86400000L
        Files.setLastModifiedTime(source.toPath(),FileTime.fromMillis(time))
        val archive=File(root,"historical.tar")
        ArchiveOps.create(listOf(source),archive)
        val out=File(root,"out");val warnings=ArchiveOps.extract(archive,out)
        assertEquals(source.readText(),File(out,source.name).readText())
        assertTrue(warnings.isEmpty())
        assertEquals(time,Files.getLastModifiedTime(File(out,source.name).toPath()).toMillis())
    }
    @Test fun normalEmptyZipCanBeBrowsedAndExtracted(){
        val archive=File(root,"empty.zip");ZipOutputStream(archive.outputStream()).use{}
        assertTrue(ArchiveOps.entries(archive).isEmpty())
        val out=File(root,"out");ArchiveOps.extract(archive,out)
        assertTrue(out.isDirectory);assertTrue(out.listFiles().orEmpty().isEmpty())
    }
    @Test fun normalTruncatedGzipDoesNotPublishAnExtraction(){
        val archive=File(root,"ordinary.gz");GZIPOutputStream(archive.outputStream()).use{it.write(ByteArray(20000){(it*7).toByte()})}
        java.io.RandomAccessFile(archive,"rw").use{it.setLength(it.length()-5)}
        val out=File(root,"out")
        assertTrue(runCatching{ArchiveOps.extract(archive,out)}.isFailure)
        assertFalse(out.exists());assertTrue(root.listFiles().orEmpty().none{it.name.endsWith(".part")})
    }
    @Test fun copyStageMessagesFollowThePublicationSequence(){
        val source=file("note.txt");val target=File(root,"copy.txt")
        val phases=mutableListOf<String>();var bytes=0L
        FileOps.copy(source,target,true,progress={bytes+=it},status={phases.add(it)})
        val size=FileOps.readableSize(source.length())
        assertEquals(listOf("Planning and hashing source","Copying file data","Verifying source and staged output","Verifying source","Verifying source · $size / $size","Verifying staged output","Verifying staged output · $size / $size","Publishing verified copy"),phases)
        assertEquals(source.length(),bytes);assertEquals(source.readText(),target.readText())
    }
    @Test fun cancelledPublicationCleansRegisteredFolderWithKnownMembership(){
        val source=dir("source");File(source,"note.txt").writeText("Local data");File(source,"empty").mkdir()
        val registry=StageRegistry(dir("journal"));FileOps.stageRegistry=registry
        val out=dir("dest");val destination=File(out,"copied")
        assertThrows(CancellationException::class.java){FileOps.copy(source,destination,status={if(it=="Publishing verified copy")throw CancellationException("Test")})}
        assertFalse(destination.exists());assertTrue(out.listFiles().orEmpty().isEmpty());assertTrue(registry.pending().isEmpty())
    }
    @Test fun cancelledArchiveExtractionCleansRegisteredTree(){
        val source=dir("source");File(source,"note.txt").writeText("Local document")
        val archive=File(root,"ordinary.zip");ArchiveOps.create(listOf(source),archive)
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val out=dir("destination");val destination=File(out,"extracted")
        assertThrows(CancellationException::class.java){ArchiveOps.extract(archive,destination,progress={throw CancellationException("Test")})}
        assertFalse(destination.exists());assertTrue(out.listFiles().orEmpty().isEmpty());assertTrue(registry.pending().isEmpty())
    }
    @Test fun utf16MixedLineSubstitutionPreservesOriginalSeparatorAndBom(){
        val input="first\r\nsecond\nthird\r\n";val f=File(root,"unicode.txt").apply{writeBytes(byteArrayOf(0xFF.toByte(),0xFE.toByte())+input.toByteArray(Charsets.UTF_16LE))}
        val snapshot=TextDocuments.read(f)
        TextDocuments.save(f,snapshot,"first\nmodified Ω\nthird\n",true)
        assertArrayEquals(byteArrayOf(0xFF.toByte(),0xFE.toByte())+"first\r\nmodified Ω\nthird\r\n".toByteArray(Charsets.UTF_16LE),f.readBytes())
    }
    @Test fun multipleOrdinarySubstitutionsPreserveMixedSeparators(){
        val f=file("mixed.txt","one\r\ntwo\nthree\r\nfour\r")
        val snapshot=TextDocuments.read(f);TextDocuments.save(f,snapshot,"new one\nnew two\nthree\nfour\n",true)
        assertEquals("new one\r\nnew two\nthree\r\nfour\r",f.readText())
    }
    @Test fun preExistingDestinationRemainsIntactWhenCopyIsRefused(){
        val source=file("source.txt","Source");val out=file("destination.txt","Keep existing")
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        assertThrows(IllegalArgumentException::class.java){FileOps.copy(source,out)}
        assertEquals("Keep existing",out.readText());assertTrue(registry.pending().isEmpty())
    }
    @Test fun residualEncryptedRecordIsReportedWithoutLosingHealthyItem(){
        val folder=dir("vault");val v=Vault(folder);v.unlock("ordinary-local-password".toCharArray());v.add(file("note.txt"))
        val item=v.list().single();val partial=File(folder,"${item.id}.meta.partial")
        File(folder,"${item.id}.meta").copyTo(partial)
        val inventory=v.inventory()
        assertEquals(1,inventory.items.size);assertEquals(1,inventory.residual);assertEquals(1,v.verifyIntegrity().second)
        assertEquals("Ordinary local document",v.export(item,dir("output")).readText())
    }
    @Test fun cancellationDuringPrivateVaultExportRemovesPrivateStage(){
        val v=Vault(dir("vault"));val f=File(root,"large.txt").apply{writeBytes(ByteArray(1500000){(it*11).toByte()})}
        v.unlock("ordinary-local-password".toCharArray());v.add(f)
        val registry=StageRegistry(dir("registry"));FileOps.stageRegistry=registry
        val out=dir("output")
        assertThrows(CancellationException::class.java){v.export(v.list().single(),out,progress={throw CancellationException("Cancel")})}
        assertTrue(out.listFiles().orEmpty().isEmpty());assertTrue(registry.pending().isEmpty())
        assertTrue(root.listFiles().orEmpty().none{it.name.endsWith(".part")})
    }
    @Test fun validArchiveWithNoSelectedMatchDoesNotPublish(){
        val f=file("note.txt");val archive=File(root,"archive.zip");ArchiveOps.create(listOf(f),archive)
        val out=File(root,"output");assertThrows(IllegalArgumentException::class.java){ArchiveOps.extract(archive,out,selected="not-present")}
        assertFalse(out.exists());assertEquals("Ordinary local document",f.readText())
    }
}
