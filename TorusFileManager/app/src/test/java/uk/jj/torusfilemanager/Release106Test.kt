// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class Release106Test {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-release106").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    @Test fun activeReservationIsProtectedAcrossRegistryInstances(){
        val directory=File(root,"journal")
        val one=StageRegistry(directory);val two=StageRegistry(directory)
        val stage=File(root,".torus-${UUID.randomUUID()}.part")
        one.record(stage);assertTrue(two.pending().isEmpty())
        assertTrue(stage.createNewFile());one.claim(stage)
        assertFalse(two.recoverable().contains(stage));assertFalse(two.cleanRecovered(stage))
        one.finish(stage);assertTrue(two.recoverable().contains(stage));assertTrue(two.cleanRecovered(stage))
    }
    @Test fun archiveVerificationReadsEveryPayloadWithoutCreatingFiles(){
        val source=File(root,"note.txt").apply{writeText("ordinary")}
        val archive=File(root,"note.zip");ArchiveOps.create(listOf(source),archive)
        val before=root.list()!!.toSet()
        val result=ArchiveOps.verify(archive)
        assertEquals(1,result.entries);assertEquals(8L,result.bytes)
        assertEquals(before,root.list()!!.toSet())
    }
    @Test fun virtualArchiveFoldersAreAvailableForImplicitParents(){
        assertEquals(listOf("reports/","reports/2026/","reports/2026/note.txt","other.txt"),ArchiveOps.browseEntries(listOf("reports/2026/note.txt","other.txt")))
    }
    @Test fun metadataOnlyCopyLabelsItsActualVerificationLevel(){
        val source=File(root,"note.txt").apply{writeText("ordinary")}
        val target=File(root,"copy.txt");val stages=mutableListOf<String>()
        FileOps.copy(source,target,false,status={stages.add(it)})
        assertEquals(source.readText(),target.readText())
        assertTrue("Planning source metadata" in stages);assertTrue("Publishing length-checked copy" in stages)
    }
    @Test fun providerRecoveryEventsRemainAvailableAfterReopening(){
        val folder=File(root,"provider");val id=UUID.randomUUID().toString()
        ProviderJournal(folder).append(id,"Pending: document")
        ProviderJournal(folder).append(id,"Verified: document")
        val reopened=ProviderJournal(folder);val report=reopened.reports().single()
        assertEquals("Pending: document\nVerified: document\n",reopened.preview(report))
    }
    @Test fun operationCoordinatorSerializesIndependentJobOwners(){
        assertTrue(OperationCoordinator.tryBegin())
        try{assertTrue(OperationCoordinator.busy());assertFalse(OperationCoordinator.tryBegin())}finally{OperationCoordinator.end()}
        assertFalse(OperationCoordinator.busy())
    }
    @Test fun gzipTimestampAbsenceIsReportedWithoutLosingPayload(){
        val archive=File(root,"plain.gz")
        java.util.zip.GZIPOutputStream(archive.outputStream()).use{it.write("ordinary".toByteArray())}
        val out=File(root,"out")
        val warnings=ArchiveOps.extract(archive,out)
        assertEquals("ordinary",File(out,"plain").readText())
        assertTrue(warnings.any{it.contains("Timestamp unavailable")})
    }
}
