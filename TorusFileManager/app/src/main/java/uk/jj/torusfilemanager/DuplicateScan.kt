// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.concurrent.CancellationException

/** Performs candidate grouping on disk; only a bounded review result is retained in memory. */
object DuplicateScan {
    data class Result(val groups:List<List<File>>,val inaccessible:Int,val partial:Boolean,val scanned:Int,val changed:Int=0,val skipped:Int=0)
    fun cleanupAbandoned(cache:File){val cutoff=System.currentTimeMillis()-24L*60*60*1000;cache.listFiles().orEmpty().filter{it.isFile&&it.name.matches(Regex("torus-duplicates-[0-9]+\\.db(?:-journal|-wal|-shm)?"))&&it.lastModified()<cutoff}.forEach{it.delete()}}
    fun scan(root:File,cache:File,hidden:Boolean,check:()->Unit):Result{
        val store=File.createTempFile("torus-duplicates-",".db",cache)
        val db=try{SQLiteDatabase.openOrCreateDatabase(store,null)}catch(e:Exception){store.delete();throw e};var inaccessible=0;var partial=false;var scanned=0;var changed=0;var skipped=0
        try{
            db.execSQL("CREATE TABLE files(path TEXT PRIMARY KEY, size INTEGER NOT NULL, modified INTEGER NOT NULL, file_key TEXT, digest TEXT)")
            db.execSQL("CREATE INDEX size_index ON files(size)")
            db.beginTransaction()
            try{
                db.compileStatement("INSERT INTO files(path,size,modified,file_key) VALUES(?,?,?,?)").use{stmt->
                    for(f in FileOps.walk(root,check,hidden,onLink={skipped++},onInaccessible={inaccessible++})){
                        if(!f.isFile)continue;if(!f.canRead()){inaccessible++;continue}
                        if(scanned>=100_000){partial=true;break}
                        val identity=runCatching{FileOps.identity(f)}.getOrNull();if(identity==null){inaccessible++;continue};stmt.clearBindings();stmt.bindString(1,f.path);stmt.bindLong(2,identity.size);stmt.bindLong(3,identity.modified);if(identity.key==null)stmt.bindNull(4)else stmt.bindString(4,identity.key);stmt.executeInsert();scanned++
                    }
                }
                db.setTransactionSuccessful()
            }finally{db.endTransaction()}
            db.compileStatement("UPDATE files SET digest=? WHERE path=?").use{update->
                db.rawQuery("SELECT path,size,modified,file_key FROM files WHERE size IN (SELECT size FROM files GROUP BY size HAVING COUNT(*)>1)",null).use{cursor->
                    while(cursor.moveToNext()){
                        check();val file=File(cursor.getString(0))
                        try{val before=FileOps.identity(file);if(before.size!=cursor.getLong(1)||before.modified!=cursor.getLong(2)||before.key!=(if(cursor.isNull(3))null else cursor.getString(3))){changed++;partial=true;continue};val hash=FileOps.digest(file,check);if(FileOps.identity(file)!=before){changed++;partial=true;continue};update.clearBindings();update.bindString(1,hash);update.bindString(2,file.path);update.executeUpdateDelete()}
                        catch(e:CancellationException){throw e}catch(e:Exception){inaccessible++}
                    }
                }
            }
            val groups=mutableListOf<List<File>>();var count=0
            db.rawQuery("SELECT digest,COUNT(*) FROM files WHERE digest IS NOT NULL GROUP BY digest HAVING COUNT(*)>1 ORDER BY COUNT(*) DESC LIMIT 1001",null).use{cursor->
                while(cursor.moveToNext()){
                    check();if(groups.size==1000||count>=15000){partial=true;break}
                    val members=mutableListOf<File>();val capacity=minOf(1000,15000-count)
                    db.rawQuery("SELECT path FROM files WHERE digest=? ORDER BY path LIMIT ?",arrayOf(cursor.getString(0),capacity.toString())).use{rows->while(rows.moveToNext()){check();members.add(File(rows.getString(0)))}}
                    if(cursor.getInt(1)>members.size)partial=true
                    if(members.size>1){groups.add(members);count+=members.size}
                }
            }
            return Result(groups,inaccessible,partial,scanned,changed,skipped)
        }finally{db.close();store.delete();File(store.path+"-journal").delete();File(store.path+"-wal").delete();File(store.path+"-shm").delete()}
    }
}
