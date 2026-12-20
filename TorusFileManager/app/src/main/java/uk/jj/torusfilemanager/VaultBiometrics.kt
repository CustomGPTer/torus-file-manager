// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class VaultBiometrics(private val activity:Activity,private val vault:Vault){
    private val saved=File(activity.filesDir,"vault-biometric")
    private var active:CancellationSignal?=null
    fun cancel(){val signal=active;active=null;signal?.cancel()}
    private val alias="torus-vault-biometric-v1"
    val enabled get()=saved.isFile
    val available get()=activity.getSystemService(BiometricManager::class.java).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)==BiometricManager.BIOMETRIC_SUCCESS
    private fun store()=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
    fun disable(){saved.delete();store().deleteEntry(alias)}
    fun enroll(onResult:(String?)->Unit){try{require(available){"A strong biometric must be configured on this device"};require(vault.unlocked);val epoch=vault.epoch();disable();val key=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).setUserAuthenticationRequired(true).setUserAuthenticationParameters(0,KeyProperties.AUTH_BIOMETRIC_STRONG).setInvalidatedByBiometricEnrollment(true).build())}.generateKey();val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.ENCRYPT_MODE,key)};prompt("Enable biometric vault unlock",cipher){c,error->if(c==null){onResult(error);return@prompt};try{require(vault.epoch()==epoch&&vault.unlocked){"Vault session ended"};val clear=vault.keyForWrapping();try{val staging=File(saved.parentFile,"vault-biometric.new");try{java.io.FileOutputStream(staging).use{it.write(c.iv+c.doFinal(clear));it.fd.sync()};java.nio.file.Files.move(staging.toPath(),saved.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING)}finally{staging.delete()}}finally{clear.fill(0)};onResult(null)}catch(e:Exception){onResult(e.message?:"Unable to enable biometric unlock")}}}catch(e:Exception){onResult(e.message?:"Biometric setup failed")}}
    fun unlock(onResult:(String?)->Unit){try{val epoch=vault.epoch();require(enabled&&available){"Biometric unlock is unavailable; use your vault password"};val bytes=saved.readBytes();require(bytes.size>28);val key=store().getKey(alias,null) as SecretKey;val cipher=Cipher.getInstance("AES/GCM/NoPadding").apply{init(Cipher.DECRYPT_MODE,key,GCMParameterSpec(128,bytes.copyOfRange(0,12)))};prompt("Unlock Torus vault",cipher){c,error->if(c==null){onResult(error);return@prompt};try{vault.unlockWrapped(c.doFinal(bytes.copyOfRange(12,bytes.size)),epoch);onResult(null)}catch(e:Exception){onResult("Unable to unlock. Use your vault password.")}}}catch(e:Exception){onResult("Biometric key is unavailable. Use your vault password.")}}
    private fun prompt(title:String,cipher:Cipher,result:(Cipher?,String?)->Unit){cancel();val signal=CancellationSignal();active=signal;val callback=object:BiometricPrompt.AuthenticationCallback(){override fun onAuthenticationSucceeded(r:BiometricPrompt.AuthenticationResult){if(active!==signal)return;active=null;result(r.cryptoObject?.cipher,null)};override fun onAuthenticationError(code:Int,message:CharSequence){if(active!==signal)return;active=null;result(null,message.toString())}};BiometricPrompt.Builder(activity).setTitle(title).setSubtitle("Privacy by design").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButton("Cancel",activity.mainExecutor){_,_->if(active===signal){active=null;signal.cancel();result(null,"Cancelled")}}.build().authenticate(BiometricPrompt.CryptoObject(cipher),signal,activity.mainExecutor,callback)}
}
