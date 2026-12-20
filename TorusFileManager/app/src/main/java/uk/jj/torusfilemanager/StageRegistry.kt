// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Durable list of explicitly allocated app-owned temporary files; never scans or deletes unrelated files. */
class StageRegistry(private val records:File) {
    private companion object { val lock=Any();val active=mutableSetOf<String>() }
    private fun reservation(file:File)=records.absolutePath+File.separator+token(file.absoluteFile)
    private val pattern=Regex("\\.torus-(?:[a-z]+-)?[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.part")
    private fun valid(file:File)=pattern.matches(file.name)&&file.isAbsolute
    private fun token(file:File)=UUID.nameUUIDFromBytes(file.absolutePath.toByteArray()).toString()
    fun record(file:File)=synchronized(lock){val f=file.absoluteFile;require(valid(f));require(!f.exists()&&reservation(f) !in active){"Staging name already exists"};require(records.mkdirs()||records.isDirectory);val record=File(records,token(f));val temporary=File(records,"${record.name}.new");try{FileOutputStream(temporary).use{it.write(f.absolutePath.toByteArray(Charsets.UTF_8));it.fd.sync()};Files.move(temporary.toPath(),record.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);active.add(reservation(f));Unit}finally{temporary.delete()}}
    private fun ownershipKey(file:File):String?{val a=Files.readAttributes(file.toPath(),java.nio.file.attribute.BasicFileAttributes::class.java,java.nio.file.LinkOption.NOFOLLOW_LINKS);return a.fileKey()?.let{"$it|${a.creationTime().toMillis()}|${a.isDirectory}"}}
    private fun claimFile(file:File)=File(records,token(file.absoluteFile)+".claim")
    fun claim(file:File):Unit=synchronized(lock){val f=file.absoluteFile;require(valid(f)&&File(records,token(f)).isFile&&f.exists()&&!Files.isSymbolicLink(f.toPath()));val key=ownershipKey(f)?:return;val dest=claimFile(f);val part=File(records,dest.name+".new");try{FileOutputStream(part).use{it.write(key.toByteArray(Charsets.UTF_8));it.fd.sync()};Files.move(part.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}finally{part.delete()}}
    private fun membersFile(file:File)=File(records,token(file.absoluteFile)+".members")
    fun claimChild(root:File,child:File):Unit=synchronized(lock){
        val base=root.absoluteFile;val item=child.absoluteFile
        if(!valid(base)||!File(records,token(base)).isFile||!item.path.startsWith(base.path+File.separator)||Files.isSymbolicLink(item.toPath()))return
        val key=ownershipKey(item)?:return
        val relative=item.relativeTo(base).invariantSeparatorsPath
        val encoded=java.util.Base64.getEncoder().encodeToString(relative.toByteArray(Charsets.UTF_8))
        FileOutputStream(membersFile(base),true).use{it.write(("$encoded|$key\n").toByteArray(Charsets.UTF_8));it.fd.sync()}
    }
    private fun membersConfirmed(root:File):Boolean{
        if(!root.isDirectory)return true
        val recorded=mutableMapOf<String,String>()
        if(membersFile(root).isFile)membersFile(root).forEachLine{line->val split=line.indexOf('|');if(split>0){val path=String(java.util.Base64.getDecoder().decode(line.substring(0,split)),Charsets.UTF_8);recorded[path]=line.substring(split+1)}}
        var unsupported=false
        val items=FileOps.walk(root,onLink={unsupported=true},onInaccessible={unsupported=true}).filter{it!=root}.toList()
        return !unsupported&&items.all{item->val actual=ownershipKey(item);actual!=null&&actual==recorded[item.relativeTo(root).invariantSeparatorsPath]}
    }
    fun auxiliaryRecords():List<String> = records.listFiles().orEmpty().filter{f->f.name.endsWith(".new")||((f.name.endsWith(".claim")||f.name.endsWith(".members"))&&!File(records,f.name.substringBefore('.')).isFile)}.map{it.name}.sorted()
    fun canClean(file:File):Boolean=synchronized(lock){runCatching{val f=file.absoluteFile;valid(f)&&f in pending()&&!Files.isSymbolicLink(f.toPath())&&claimFile(f).isFile&&ownershipKey(f)==claimFile(f).readText()&&membersConfirmed(f)}.getOrDefault(false)}
    fun finish(file:File)=synchronized(lock){active.remove(reservation(file));if(!file.exists()){File(records,token(file.absoluteFile)).delete();claimFile(file).delete();membersFile(file).delete()};Unit}
    fun pending():List<File> = synchronized(lock){ records.listFiles().orEmpty().filter{it.isFile&&!it.name.endsWith(".new")&&!it.name.endsWith(".claim")&&!it.name.endsWith(".members")}.mapNotNull{record->runCatching{File(record.readText())}.getOrNull()?.takeIf{valid(it)&&token(it)==record.name}?.let{file->if(!file.exists()){if(reservation(file) !in active){record.delete();claimFile(file).delete();membersFile(file).delete()};null}else file}}}
    /** UI recovery excludes currently active operations; owner cleanup uses the normal clean path. */
    fun recoverable():List<File> = synchronized(lock){pending().filter{reservation(it) !in active}}
    fun cleanRecovered(file:File):Boolean=synchronized(lock){if(reservation(file) in active)false else clean(file)}
    /** Only records generated by this instance are eligible; callers ask before invoking. */
    fun clean(file:File):Boolean = synchronized(lock){val absolute=file.absoluteFile;if(!canClean(absolute))return false;val deleted=FileOps.delete(absolute);if(deleted)finish(absolute);return deleted}
}
