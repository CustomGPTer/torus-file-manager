// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Revision 12: wrong-password limits, optional erase and the security-chip seal. */
class Release112Test {
    private lateinit var root:File
    private var now=1_000_000L
    private var boot=1L
    @Before fun init(){root=Files.createTempDirectory("torus-rev12").toFile();now=1_000_000L;boot=1L}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun guard()=VaultGuard(File(root,"vault-guard"),{now},{boot})
    /** Stands in for the phone's Keystore: a key that exists only in this object. */
    private class FakeSeal:DeviceSeal{
        private val key=ByteArray(32).also{SecureRandom().nextBytes(it)}
        override fun seal(data:ByteArray):ByteArray{val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"))};return c.iv+c.doFinal(data)}
        override fun open(sealed:ByteArray):ByteArray=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,sealed.copyOfRange(0,12)))}.doFinal(sealed.copyOfRange(12,sealed.size))
    }
    private fun note(text:String="private note")=File(root,"note.txt").apply{writeText(text)}
    private fun wrong(v:Vault)=runCatching{v.unlock("wrong-password-123".toCharArray())}.exceptionOrNull()

    @Test fun waitsGrowAfterThreeWrongPasswords(){
        assertEquals(0L,VaultGuard.waitFor(3));assertEquals(30_000L,VaultGuard.waitFor(4));assertEquals(60_000L,VaultGuard.waitFor(5))
        assertEquals(60*60_000L,VaultGuard.waitFor(9));assertEquals(3*60*60_000L,VaultGuard.waitFor(10));assertEquals(3*60*60_000L,VaultGuard.waitFor(40))
        val v=Vault(File(root,"vault"),guard());v.unlock("correct-password".toCharArray());v.lock()
        repeat(3){assertTrue(wrong(v) is IllegalArgumentException)}
        val fourth=wrong(v);assertTrue(fourth is IllegalArgumentException);assertTrue(fourth!!.message!!.contains("try again in 30 seconds"))
        assertTrue(wrong(v) is VaultGuard.LockedOut)
        val locked=runCatching{v.unlock("correct-password".toCharArray())}.exceptionOrNull()
        assertTrue("the right password must also wait",locked is VaultGuard.LockedOut);assertFalse(v.unlocked)
        now+=30_000L;v.unlock("correct-password".toCharArray());assertTrue(v.unlocked);assertEquals(0,v.guard!!.failures)
    }
    @Test fun restartingThePhoneDoesNotShortenAWait(){
        val g=guard();repeat(6){g.failed()};assertEquals(5*60_000L,g.remaining())
        now+=4*60_000L;assertEquals(60_000L,g.remaining())
        boot=2L;now=5_000L;assertEquals("a new boot starts the wait again",5*60_000L,g.remaining())
        now+=5*60_000L;assertEquals(0L,g.remaining())
        repeat(1){g.failed()};now-=1_000L;assertEquals("clock going backwards counts as a restart",15*60_000L,g.remaining())
    }
    @Test fun damagedLimitRecordNeverUnlocksTheLimits(){
        val g=guard();g.failed();File(root,"vault-guard").writeText("garbage");val r=g.remaining()
        assertEquals(3*60*60_000L,r);now+=r;assertEquals(0L,g.remaining())
    }
    @Test fun eraseAfterTenIsOffByDefault(){
        val v=Vault(File(root,"vault"),guard());v.unlock("correct-password".toCharArray());v.add(note());v.lock()
        assertFalse(v.guard!!.eraseEnabled)
        repeat(12){now+=4*60*60_000L;assertTrue(wrong(v) is IllegalArgumentException)}
        assertTrue(v.configured);now+=4*60*60_000L;v.unlock("correct-password".toCharArray());assertEquals(1,v.list().size)
    }
    @Test fun eraseAfterTenWhenTurnedOn(){
        val v=Vault(File(root,"vault"),guard());v.unlock("correct-password".toCharArray());v.add(note());v.guard!!.setErase(true);v.lock()
        repeat(9){now+=4*60*60_000L;assertTrue(wrong(v) is IllegalArgumentException)};assertTrue(v.configured)
        now+=4*60*60_000L;assertTrue(wrong(v) is VaultGuard.Erased)
        assertFalse(v.configured);assertTrue(File(root,"vault").listFiles().orEmpty().isEmpty());assertEquals(0,v.guard!!.failures);assertTrue(v.guard!!.eraseEnabled)
        assertTrue(File(root,"note.txt").isFile)
    }
    @Test fun successResetsTheCount(){
        val v=Vault(File(root,"vault"),guard());v.unlock("correct-password".toCharArray());v.lock()
        repeat(3){wrong(v)};v.unlock("correct-password".toCharArray());v.lock();assertEquals(0,v.guard!!.failures)
        assertTrue(wrong(v)!!.message=="Incorrect password.")
    }
    @Test fun sealedVaultCannotBeOpenedOrGuessedElsewhere(){
        val seal=FakeSeal();val dir=File(root,"vault");val v=Vault(dir,guard(),seal)
        v.unlock("correct-password".toCharArray());v.add(note("sealed text"));assertTrue(v.deviceBound);v.lock()
        val copy=File(root,"copied").apply{mkdir()};dir.listFiles()!!.forEach{it.copyTo(File(copy,it.name))}
        val elsewhere=runCatching{Vault(copy).unlock("correct-password".toCharArray())}.exceptionOrNull()
        assertNotNull(elsewhere);assertTrue(elsewhere!!.message!!.contains("security chip"))
        val otherPhone=runCatching{Vault(copy,null,FakeSeal()).unlock("correct-password".toCharArray())}.exceptionOrNull()
        assertNotNull(otherPhone);assertTrue(otherPhone!!.message!!.contains("security chip"))
        assertEquals("a failed chip check is not a wrong password",0,v.guard!!.failures)
        v.unlock("correct-password".toCharArray());val out=v.export(v.list().single(),File(root,"out").apply{mkdir()});assertEquals("sealed text",out.readText())
    }
    @Test fun backupsFromASealedVaultRestoreOnAnotherPhone(){
        val v=Vault(File(root,"vault"),guard(),FakeSeal());v.unlock("correct-password".toCharArray());v.add(note("travels"))
        val backup=v.backup(File(root,"backup.zip"))
        val restored=Vault(File(root,"newphone"),null,FakeSeal());restored.restoreBackup(backup,"correct-password".toCharArray())
        restored.unlock("correct-password".toCharArray());assertTrue("the new phone seals it again",restored.deviceBound)
        assertEquals("travels",restored.export(restored.list().single(),File(root,"out").apply{mkdir()}).readText())
        val recovery=v.recoveryCopy(File(root,"recovery.zip"));assertTrue("identity" in ArchiveOps.entries(recovery))
    }
    @Test fun existingVaultsAreSealedOnNextUnlock(){
        val dir=File(root,"vault");val old=Vault(dir);old.unlock("correct-password".toCharArray());old.add(note("from 1.0.11"));old.lock()
        val upgraded=Vault(dir,guard(),FakeSeal());assertFalse(upgraded.deviceBound)
        upgraded.unlock("correct-password".toCharArray());assertTrue(upgraded.deviceBound)
        assertEquals("from 1.0.11",upgraded.export(upgraded.list().single(),File(root,"out").apply{mkdir()}).readText())
        upgraded.lock();upgraded.unlock("correct-password".toCharArray());assertTrue(upgraded.unlocked)
    }
    @Test fun originalFormatVaultIsUpgradedAndSealed(){
        // 1.0.0-era identity: salt + proof encrypted with the password-derived key itself.
        val dir=File(root,"vault").apply{mkdir()};val salt=ByteArray(16).also{SecureRandom().nextBytes(it)}
        val spec=javax.crypto.spec.PBEKeySpec("correct-password".toCharArray(),salt,310_000,256)
        val k=javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val iv=ByteArray(12).also{SecureRandom().nextBytes(it)}
        val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,iv));updateAAD("torus-identity".toByteArray())}
        File(dir,"identity").writeBytes(salt+iv+c.doFinal("Torus File Manager vault v1".toByteArray()))
        val v=Vault(dir,guard(),FakeSeal());v.unlock("correct-password".toCharArray());assertTrue(v.deviceBound);assertArrayEquals(k,v.keyForWrapping());v.lock()
        v.unlock("correct-password".toCharArray());assertArrayEquals("the data key never changes",k,v.keyForWrapping())
    }
    @Test fun passwordChangeAndFingerprintKeepTheSeal(){
        val v=Vault(File(root,"vault"),guard(),FakeSeal());v.unlock("correct-password".toCharArray());v.add(note())
        val wrapped=v.keyForWrapping();v.changePassword("correct-password".toCharArray(),"a-new-password".toCharArray());assertTrue(v.deviceBound);v.lock()
        repeat(2){wrong(v)};v.unlockWrapped(wrapped);assertTrue(v.unlocked);assertEquals("fingerprint unlock clears the count",0,v.guard!!.failures);v.lock()
        v.unlock("a-new-password".toCharArray());assertEquals(1,v.list().size)
    }
}
