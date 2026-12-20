// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Color
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.pow

object TextDocuments {
    data class Snapshot(val text:String,val charset:Charset,val bom:ByteArray,val lineEnding:String,val hash:String,val originalBytes:ByteArray,val separators:List<String>)
    private fun hash(bytes:ByteArray)=java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    fun read(file:File,overrideEncoding:Charset?=null):Snapshot {
        require(file.length()<=3*1024*1024){"Text file is too large for the built-in editor"};val bytes=file.readBytes();require(bytes.size<=3*1024*1024){"Text grew during reading"}
        fun starts(vararg values:Int)=bytes.size>=values.size&&values.indices.all{(bytes[it].toInt() and 255)==values[it]}
        val (charset,bom)=when{starts(0xFF,0xFE,0,0)->Charset.forName("UTF-32LE") to bytes.copyOfRange(0,4);starts(0,0,0xFE,0xFF)->Charset.forName("UTF-32BE") to bytes.copyOfRange(0,4);starts(0xEF,0xBB,0xBF)->Charsets.UTF_8 to bytes.copyOfRange(0,3);starts(0xFF,0xFE)->Charsets.UTF_16LE to bytes.copyOfRange(0,2);starts(0xFE,0xFF)->Charsets.UTF_16BE to bytes.copyOfRange(0,2);else->Charsets.UTF_8 to byteArrayOf()}
        val selected=overrideEncoding?:charset;val selectedBom=if(selected==charset)bom else byteArrayOf();val body=bytes.copyOfRange(selectedBom.size,bytes.size)
        fun decode(cs:Charset)=cs.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString()
        val detected=try{decode(selected) to selected}catch(e:Exception){require(overrideEncoding==null&&bom.isEmpty()){"Invalid text encoding"};val legacy=Charset.forName("windows-1252");try{decode(legacy) to legacy}catch(_:Exception){decode(Charsets.ISO_8859_1) to Charsets.ISO_8859_1}}
        val separators=Regex("\\r\\n|\\r|\\n").findAll(detected.first).map{it.value}.toList();val delimiter=separators.groupingBy{it}.eachCount().maxByOrNull{it.value}?.key?:"\n"
        return Snapshot(detected.first.replace("\r\n","\n").replace('\r','\n'),detected.second,selectedBom,delimiter,hash(bytes),bytes,separators)
    }
    /** Align unchanged lines in order; substitutions within each unmatched gap retain the corresponding line break. */
    fun retainedSeparators(snapshot:Snapshot,text:String):List<String>{
        val old=snapshot.text.split('\n');val now=text.split('\n')
        val result=MutableList((now.size-1).coerceAtLeast(0)){snapshot.lineEnding}
        val anchors=mutableListOf<Pair<Int,Int>>()
        var prefix=0
        while(prefix<old.size&&prefix<now.size&&old[prefix]==now[prefix]){anchors.add(prefix to prefix);prefix++}
        var oi=old.lastIndex;var ni=now.lastIndex;val tail=mutableListOf<Pair<Int,Int>>()
        while(oi>=prefix&&ni>=prefix&&old[oi]==now[ni]){tail.add(oi to ni);oi--;ni--}
        val positions=HashMap<String,java.util.ArrayDeque<Int>>()
        for(i in prefix..oi)positions.getOrPut(old[i]){java.util.ArrayDeque()}.add(i)
        var previous=prefix-1
        for(i in prefix..ni){val queue=positions[now[i]]?:continue;while(queue.isNotEmpty()&&(queue.peekFirst()?:Int.MAX_VALUE)<=previous)queue.removeFirst();if(queue.isNotEmpty()){previous=queue.removeFirst();anchors.add(previous to i)}}
        anchors.addAll(tail.asReversed());anchors.add(old.size to now.size)
        fun preserve(o:Int,n:Int){if(n in result.indices&&o in snapshot.separators.indices)result[n]=snapshot.separators[o]}
        var lastOld=-1;var lastNew=-1
        for((o,n) in anchors){val gap=minOf(o-lastOld-1,n-lastNew-1);for(k in 1..gap)preserve(lastOld+k,lastNew+k);preserve(o,n);lastOld=o;lastNew=n}
        return result
    }
    fun save(file:File,snapshot:Snapshot,text:String,replace:Boolean,normalize:Boolean=false,encoding:Charset?=null,delimiter:String?=null){
        val normalized=text.replace("\r\n","\n").replace('\r','\n')
        if(replace){require(file.isFile&&FileOps.digest(file)==snapshot.hash){"The original file changed; choose Save As"};if(normalized==snapshot.text&&!normalize&&encoding==null&&delimiter==null)return}
        else require(!file.exists()){"Destination already exists"}
        val bytes=if(normalized==snapshot.text&&!normalize&&encoding==null&&delimiter==null)snapshot.originalBytes else {
            val retained=retainedSeparators(snapshot,normalized);var line=0;val restored=buildString{normalized.forEach{c->if(c=='\n'){append(delimiter?:if(normalize)snapshot.lineEnding else retained.getOrElse(line){snapshot.lineEnding});line++}else append(c)}}
            val cs=encoding?:snapshot.charset;val encoded=cs.newEncoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).encode(java.nio.CharBuffer.wrap(restored));val data=ByteArray(encoded.remaining());encoded.get(data);(if(encoding==null)snapshot.bom else when(encoding.name()){ "UTF-16LE"->byteArrayOf(0xFF.toByte(),0xFE.toByte());"UTF-16BE"->byteArrayOf(0xFE.toByte(),0xFF.toByte());else->byteArrayOf()})+data
        }
        require(bytes.size<=3*1024*1024){"Edited output exceeds the 3 MiB editor limit; original was not changed"}
        val parent=file.parentFile?:error("No destination");val part=File(parent,".torus-text-${UUID.randomUUID()}.part");FileOps.trackStage(part);var owned=false
        try{require(part.createNewFile());owned=true;FileOps.claimStage(part);FileOutputStream(part).use{it.write(bytes);it.fd.sync()};if(replace){require(file.isFile&&FileOps.digest(file)==snapshot.hash){"The original file changed; choose Save As"};Files.move(part.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}else{require(!file.exists()){"Destination already exists"};Files.move(part.toPath(),file.toPath())}}finally{if(owned&&part.exists())FileOps.cleanOwnedStage(part);FileOps.finishStage(part)}
    }
}

