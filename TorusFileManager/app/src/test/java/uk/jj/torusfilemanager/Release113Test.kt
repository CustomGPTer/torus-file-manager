// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.security.SecureRandom
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

/** Revision 13: Argon2id for the vault password, with older vaults switched over on unlock. */
class Release113Test {
    private lateinit var root:File
    @Before fun init(){root=Files.createTempDirectory("torus-rev13").toFile()}
    @After fun done(){FileOps.stageRegistry=null;root.deleteRecursively()}
    private fun hex(b:ByteArray)=b.joinToString(""){"%02x".format(it)}
    private fun bc(pw:ByteArray,salt:ByteArray,p:Argon2.Params,len:Int,secret:ByteArray=ByteArray(0),ad:ByteArray=ByteArray(0)):ByteArray{
        val params=Argon2Parameters.Builder(Argon2Parameters.ARGON2_id).withVersion(Argon2Parameters.ARGON2_VERSION_13).withMemoryAsKB(p.memoryKb).withIterations(p.iterations).withParallelism(p.parallelism).withSalt(salt).withSecret(secret).withAdditional(ad).build()
        return ByteArray(len).also{Argon2BytesGenerator().apply{init(params)}.generateBytes(pw,it)}
    }
    private class FakeSeal:DeviceSeal{
        private val key=ByteArray(32).also{SecureRandom().nextBytes(it)}
        override fun seal(data:ByteArray):ByteArray{val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,SecretKeySpec(key,"AES"))};return c.iv+c.doFinal(data)}
        override fun open(sealed:ByteArray):ByteArray=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,SecretKeySpec(key,"AES"),GCMParameterSpec(128,sealed.copyOfRange(0,12)))}.doFinal(sealed.copyOfRange(12,sealed.size))
    }
    private fun gcm(data:ByteArray,k:ByteArray,aad:String):ByteArray{val iv=ByteArray(12).also{SecureRandom().nextBytes(it)};val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,SecretKeySpec(k,"AES"),GCMParameterSpec(128,iv));updateAAD(aad.toByteArray())};return iv+c.doFinal(data)}
    /** The identity a 1.0.2 – 1.0.12 vault wrote: PBKDF2-wrapped random key. */
    private fun oldIdentity(k:ByteArray,pw:String):ByteArray{
        val salt=ByteArray(16).also{SecureRandom().nextBytes(it)}
        val wrap=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw.toCharArray(),salt,310_000,256)).encoded
        return "TORUSV02".toByteArray()+salt+gcm(k,wrap,"torus-key-wrap-v2")+gcm("Torus File Manager vault v1".toByteArray(),k,"torus-identity")
    }
    private fun magicOf(dir:File)=String(File(dir,"identity").readBytes().copyOfRange(0,8))

    @Test fun matchesTheRfc9106TestVector(){
        val tag=Argon2.hash(ByteArray(32){1},ByteArray(16){2},Argon2.Params(32,3,4),32,ByteArray(8){3},ByteArray(12){4})
        assertEquals("0d640df58d78766c08c037a34a8b53c9d01ef0452d75b65eb52520e96b01e659",hex(tag))
    }
    @Test fun blake2bMatchesAnIndependentImplementation(){
        val rnd=Random(7)
        for(len in listOf(0,1,63,64,127,128,129,255,256,1000))for(out in listOf(1,20,32,64)){
            val data=ByteArray(len).also{rnd.nextBytes(it)}
            val mine=Argon2.Blake2b(out).apply{update(data)}.finish()
            val theirs=ByteArray(out).also{Blake2bDigest(out*8).apply{update(data,0,data.size);doFinal(it,0)}}
            assertArrayEquals("len=$len out=$out",theirs,mine)
        }
    }
    @Test fun argon2idMatchesAnIndependentImplementation(){
        val rnd=Random(13)
        for(i in 0 until 24){
            val p=Argon2.Params(listOf(8,16,33,64,100,256,1024)[i%7].coerceAtLeast(8*(1+i%4)),1+i%3,1+i%4)
            val pw=ByteArray(rnd.nextInt(40)).also{rnd.nextBytes(it)};val salt=ByteArray(8+rnd.nextInt(24)).also{rnd.nextBytes(it)}
            val len=listOf(4,16,32,64,65,100,1024)[i%7]
            assertArrayEquals("case $i $p",bc(pw,salt,p,len),Argon2.hash(pw,salt,p,len))
        }
        val salt=ByteArray(16){it.toByte()};val pw="correct horse battery".toByteArray()
        assertArrayEquals("the vault's own setting",bc(pw,salt,VaultSecurityInfo.KDF_CHOICES[0],32),Argon2.hash(pw,salt,VaultSecurityInfo.KDF_CHOICES[0],32))
    }
    @Test fun newVaultsUseArgon2idAndRoundTrip(){
        val dir=File(root,"vault");val v=Vault(dir);v.unlock("correct-password".toCharArray())
        assertEquals("TORUSV04",magicOf(dir))
        v.add(File(root,"a.txt").apply{writeText("hello")});v.lock()
        assertTrue(runCatching{v.unlock("wrong-password".toCharArray())}.isFailure)
        v.unlock("correct-password".toCharArray());assertEquals("hello",v.export(v.list().single(),File(root,"out").apply{mkdir()}).readText())
    }
    @Test fun oldVaultSwitchesToArgon2idOnUnlockAndKeepsItsFiles(){
        val dir=File(root,"vault").apply{mkdir()};val k=ByteArray(32).also{SecureRandom().nextBytes(it)}
        File(dir,"identity").writeBytes(oldIdentity(k,"correct-password"))
        val v=Vault(dir,null,FakeSeal());v.unlock("correct-password".toCharArray())
        assertArrayEquals("same data key",k,v.keyForWrapping());assertTrue(v.deviceBound)
        v.add(File(root,"b.txt").apply{writeText("kept")});v.lock()
        val plain=Vault(dir.parentFile.resolve("copy").also{dir.copyRecursively(it)})
        assertTrue("sealed copy cannot open off the phone",runCatching{plain.unlock("correct-password".toCharArray())}.isFailure)
        v.unlock("correct-password".toCharArray());assertArrayEquals(k,v.keyForWrapping())
        val backup=v.backup(File(root,"backup.zip"));v.lock()
        val restored=Vault(File(root,"restored"));restored.restoreBackup(backup,"correct-password".toCharArray())
        assertEquals("TORUSV04",magicOf(File(root,"restored")))
        restored.unlock("correct-password".toCharArray());assertEquals("kept",restored.export(restored.list().single(),File(root,"o2").apply{mkdir()}).readText())
    }
    @Test fun unsealedOldVaultIsRewrittenAsArgon2id(){
        val dir=File(root,"vault").apply{mkdir()};val k=ByteArray(32).also{SecureRandom().nextBytes(it)}
        File(dir,"identity").writeBytes(oldIdentity(k,"correct-password"))
        val v=Vault(dir);v.unlock("correct-password".toCharArray());assertEquals("TORUSV04",magicOf(dir));v.lock()
        v.unlock("correct-password".toCharArray());assertArrayEquals(k,v.keyForWrapping())
    }
    @Test fun oldBackupsStillRestore(){
        val src=File(root,"old").apply{mkdir()};val k=ByteArray(32).also{SecureRandom().nextBytes(it)}
        File(src,"identity").writeBytes(oldIdentity(k,"correct-password"))
        val zip=ArchiveOps.create(listOf(File(src,"identity")),File(root,"old.zip")).let{File(root,"old.zip")}
        val v=Vault(File(root,"vault"));v.restoreBackup(zip,"correct-password".toCharArray())
        v.unlock("correct-password".toCharArray());assertArrayEquals(k,v.keyForWrapping())
    }
    @Test fun passwordChangeUsesArgon2id(){
        val dir=File(root,"vault");val v=Vault(dir,null,FakeSeal());v.unlock("correct-password".toCharArray())
        v.changePassword("correct-password".toCharArray(),"another-password".toCharArray());v.lock()
        assertTrue(runCatching{v.unlock("correct-password".toCharArray())}.isFailure)
        v.unlock("another-password".toCharArray());assertTrue(v.unlocked)
    }
    @Test fun tamperedKeySettingsAreRefused(){
        val dir=File(root,"vault");val v=Vault(dir);v.unlock("correct-password".toCharArray());v.lock()
        val bytes=File(dir,"identity").readBytes();bytes[27]=(bytes[27]+1).toByte() // memory KB
        File(dir,"identity").writeBytes(bytes)
        assertTrue(runCatching{v.unlock("correct-password".toCharArray())}.isFailure)
    }
    @Test fun lighterSettingIsUsedWhenTheFirstCannotRun(){
        val dir=File(root,"vault");val tooBig=Argon2.Params(1_048_576,1,1)
        val v=Vault(dir,null,null,listOf(tooBig,Argon2.Params(8192,1,1)))
        // A 1 GB request on the test heap fails; the lighter setting is recorded and used.
        v.unlock("correct-password".toCharArray());v.lock();v.unlock("correct-password".toCharArray());assertTrue(v.unlocked)
        val b=java.nio.ByteBuffer.wrap(File(dir,"identity").readBytes(),24,4);assertEquals(8192,b.int)
    }
}
