// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import uk.jj.torusfilemanager.check.Analyzer
import uk.jj.torusfilemanager.check.ScenarioId
import uk.jj.torusfilemanager.check.StrengthMeter
import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 1.0.15: the wrong-password record can't be deleted away, sealed identities can't be relabelled, the fingerprint step, Move on import, and the strength meter. */
class Release115Test {
    private lateinit var root:File
    private var clock=1_000L
    private val light=listOf(Argon2.Params(8192,1,1))
    @Before fun init(){root=Files.createTempDirectory("torus-rev15").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private class FakeSeal:DeviceSeal{
        private val key=ByteArray(32).also{SecureRandom().nextBytes(it)}
        private fun enc(data:ByteArray,aad:ByteArray?):ByteArray{val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"));if(aad!=null)updateAAD(aad)};return c.iv+c.doFinal(data)}
        private fun dec(sealed:ByteArray,aad:ByteArray?):ByteArray=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,sealed.copyOfRange(0,12)));if(aad!=null)updateAAD(aad)}.doFinal(sealed.copyOfRange(12,sealed.size))
        override fun seal(data:ByteArray)=enc(data,null)
        override fun open(sealed:ByteArray)=dec(sealed,null)
        override fun sealBound(data:ByteArray,context:ByteArray)=byteArrayOf(1)+enc(data,context+1)
        override fun openBound(sealed:ByteArray,context:ByteArray)=dec(sealed.copyOfRange(1,sealed.size),context+sealed[0])
    }
    private fun guardFile(name:String)=File(root,"$name-guard")
    private fun guard(name:String)=VaultGuard(guardFile(name),{clock},{7L})
    private fun dir(name:String)=File(root,name)
    private fun magicOf(d:File)=String(File(d,"identity").readBytes().copyOfRange(0,8))
    private fun sample(name:String,text:String)=File(root,name).apply{writeText(text)}
    private val longest=VaultGuard.waitFor(VaultGuard.ERASE_AFTER)

    @Test fun aNewVaultIsSealedInTheBoundFormAndItsWrongPasswordRecordExists(){
        val seal=FakeSeal();val v=Vault(dir("a"),guard("a"),seal,light);v.unlock("correct-password".toCharArray())
        assertEquals("TORUSV05",magicOf(dir("a")));assertTrue(guardFile("a").isFile);assertTrue(v.deviceBound);assertFalse(v.presenceRequired);v.lock()
        Vault(dir("a"),guard("a"),seal,light).apply{unlock("correct-password".toCharArray());assertTrue(unlocked);lock()}
    }
    @Test fun deletingTheWrongPasswordRecordGivesTheLongestWaitNotAFreshCount(){
        val seal=FakeSeal();Vault(dir("b"),guard("b"),seal,light).apply{unlock("correct-password".toCharArray());lock()}
        val g=guard("b");val v=Vault(dir("b"),g,seal,light)
        repeat(4){assertThrows(IllegalArgumentException::class.java){v.unlock("wrong-password-$it".toCharArray())};clock+=longest}
        assertEquals(4,g.failures)
        assertTrue(guardFile("b").delete())
        assertEquals(longest,g.remaining());assertEquals(VaultGuard.ERASE_AFTER-1,g.failures)
        assertThrows(VaultGuard.LockedOut::class.java){v.unlock("correct-password".toCharArray())};assertFalse(v.unlocked)
        clock+=longest;v.unlock("correct-password".toCharArray());assertTrue(v.unlocked);assertEquals(0,g.failures);v.lock()
    }
    @Test fun anOlderSealedVaultWithNoRecordStillOpensAndIsThenBroughtUpToDate(){
        val seal=FakeSeal();Vault(dir("c"),null,null,light).apply{unlock("correct-password".toCharArray());add(sample("c.txt","kept"));lock()}
        val id=File(dir("c"),"identity");id.writeBytes("TORUSV03".toByteArray()+seal.seal(id.readBytes()))
        val g=guard("c");val v=Vault(dir("c"),g,seal,light)
        assertFalse(guardFile("c").exists());assertEquals(0L,g.remaining())
        v.unlock("correct-password".toCharArray());assertEquals("TORUSV05",magicOf(dir("c")));assertTrue(guardFile("c").isFile);assertEquals(1,v.list().size);v.lock()
        assertTrue(guardFile("c").delete());assertEquals(longest,guard("c").also{Vault(dir("c"),it,seal,light)}.remaining())
    }
    @Test fun aSealedIdentityCannotBeRelabelledAsTheOlderKind(){
        val seal=FakeSeal();Vault(dir("d"),guard("d"),seal,light).apply{unlock("correct-password".toCharArray());lock()}
        val id=File(dir("d"),"identity");val bytes=id.readBytes();id.writeBytes("TORUSV03".toByteArray()+bytes.copyOfRange(8,bytes.size))
        guardFile("d").delete()
        val v=Vault(dir("d"),guard("d"),seal,light)
        assertThrows(IllegalArgumentException::class.java){v.unlock("correct-password".toCharArray())};assertFalse(v.unlocked)
    }
    @Test fun theFingerprintStepNeedsItsKeyBeforeAnyPasswordIsTried(){
        val seal=FakeSeal();val g=guard("e");val v=Vault(dir("e"),g,seal,light);v.unlock("correct-password".toCharArray());v.add(sample("e.txt","secret"))
        val l=ByteArray(32).also{SecureRandom().nextBytes(it)};val wrapped=ByteArray(60).also{SecureRandom().nextBytes(it)}
        v.enablePresence(wrapped,l);assertEquals("TORUSV06",magicOf(dir("e")));assertTrue(v.presenceRequired);assertArrayEquals(wrapped,v.presenceWrapped());assertTrue(v.deviceBound)
        v.changePassword("correct-password".toCharArray(),"another-password".toCharArray());assertEquals("TORUSV06",magicOf(dir("e")));assertArrayEquals(wrapped,v.presenceWrapped())
        val backup=v.backup(File(root,"e-backup.zip"));v.lock()
        assertThrows(Vault.PresenceNeeded::class.java){v.unlock("another-password".toCharArray())};assertFalse(v.unlocked);assertEquals(0,g.failures)
        assertThrows(IllegalArgumentException::class.java){v.unlock("another-password".toCharArray(),v.epoch(),ByteArray(32))};assertFalse(v.unlocked)
        assertThrows(IllegalArgumentException::class.java){v.unlock("wrong-password".toCharArray(),v.epoch(),l.clone())};assertEquals(1,g.failures)
        assertThrows(IllegalArgumentException::class.java){v.unlockWrapped(ByteArray(32))}
        v.unlock("another-password".toCharArray(),v.epoch(),l.clone());assertTrue(v.unlocked);assertEquals(1,v.list().size);assertEquals(0,g.failures)
        val out=v.export(v.list().single(),File(root,"out").apply{mkdirs()});assertEquals("secret",out.readText())
        // A backup made with the step on is an ordinary backup: it restores anywhere with the password alone.
        Vault(dir("e2"),null,null,light).apply{restoreBackup(backup,"another-password".toCharArray());unlock("another-password".toCharArray());assertEquals(1,list().size);lock()}
        v.disablePresence();assertEquals("TORUSV05",magicOf(dir("e")));assertFalse(v.presenceRequired);v.lock()
        v.unlock("another-password".toCharArray());assertTrue(v.unlocked);v.lock()
    }
    @Test fun anUnopenableVaultCanOnlyBeRemovedWhenTheFingerprintStepIsOn(){
        val seal=FakeSeal();val v=Vault(dir("f"),guard("f"),seal,light);v.unlock("correct-password".toCharArray())
        assertThrows(IllegalArgumentException::class.java){v.discardUnopenable()}
        v.enablePresence(ByteArray(60){1},ByteArray(32){2});assertThrows(IllegalArgumentException::class.java){v.discardUnopenable()}
        v.lock();v.discardUnopenable();assertFalse(v.configured);assertTrue(dir("f").listFiles().orEmpty().isEmpty())
    }
    @Test fun moveDeletesTheOriginalAndSaysWhatHappened(){
        val f=sample("move.txt","x");assertTrue(VaultImport.removeOriginal(f));assertFalse(f.exists());assertTrue(VaultImport.removeOriginal(f))
        assertEquals("Moved 1 file into the vault. The originals have been deleted.",VaultImport.summary(1,true,emptyList()))
        assertEquals("Copied 3 files into the vault. The originals are still where they were.",VaultImport.summary(3,false,emptyList()))
        val partial=VaultImport.summary(3,true,listOf("a.jpg"));assertTrue(partial.contains("2 files moved"));assertTrue(partial.contains("a.jpg"));assertTrue(partial.contains("still in place"))
    }
    @Test fun theStrengthMeterRatesLikePasswordChecker(){
        val a=Analyzer(setOf("correct","horse","battery","staple"),mapOf("password" to 1,"123456" to 2))
        val weak=a.analyse("password")!!;assertEquals(0,weak.score);assertNotNull(weak.leakedRank)
        val strong=a.analyse("v9#Lq2!xT7@pZr4&Wm8k")!!;assertEquals(4,strong.score)
        fun time(x:uk.jj.torusfilemanager.check.Analysis,id:ScenarioId)=x.outcomes.first{it.scenario.id==id}.fastest
        assertTrue(time(strong,ScenarioId.FILE)>time(weak,ScenarioId.FILE));assertTrue(time(strong,ScenarioId.THIEF)>time(weak,ScenarioId.THIEF))
        assertTrue(a.analyse("1234")!!.isPin);assertNull(a.analyse(""))
        assertNotEquals(StrengthMeter.colour(0),StrengthMeter.colour(4));assertEquals(StrengthMeter.colour(4),StrengthMeter.colour(9))
    }
}
