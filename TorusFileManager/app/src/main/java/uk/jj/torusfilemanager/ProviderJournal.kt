// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Append-only private provider recovery evidence. A failed append prevents the next provider step. */
class ProviderJournal(private val directory:File){
    private companion object {val lock=Any()}
    private fun record(id:String):File{UUID.fromString(id);return File(directory,"$id.log")}
    fun append(id:String,line:String)=synchronized(lock){
        require(directory.mkdirs()||directory.isDirectory)
        val target=record(id)
        val cleaned=line.replace('\n',' ').replace('\r',' ')
        val suffix=" … [line shortened]"
        val text=if(cleaned.length<=8192)cleaned else cleaned.take(8192-suffix.length).trimEnd { Character.isHighSurrogate(it) }+suffix
        require(target.length()<64L*1024*1024){"Provider recovery report reached its size limit"}
        FileOutputStream(target,true).use{it.write(("$text\n").toByteArray(Charsets.UTF_8));it.fd.sync()}
    }
    private fun allReports():List<File> = directory.listFiles().orEmpty().filter{it.isFile&&it.extension=="log"&&runCatching{UUID.fromString(it.nameWithoutExtension)}.isSuccess}.sortedWith(compareByDescending<File>{it.lastModified()}.thenBy{it.name})
    fun reports(page:Int=0):List<File> = synchronized(lock){allReports().drop(page.coerceIn(0,Int.MAX_VALUE/100)*100).take(100)}
    fun count():Int=synchronized(lock){allReports().size}
    fun preview(file:File):String=synchronized(lock){
        require(file.parentFile==directory&&file in allReports())
        val bytes=file.inputStream().use{input->val buffer=ByteArray(128*1024);var used=0;while(used<buffer.size){val n=input.read(buffer,used,buffer.size-used);if(n<0)break;used+=n};buffer.copyOf(used)}
        val truncated=file.length()>bytes.size
        val valid=if(truncated)completeUtf8Prefix(bytes)else bytes.size
        String(bytes,0,valid,Charsets.UTF_8)+(if(truncated)"\n… Export for full recovery evidence" else "")
    }
    fun clear():Int=synchronized(lock){allReports().count{!it.delete()&&it.exists()}}
    /** A bounded byte preview must not finish halfway through a UTF-8 character. */
    private fun completeUtf8Prefix(bytes:ByteArray):Int{
        if(bytes.isEmpty())return 0
        var lead=bytes.lastIndex
        while(lead>=0&&(bytes[lead].toInt() and 0xC0)==0x80)lead--
        if(lead<0)return 0
        val b=bytes[lead].toInt() and 0xFF
        val width=when{b<0x80->1;b in 0xC2..0xDF->2;b in 0xE0..0xEF->3;b in 0xF0..0xF4->4;else->1}
        return if(bytes.size-lead<width)lead else bytes.size
    }
}
