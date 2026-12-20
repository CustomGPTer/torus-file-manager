// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals the vault identity with a key that cannot leave this phone, so copied vault files are useless elsewhere. */
interface DeviceSeal {
    fun seal(data:ByteArray):ByteArray
    fun open(sealed:ByteArray):ByteArray
    /** Seals with [context] bound in, so a sealed record cannot be relabelled as an older, laxer kind (1.0.15). */
    fun sealBound(data:ByteArray,context:ByteArray):ByteArray=seal(data)
    fun openBound(sealed:ByteArray,context:ByteArray):ByteArray=open(sealed)
}

/**
 * Android Keystore keys, held in the phone's StrongBox security chip where available and otherwise in its
 * trusted execution environment. They are never exportable and need no user authentication, so they
 * survive lock screen changes; they are lost only with the app's data or a factory reset.
 *
 * 1.0.15: on Android 15 and later the key also works only while the phone is unlocked. Earlier Android
 * versions keep the original key: there, an unlocked-only key cannot be made or used without a screen lock
 * and is deleted when the screen lock is removed, which would lose the vault.
 */
class AndroidVaultSeal:DeviceSeal {
    private val alias="torus-vault-device-v1"
    private val unlockedAlias="torus-vault-device-v2"
    @Volatile private var unlockedUsable:Boolean?=null
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun generate(name:String,unlockedOnly:Boolean):SecretKey{
        fun spec(strongBox:Boolean)=KeyGenParameterSpec.Builder(name,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setRandomizedEncryptionRequired(true).setIsStrongBoxBacked(strongBox).apply{if(unlockedOnly)setUnlockedDeviceRequired(true)}.build()
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        return try{generator.init(spec(true));generator.generateKey()}catch(_:StrongBoxUnavailableException){generator.init(spec(false));generator.generateKey()}
    }
    private fun key(create:Boolean):SecretKey{
        (store().getKey(alias,null) as? SecretKey)?.let{return it}
        check(create){"This vault is tied to this phone's security chip, and the chip's key is not available. Restore your encrypted vault backup with its password."}
        return generate(alias,false)
    }
    /** The unlocked-only key, made and tried once; null where it cannot be relied on. */
    private fun unlockedKey(create:Boolean):SecretKey?{
        if(Build.VERSION.SDK_INT<35)return null
        (store().getKey(unlockedAlias,null) as? SecretKey)?.let{return it}
        if(!create||unlockedUsable==false)return null
        return try{
            val k=generate(unlockedAlias,true);val probe=ByteArray(16){it.toByte()}
            val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,k)};val sealed=c.doFinal(probe)
            val back=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,k,GCMParameterSpec(128,c.iv))}.doFinal(sealed)
            check(back.contentEquals(probe));unlockedUsable=true;k
        }catch(_:Exception){unlockedUsable=false;runCatching{store().deleteEntry(unlockedAlias)};null}
    }
    /** True when new seals use the key that only works while the phone is unlocked. */
    val unlockedOnly:Boolean get()=runCatching{Build.VERSION.SDK_INT>=35&&store().containsAlias(unlockedAlias)}.getOrDefault(false)
    override fun seal(data:ByteArray):ByteArray{val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key(true))};val iv=c.iv;require(iv.size==12);return iv+c.doFinal(data)}
    override fun open(sealed:ByteArray):ByteArray{require(sealed.size>28){"Sealed vault identity is damaged"};val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key(false),GCMParameterSpec(128,sealed.copyOfRange(0,12)))};return c.doFinal(sealed.copyOfRange(12,sealed.size))}
    /** Layout: key number (1 or 2), nonce (12), ciphertext and tag. The context and key number are authenticated. */
    override fun sealBound(data:ByteArray,context:ByteArray):ByteArray{
        val strict=unlockedKey(true);val id:Byte=if(strict!=null)2 else 1
        val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,strict?:key(true));updateAAD(context+id)}
        val iv=c.iv;require(iv.size==12);return byteArrayOf(id)+iv+c.doFinal(data)
    }
    override fun openBound(sealed:ByteArray,context:ByteArray):ByteArray{
        require(sealed.size>29){"Sealed vault identity is damaged"};val id=sealed[0]
        val k=when(id.toInt()){1->key(false);2->unlockedKey(false)?:error("This vault is tied to this phone's security chip, and the chip's key is not available. Restore your encrypted vault backup with its password.");else->error("Sealed vault identity is damaged")}
        val c=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,k,GCMParameterSpec(128,sealed.copyOfRange(1,13)));updateAAD(context+id)}
        return c.doFinal(sealed.copyOfRange(13,sealed.size))
    }
}
