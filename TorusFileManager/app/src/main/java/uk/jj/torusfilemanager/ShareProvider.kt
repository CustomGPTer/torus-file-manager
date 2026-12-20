// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileNotFoundException
import java.util.UUID
import org.json.JSONObject

class ShareProvider:ContentProvider(){
    companion object{
        private lateinit var appContext:Context
        private const val TTL=24*60*60*1000L
        private fun prefs()=appContext.getSharedPreferences("temporary_share_tokens",Context.MODE_PRIVATE)
        @Synchronized fun uri(file:File):Uri{require(file.isFile&&file.canRead()){"File is unavailable"};val f=file.canonicalFile;val identity=FileOps.identity(f);val now=System.currentTimeMillis();val store=prefs();val edit=store.edit();val valid=store.all.mapNotNull{(k,v)->runCatching{val j=JSONObject(v as String);val expires=j.getLong("expires");if(expires<now){edit.remove(k);null}else k to expires}.getOrElse{edit.remove(k);null}}.sortedByDescending{it.second};valid.drop(499).forEach{edit.remove(it.first)};val token=UUID.randomUUID().toString();edit.putString(token,JSONObject().put("path",f.path).put("size",f.length()).put("modified",f.lastModified()).put("identity",identity.key?:JSONObject.NULL).put("expires",now+TTL).toString());require(edit.commit()){"Unable to create share handle"};return Uri.parse("content://uk.jj.torusfilemanager.share/$token/${Uri.encode(f.name)}")}
        @Synchronized fun cleanupExpired(){val store=prefs();val now=System.currentTimeMillis();val edit=store.edit();store.all.forEach{(key,value)->if(runCatching{JSONObject(value as String).getLong("expires")<=now}.getOrDefault(true))edit.remove(key)};edit.apply()}
        @Synchronized fun clearShareRecords(){prefs().edit().clear().commit()}
        fun mime(file:File):String=MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())?:"application/octet-stream"
    }
    private fun resolve(uri:Uri):File{val segments=uri.pathSegments;val token=segments.firstOrNull()?:throw FileNotFoundException();val j=runCatching{JSONObject(prefs().getString(token,null)?:error("Expired share"))}.getOrElse{throw FileNotFoundException("Share has expired")};val f=File(j.optString("path"));if(segments.size!=2||segments[1]!=f.name||System.currentTimeMillis()>j.optLong("expires")||!f.isFile||f.canonicalPath!=f.path||!j.has("identity")||(!j.isNull("identity")&&runCatching{FileOps.identity(f).key}.getOrNull()!=j.optString("identity"))||f.length()!=j.optLong("size")||f.lastModified()!=j.optLong("modified"))throw FileNotFoundException("Shared file changed or expired");return f}
    override fun onCreate():Boolean{appContext=context!!.applicationContext;cleanupExpired();return true}
    override fun getType(uri:Uri)=mime(resolve(uri))
    override fun openFile(uri:Uri,mode:String):ParcelFileDescriptor{if(mode!="r")throw FileNotFoundException();return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY)}
    override fun query(uri:Uri,projection:Array<out String>?,selection:String?,selectionArgs:Array<out String>?,sortOrder:String?):Cursor{val f=resolve(uri);val cols=projection?:arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE);return MatrixCursor(cols).apply{addRow(cols.map{when(it){OpenableColumns.DISPLAY_NAME->f.name;OpenableColumns.SIZE->f.length();else->null}})}}
    override fun insert(uri:Uri,values:ContentValues?):Uri?=throw UnsupportedOperationException()
    override fun update(uri:Uri,values:ContentValues?,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
    override fun delete(uri:Uri,selection:String?,selectionArgs:Array<out String>?):Int=throw UnsupportedOperationException()
}
