// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.*
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CancellationException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Local encrypted vault. Existing v1 encrypted bodies remain unchanged on password rotation. */
class Vault(private val root:File,val guard:VaultGuard?=null,private val deviceSeal:DeviceSeal?=null,private val kdfChoices:List<Argon2.Params> = VaultSecurityInfo.KDF_CHOICES) {
    private val random=SecureRandom();private var key:ByteArray?=null;private var generation=0L
    /** 1.0.15: the fingerprint step's layer key, in memory only while the vault is unlocked. */
    private var layer:ByteArray?=null
    private val magic="TORUSV02".toByteArray(Charsets.US_ASCII);private val sealedMagic="TORUSV03".toByteArray(Charsets.US_ASCII);private val argonMagic="TORUSV04".toByteArray(Charsets.US_ASCII);private val proof="Torus File Manager vault v1".toByteArray()
    /** 1.0.15 identities. V05: sealed with the record type bound in, and the wrong-password record must exist. V06: V05 inside the fingerprint step's layer. */
    private val boundMagic="TORUSV05".toByteArray(Charsets.US_ASCII);private val presenceMagic="TORUSV06".toByteArray(Charsets.US_ASCII)
    init{guard?.enforced={enforcedIdentity()}}
    private fun head(bytes:ByteArray,m:ByteArray)=bytes.size>m.size+28&&bytes.copyOfRange(0,m.size).contentEquals(m)
    private fun isV5(bytes:ByteArray)=head(bytes,boundMagic)
    private fun isV6(bytes:ByteArray)=head(bytes,presenceMagic)&&bytes.size>presenceMagic.size+2+60+28
    /** True when the stored identity is one that requires the wrong-password record to exist. */
    private fun enforcedIdentity():Boolean{val f=File(root,"identity");if(!f.isFile)return false;val b=ByteArray(8);val n=f.inputStream().use{it.read(b)};return n==8&&(b.contentEquals(boundMagic)||b.contentEquals(presenceMagic))}
    private fun wrappedLayer(bytes:ByteArray):ByteArray{require(isV6(bytes)){"The fingerprint step is not on"};val n=((bytes[8].toInt() and 255) shl 8) or (bytes[9].toInt() and 255);require(n in 29..512&&bytes.size>10+n+28){"Vault identity is damaged"};return bytes.copyOfRange(10,10+n)}
    private fun layerBody(bytes:ByteArray):ByteArray=bytes.copyOfRange(10+wrappedLayer(bytes).size,bytes.size)
    /** True when unlocking needs the phone's fingerprint or screen lock before the password is tested. */
    val presenceRequired get()=runCatching{val f=File(root,"identity");f.isFile&&isV6(f.readBytes())}.getOrDefault(false)
    /** The layer key as wrapped by the phone's authentication-bound chip key; only that key can open it. */
    fun presenceWrapped():ByteArray=wrappedLayer(File(root,"identity").readBytes())
    val unlocked get()=synchronized(this){key!=null};val configured get()=File(root,"identity").isFile
    data class Item(val id:String,val name:String,val size:Long)
    private data class Session(val epoch:Long,val key:ByteArray)
    @Synchronized fun epoch()=generation
    @Synchronized fun lock(){generation++;key?.fill(0);key=null;layer?.fill(0);layer=null}
    @Synchronized private fun session()=Session(generation,key?.clone()?:error("Vault is locked"))
    @Synchronized private fun ensure(s:Session){if(generation!=s.epoch||key==null)throw CancellationException("Vault session ended")}
    @Synchronized private fun ensureEpoch(expected:Long){if(generation!=expected)throw CancellationException("Vault session ended")}
    private fun random(n:Int)=ByteArray(n).also{random.nextBytes(it)}
    /** PBKDF2 key used by vaults made before 1.0.13; only read to open and upgrade them. */
    private fun derive(password:CharArray,salt:ByteArray):ByteArray {val spec=PBEKeySpec(password,salt,VaultSecurityInfo.LEGACY_KDF_ROUNDS,VaultSecurityInfo.KEY_BITS);return try{SecretKeyFactory.getInstance(VaultSecurityInfo.LEGACY_KDF_NAME).generateSecret(spec).encoded}finally{spec.clearPassword();password.fill('\u0000')}}
    /** Argon2id key; clears the password. */
    private fun argon(password:CharArray,salt:ByteArray,p:Argon2.Params):ByteArray{val bb=Charsets.UTF_8.encode(java.nio.CharBuffer.wrap(password));val pw=ByteArray(bb.remaining()).also{bb.get(it)};try{return Argon2.hash(pw,salt,p,VaultSecurityInfo.KEY_BITS/8)}catch(e:OutOfMemoryError){throw NotEnoughMemory()}finally{pw.fill(0);if(bb.hasArray())bb.array().fill(0);password.fill('\u0000')}}
    /** Uses the full memory setting, or a lighter one on a phone that cannot spare it. */
    private fun argonNew(password:CharArray,salt:ByteArray):Pair<Argon2.Params,ByteArray>{for(p in kdfChoices){val copy=password.copyOf();try{return p to argon(copy,salt,p)}catch(e:NotEnoughMemory){System.gc()}finally{copy.fill('\u0000')}};password.fill('\u0000');throw NotEnoughMemory()}
    private fun cipher(mode:Int,k:ByteArray,iv:ByteArray,aad:String)=Cipher.getInstance(VaultSecurityInfo.CIPHER_NAME).apply{init(mode,SecretKeySpec(k,"AES"),GCMParameterSpec(VaultSecurityInfo.TAG_BITS,iv));updateAAD(aad.toByteArray(Charsets.UTF_8))}
    private fun encrypt(data:ByteArray,k:ByteArray,aad:String):ByteArray{val iv=random(VaultSecurityInfo.IV_BYTES);return iv+cipher(Cipher.ENCRYPT_MODE,k,iv,aad).doFinal(data)}
    private fun decrypt(data:ByteArray,k:ByteArray,aad:String):ByteArray{require(data.size>=28);return cipher(Cipher.DECRYPT_MODE,k,data.copyOfRange(0,12),aad).doFinal(data.copyOfRange(12,data.size))}
    private fun isV2(bytes:ByteArray)=bytes.size>=84&&bytes.copyOfRange(0,magic.size).contentEquals(magic)
    /** Argon2id identity: magic, salt, memory KB, passes, lanes (36 bytes), wrapped key (60), proof. */
    private fun isV4(bytes:ByteArray)=bytes.size>=V4_HEADER+60+28&&bytes.copyOfRange(0,argonMagic.size).contentEquals(argonMagic)
    private fun v4Params(bytes:ByteArray):Argon2.Params{val b=ByteBuffer.wrap(bytes,24,12);val p=Argon2.Params(b.int,b.int,b.int);require(p.memoryKb in 8192..1_048_576&&p.iterations in 1..10&&p.parallelism in 1..4){"Unsupported vault key settings"};return p}
    private fun proofOffset(bytes:ByteArray)=when{isV4(bytes)->V4_HEADER+60;isV2(bytes)->84;else->16}
    private fun isV3(bytes:ByteArray)=head(bytes,sealedMagic)
    private fun isSealed(bytes:ByteArray)=isV3(bytes)||isV5(bytes)||isV6(bytes)
    /** The password-only identity: opens a phone-sealed identity with the security-chip key. */
    private fun portable(bytes:ByteArray,layerKey:ByteArray?=synchronized(this){layer?.clone()}):ByteArray{
        if(!isSealed(bytes))return bytes;val seal=deviceSeal?:throw IOException("This vault is tied to a phone's security chip. Restore your encrypted vault backup with its password.")
        if(isV6(bytes)){val l=layerKey?:throw PresenceNeeded();return seal.openBound(decrypt(layerBody(bytes),l,"torus-presence-layer"),presenceMagic)}
        if(isV5(bytes))return seal.openBound(bytes.copyOfRange(boundMagic.size,bytes.size),boundMagic)
        return seal.open(bytes.copyOfRange(sealedMagic.size,bytes.size))}
    /** Seals a password-only identity to this phone when a security-chip key is available. */
    private fun sealIfPossible(portableBytes:ByteArray):ByteArray{val seal=deviceSeal?:return portableBytes;return runCatching{guard?.ensure();boundMagic+seal.sealBound(portableBytes,boundMagic)}.getOrDefault(portableBytes)}
    /** The form to store: inside the fingerprint step's layer when that is on, otherwise sealed to the phone. */
    private fun storedForm(portableBytes:ByteArray,current:ByteArray?):ByteArray{
        val l=synchronized(this){layer?.clone()}
        if(current!=null&&isV6(current)){l?:throw PresenceNeeded();val seal=deviceSeal?:error("Security chip unavailable");guard?.ensure();val wrapped=wrappedLayer(current);return presenceMagic+byteArrayOf((wrapped.size ushr 8).toByte(),wrapped.size.toByte())+wrapped+encrypt(seal.sealBound(portableBytes,presenceMagic),l,"torus-presence-layer")}
        return sealIfPossible(portableBytes)}
    /**
     * Turns the fingerprint step on. [wrapped] is [l] as encrypted by the phone's authentication-bound chip key.
     * From then on the identity can only be opened after that key releases [l], which needs a fingerprint, face
     * or the phone's screen lock each time. Needs the vault unlocked and sealed to this phone.
     */
    fun enablePresence(wrapped:ByteArray,l:ByteArray){val s=session();try{require(l.size==32&&wrapped.size in 29..512);val seal=deviceSeal?:error("This phone's security chip is unavailable");val identity=File(root,"identity");val raw=identity.readBytes();require(!isV6(raw)){"The fingerprint step is already on"};val p=portable(raw);guard?.ensure()
        val out=presenceMagic+byteArrayOf((wrapped.size ushr 8).toByte(),wrapped.size.toByte())+wrapped+encrypt(seal.sealBound(p,presenceMagic),l,"torus-presence-layer")
        require(MessageDigest.isEqual(portable(out,l),p)){"The fingerprint step could not be verified"};identityProof(p,s.key)
        synchronized(this){ensure(s);writeIdentity(identity,out,true);layer?.fill(0);layer=l.clone()}}finally{s.key.fill(0)}}
    /** Turns the fingerprint step off again, leaving the identity sealed to the phone. Needs the vault unlocked. */
    fun disablePresence(){val s=session();try{val identity=File(root,"identity");val raw=identity.readBytes();if(!isV6(raw))return;val p=portable(raw);identityProof(p,s.key);val stored=sealIfPossible(p);require(isV5(stored)){"This phone's security chip is unavailable"};synchronized(this){ensure(s);writeIdentity(identity,stored,true);layer?.fill(0);layer=null}}finally{s.key.fill(0)}}
    private fun makeV4(k:ByteArray,password:CharArray):ByteArray{val salt=random(16);val (p,wrap)=argonNew(password,salt);try{val header=argonMagic+salt+ByteBuffer.allocate(12).putInt(p.memoryKb).putInt(p.iterations).putInt(p.parallelism).array();return header+encrypt(k,wrap,wrapAad(header))+encrypt(proof,k,"torus-identity")}finally{wrap.fill(0)}}
    private fun wrapAad(header:ByteArray)="torus-key-wrap-v4:"+header.joinToString(""){"%02x".format(it)}
    /** True when the vault's identity is sealed to this phone's security chip. */
    val deviceBound get()=runCatching{val f=File(root,"identity");f.isFile&&isSealed(f.readBytes())}.getOrDefault(false)
    private fun cleanupIdentityStaging(){root.parentFile?.listFiles()?.filter{it.name.startsWith(".torus-identity-")}?.forEach{FileOps.delete(it)}}
    private fun <T> withPortableIdentity(files:List<File>,strict:Boolean,block:(List<File>)->T):T{
        val id=files.firstOrNull{it.name=="identity"};val raw=id?.readBytes()
        if(id==null||raw==null||!isSealed(raw))return block(files)
        val portableBytes=if(strict)portable(raw) else runCatching{portable(raw)}.getOrNull()?:return block(files)
        val dir=File(root.parentFile?:error("Vault unavailable"),".torus-identity-${UUID.randomUUID()}.part");require(dir.mkdir())
        try{val f=File(dir,"identity");FileOutputStream(f).use{it.write(portableBytes);it.fd.sync()};return block(files.map{if(it==id)f else it})}finally{FileOps.delete(dir)}
    }
    /** Erases every vault record after too many wrong passwords. */
    @Synchronized private fun wipe(){generation++;key?.fill(0);key=null;root.listFiles()?.forEach{FileOps.delete(it)}}
    private fun identityProof(raw:ByteArray,k:ByteArray){val bytes=portable(raw);val encrypted=bytes.copyOfRange(proofOffset(bytes),bytes.size);require(MessageDigest.isEqual(decrypt(encrypted,k,"torus-identity"),proof)){"Incorrect password"}}
    private fun passwordKey(raw:ByteArray,pw:CharArray):ByteArray{val bytes=portable(raw);if(isV4(bytes)){val header=bytes.copyOfRange(0,V4_HEADER);val wrapping=argon(pw,bytes.copyOfRange(8,24),v4Params(bytes));try{val data=decrypt(bytes.copyOfRange(V4_HEADER,V4_HEADER+60),wrapping,wrapAad(header));try{require(data.size==32);identityProof(bytes,data);return data}catch(e:Exception){data.fill(0);throw e}}finally{wrapping.fill(0)}};if(isV2(bytes)){val wrapping=derive(pw,bytes.copyOfRange(8,24));try{val data=decrypt(bytes.copyOfRange(24,84),wrapping,"torus-key-wrap-v2");try{require(data.size==32);identityProof(bytes,data);return data}catch(e:Exception){data.fill(0);throw e}}finally{wrapping.fill(0)}};val k=derive(pw,bytes.copyOfRange(0,16));try{identityProof(bytes,k);return k}catch(e:Exception){k.fill(0);throw e}}
    private fun writeIdentity(destination:File,bytes:ByteArray,replace:Boolean){val part=File(root,"identity-${UUID.randomUUID()}.partial");try{FileOutputStream(part).use{it.write(bytes);it.fd.sync()};if(replace)Files.move(part.toPath(),destination.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)else Files.move(part.toPath(),destination.toPath())}finally{part.delete()}}
    fun unlock(password:CharArray,expectedEpoch:Long=epoch(),layerKey:ByteArray?=null) {var candidate:ByteArray?=null;var spare:CharArray?=null;try{require(password.size>=8){"Use at least eight characters"};ensureEpoch(expectedEpoch);require(root.mkdirs()||root.isDirectory);runCatching{cleanupIdentityStaging()};val identity=File(root,"identity");val fresh=!identity.exists();if(fresh&&root.listFiles().orEmpty().any{it.extension in setOf("data","meta","partial")})throw IOException("Vault identity is missing; retain existing encrypted recovery records");if(!fresh&&identity.length() !in 44L..4096L)throw IOException("Vault identity has an invalid size");spare=password.copyOf()
        if(fresh){val k=random(32);candidate=k;val portableBytes=makeV4(k,spare!!);synchronized(this){ensureEpoch(expectedEpoch);require(!identity.exists());writeIdentity(identity,sealIfPossible(portableBytes),false);key?.fill(0);key=candidate;candidate=null};guard?.succeeded();return}
        val raw=identity.readBytes();val portableBytes=try{portable(raw,layerKey)}catch(e:IOException){throw e}catch(e:Exception){throw IOException("This vault is tied to this phone's security chip, and the chip's key is not available. Restore your encrypted vault backup with its password.",e)}
        guard?.check()
        candidate=try{passwordKey(portableBytes,password)}catch(e:NotEnoughMemory){throw e}catch(e:Exception){if(guard?.failed()==true){wipe();guard.resetAfterErase();throw VaultGuard.Erased()};val left=guard?.remaining()?:0L;throw IllegalArgumentException(if(left>0)"Incorrect password. Too many wrong passwords: try again in ${VaultGuard.describe(left)}." else "Incorrect password.",e)}
        guard?.succeeded()
        // Older or unsealed identities are rewritten outside the lock (Argon2id is slow), checked, then swapped in.
        // 1.0.15: identities sealed the earlier way are re-sealed in the current form, which also makes the wrong-password record required.
        val current=isV5(raw)||isV6(raw)
        val upgradeTo:ByteArray?=runCatching{if(current)null else if(isV4(portableBytes)){val stored=sealIfPossible(portableBytes);if(isV5(stored))stored else null}else{val stored=sealIfPossible(makeV4(candidate!!,spare!!.copyOf()));if(isV5(stored)||!isSealed(raw))stored else null}}.getOrNull()?.takeIf{runCatching{identityProof(it,candidate!!);passwordKeyMatches(it,spare!!,candidate!!)}.getOrDefault(false)}
        synchronized(this){ensureEpoch(expectedEpoch);if(upgradeTo!=null)runCatching{writeIdentity(identity,upgradeTo,true)};key?.fill(0);key=candidate;candidate=null;layer?.fill(0);layer=if(isV6(raw))layerKey?.clone() else null}
    }catch(e:CancellationException){throw e}catch(e:VaultGuard.LockedOut){throw e}catch(e:VaultGuard.Erased){throw e}catch(e:PresenceNeeded){throw e}catch(e:IOException){throw IllegalArgumentException("Vault storage or identity could not be read: ${e.message}",e)}catch(e:IllegalArgumentException){throw if(e.message?.startsWith("Incorrect password")==true||e.message=="Use at least eight characters")e else IllegalArgumentException("Unable to authenticate the vault. Check the password or identity.",e)}catch(e:Exception){throw IllegalArgumentException("Unable to authenticate the vault. Check the password or identity.",e)}finally{candidate?.fill(0);password.fill('\u0000');spare?.fill('\u0000')}}
    /** Confirms a rewritten identity still opens with the same password and key before it replaces the old one. */
    private fun passwordKeyMatches(bytes:ByteArray,pw:CharArray,k:ByteArray):Boolean{val copy=pw.copyOf();val opened=passwordKey(bytes,copy);try{return MessageDigest.isEqual(opened,k)}finally{opened.fill(0)}}
    @Synchronized fun keyForWrapping():ByteArray=key?.clone()?:error("Vault is locked")
    fun unlockWrapped(candidate:ByteArray,expectedEpoch:Long=epoch()){try{require(candidate.size==32);require(!presenceRequired){"The fingerprint step is on: unlock with your vault password"};identityProof(File(root,"identity").readBytes(),candidate);synchronized(this){ensureEpoch(expectedEpoch);key?.fill(0);key=candidate.clone()};runCatching{guard?.succeeded()}}finally{candidate.fill(0)}}
    fun changePassword(old:CharArray,newPassword:CharArray){val s=session();var oldKey:ByteArray?=null;var wrap:ByteArray?=null;try{require(newPassword.size>=8){"Use at least eight characters"};val identity=File(root,"identity");oldKey=passwordKey(identity.readBytes(),old);require(MessageDigest.isEqual(oldKey,s.key)){"Incorrect password"};val bytes=makeV4(s.key,newPassword.copyOf());val stored=storedForm(bytes,identity.readBytes());synchronized(this){ensure(s);writeIdentity(identity,stored,true)}}finally{old.fill('\u0000');newPassword.fill('\u0000');oldKey?.fill(0);wrap?.fill(0);s.key.fill(0)}}
    fun add(file:File,check:()->Unit={},progress:(Long)->Unit={}) {require(file.isFile);val s=session();val id=UUID.randomUUID().toString();val body=File(root,"$id.data");val meta=File(root,"$id.meta");val temp=File(root,"$id.partial");val metaTemp=File(root,"$id.meta.partial");var published=false
        try{val original=FileOps.identity(file);val expected=file.length();val digest=MessageDigest.getInstance("SHA-256");var total=0L;DataOutputStream(temp.outputStream().buffered()).use{out->file.inputStream().buffered().use{input->val buf=ByteArray(1024*1024);try{var block=0L;while(true){check();ensure(s);val n=input.read(buf).coerceAtLeast(0);out.writeInt(n);val chunk=buf.copyOf(n);digest.update(chunk);try{out.write(encrypt(chunk,s.key,"$id/body/$block/$n"))}finally{chunk.fill(0)};total+=n;block++;progress(n.toLong());if(n==0)break}}finally{buf.fill(0)}}};require(total==expected&&FileOps.identity(file)==original&&FileOps.digest(file,check)==digest.digest().joinToString(""){"%02x".format(it)}&&FileOps.identity(file)==original){"Source changed during encryption"};val name=file.name.toByteArray(Charsets.UTF_8);val data=ByteBuffer.allocate(8+name.size).putLong(total).put(name).array();metaTemp.writeBytes(encrypt(data,s.key,"$id/name"));check();synchronized(this){ensure(s);Files.move(temp.toPath(),body.toPath());Files.move(metaTemp.toPath(),meta.toPath());published=true}}finally{temp.delete();metaTemp.delete();if(!published){body.delete();meta.delete()};s.key.fill(0)}
    }
    data class Inventory(val items:List<Item>,val damaged:Int,val residual:Int=0)
    fun inventory(check:()->Unit={}):Inventory{
        val s=session();return try{
            val files=root.listFiles()?:error("Vault folder unavailable")
            val items=files.filter{it.extension=="meta"}.mapNotNull{meta->check();ensure(s);runCatching{val id=meta.nameWithoutExtension;val data=ByteBuffer.wrap(decrypt(meta.readBytes(),s.key,"$id/name"));val size=data.long;require(size>=0);val name=ByteArray(data.remaining()).also{data.get(it)}.toString(Charsets.UTF_8);if(structuralBody(File(root,"$id.data"),size){check();ensure(s)})Item(id,FileOps.requireName(name),size)else null}.getOrElse{if(it is CancellationException)throw it else null}}.sortedBy{it.name.lowercase()}
            val valid=items.map{it.id}.toSet()
            val damaged=files.filter{it.name!="identity"&&(it.extension in setOf("data","meta","partial"))}.map{it.name.substringBefore('.')}.distinct().count{it !in valid}
            val residual=files.count{it.extension=="partial"&&it.name.substringBefore('.') in valid};Inventory(items,damaged,residual)
        }finally{s.key.fill(0)}
    }
    fun list():List<Item> = inventory().items
    fun damagedCount():Int=inventory().damaged
    fun recoveryCopy(destination:File,check:()->Unit={}):File{
        val files=root.listFiles().orEmpty().filter{it.isFile&&(it.name=="identity"||it.extension in setOf("data","meta","partial"))}
        require(files.isNotEmpty()){"No encrypted recovery records"}
        withPortableIdentity(files,strict=false){ArchiveOps.create(it,destination,check=check)}
        return destination
    }
    private fun structuralBody(body:File,expected:Long,check:()->Unit={}):Boolean=runCatching{if(!body.isFile||body.length()<32L)return@runCatching false;RandomAccessFile(body,"r").use{input->var total=0L;while(input.filePointer<input.length()){check();if(input.length()-input.filePointer<4)return@use false;val n=input.readInt();if(n !in 0..1024*1024||input.length()-input.filePointer<n+28L)return@use false;input.seek(input.filePointer+n+28L);if(n==0)return@use total==expected&&input.filePointer==input.length();if(n>expected-total)return@use false;total+=n};false}}.getOrElse{if(it is CancellationException)throw it else false}
    data class Integrity(val healthy:Int,val damaged:Int,val residual:Int)
    fun verifyIntegrity(check:()->Unit={}):Pair<Int,Int> = integrityDetails(check).let{it.healthy to it.damaged+it.residual}
    fun integrityDetails(check:()->Unit={}):Integrity{val s=session();try{val inventory=inventory(check);val healthy=inventory.items;var failed=inventory.damaged;var passed=0;for(item in healthy){check();ensure(s);try{DataInputStream(File(root,"${item.id}.data").inputStream().buffered()).use{input->var total=0L;var block=0L;while(true){check();ensure(s);val n=input.readInt();require(n in 0..1024*1024);val encrypted=ByteArray(n+28);input.readFully(encrypted);val clear=decrypt(encrypted,s.key,"${item.id}/body/$block/$n");try{require(clear.size==n);if(n==0){require(input.read()==-1);break};total+=n;block++}finally{clear.fill(0)}};require(total==item.size)};passed++}catch(e:CancellationException){throw e}catch(e:Exception){failed++}};return Integrity(passed,failed,inventory.residual)}finally{s.key.fill(0)}}
    fun backup(destination:File,check:()->Unit={}):File=backupWithReport(destination,check){_,_->}
    fun backupWithReport(destination:File,check:()->Unit={},onReport:(Integrity,List<String>)->Unit):File{val s=session();try{val health=integrityDetails(check);require(health.damaged==0&&health.residual==0){"Vault contains damaged records; retain encrypted originals and review integrity"};val files=root.listFiles().orEmpty().filter{it.name=="identity"||it.extension in setOf("data","meta")};require(files.any{it.name=="identity"});val warnings=withPortableIdentity(files,strict=true){ArchiveOps.create(it,destination,check={check();ensure(s)})};onReport(health,warnings);return destination}finally{s.key.fill(0)}}
    fun restoreBackup(archive:File,password:CharArray,check:()->Unit={}){
        if(configured||root.listFiles().orEmpty().isNotEmpty()){password.fill('\u0000');throw IllegalArgumentException("Restore is only available to an empty vault")};val epoch=epoch();val parent=root.parentFile?:run{password.fill('\u0000');error("Vault unavailable")};val stage=File(parent,".torus-restore-${UUID.randomUUID()}.part")
        try{FileOps.trackStage(stage);ArchiveOps.extract(archive,stage,check={check();ensureEpoch(epoch)});FileOps.claimStage(stage);FileOps.walk(stage,check).filter{it!=stage}.forEach{FileOps.claimStageChild(stage,it)};require(stage.listFiles().orEmpty().all{it.isFile&&(it.name=="identity"||it.extension in setOf("data","meta"))}){"Unsupported vault backup"};require(File(stage,"identity").isFile){"Missing vault identity"};val candidate=Vault(stage);candidate.unlock(password);try{val health=candidate.verifyIntegrity(check);require(health.second==0){"Backup contains damaged records"}}finally{candidate.lock()};check();synchronized(this){ensureEpoch(epoch);require(!configured&&root.listFiles().orEmpty().isEmpty());if(root.exists())require(root.delete());Files.move(stage.toPath(),root.toPath());lock()}}finally{password.fill('\u0000');if(stage.exists())FileOps.cleanOwnedStage(stage);FileOps.finishStage(stage)}
    }
    fun export(item:Item,parent:File,check:()->Unit={},progress:(Long)->Unit={}):File{val s=session();try{val out=FileOps.unique(parent,FileOps.requireName(item.name));val stagingParent=root.parentFile?:error("Vault staging unavailable");val part=File(stagingParent,".torus-${UUID.randomUUID()}.part");FileOps.trackStage(part);var owned=false;try{require(part.createNewFile());owned=true;FileOps.claimStage(part);DataInputStream(File(root,"${item.id}.data").inputStream().buffered()).use{input->part.outputStream().buffered().use{output->var total=0L;var block=0L;while(true){check();ensure(s);val n=input.readInt();require(n in 0..1024*1024);val encrypted=ByteArray(n+28);input.readFully(encrypted);val clear=decrypt(encrypted,s.key,"${item.id}/body/$block/$n");try{require(clear.size==n);if(n==0){require(input.read()==-1);break};output.write(clear);total+=n;block++;progress(n.toLong())}finally{clear.fill(0)}};require(total==item.size)}};check();ensure(s);val sameStore=runCatching{Files.getFileStore(part.toPath())==Files.getFileStore(parent.toPath())}.getOrDefault(false);if(sameStore)synchronized(this){ensure(s);require(!out.exists());Files.move(part.toPath(),out.toPath())}else FileOps.copy(part,out,true,{check();ensure(s)});return out}finally{if(owned&&part.exists())FileOps.cleanOwnedStage(part);FileOps.finishStage(part)}}finally{s.key.fill(0)}}
    @Synchronized fun remove(item:Item){require(key!=null);require(File(root,"${item.id}.data").delete()){"Encrypted content could not be removed; record retained for review"};require(File(root,"${item.id}.meta").delete()){"Encrypted content removed, but a residual encrypted metadata record remains. Review Vault recovery."}}
    /** The phone could not spare the memory Argon2id needs; not counted as a wrong password. */
    class NotEnoughMemory:IOException("Not enough free memory to check the vault password. Close other apps and try again.")
    /** Removes a vault that can no longer be opened because the fingerprint step's chip key is gone, so a backup can be restored. */
    @Synchronized fun discardUnopenable(){require(presenceRequired&&key==null){"Only for a vault whose fingerprint step key is gone"};generation++;root.listFiles()?.forEach{FileOps.delete(it)};require(root.listFiles().orEmpty().isEmpty()){"Some vault records could not be removed"};guard?.resetAfterErase()}
    /** The fingerprint step is on and the phone has not released its key yet. */
    class PresenceNeeded:IOException("This vault asks for your fingerprint or screen lock before the password is tried.")
    private companion object{const val V4_HEADER=36}
}
