// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.util.Locale

/** Thumbnail metadata is local only; it is never persisted. */
object ThumbnailPolicy {
    enum class Kind { IMAGE, VIDEO }
    data class Key(val location:String,val modified:Long,val bytes:Long,val fileKey:String?,val pixels:Int,val kind:Kind,val freshness:Long=0)
    private val photos=setOf("jpg","jpeg","png","webp","bmp","heic","heif","gif","avif")
    private val videos=setOf("mp4","m4v","mov","mkv","webm","3gp","3g2","avi","mpg","mpeg","ts","mts","m2ts","wmv","flv","ogv")
    private val localProviders=setOf("com.android.externalstorage.documents","com.android.providers.media.documents","com.android.providers.downloads.documents")
    fun classify(name:String,mime:String?=null):Kind?{
        val type=mime?.lowercase(Locale.ROOT).orEmpty()
        val extension=name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            type.startsWith("video/")||extension in videos->Kind.VIDEO
            type.startsWith("image/")||extension in photos->Kind.IMAGE
            else->null
        }
    }
    fun edge(pixels:Int)=pixels.coerceIn(96,320)
    fun isLocalProvider(authority:String?)=authority in localProviders
    fun excluded(path:String,roots:Set<String>):Boolean{
        val value=File(path).absoluteFile.normalize().path
        return roots.any{root->val base=File(root).absoluteFile.normalize().path.trimEnd(File.separatorChar);value==base||value.startsWith(base+File.separator)}
    }
    fun key(file:File,identity:FileOps.Identity,pixels:Int,kind:Kind)=Key("file:"+file.absolutePath,identity.modified,identity.size,identity.key,edge(pixels),kind,if(identity.key==null)System.currentTimeMillis()/30_000L else 0)
    fun providerKey(uri:String,generation:Long,size:Long?,pixels:Int,kind:Kind)=Key("provider:"+uri,generation,size?:-1L,null,edge(pixels),kind)
    /** Thumbnail reads do not depend on advanced filesystem metadata supported by every storage provider. */
    fun signature(file:File,readIdentity:(File)->FileOps.Identity=FileOps::identity):FileOps.Identity?{
        if(!file.isFile||!file.canRead())return null
        return runCatching{readIdentity(file)}.getOrElse{
            if(!file.isFile||!file.canRead())null else FileOps.Identity(file.length(),file.lastModified(),false,null)
        }
    }
    fun matches(before:FileOps.Identity,after:FileOps.Identity?)=after!=null&&!before.directory&&!after.directory&&before.modified==after.modified&&before.size==after.size&&(before.key==null||after.key==null||before.key==after.key)
    fun canUseFullFrame(width:Long,height:Long)=width in 1..4000&&height in 1..4000&&width*height<=4_000_000L
    /** MediaStore timestamps are stored in seconds, not milliseconds. Unknown dates are tolerated. */
    fun indexedTimestampMatches(fileMillis:Long,indexedSeconds:Long?)=fileMillis<=0||indexedSeconds==null||indexedSeconds<=0||fileMillis/1000L==indexedSeconds
}
