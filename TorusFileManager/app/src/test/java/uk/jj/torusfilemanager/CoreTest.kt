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

class CoreTest {
    private lateinit var root: File
    @Before fun init(){root=Files.createTempDirectory("torus-test").toFile()}
    @After fun cleanup(){root.deleteRecursively()}
    private fun source()=File(root,"sample.txt").apply{writeText("Torus private file manager\nContent integrity test")}
    @Test fun verifiedCopyAndMove(){val source=source();val copy=File(root,"copy.txt");FileOps.copy(source,copy);assertEquals(FileOps.digest(source),FileOps.digest(copy));val moved=File(root,"moved.txt");FileOps.move(copy,moved);assertFalse(copy.exists());assertEquals(source.readText(),moved.readText())}
    @Test fun existingDestinationPreserved(){val source=source();val dst=File(root,"existing.txt").apply{writeText("Don't overwrite")};assertThrows(IllegalArgumentException::class.java){FileOps.copy(source,dst)};assertEquals("Don't overwrite",dst.readText());assertNotEquals(dst,FileOps.unique(root,dst.name))}
    @Test fun selfAndNestedCopyRejected(){val folder=File(root,"a").apply{mkdir()};assertThrows(IllegalArgumentException::class.java){FileOps.copy(folder,File(folder,"another"))};assertFalse(File(folder,"another").exists())}
    @Test fun canceledCopyDoesNotPublish(){val source=File(root,"large").apply{writeBytes(ByteArray(512*1024))};val dst=File(root,"dest");var callbacks=0;assertThrows(CancellationException::class.java){FileOps.copy(source,dst,check={if(++callbacks>=3)throw CancellationException()})};assertFalse(dst.exists());assertTrue(source.exists());assertFalse(root.listFiles()!!.any{it.name.endsWith(".part")})}
    @Test fun archiveRoundTrips(){val source=source();for(ext in listOf("zip","7z","tar")){val archive=File(root,"archive.$ext");ArchiveOps.create(listOf(source),archive);assertTrue(ArchiveOps.entries(archive).contains(source.name));val out=File(root,"extract-$ext");ArchiveOps.extract(archive,out);assertEquals(source.readText(),File(out,source.name).readText())}}
    @Test fun encryptedZipRoundTrip(){val source=source();val archive=File(root,"private.zip");ArchiveOps.create(listOf(source),archive,"long-password");val out=File(root,"private");ArchiveOps.extract(archive,out,"long-password");assertEquals(source.readText(),File(out,source.name).readText());val broken=File(root,"wrong");assertThrows(Exception::class.java){ArchiveOps.extract(archive,broken,"wrong-password")};assertFalse(broken.exists())}
    @Test fun gzipRoundTrip(){val source=source();val gz=File(root,"sample.txt.gz");GZIPOutputStream(gz.outputStream()).use{it.write(source.readBytes())};val out=File(root,"gunzip");ArchiveOps.extract(gz,out);assertEquals(source.readText(),File(out,source.name).readText())}
    @Test fun vaultRoundTripAndWrongPassword(){val source=File(root,"sample.bin").apply{writeBytes(ByteArray(2_210_983){(it*31).toByte()})};val vault=Vault(File(root,"vault"));vault.unlock("a-strong-password".toCharArray());vault.add(source);assertEquals(source.length(),vault.list().single().size);vault.lock();assertFalse(vault.unlocked);assertThrows(Exception::class.java){vault.unlock("incorrect-password".toCharArray())};vault.unlock("a-strong-password".toCharArray());val out=File(root,"output").apply{mkdir()};assertEquals(FileOps.digest(source),FileOps.digest(vault.export(vault.list().single(),out)))}
    @Test fun tamperedVaultFailsWithoutPlaintextPublication(){val source=source();val dir=File(root,"vault");val vault=Vault(dir);vault.unlock("vault-secret".toCharArray());vault.add(source);val item=vault.list().single();val file=File(dir,"${item.id}.data");val bytes=file.readBytes();bytes[20]=(bytes[20].toInt() xor 1).toByte();file.writeBytes(bytes);val out=File(root,"out").apply{mkdir()};assertThrows(Exception::class.java){vault.export(item,out)};assertTrue(out.listFiles()!!.isEmpty())}
    @Test fun reservedNamesDoNotCollide(){val first=FileOps.unique(root,"photo.jpg");assertNotEquals(first,FileOps.unique(root,"photo.jpg",setOf(first)))}
    @Test fun archiveCannotBeCreatedInsideItsOwnSource(){val source=File(root,"folder").apply{mkdir()};val output=File(source,"archive.zip");assertThrows(IllegalArgumentException::class.java){ArchiveOps.create(listOf(source),output)};assertFalse(output.exists())}
    @Test fun emptyFileVaultRoundTrip(){val source=File(root,"empty").apply{createNewFile()};val vault=Vault(File(root,"vault"));vault.unlock("empty-file-password".toCharArray());vault.add(source);val out=File(root,"out").apply{mkdir()};assertEquals(0L,vault.export(vault.list().single(),out).length())}
}
