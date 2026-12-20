// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.*
import java.nio.file.Files
import java.security.MessageDigest
import java.util.UUID

object FileOps {
    @Volatile var stageRegistry:StageRegistry?=null
    fun trackStage(file:File){stageRegistry?.record(file)}
    fun claimStage(file:File){stageRegistry?.claim(file)}
    fun claimStageChild(root:File,child:File){stageRegistry?.claimChild(root,child)}
    fun finishStage(file:File){stageRegistry?.finish(file)}
    fun syncFile(file:File){java.io.RandomAccessFile(file,"rw").use{it.fd.sync()}}
    fun cleanOwnedStage(file:File):Boolean {if(!file.exists())return true;val registry=stageRegistry;return if(registry==null)delete(file) else registry.clean(file)}
    data class Measurement(val bytes:Long,val files:Long,val directories:Long,val inaccessible:Long)
    data class Identity(val size:Long,val modified:Long,val directory:Boolean,val key:String?)
    fun identity(file:File):Identity{require(file.exists()){"Item no longer exists"};val a=Files.readAttributes(file.toPath(),java.nio.file.attribute.BasicFileAttributes::class.java,java.nio.file.LinkOption.NOFOLLOW_LINKS);return Identity(a.size(),a.lastModifiedTime().toMillis(),a.isDirectory,a.fileKey()?.toString())}
    fun measure(root:File,check:()->Unit={},includeHidden:Boolean=true):Measurement {
        var bytes=0L;var files=0L;var dirs=0L;var skipped=0L;val stack=ArrayDeque<File>();stack.add(root)
        while(stack.isNotEmpty()){check();val f=stack.removeLast();if(Files.isSymbolicLink(f.toPath())||(!includeHidden&&f!=root&&f.name.startsWith('.')))continue
            if(f.isDirectory){dirs++;val children=f.listFiles();if(children==null)skipped++ else children.forEach(stack::add)}else if(f.isFile&&f.canRead()){bytes+=f.length();files++}else skipped++}
        return Measurement(bytes,files,dirs,skipped)
    }
    data class SnapshotEntry(val relative:String,val directory:Boolean,val identity:Identity,val digest:String?)
    fun snapshot(root:File,check:()->Unit={},hashContents:Boolean=true,onBytes:(Long)->Unit={}):List<SnapshotEntry>{
        val entries=mutableListOf<SnapshotEntry>()
        walk(root,check,onLink={error("Folder contains unsupported symbolic links")},onInaccessible={error("Cannot read ${it.name}")}).forEach{f->
            check();require(entries.size<100_000){"Tree exceeds the 100,000 item verification limit"}
            require(f.isDirectory||f.isFile&&f.canRead()){"Source unavailable: ${f.name}"}
            val before=identity(f);val hash=if(hashContents&&f.isFile)digestProgress(f,check,onBytes)else null
            require(identity(f)==before){"Source changed during verification"}
            entries.add(SnapshotEntry(f.relativeTo(root).invariantSeparatorsPath,f.isDirectory,before,hash))
        }
        return entries.sortedBy{it.relative}
    }
    fun treeFingerprint(root:File,check:()->Unit={}):String{
        val md=MessageDigest.getInstance("SHA-256")
        fun add(value:String){val b=value.toByteArray(Charsets.UTF_8);md.update(java.nio.ByteBuffer.allocate(4).putInt(b.size).array());md.update(b)}
        snapshot(root,check,true).forEach{entry->add(entry.relative);add(entry.directory.toString());add(entry.identity.size.toString());add(entry.identity.modified.toString());add(entry.identity.key.orEmpty());add(entry.digest.orEmpty())}
        return md.digest().joinToString(""){"%02x".format(it)}
    }
    fun sameContents(a:List<SnapshotEntry>,b:List<SnapshotEntry>)=a.size==b.size&&a.zip(b).all{(x,y)->x.relative==y.relative&&x.directory==y.directory&&(x.directory||x.identity.size==y.identity.size&&x.digest==y.digest)}
    fun restoreModified(file:File,time:Long):Boolean=runCatching{Files.setLastModifiedTime(file.toPath(),java.nio.file.attribute.FileTime.fromMillis(time));kotlin.math.abs(Files.getLastModifiedTime(file.toPath()).toMillis()-time)<=2000L}.getOrDefault(false)
    fun size(file:File):Long=measure(file).bytes
    fun digest(file:File,check:()->Unit={}):String=digestProgress(file,check){}
    private fun digestProgress(file:File,check:()->Unit,onBytes:(Long)->Unit):String {val hash=MessageDigest.getInstance("SHA-256");file.inputStream().buffered().use{input->val buf=ByteArray(128*1024);while(true){check();val n=input.read(buf);if(n<0)break;hash.update(buf,0,n);onBytes(n.toLong())}};return hash.digest().joinToString(""){"%02x".format(it)}}
    fun requireName(name:String):String {require(name.isNotBlank()&&name !in listOf(".","..")&&!name.contains('/')&&!name.contains('\u0000')){"Invalid file name"};return name}
    fun unique(parent:File,name:String,reserved:Set<File> = emptySet(),directory:Boolean=false):File {requireName(name);var result=File(parent,name);var i=1;val dot=if(directory)-1 else name.lastIndexOf('.');val base=if(dot>0)name.substring(0,dot)else name;val ext=if(dot>0)name.substring(dot)else "";val names=reserved.filter{it.parentFile==parent}.map{it.name.lowercase(java.util.Locale.ROOT)}.toHashSet();while(result.exists()||result.name.lowercase(java.util.Locale.ROOT) in names){result=File(parent,"$base ($i)$ext");i++};return result}
    fun restoreDestination(parent:File,name:String,content:File)=unique(parent,name,directory=content.isDirectory)
    fun sameLocation(a:File,b:File)=a.canonicalFile==b.canonicalFile
    fun normalise(items:Collection<File>):List<File>{val distinct=items.distinctBy{it.canonicalPath};val dirs=distinct.filter{it.isDirectory}.map{it.canonicalPath+File.separator};return distinct.filter{item->dirs.none{prefix->item.canonicalPath.startsWith(prefix)}}}
    fun walk(root:File,check:()->Unit={},includeHidden:Boolean=true,onLink:(File)->Unit={},onInaccessible:(File)->Unit={}):Sequence<File> = sequence {
        val stack=ArrayDeque<File>();stack.add(root);while(stack.isNotEmpty()){check();val f=stack.removeLast();if(!includeHidden&&f!=root&&f.name.startsWith('.'))continue;if(Files.isSymbolicLink(f.toPath())){onLink(f);continue};yield(f);if(f.isDirectory){val children=f.listFiles();if(children==null)onInaccessible(f)else children.forEach(stack::add)}}
    }
    private fun preflight(src:File,dest:File){require(src.exists()){"Source is missing"};require(!Files.isSymbolicLink(src.toPath())){"Symbolic links are not copied"};require(!sameLocation(src,dest)&&!dest.canonicalPath.startsWith(src.canonicalPath+File.separator)){"Cannot copy a folder into itself"};require(!dest.exists()){"Destination already exists"};require(dest.parentFile?.isDirectory==true){"Destination folder is unavailable"}}
    /** True when [dest] differs from [src] only in letter case and is the same item, as on Android's case-insensitive shared storage. */
    fun caseOnlyRename(src:File,dest:File):Boolean=src.parentFile==dest.parentFile&&src.name!=dest.name&&src.name.equals(dest.name,ignoreCase=true)&&dest.exists()&&runCatching{Files.isSameFile(src.toPath(),dest.toPath())}.getOrDefault(false)
    fun renameNoReplace(src:File,dest:File){if(sameLocation(src,dest))return
        if(caseOnlyRename(src,dest)){require(!Files.isSymbolicLink(src.toPath())){"Symbolic links are not copied"};val step=File(src.parentFile,".torus-rename-${UUID.randomUUID()}");require(!step.exists()){"Destination already exists"};Files.move(src.toPath(),step.toPath());try{Files.move(step.toPath(),dest.toPath())}catch(e:Exception){runCatching{Files.move(step.toPath(),src.toPath())};throw e};return}
        preflight(src,dest);Files.move(src.toPath(),dest.toPath())}
    private fun measuredSnapshot(root:File,check:()->Unit,verify:Boolean,total:Long,label:String,status:(String)->Unit):List<SnapshotEntry>{
        var bytes=0L;var last=0L;var lastUpdate=0L;status(label)
        return snapshot(root,check,verify){n->bytes+=n;val now=System.nanoTime();if(bytes==total||bytes-last>=4L*1024*1024&&now-lastUpdate>=250_000_000L){last=bytes;lastUpdate=now;status("$label · ${readableSize(bytes)} / ${readableSize(total)}")}}
    }
    fun copy(src:File,dest:File,verify:Boolean=true,check:()->Unit={},progress:(Long)->Unit={},status:(String)->Unit={}):List<String> {
        check();preflight(src,dest);val parent=dest.parentFile!!;val part=File(parent,".torus-${UUID.randomUUID()}.part");var owned=false;val warnings=mutableListOf<String>()
        fun copyEntry(a:File,b:File){check();require(!Files.isSymbolicLink(a.toPath())){"Symbolic links are not copied"};if(a.isDirectory){require(b.mkdir());if(b==part){owned=true;claimStage(b)}else claimStageChild(part,b)}else{require(a.isFile&&a.canRead()){"Cannot read ${a.name}"};require(b.createNewFile());if(b==part){owned=true;claimStage(b)}else claimStageChild(part,b);val originalSize=a.length();a.inputStream().buffered().use{input->FileOutputStream(b).use{raw->val output=raw.buffered();val buf=ByteArray(128*1024);while(true){check();val n=input.read(buf);if(n<0)break;output.write(buf,0,n);progress(n.toLong())};output.flush();raw.fd.sync()}};check();require(b.length()==originalSize&&a.length()==originalSize){"Source changed during copying"};if(!restoreModified(b,a.lastModified()))warnings.add(a.relativeTo(src).invariantSeparatorsPath.ifEmpty{a.name})}}
        try{trackStage(part);status(if(verify)"Planning and hashing source" else "Planning source metadata");val before=snapshot(src,check,verify);val estimateBytes=before.filterNot{it.directory}.sumOf{it.identity.size};val free=parent.usableSpace;require(free==0L||estimateBytes<=free){"Not enough free space"};status("Copying file data");before.forEach{entry->check();val a=if(entry.relative.isEmpty())src else File(src,entry.relative);val b=if(entry.relative.isEmpty())part else File(part,entry.relative);copyEntry(a,b)};before.filter{it.directory}.sortedByDescending{it.relative.length}.forEach{entry->check();val b=if(entry.relative.isEmpty())part else File(part,entry.relative);if(!restoreModified(b,entry.identity.modified))warnings.add(entry.relative.ifEmpty{src.name})};check();status(if(verify)"Verifying source and staged output" else "Checking source metadata and staged lengths");val current=measuredSnapshot(src,check,verify,estimateBytes,if(verify)"Verifying source" else "Checking source metadata",status);require(before==current){"Source folder or file changed; copy not published"};require(sameContents(before,measuredSnapshot(part,check,verify,estimateBytes,if(verify)"Verifying staged output" else "Checking staged lengths",status))){"Destination verification failed"};check();require(!dest.exists()){"Destination changed during copying"};status(if(verify)"Publishing verified copy" else "Publishing length-checked copy");check();Files.move(part.toPath(),dest.toPath());return warnings}finally{if(owned&&part.exists())cleanOwnedStage(part);finishStage(part)}
    }
    fun move(src:File,dest:File,verify:Boolean=true,check:()->Unit={},progress:(Long)->Unit={},status:(String)->Unit={},phase:(String)->Unit={}):List<String> {
        check();preflight(src,dest);phase("planned");val sameStore=runCatching{Files.getFileStore(src.toPath())==Files.getFileStore(dest.parentFile!!.toPath())}.getOrDefault(false)
        if(sameStore){val tree=snapshot(src,check,verify);val n=tree.filterNot{it.directory}.sumOf{it.identity.size};try{check();require(snapshot(src,check,verify)==tree){"Source changed before rename"};Files.move(src.toPath(),dest.toPath());phase("committed");progress(n);return emptyList()}catch(ex:IOException){if(!src.exists()||dest.exists())throw ex}}
        val warnings=copy(src,dest,true,check,progress,status);phase("verified-copy");check()
        val total=measure(src,check).bytes;val srcFiles=measuredSnapshot(src,check,true,total,"Rechecking source",status);val dstFiles=measuredSnapshot(dest,check,true,total,"Rechecking copied data",status)
        require(sameContents(srcFiles,dstFiles)&&snapshot(src,check,true)==srcFiles){"Verified destination retained; source changed and was not removed"}
        check();phase("removing-source");require(removeVerifiedSource(src,srcFiles,check)){"Verified destination retained; changed or unverified source items remain for review"};phase("committed");return warnings
    }
    /** Remove only members of the verified source snapshot; never recursively discover new items during a move. */
    private fun tryDigest(file:File,check:()->Unit):String?=try{digest(file,check)}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){null}
    private fun removeVerifiedSource(root:File,verified:List<SnapshotEntry>,check:()->Unit):Boolean{
        val paths=verified.sortedByDescending{it.relative.count{c->c=='/'}+if(it.relative.isEmpty())0 else 1}
        var complete=true
        for(entry in paths){check();val file=if(entry.relative.isEmpty())root else File(root,entry.relative)
            val actual=runCatching{identity(file)}.getOrNull()
            if(actual==null){complete=false;continue}
            if(entry.directory){if(!actual.directory||actual.key!=entry.identity.key||file.list()?.isNotEmpty()!=false||!file.delete())complete=false}
            else if(actual!=entry.identity||tryDigest(file,check)!=entry.digest||identity(file)!=actual||!file.delete())complete=false
        }
        return complete
    }
    fun delete(f:File):Boolean {
        val stack=ArrayDeque<Pair<File,Boolean>>();stack.add(f to false);var success=true
        while(stack.isNotEmpty()){val (item,visited)=stack.removeLast()
            if(visited||Files.isSymbolicLink(item.toPath())||!item.isDirectory){if(!item.delete())success=false}
            else{val children=item.listFiles();if(children==null){success=false;continue};stack.add(item to true);children.forEach{stack.add(it to false)}}
        }
        return success
    }
    fun importStream(destination:File,input:InputStream,expected:Long?=null,check:()->Unit={},progress:(Long)->Unit={}):Long {
        require(!destination.exists()){"Destination already exists"};val parent=destination.parentFile?:error("Destination unavailable");require(parent.isDirectory);val stage=File(parent,".torus-${UUID.randomUUID()}.part");trackStage(stage);var bytes=0L;var owned=false
        try{require(stage.createNewFile());owned=true;claimStage(stage);FileOutputStream(stage).use{out->val buf=ByteArray(128*1024);while(true){check();val n=input.read(buf);if(n<0)break;out.write(buf,0,n);bytes+=n;progress(n.toLong())};out.fd.sync()};check();if(expected!=null&&expected>=0)require(bytes==expected){"Incomplete document transfer"};require(!destination.exists()){"Destination changed"};Files.move(stage.toPath(),destination.toPath());return bytes}finally{if(owned&&stage.exists())cleanOwnedStage(stage);finishStage(stage)}
    }
    fun batchRename(pairs:List<Pair<File,File>>,before:(File)->Unit={}):Int {val plan=pairs.filterNot{sameLocation(it.first,it.second)};require(plan.map{it.second.canonicalPath}.distinct().size==plan.size){"Duplicate destinations"};require(plan.all{it.first.exists()&&(!it.second.exists()||caseOnlyRename(it.first,it.second))}){"A source or destination changed"};val completed=mutableListOf<Pair<File,File>>();try{plan.forEach{(a,b)->before(a);renameNoReplace(a,b);completed.add(a to b)};return completed.size}catch(e:Exception){val unresolved=completed.asReversed().filter{(a,b)->runCatching{renameNoReplace(b,a)}.isFailure};throw IOException(if(unresolved.isEmpty())"Batch rename rolled back: ${e.message}" else "Rename interrupted; ${unresolved.size} items require recovery. ${e.message}",e)}}
    fun readableSize(n:Long):String {val units=listOf("B","KB","MB","GB","TB");var v=n.toDouble();var i=0;while(v>=1024&&i<units.lastIndex){v/=1024;i++};return if(i==0)"$n B" else "%.1f %s".format(v,units[i])}
}
