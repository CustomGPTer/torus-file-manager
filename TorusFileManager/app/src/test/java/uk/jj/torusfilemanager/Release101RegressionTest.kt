// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class Release101RegressionTest {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-101-regression").toFile()}
    @After fun cleanup(){root.deleteRecursively()}
    private fun file(name:String,text:String="contents")=File(root,name).apply{writeText(text)}
    @Test fun encryptedSelectionIsActuallyEncrypted(){val f=file("example.txt");val out=File(root,"encrypted.zip");ArchiveOps.create(listOf(f),out,"a-long-password",ArchiveOps.Format.ZIP_AES);ZipFile(out,"a-long-password".toCharArray()).use{z->assertTrue(z.fileHeaders.single().isEncrypted)};val extracted=File(root,"out");ArchiveOps.extract(out,extracted,"a-long-password");assertEquals(f.readText(),File(extracted,f.name).readText())}
    @Test fun explicitFormatRejectsIncompatibleName(){val source=file("note.txt");val out=File(root,"example.tar");assertThrows(IllegalArgumentException::class.java){ArchiveOps.create(listOf(source),out,"a-long-password",ArchiveOps.Format.ZIP_AES)};assertFalse(out.exists())}
    @Test fun passwordCannotBeIgnoredByNonEncryptedWriter(){val source=file("note.txt");val out=File(root,"example.7z");assertThrows(IllegalArgumentException::class.java){ArchiveOps.create(listOf(source),out,"a-long-password")};assertFalse(out.exists())}
    @Test fun cancelledArchiveNeverPublishes(){val source=File(root,"blob").apply{writeBytes(ByteArray(2_000_000))};val out=File(root,"archive.zip");var callbacks=0;assertThrows(CancellationException::class.java){ArchiveOps.create(listOf(source),out,check={if(++callbacks>5)throw CancellationException()})};assertFalse(out.exists());assertTrue(root.listFiles()!!.none{it.name.endsWith(".part")})}
    @Test fun unsupportedSelectionNormalised(){val parent=File(root,"folder").apply{mkdir()};val nested=File(parent,"child.txt").apply{writeText("child")};val other=file("else.txt");assertEquals(listOf(parent,other),FileOps.normalise(listOf(parent,nested,other,parent)))}
    @Test fun undoRenameCannotOverwriteExistingFile(){val changed=file("new.txt","new content");val original=file("old.txt","existing content");assertThrows(IllegalArgumentException::class.java){FileOps.renameNoReplace(changed,original)};assertEquals("new content",changed.readText());assertEquals("existing content",original.readText())}
    @Test fun batchRenamePreflightPreservesAllSourcesOnConflict(){val f=file("alpha.txt");val g=file("beta.txt");val taken=file("taken.txt","preserve");val new=File(root,"fresh.txt");assertThrows(IllegalArgumentException::class.java){FileOps.batchRename(listOf(f to new,g to taken))};assertTrue(f.exists());assertTrue(g.exists());assertFalse(new.exists());assertEquals("preserve",taken.readText())}
    @Test fun batchRenameCanRoundTrip(){val a=file("a.txt","one");val b=file("b.txt","two");val x=File(root,"x.txt");val y=File(root,"y.txt");assertEquals(2,FileOps.batchRename(listOf(a to x,b to y)));assertEquals("one",x.readText());assertEquals(2,FileOps.batchRename(listOf(y to b,x to a)));assertEquals("two",b.readText())}
    @Test fun documentImportPublishesOnlyCompleteContent(){val data="hello document".toByteArray();val out=File(root,"imported.txt");assertEquals(data.size.toLong(),FileOps.importStream(out,ByteArrayInputStream(data),data.size.toLong()));assertArrayEquals(data,out.readBytes())}
    @Test fun incompleteDocumentImportLeavesNoFinalFile(){val out=File(root,"imported.txt");assertThrows(IllegalArgumentException::class.java){FileOps.importStream(out,ByteArrayInputStream(byteArrayOf(1,2)),3L)};assertFalse(out.exists());assertTrue(root.listFiles()!!.none{it.name.endsWith(".part")})}
    @Test fun cancelledDocumentImportLeavesNoFile(){val out=File(root,"imported.txt");var calls=0;assertThrows(CancellationException::class.java){FileOps.importStream(out,ByteArrayInputStream(ByteArray(700_000)),check={if(++calls>2)throw CancellationException()})};assertFalse(out.exists())}
    @Test fun staleUnlockDoesNotPublishKey(){val vault=Vault(File(root,"vault"));val epoch=vault.epoch();vault.lock();assertThrows(CancellationException::class.java){vault.unlock("a-test-password".toCharArray(),epoch)};assertFalse(vault.unlocked);assertFalse(vault.configured)}
    @Test fun passwordRotationKeepsOldEncryptedData(){val v=Vault(File(root,"vault"));val input=file("original.txt","preserved text");v.unlock("original-password".toCharArray());v.add(input);v.changePassword("original-password".toCharArray(),"changed-password".toCharArray());v.lock();assertThrows(IllegalArgumentException::class.java){v.unlock("original-password".toCharArray())};v.unlock("changed-password".toCharArray());val out=File(root,"export").apply{mkdir()};assertEquals("preserved text",v.export(v.list().single(),out).readText())}
    @Test fun passwordRotationRetainsWrappedDataKey(){val v=Vault(File(root,"vault"));v.unlock("initial-password".toCharArray());val dataKey=v.keyForWrapping();v.add(file("note.txt"));v.changePassword("initial-password".toCharArray(),"different-password".toCharArray());v.lock();v.unlockWrapped(dataKey);assertEquals("note.txt",v.list().single().name);v.lock()}
    @Test fun cancelledVaultImportCleansStaging(){val v=Vault(File(root,"vault"));v.unlock("cancel-import-password".toCharArray());val source=File(root,"data").apply{writeBytes(ByteArray(2_500_000))};var callbacks=0;assertThrows(CancellationException::class.java){v.add(source,check={if(++callbacks>1)throw CancellationException()})};assertTrue(v.list().isEmpty());assertEquals(0,v.damagedCount())}
    @Test fun cancelledVaultExportLeavesNoPlaintextFile(){val v=Vault(File(root,"vault"));v.unlock("cancel-export-password".toCharArray());v.add(File(root,"data").apply{writeBytes(ByteArray(2_500_000))});val out=File(root,"out").apply{mkdir()};var callbacks=0;assertThrows(CancellationException::class.java){v.export(v.list().single(),out,check={if(++callbacks>1)throw CancellationException()})};assertTrue(out.listFiles()!!.isEmpty())}
    @Test fun hiddenDirectoryDescendantsAreExcluded(){val hidden=File(root,".hidden").apply{mkdir()};File(hidden,"inside.txt").writeText("hidden");file("visible.txt");assertEquals(listOf("visible.txt"),FileOps.walk(root,includeHidden=false).filter{it.isFile}.map{it.name}.toList())}
    @Test fun utf16DocumentPreservesEncodingAndLineEndings(){val f=File(root,"utf16.txt");val original=byteArrayOf(0xFF.toByte(),0xFE.toByte())+"one\r\ntwo".toByteArray(Charsets.UTF_16LE);f.writeBytes(original);val snap=TextDocuments.read(f);assertEquals("one\ntwo",snap.text);TextDocuments.save(f,snap,"three\nfour",true);assertArrayEquals(byteArrayOf(0xFF.toByte(),0xFE.toByte())+"three\r\nfour".toByteArray(Charsets.UTF_16LE),f.readBytes())}
    @Test fun externallyChangedTextIsNotOverwritten(){val f=file("draft.txt","original");val snap=TextDocuments.read(f);f.writeText("different external version");assertThrows(IllegalArgumentException::class.java){TextDocuments.save(f,snap,"edited",true)};assertEquals("different external version",f.readText())}
    @Test fun legacyTextEncodingRetainsRepresentableCharacters(){val f=File(root,"legacy.txt");val cp=java.nio.charset.Charset.forName("windows-1252");f.writeBytes("£15 – café".toByteArray(cp));val snap=TextDocuments.read(f);assertEquals("windows-1252",snap.charset.name());TextDocuments.save(f,snap,"£20 – café",true);assertArrayEquals("£20 – café".toByteArray(cp),f.readBytes())}
    @Test fun identityDetectsChangedItem(){val f=file("identity.txt","one");val original=FileOps.identity(f);f.writeText("different contents");assertNotEquals(original,FileOps.identity(f))}
    @Test fun measurementReportsActualBytesAndCounts(){val folder=File(root,"folder").apply{mkdir()};File(folder,"a").writeBytes(ByteArray(100));File(folder,"b").writeBytes(ByteArray(200));File(folder,"empty").mkdir();val m=FileOps.measure(folder);assertEquals(300,m.bytes);assertEquals(2,m.files);assertEquals(2,m.directories);assertEquals(0,m.inaccessible)}
    @Test fun themeContrastUsesCorrectLuminance(){assertEquals(21.0,ThemeValues.contrast(0xFF000000.toInt(),0xFFFFFFFF.toInt()),0.001);assertEquals(1.0,ThemeValues.contrast(0xFF777777.toInt(),0xFF777777.toInt()),0.001);assertTrue(ThemeValues.contrast(ThemeValues.paletteDefaults[3],ThemeValues.paletteDefaults[0])>4.5)}
}
