// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class Release105Test {
    private lateinit var root: File
    @Before fun init(){root=Files.createTempDirectory("torus-release105").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun file(name:String)=File(root,name).apply{writeText("Ordinary document")}
    @Test fun tarHistoricalAndModernDatesRoundTrip(){
        val historical=file("historical.txt")
        val modern=file("modern.txt")
        val times=listOf(-86400000L,1700000000000L)
        listOf(historical,modern).zip(times).forEach{(f,t)->Files.setLastModifiedTime(f.toPath(),FileTime.fromMillis(t))}
        val archive=File(root,"documents.tar")
        assertTrue(ArchiveOps.create(listOf(historical,modern),archive).isEmpty())
        val out=File(root,"unpacked")
        assertTrue(ArchiveOps.extract(archive,out).isEmpty())
        listOf(historical,modern).zip(times).forEach{(f,t)->val copied=File(out,f.name);assertEquals(f.readText(),copied.readText());assertEquals(t,copied.lastModified())}
    }
    @Test fun zipMetadataWarningDoesNotPreventContentPublication(){
        val source=file("historical.txt")
        Files.setLastModifiedTime(source.toPath(),FileTime.fromMillis(-86400000L))
        val archive=File(root,"documents.zip")
        val warnings=ArchiveOps.create(listOf(source),archive)
        assertTrue(archive.isFile)
        val out=File(root,"unpacked");ArchiveOps.extract(archive,out)
        assertEquals(source.readText(),File(out,source.name).readText())
        if(kotlin.math.abs(File(out,source.name).lastModified()-source.lastModified())>=2000L)assertTrue(warnings.isNotEmpty())
    }
    @Test fun dottedDirectoryAndCaseInsensitiveReservations(){
        val first=File(root,"project.docs").apply{mkdir()}
        assertEquals("project.docs (1)",FileOps.unique(root,first.name,directory=true).name)
        assertEquals("Report (1).txt",FileOps.unique(root,"Report.txt",setOf(File(root,"report.txt"))).name)
    }
    @Test fun iterativeDeletionRemovesOnlyDisposableTree(){
        val tree=File(root,"tree").apply{mkdir()}
        var current=tree
        repeat(96){current=File(current,"d").apply{mkdir()}}
        File(current,"item.txt").writeText("test")
        val other=file("keep.txt")
        assertTrue(FileOps.delete(tree));assertFalse(tree.exists());assertTrue(other.isFile)
    }
    @Test fun archiveInspectionIsNotAdvertisedAsPayloadVerification(){
        val source=file("document.txt");val archive=File(root,"archive.zip")
        ArchiveOps.create(listOf(source),archive)
        assertFalse(ArchiveOps.inspect(archive).payloadVerified)
        assertEquals(listOf("document.txt"),ArchiveOps.inspect(archive).entries)
    }
    @Test fun vaultHealthSeparatesResidualRecordsFromDamagedItems(){
        val folder=File(root,"vault").apply{mkdir()};val vault=Vault(folder)
        vault.unlock("local-test-passphrase".toCharArray());vault.add(file("doc.txt"))
        val item=vault.list().single()
        File(folder,"${item.id}.meta").copyTo(File(folder,"${item.id}.meta.partial"))
        val d=vault.integrityDetails()
        assertEquals(1,d.healthy);assertEquals(0,d.damaged);assertEquals(1,d.residual)
    }
    @Test fun deepCopyPreservesEmptyFoldersAndDirectoryDates(){
        val source=File(root,"source").apply{mkdir()}
        var current=source
        repeat(96){current=File(current,"d").apply{mkdir()}}
        File(current,"item.txt").writeText("deep document")
        val empty=File(current,"empty").apply{mkdir()}
        val date=1600000000000L
        Files.setLastModifiedTime(empty.toPath(),FileTime.fromMillis(date))
        val out=File(root,"copy")
        assertTrue(FileOps.copy(source,out).isEmpty())
        val copied=File(out,empty.relativeTo(source).path)
        assertTrue(copied.isDirectory);assertEquals(date,copied.lastModified())
        assertTrue(FileOps.sameContents(FileOps.snapshot(source),FileOps.snapshot(out)))
    }
    @Test fun archivePhaseOrderAndPublicationAreExplicit(){
        val file=file("note.txt");val target=File(root,"out.tar")
        val phases=mutableListOf<String>()
        ArchiveOps.create(listOf(file),target,status={phases.add(it)})
        assertEquals(listOf("Planning archive entries and hashing","Writing archive","Verifying archive contents and timestamps","Publishing verified archive"),phases)
        assertTrue(target.isFile)
    }
    @Test fun externalZipFixtureWithUnicodeAndEmptyFolder(){
        val archive=File(root,"external.zip")
        java.util.zip.ZipOutputStream(archive.outputStream()).use{zip->
            zip.putNextEntry(java.util.zip.ZipEntry("empty/"));zip.closeEntry()
            zip.putNextEntry(java.util.zip.ZipEntry("Résumé.txt"));zip.write("ordinary text".toByteArray());zip.closeEntry()
        }
        val target=File(root,"out");ArchiveOps.extract(archive,target)
        assertTrue(File(target,"empty").isDirectory);assertEquals("ordinary text",File(target,"Résumé.txt").readText())
    }
}
