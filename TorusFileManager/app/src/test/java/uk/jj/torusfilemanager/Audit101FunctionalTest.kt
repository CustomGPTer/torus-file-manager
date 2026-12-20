// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.concurrent.CancellationException
import net.lingala.zip4j.ZipFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class Audit101FunctionalTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-101-audit").toFile()}
    @After fun cleanup(){root.deleteRecursively()}
    private fun dir(name:String)=File(root,name).apply{mkdirs()}
    private fun file(name:String,text:String="local test data")=File(root,name).apply{parentFile.mkdirs();writeText(text)}
    @Test fun ordinaryTarDotRootIsExtractable(){val archive=File(root,"normal-root.tar");TarArchiveOutputStream(archive.outputStream()).use{tar->val folder=TarArchiveEntry("./");folder.size=0;tar.putArchiveEntry(folder);tar.closeArchiveEntry();val content="normal tar file".toByteArray();val e=TarArchiveEntry("./note.txt");e.size=content.size.toLong();tar.putArchiveEntry(e);tar.write(content);tar.closeArchiveEntry()};val out=File(root,"extracted");ArchiveOps.extract(archive,out);assertEquals("normal tar file",File(out,"note.txt").readText())}
    @Test fun mixedLineEndingsSurviveAnUnchangedSave(){val f=File(root,"mixed.txt");val bytes="one\r\ntwo\nthree\rfour".toByteArray();f.writeBytes(bytes);val s=TextDocuments.read(f);TextDocuments.save(f,s,s.text,true);assertArrayEquals(bytes,f.readBytes())}
    @Test fun utf32BomIsNotMisreadAsUtf16(){val f=File(root,"unicode32.txt");val bytes=byteArrayOf(0xFF.toByte(),0xFE.toByte(),0,0)+"Test Ω".toByteArray(Charset.forName("UTF-32LE"));f.writeBytes(bytes);val s=TextDocuments.read(f);assertEquals("Test Ω",s.text)}
    @Test fun encryptedEmptyFolderIsNotReportedAsAnEncryptedArchive(){val folder=dir("empty");val output=File(root,"encrypted.zip");try{ArchiveOps.create(listOf(folder),output,"a-local-password",ArchiveOps.Format.ZIP_AES)}catch(e:IllegalArgumentException){assertFalse(output.exists());return};ZipFile(output,"a-local-password".toCharArray()).use{zip->assertTrue("An archive reported as encrypted must contain an encrypted entry",zip.isEncrypted)}}
    @Test fun ordinaryFolderWithLinkIsNotSilentlyIncomplete(){val folder=dir("source");val f=File(folder,"original.txt").apply{writeText("file")};Files.createSymbolicLink(File(folder,"alias.txt").toPath(),f.toPath());val archive=File(root,"folder.zip");try{ArchiveOps.create(listOf(folder),archive)}catch(e:Exception){assertFalse(archive.exists());return};assertTrue("If accepted, the selected folder must not silently omit a link",ArchiveOps.entries(archive).any{it.endsWith("alias.txt")})}
    @Test fun interruptedVaultBodyIsReportedAsDamaged(){val vaultDir=dir("vault");val v=Vault(vaultDir);v.unlock("local-vault-password".toCharArray());v.add(file("note.txt"));val item=v.list().single();File(vaultDir,"${item.id}.data").writeBytes(byteArrayOf());assertTrue("A visibly truncated encrypted record should be reported as damaged",v.damagedCount()>0)}
    @Test fun missingVaultBodyIsReportedAsDamaged(){val vaultDir=dir("vault");val v=Vault(vaultDir);v.unlock("local-vault-password".toCharArray());v.add(file("note.txt"));val item=v.list().single();assertTrue(File(vaultDir,"${item.id}.data").delete());assertEquals(1,v.damagedCount());assertTrue(v.list().isEmpty())}
    @Test fun utf8BomAndCrlfArePreserved(){val f=File(root,"bom.txt");val bom=byteArrayOf(0xEF.toByte(),0xBB.toByte(),0xBF.toByte());f.writeBytes(bom+"one\r\ntwo".toByteArray());val s=TextDocuments.read(f);assertEquals("one\ntwo",s.text);TextDocuments.save(f,s,"new\ntext",true);assertArrayEquals(bom+"new\r\ntext".toByteArray(),f.readBytes())}
    @Test fun emptyFileCanBeEncryptedAndExtracted(){val f=File(root,"empty.txt").apply{createNewFile()};val archive=File(root,"empty.zip");ArchiveOps.create(listOf(f),archive,"empty-file-password",ArchiveOps.Format.ZIP_AES);val output=File(root,"out");ArchiveOps.extract(archive,output,"empty-file-password");assertTrue(File(output,"empty.txt").isFile);assertEquals(0L,File(output,"empty.txt").length())}
    @Test fun unicodeLongNamesRoundTripAcrossFormats(){val name="Résumé 日本語 "+"a".repeat(130)+".txt";val f=file(name,"content");for(ext in listOf("zip","7z","tar")){val ar=File(root,"unicode.$ext");ArchiveOps.create(listOf(f),ar);val out=File(root,"out-$ext");ArchiveOps.extract(ar,out);assertEquals("content",File(out,name).readText())}}
    @Test fun sameNamedFolderRootsRemainDistinct(){val a=dir("first/shared");val b=dir("second/shared");File(a,"value.txt").writeText("first");File(b,"value.txt").writeText("second");for(ext in listOf("zip","7z","tar")){val ar=File(root,"folders.$ext");ArchiveOps.create(listOf(a,b),ar);val out=File(root,"out-$ext");ArchiveOps.extract(ar,out);assertEquals(setOf("first","second"),FileOps.walk(out).filter{it.isFile}.map{it.readText()}.toSet())}}
    @Test fun selectedArchiveFolderDoesNotExtractUnrelatedContent(){val folder=dir("folder");val a=File(folder,"first").apply{mkdir()};File(a,"inside.txt").writeText("inside");File(folder,"other.txt").writeText("other");for(ext in listOf("zip","7z","tar")){val ar=File(root,"selection.$ext");ArchiveOps.create(listOf(folder),ar);val out=File(root,"out-$ext");ArchiveOps.extract(ar,out,selected="folder/first");assertEquals("inside",File(out,"folder/first/inside.txt").readText());assertFalse(File(out,"folder/other.txt").exists())}}
    @Test fun unknownLengthDocumentImportPreservesAllBytes(){val data=ByteArray(300_011){(it*17).toByte()};val out=File(root,"document");assertEquals(data.size.toLong(),FileOps.importStream(out,ByteArrayInputStream(data)));assertArrayEquals(data,out.readBytes())}
    @Test fun interruptedProviderReadPublishesNoOutput(){val out=File(root,"document");val input=object:InputStream(){var first=true;override fun read():Int=throw IOException("Read unavailable");override fun read(b:ByteArray,off:Int,len:Int):Int{if(!first)throw IOException("Read unavailable");first=false;b[off]=1;return 1}};assertThrows(IOException::class.java){FileOps.importStream(out,input)};assertFalse(out.exists());assertTrue(root.listFiles()!!.none{it.name.endsWith(".part")})}
    @Test fun renameToCurrentNameIsNoOp(){val f=file("unchanged.txt","one");assertEquals(0,FileOps.batchRename(listOf(f to f)));assertEquals("one",f.readText())}
    @Test fun rejectedPasswordChangeKeepsOriginalVault(){val v=Vault(dir("vault"));v.unlock("original-local-password".toCharArray());v.add(file("note.txt"));assertThrows(Exception::class.java){v.changePassword("incorrect-password".toCharArray(),"new-local-password".toCharArray())};v.lock();v.unlock("original-local-password".toCharArray());assertEquals("note.txt",v.list().single().name)}
    @Test fun vaultLockDuringImportStopsPublication(){val v=Vault(dir("vault"));v.unlock("import-local-password".toCharArray());val source=File(root,"large").apply{writeBytes(ByteArray(2_000_000))};var calls=0;assertThrows(CancellationException::class.java){v.add(source,check={if(++calls==2)v.lock()})};v.unlock("import-local-password".toCharArray());assertTrue(v.list().isEmpty());assertEquals(0,v.damagedCount())}
    @Test fun vaultLockDuringExportLeavesNoPlaintext(){val v=Vault(dir("vault"));v.unlock("export-local-password".toCharArray());v.add(File(root,"large").apply{writeBytes(ByteArray(2_000_000))});val item=v.list().single();val out=dir("out");var calls=0;assertThrows(CancellationException::class.java){v.export(item,out,check={if(++calls==2)v.lock()})};assertTrue(out.listFiles()!!.isEmpty())}
    @Test fun hiddenDirectoryBytesAreExcludedFromMeasurement(){val folder=dir("data");val hidden=File(folder,".hidden").apply{mkdir()};File(hidden,"private.txt").writeBytes(ByteArray(500));File(folder,"visible.txt").writeBytes(ByteArray(100));val value=FileOps.measure(folder,includeHidden=false);assertEquals(100L,value.bytes);assertEquals(1L,value.files)}
    @Test fun textSaveAsDoesNotOverwriteExistingDestination(){val a=file("original.txt","original");val b=file("existing.txt","existing");val snapshot=TextDocuments.read(a);assertThrows(IllegalArgumentException::class.java){TextDocuments.save(b,snapshot,"new",false)};assertEquals("existing",b.readText());assertEquals("original",a.readText())}
}
