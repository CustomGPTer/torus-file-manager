// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.concurrent.CancellationException
import java.util.zip.GZIPOutputStream
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class AuditFunctionalTest {
    private lateinit var root: File
    @Before fun init(){root=Files.createTempDirectory("torus-functional-audit").toFile()}
    @After fun cleanup(){root.deleteRecursively()}
    private fun directory(name:String)=File(root,name).apply{mkdirs()}
    private fun file(parent:File,name:String,value:String)=File(parent,name).apply{writeText(value)}
    @Test fun nestedCopyPreservesEmptyAndUnicodeItems(){val src=directory("source");val nested=File(src,"nested").apply{mkdir()};File(src,"empty").mkdir();val original=file(nested,"Résumé 日本語.txt","contents");val dest=File(root,"copy");FileOps.copy(src,dest);assertTrue(File(dest,"empty").isDirectory);assertEquals(FileOps.digest(original),FileOps.digest(File(dest,"nested/${original.name}")));assertEquals(FileOps.size(src),FileOps.size(dest))}
    @Test fun nestedMovePreservesContents(){val src=directory("source");file(src,"alpha.txt","alpha");val dst=File(root,"moved");FileOps.move(src,dst);assertFalse(src.exists());assertEquals("alpha",File(dst,"alpha.txt").readText())}
    @Test fun moveDoesNotReplaceExistingDestination(){val a=file(root,"a.txt","source");val b=file(root,"b.txt","destination");assertThrows(IllegalArgumentException::class.java){FileOps.move(a,b)};assertEquals("source",a.readText());assertEquals("destination",b.readText())}
    @Test fun canceledDirectoryCopyRemovesOutput(){val src=directory("source");file(src,"small.txt","one");File(src,"large.bin").writeBytes(ByteArray(1024*1024));val out=File(root,"out");var calls=0;assertThrows(CancellationException::class.java){FileOps.copy(src,out,check={if(++calls>=5)throw CancellationException()})};assertFalse(out.exists());assertTrue(src.isDirectory)}
    @Test fun progressReportsActualFileBytes(){val input=File(root,"blob").apply{writeBytes(ByteArray(2_000_123){it.toByte()})};var count=0L;FileOps.copy(input,File(root,"copy"),progress={count+=it});assertEquals(input.length(),count)}
    @Test fun ordinaryNestedArchiveRoundTrips(){val src=directory("folder");val nested=File(src,"nested").apply{mkdir()};File(src,"empty").mkdir();file(nested,"note.txt","hello");for(ext in listOf("zip","7z","tar")){val archive=File(root,"nested.$ext");ArchiveOps.create(listOf(src),archive);val out=File(root,"out-$ext");ArchiveOps.extract(archive,out);assertEquals("hello",File(out,"folder/nested/note.txt").readText());assertTrue("$ext empty folder",File(out,"folder/empty").isDirectory)}}
    @Test fun selectedArchiveEntryOnly(){val a=file(root,"first.txt","first");val b=file(root,"second.txt","second");for(ext in listOf("zip","7z","tar")){val ar=File(root,"select.$ext");ArchiveOps.create(listOf(a,b),ar);val out=File(root,"out-$ext");ArchiveOps.extract(ar,out,selected="second.txt");assertFalse(File(out,"first.txt").exists());assertEquals("second",File(out,"second.txt").readText())}}
    @Test fun uppercaseGzipExtensionUsesDecompressedFilename(){val ar=File(root,"report.txt.GZ");GZIPOutputStream(ar.outputStream()).use{it.write("report".toByteArray())};val out=File(root,"out");ArchiveOps.extract(ar,out);assertTrue("Expected decompressed name report.txt",File(out,"report.txt").isFile)}
    private fun assertSameBasenamePreserved(extension:String){val first=file(directory("first"),"report.txt","first report");val second=file(directory("second"),"report.txt","second report");val ar=File(root,"reports.$extension");ArchiveOps.create(listOf(first,second),ar);val out=File(root,"out");ArchiveOps.extract(ar,out);val contents=FileOps.walk(out).filter{it.isFile}.map{it.readText()}.toSet();assertEquals(setOf("first report","second report"),contents)}
    @Test fun zipPreservesBothOrdinarySameNamedInputs()=assertSameBasenamePreserved("zip")
    @Test fun tarPreservesBothOrdinarySameNamedInputs()=assertSameBasenamePreserved("tar")
    @Test fun sevenZipPreservesBothOrdinarySameNamedInputs()=assertSameBasenamePreserved("7z")
    @Test fun unicodeVaultRoundTrip(){val input=file(root,"Résumé 日本語.txt","private text");val v=Vault(directory("vault"));v.unlock("unicode-vault-password".toCharArray());v.add(input);val name=v.list().single().name;assertEquals(input.name,name);val out=v.export(v.list().single(),directory("out"));assertEquals(input.readText(),out.readText())}
    @Test fun repeatedVaultImportsExportUniquely(){val first=file(directory("a"),"note.txt","first");val second=file(directory("b"),"note.txt","second");val v=Vault(directory("vault"));v.unlock("repeated-note-password".toCharArray());v.add(first);v.add(second);val out=directory("out");val exports=v.list().map{v.export(it,out)};assertEquals(2,exports.distinct().size);assertEquals(setOf("first","second"),exports.map{it.readText()}.toSet())}
    @Test fun vaultReopensAndDeletionPersists(){val dir=directory("vault");val v=Vault(dir);v.unlock("persistent-vault-password".toCharArray());v.add(file(root,"note.txt","one"));v.lock();val reopened=Vault(dir);reopened.unlock("persistent-vault-password".toCharArray());assertEquals(1,reopened.list().size);reopened.remove(reopened.list().single());reopened.lock();val again=Vault(dir);again.unlock("persistent-vault-password".toCharArray());assertTrue(again.list().isEmpty())}
    @Test fun wrappedKeyReopensSameVaultInJvm(){val dir=directory("vault");val v=Vault(dir);v.unlock("test-clone-password".toCharArray());v.add(file(root,"note.txt","one"));val key=v.keyForWrapping();v.lock();val reopened=Vault(dir);reopened.unlockWrapped(key);assertEquals("note.txt",reopened.list().single().name);reopened.lock()}
}
