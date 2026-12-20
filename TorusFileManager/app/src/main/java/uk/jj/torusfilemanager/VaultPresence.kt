// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 1.0.15: the optional fingerprint step.
 *
 * When it is on, the vault's identity sits inside one more layer whose key is wrapped by a chip key that the
 * phone only allows to be used straight after a fingerprint, face match or the phone's own screen lock.
 * So the order on unlock is: type the vault password, the phone asks for the fingerprint, and only then can
 * the password be tried at all. The phone's security chip enforces that, not this app, so the limit on
 * guesses can't be removed by tampering with the app's files.
 *
 * The cost: if the phone's screen lock is removed, Android deletes this key and the vault can then only be
 * restored from a verified encrypted backup. Adding a fingerprint does not delete it, because adding one
 * needs the screen lock anyway.
 */
class VaultPresence(private val activity:Activity,private val vault:Vault){
    private val alias="torus-vault-presence-v1"
    private val allowed=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    private var active:CancellationSignal?=null
    fun cancel(){val signal=active;active=null;signal?.cancel()}
    /** True when the phone has a screen lock (with or without a fingerprint) that the chip key can depend on. */
    val available get()=runCatching{activity.getSystemService(BiometricManager::class.java).canAuthenticate(allowed)==BiometricManager.BIOMETRIC_SUCCESS}.getOrDefault(false)
    val enabled get()=vault.presenceRequired
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    private fun deleteKey(){runCatching{store().deleteEntry(alias)}}
    private fun newKey():SecretKey{
        deleteKey()
        fun spec(strongBox:Boolean)=KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setUserAuthenticationRequired(true).setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
            .setInvalidatedByBiometricEnrollment(false).setIsStrongBoxBacked(strongBox).build()
        val generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore")
        return try{generator.init(spec(true));generator.generateKey()}catch(_:Exception){deleteKey();generator.init(spec(false));generator.generateKey()}
    }
    /**
     * Turns the step on. Asks twice: once to lock the new layer key with the chip key, and once to prove the
     * chip key opens it again. The vault is only changed after both have worked, so a phone where this
     * can't work leaves the vault exactly as it was.
     */
    fun enable(onResult:(String?)->Unit){
        try{
            require(available){"Set a screen lock (PIN, pattern or password) on this phone first."};require(vault.unlocked){"Unlock the vault first"};require(vault.deviceBound){"The vault is not tied to this phone's security chip yet"}
            val epoch=vault.epoch();val key=newKey();val l=ByteArray(32).also{SecureRandom().nextBytes(it)}
            val lockCipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key)}
            prompt("Turn on the fingerprint step","Step 1 of 2: lock the vault's extra key",lockCipher){c,error->
                if(c==null){l.fill(0);deleteKey();onResult(error);return@prompt}
                try{
                    val wrapped=c.iv+c.doFinal(l)
                    val openCipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,wrapped.copyOfRange(0,12)))}
                    prompt("Turn on the fingerprint step","Step 2 of 2: check it opens again",openCipher){c2,error2->
                        try{
                            if(c2==null){deleteKey();onResult(error2);return@prompt}
                            val back=c2.doFinal(wrapped.copyOfRange(12,wrapped.size))
                            try{require(MessageDigest.isEqual(back,l)){"The phone's security chip did not return the key"};require(vault.epoch()==epoch&&vault.unlocked){"The vault locked before this finished. Unlock it and try again."};vault.enablePresence(wrapped,l)}finally{back.fill(0)}
                            onResult(null)
                        }catch(e:Exception){if(!vault.presenceRequired)deleteKey();onResult(e.message?:"The fingerprint step could not be turned on")}finally{l.fill(0)}
                    }
                }catch(e:Exception){l.fill(0);deleteKey();onResult(e.message?:"The fingerprint step could not be turned on")}
            }
        }catch(e:Exception){onResult(e.message?:"The fingerprint step could not be turned on")}
    }
    /** Asks the phone to release the layer key. Gives the key, or a message saying why not (null message when cancelled). */
    fun open(onResult:(ByteArray?,String?)->Unit){
        try{
            val wrapped=vault.presenceWrapped()
            // Android deletes or disables this key when the phone's screen lock is removed. Depending on the Android
            // version that shows up as a missing key, an unreadable key, or a key that is permanently invalidated.
            val key=try{store().getKey(alias,null) as? SecretKey}catch(e:java.security.UnrecoverableKeyException){null}catch(e:java.security.KeyStoreException){null} ?: run{onResult(null,LOST);return}
            val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,wrapped.copyOfRange(0,12)))}
            prompt("Unlock Torus vault","Confirm it's you before the password is tried",cipher){c,error->
                if(c==null){onResult(null,error);return@prompt}
                try{onResult(c.doFinal(wrapped.copyOfRange(12,wrapped.size)),null)}catch(e:Exception){onResult(null,"The phone could not release the vault's extra key. Try again.")}
            }
        }catch(e:KeyPermanentlyInvalidatedException){onResult(null,LOST)}catch(e:Exception){onResult(null,if(!available)NO_LOCK else "The fingerprint step is unavailable: ${e.message?:"try again"}")}
    }
    /** Turns the step off (vault unlocked) and removes the chip key. */
    fun disable(){vault.disablePresence();if(!vault.presenceRequired)deleteKey()}
    private fun prompt(title:String,subtitle:String,cipher:Cipher,result:(Cipher?,String?)->Unit){
        cancel();val signal=CancellationSignal();active=signal
        val callback=object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(r:BiometricPrompt.AuthenticationResult){if(active!==signal)return;active=null;val c=r.cryptoObject?.cipher;if(c!=null)result(c,null) else result(null,"The phone did not release the key")}
            override fun onAuthenticationError(code:Int,message:CharSequence){if(active!==signal)return;active=null;val quiet=code==BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED||code==BiometricPrompt.BIOMETRIC_ERROR_CANCELED;result(null,if(quiet)null else message.toString())}
        }
        BiometricPrompt.Builder(activity).setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(allowed).build()
            .authenticate(BiometricPrompt.CryptoObject(cipher),signal,activity.mainExecutor,callback)
    }
    companion object{
        const val NO_LOCK="This phone has no screen lock at the moment, so the fingerprint step can't run. If the screen lock was removed after the step was turned on, the phone has deleted the step's key and the vault can only be restored from your verified encrypted backup."
        const val LOST="This phone's screen lock was removed or reset, so the chip deleted the key for the fingerprint step. The vault can't be opened here any more. Restore your verified encrypted backup with its password."
    }
}