class TransferLedger(context:Context){
    companion object {private val instances=mutableMapOf<String,TransferLedger>();@Synchronized fun shared(context:Context):TransferLedger=instances.getOrPut(context.filesDir.absolutePath){TransferLedger(context.applicationContext)}}
    private val dir=File(context.filesDir,"transfer-ledger").apply{mkdirs()}
    private data class Journal(val data:JSONObject,val items:JSONArray,val indices:MutableMap<Pair<String,String>,Int>,var incomplete:Boolean=false)
    private val active=linkedMapOf<String,Journal>()
    private fun base(id:String)=File(dir,"$id.json")
    private fun events(id:String)=File(dir,"$id.events")
    private fun summaryFile(id:String)=File(dir,"$id.summary")
    private fun key(row:JSONObject)=row.getString("source") to row.getString("destination")
    private fun apply(j:Journal,row:JSONObject){val k=key(row);val i=j.indices[k];if(i==null){j.indices[k]=j.items.length();j.items.put(row)}else j.items.put(i,row)}
    private fun read(id:String):Journal{
        active[id]?.let{return it}
        val data=JSONObject(base(id).readText());val items=data.getJSONArray("items");val index=mutableMapOf<Pair<String,String>,Int>()
        for(i in 0 until items.length())index[key(items.getJSONObject(i))]=i
        val j=Journal(data,items,index)
        if(events(id).isFile)events(id).forEachLine{line->if(!j.incomplete&&line.isNotBlank()){try{apply(j,JSONObject(line))}catch(_:Exception){j.incomplete=true}}}
        if(active.size>=16)active.remove(active.keys.first())
        active[id]=j;return j
    }
    private fun write(id:String,data:JSONObject){val out=base(id);val part=File(dir,"$id.partial");try{FileOutputStream(part).use{it.write(data.toString().toByteArray());it.fd.sync()};Files.move(part.toPath(),out.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}finally{part.delete()}}
    @Synchronized fun start(label:String):String{val id=UUID.randomUUID().toString();write(id,JSONObject().put("label",label).put("date",System.currentTimeMillis()).put("state","in-progress").put("items",JSONArray()));return id}
    @Synchronized fun item(id:String,src:File,dest:File,state:String,check:()->Unit={}){
        val j=read(id);require(!j.incomplete){"Incomplete journal retained for read-only review"};val prior=j.indices[src.path to dest.path]?.let{j.items.optJSONObject(it)}
        val row=JSONObject().put("source",src.path).put("destination",dest.path).put("state",state)
        prior?.optString("plannedFingerprint")?.takeIf{it.isNotBlank()}?.let{row.put("plannedFingerprint",it)};prior?.optJSONArray("warnings")?.let{row.put("warnings",it)}
        if(state=="planned"&&!row.has("plannedFingerprint"))row.put("plannedFingerprint",FileOps.treeFingerprint(src,check))
        var interrupted:Throwable?=null
        if(state=="committed"){
            try{val identity=FileOps.identity(dest);row.put("identity",JSONObject().put("size",identity.size).put("modified",identity.modified).put("directory",identity.directory).put("key",identity.key?:""));row.put("committedFingerprint",FileOps.treeFingerprint(dest,check))}
            catch(e:Exception){row.put("state","committed-unverified");interrupted=e}
        }
        // Each event is durable before the in-memory state changes. Base compaction is idempotent.
        FileOutputStream(events(id),true).use{it.write((row.toString()+"\n").toByteArray(Charsets.UTF_8));it.fd.sync()}
        apply(j,row)
        interrupted?.let{throw it}
    }
    @Synchronized fun finish(id:String,state:String){val j=read(id);require(!j.incomplete){"Incomplete journal retained for read-only review"};j.data.put("state",state);write(id,j.data);events(id).delete();active.remove(id);if(!events(id).exists())runCatching{writeSummary(id,j)};val completed=dir.listFiles().orEmpty().filter{it.extension=="json"&&!events(it.nameWithoutExtension).exists()&&runCatching{JSONObject(it.readText()).optString("state")=="complete"}.getOrDefault(false)}.sortedByDescending{it.lastModified()};completed.drop(200).forEach{if(it.delete())summaryFile(it.nameWithoutExtension).delete()}}
    @Synchronized fun addWarnings(id:String,src:File,dest:File,warnings:List<String>){if(warnings.isEmpty())return;val j=read(id);require(!j.incomplete);val index=j.indices[src.path to dest.path]?:return;val row=JSONObject(j.items.getJSONObject(index).toString());row.put("warnings",JSONArray(warnings));FileOutputStream(events(id),true).use{it.write((row.toString()+"\n").toByteArray(Charsets.UTF_8));it.fd.sync()};apply(j,row)}
    data class RecoveryItem(val source:File,val destination:File,val state:String,val identity:FileOps.Identity?,val plannedFingerprint:String?=null,val committedFingerprint:String?=null,val warnings:List<String> = emptyList())
    data class RecoveryRecord(val id:String,val label:String,val date:Long,val state:String,val items:List<RecoveryItem>)
    @Synchronized fun record(id:String):RecoveryRecord{val j=read(id);return RecoveryRecord(id,j.data.getString("label"),j.data.optLong("date"),if(j.incomplete)"retained-review" else j.data.getString("state"),(0 until j.items.length()).map{i->val row=j.items.getJSONObject(i);val value=row.optJSONObject("identity");RecoveryItem(File(row.getString("source")),File(row.getString("destination")),row.getString("state"),value?.let{FileOps.Identity(it.getLong("size"),it.getLong("modified"),it.getBoolean("directory"),it.optString("key").ifBlank{null})},row.optString("plannedFingerprint").ifBlank{null},row.optString("committedFingerprint").ifBlank{null},row.optJSONArray("warnings")?.let{a->(0 until a.length()).map{a.getString(it)}}?:emptyList())})}
    data class RecoverySummary(val id:String,val label:String,val date:Long,val state:String,val count:Int)
    private fun writeSummary(id:String,j:Journal){val b=base(id);val value=JSONObject().put("baseSize",b.length()).put("baseModified",b.lastModified()).put("label",j.data.getString("label")).put("date",j.data.optLong("date")).put("state",j.data.getString("state")).put("count",j.items.length());val f=summaryFile(id);val partial=File(dir,"$id.summary-new");try{FileOutputStream(partial).use{it.write(value.toString().toByteArray());it.fd.sync()};Files.move(partial.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)}finally{partial.delete()}}
    private fun summary(id:String):RecoverySummary{val f=base(id);if(!events(id).exists()&&summaryFile(id).isFile){val cached=runCatching{val v=JSONObject(summaryFile(id).readText());require(v.getLong("baseSize")==f.length()&&v.getLong("baseModified")==f.lastModified());RecoverySummary(id,v.getString("label"),v.getLong("date"),v.getString("state"),v.getInt("count"))}.getOrNull();if(cached!=null)return cached};val j=read(id);if(!j.incomplete&&!events(id).exists())runCatching{writeSummary(id,j)};return RecoverySummary(id,j.data.getString("label"),j.data.optLong("date"),if(j.incomplete)"retained-review" else j.data.getString("state"),j.items.length())}
    @Synchronized fun summaries():List<RecoverySummary> = dir.listFiles().orEmpty().filter{it.extension=="json"}.mapNotNull{f->runCatching{summary(f.nameWithoutExtension)}.getOrNull()}.sortedWith(compareBy<RecoverySummary>{it.state=="complete"||it.state=="undone"}.thenByDescending{it.date})
    @Synchronized fun records():List<RecoveryRecord> = dir.listFiles().orEmpty().filter{it.extension=="json"}.mapNotNull{f->runCatching{record(f.nameWithoutExtension)}.getOrNull()}.sortedWith(compareBy<RecoveryRecord>{it.state=="complete"||it.state=="undone"}.thenByDescending{it.date})
    fun unreadableRecords():List<String>{val all=summaries();val known=all.filter{it.state!="retained-review"}.map{it.id}.toSet();val finished=all.filter{it.state in setOf("complete","undone")}.map{it.id}.toSet();return dir.listFiles().orEmpty().filter{it.extension=="partial"||it.extension in setOf("json","events")&&it.nameWithoutExtension !in known||it.extension=="events"&&it.nameWithoutExtension in finished}.map{it.name}.sorted()}
    fun review(record:RecoveryRecord,page:Int=0):String="${record.label} · ${record.state} · page ${page+1}\n"+stateSummary(record)+"\n\n"+record.items.drop(page*100).take(100).joinToString("\n"){row->"${row.state}: ${row.source.path} → ${row.destination.path}${row.identity?.let{" · "+FileOps.readableSize(it.size)}.orEmpty()} · ${if(row.committedFingerprint!=null)"verified" else "not verified"}${if(row.warnings.isEmpty())"" else " · "+row.warnings.joinToString("; ")}"}
    fun stateSummary(record:RecoveryRecord):String{val counts=record.items.groupingBy{it.state}.eachCount();val committed=counts.getOrDefault("committed",0);val undone=counts.getOrDefault("undone",0);val planned=counts.getOrDefault("planned",0);val copied=counts.getOrDefault("verified-copy",0)+counts.getOrDefault("removing-source",0);return "$committed committed · $copied verified copy/source cleanup pending · $planned unstarted · $undone reversed · ${record.items.size-committed-undone-planned-copied} require review. Check actual item status before retrying."}
    fun writeReport(record:RecoveryRecord,destination:File){destination.bufferedWriter().use{out->out.appendLine("${record.label} · ${record.state}");out.appendLine(stateSummary(record));record.items.forEach{row->out.appendLine("${row.state}: ${row.source.path} → ${row.destination.path}${row.identity?.let{" · "+FileOps.readableSize(it.size)}.orEmpty()} · ${if(row.committedFingerprint!=null)"verified" else "not verified"}${if(row.warnings.isEmpty())"" else " · "+row.warnings.joinToString("; ")}")}}}
    fun review():String=records().joinToString("\n\n"){review(it)}.ifBlank{"No saved transfer records"}
    @Synchronized fun clearCompleted(){records().filter{it.state in setOf("complete","undone")}.forEach{if(!events(it.id).exists()||events(it.id).delete()){base(it.id).delete();summaryFile(it.id).delete();active.remove(it.id)}}}
    @Synchronized fun reconcileInterrupted(includeReview:Boolean=false){if(includeReview)summaries().filter{it.state in setOf("complete","undone")&&events(it.id).exists()}.forEach{r->runCatching{finish(r.id,r.state)}};records().filter{it.state=="in-progress"||includeReview&&it.state=="needs-review"}.forEach{r->
        r.items.filter{it.state !in setOf("committed","undone")}.forEach{item->
            val source=item.source.exists();val destination=item.destination.exists()
            val recovered=!source&&destination&&r.label in setOf("Move","Rename","Batch rename")&&item.plannedFingerprint!=null&&runCatching{FileOps.treeFingerprint(item.destination)==item.plannedFingerprint}.getOrDefault(false)
            val matchesSource=source&&!destination&&item.plannedFingerprint!=null&&runCatching{FileOps.treeFingerprint(item.source)==item.plannedFingerprint}.getOrDefault(false)
            val next=when{recovered->"committed";item.state=="committed-unverified"->"committed-unverified";source&&destination->"both-retained-review";!source&&!destination->"missing-review";!source&&destination->"destination-review";matchesSource->"planned";else->"source-changed-review"}
            if(next!=item.state){runCatching{this.item(r.id,item.source,item.destination,next)}}
        };runCatching{finish(r.id,"needs-review")}
    }}
    @Synchronized fun markReverted(recordId:String,item:RecoveryItem){this.item(recordId,item.source,item.destination,"undone");val r=record(recordId);finish(recordId,if(r.items.all{it.state=="undone"})"undone" else r.state)}
    fun latestUndoable():RecoveryRecord?=records().filter{it.state!="retained-review"&&it.label in setOf("Move","Rename","Batch rename")&&it.items.any{item->item.state=="committed"&&item.identity!=null&&item.committedFingerprint!=null}}.maxByOrNull{it.date}
}

object SearchScope { fun characters(prefix:String)=prefix.codePointCount(0,prefix.length) }

class SearchIndex(context:Context):SQLiteOpenHelper(context,"search-index.db",null,2){
    data class Result(val files:List<File>,val truncated:Boolean,val builtAt:Long,val inaccessible:Int,val skipped:Int=0,val hasMore:Boolean=false)
    override fun onCreate(db:SQLiteDatabase){db.execSQL("CREATE TABLE entries(path TEXT PRIMARY KEY, name TEXT NOT NULL, size INTEGER, modified INTEGER, folder INTEGER)");db.execSQL("CREATE INDEX entry_name ON entries(name)");db.execSQL("CREATE TABLE metadata(key TEXT PRIMARY KEY, value TEXT NOT NULL)")}
    override fun onUpgrade(db:SQLiteDatabase,old:Int,new:Int){db.execSQL("DROP TABLE IF EXISTS entries");db.execSQL("DROP TABLE IF EXISTS metadata");onCreate(db)}
    fun rebuild(root:File,exclude:Set<String>,hidden:Boolean,check:()->Unit):Pair<Int,Int>{val db=writableDatabase;var count=0;var inaccessible=0;var skipped=0;var partial=false;val excluded=exclude.map{File(it).canonicalPath};db.beginTransaction();try{db.delete("entries",null,null);val stmt=db.compileStatement("INSERT INTO entries(path,name,size,modified,folder) VALUES(?,?,?,?,?)");try{val stack=ArrayDeque<File>();stack.add(root);while(stack.isNotEmpty()){check();val f=stack.removeLast();if(Files.isSymbolicLink(f.toPath())){skipped++;continue};if((!hidden&&f!=root&&f.name.startsWith('.'))||excluded.any{f.canonicalPath==it||f.canonicalPath.startsWith(it+File.separator)})continue;if(f==root||f.isDirectory){val children=f.listFiles();if(children==null)inaccessible++ else children.forEach(stack::add)};if(f==root)continue;if(count>=250_000){partial=true;break};stmt.clearBindings();stmt.bindString(1,f.canonicalPath);stmt.bindString(2,f.name.lowercase());stmt.bindLong(3,if(f.isFile)f.length()else 0);stmt.bindLong(4,f.lastModified());stmt.bindLong(5,if(f.isDirectory)1 else 0);stmt.executeInsert();count++}}finally{stmt.close()};val meta=ContentValues().apply{put("key","builtAt");put("value",System.currentTimeMillis().toString())};db.insertWithOnConflict("metadata",null,meta,SQLiteDatabase.CONFLICT_REPLACE);db.insertWithOnConflict("metadata",null,ContentValues().apply{put("key","inaccessible");put("value",inaccessible.toString())},SQLiteDatabase.CONFLICT_REPLACE);db.insertWithOnConflict("metadata",null,ContentValues().apply{put("key","partial");put("value",if(partial)"1" else "0")},SQLiteDatabase.CONFLICT_REPLACE);db.insertWithOnConflict("metadata",null,ContentValues().apply{put("key","skipped");put("value",skipped.toString())},SQLiteDatabase.CONFLICT_REPLACE);db.setTransactionSuccessful()}finally{db.endTransaction()};return count to inaccessible}
    fun partial():Boolean=readableDatabase.rawQuery("SELECT value FROM metadata WHERE key='partial'",null).use{it.moveToFirst()&&it.getString(0)=="1"}
    fun builtAt():Long=readableDatabase.rawQuery("SELECT value FROM metadata WHERE key='builtAt'",null).use{if(it.moveToFirst())it.getString(0).toLongOrNull()?:0 else 0}
    fun search(query:String,scope:File,limit:Int=15000,offset:Int=0,extra:List<File> = emptyList(),eligible:(File)->Boolean={true},check:()->Unit={}):Result{val prefix=scope.canonicalPath.trimEnd('/')+"/";require(limit in 1..15000&&offset in 0..500_000);val files=mutableListOf<File>();var more=false;var seen=0;fun add(f:File){if(!f.exists()||!eligible(f))return;if(seen++<offset)return;if(files.size==limit){more=true;return};files.add(f)};readableDatabase.rawQuery("SELECT path FROM entries WHERE substr(path,1,?)=? AND instr(name,?)>0 ORDER BY name,path",arrayOf(SearchScope.characters(prefix).toString(),prefix,query.lowercase())).use{c->while(c.moveToNext()){check();val f=File(c.getString(0));add(f);if(more)break}};if(!more)for(f in extra.distinct().filterNot{it.name.contains(query,true)}.sortedBy{it.path}){check();add(f);if(more)break};val skipped=readableDatabase.rawQuery("SELECT value FROM metadata WHERE key='inaccessible'",null).use{if(it.moveToFirst())it.getString(0).toIntOrNull()?:0 else 0};val links=readableDatabase.rawQuery("SELECT value FROM metadata WHERE key='skipped'",null).use{if(it.moveToFirst())it.getString(0).toIntOrNull()?:0 else 0};return Result(files,more||partial(),builtAt(),skipped,links,more)}
    fun clear(){val db=writableDatabase;db.beginTransaction();try{db.delete("entries",null,null);db.delete("metadata",null,null);db.setTransactionSuccessful()}finally{db.endTransaction()}}
    fun invalidate(){writableDatabase.delete("metadata","key=?",arrayOf("builtAt"))}
}

object ThemeValues {
    val paletteKeys=listOf("background","surface","accent","text","secondary","selection","warning")
    val paletteDefaults=listOf(0xFF10151E.toInt(),0xFF1A2432.toInt(),0xFF63B0FF.toInt(),0xFFF0F5FC.toInt(),0xFFA9B8CB.toInt(),0xFF234A74.toInt(),0xFFFFB363.toInt())
    fun luminance(c:Int):Double{fun channel(x:Int):Double{val n=x/255.0;return if(n<=.04045)n/12.92 else ((n+.055)/1.055).pow(2.4)};return .2126*channel((c ushr 16) and 255)+.7152*channel((c ushr 8) and 255)+.0722*channel(c and 255)}
    fun contrast(a:Int,b:Int):Double{val x=luminance(a);val y=luminance(b);return (maxOf(x,y)+.05)/(minOf(x,y)+.05)}
}
