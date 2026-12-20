// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.content.ContentResolver
import android.content.ContentUris
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.provider.MediaStore
import android.util.Size
import java.io.File
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.min

object MediaThumbnailDecoder {
    private fun bounded(bitmap:Bitmap,edge:Int,signal:CancellationSignal):Bitmap{
        if(signal.isCanceled){bitmap.recycle();signal.throwIfCanceled()}
        val largest=max(bitmap.width,bitmap.height)
        if(largest<=edge)return bitmap
        val scale=edge.toDouble()/largest
        val resized=try{Bitmap.createScaledBitmap(bitmap,max(1,(bitmap.width*scale).toInt()),max(1,(bitmap.height*scale).toInt()),true)}catch(e:Exception){bitmap.recycle();throw e}catch(e:OutOfMemoryError){bitmap.recycle();throw e}
        if(resized!==bitmap)bitmap.recycle()
        if(signal.isCanceled){resized.recycle();signal.throwIfCanceled()}
        return resized
    }
    fun local(file:File,kind:ThumbnailPolicy.Kind,pixels:Int,signal:CancellationSignal=CancellationSignal(),resolver:ContentResolver?=null):Bitmap?=
        inspect(file,kind,pixels,signal,resolver).value

    fun inspect(file:File,kind:ThumbnailPolicy.Kind,pixels:Int,signal:CancellationSignal=CancellationSignal(),resolver:ContentResolver?=null):PreviewAttempts.Outcome<Bitmap>{
        signal.throwIfCanceled()
        if(!file.isFile||!file.canRead())return PreviewAttempts.Outcome(null,null,listOf("File is unavailable or unreadable"))
        val edge=ThumbnailPolicy.edge(pixels)
        val steps=when(kind){
            ThumbnailPolicy.Kind.IMAGE->listOf(PreviewAttempts.Step("Local image") {ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)){decoder,info,_->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                val largest=max(info.size.width,info.size.height).coerceAtLeast(1)
                val scale=min(1.0,edge.toDouble()/largest)
                decoder.setTargetSize(max(1,(info.size.width*scale).toInt()),max(1,(info.size.height*scale).toInt()))
            }})
            ThumbnailPolicy.Kind.VIDEO->buildList{
                // A readable file descriptor avoids OEM/path-specific media-service restrictions.
                add(PreviewAttempts.Step("File descriptor, scaled frame"){descriptorFrame(file,edge,signal,false)})
                add(PreviewAttempts.Step("Android video thumbnail"){ThumbnailUtils.createVideoThumbnail(file,Size(edge,edge),signal)})
                if(resolver!=null)add(PreviewAttempts.Step("Indexed local media thumbnail"){indexedThumbnail(resolver,file,edge,signal)})
                add(PreviewAttempts.Step("File path, scaled frame"){withRetriever({it.setDataSource(file.path)}){scaledFrame(it,edge,signal)}})
                // Only request an unscaled frame for modest resolutions; never decode an 8K frame into heap.
                add(PreviewAttempts.Step("File descriptor, bounded full-frame fallback"){descriptorFrame(file,edge,signal,true)})
            }
        }
        val result=PreviewAttempts.run(steps,{signal.throwIfCanceled()}){it is OperationCanceledException||it is java.util.concurrent.CancellationException}
        val bitmap=result.value?:return result
        return result.copy(value=bounded(bitmap,edge,signal))
    }
    private fun <T> withRetriever(source:(MediaMetadataRetriever)->Unit,read:(MediaMetadataRetriever)->T):T{
        val r=MediaMetadataRetriever()
        try{source(r);return read(r)}finally{runCatching{r.release()}}
    }
    private fun descriptorFrame(file:File,edge:Int,signal:CancellationSignal,full:Boolean):Bitmap?=
        FileInputStream(file).use{input->
            withRetriever({it.setDataSource(input.fd)}){r->
                signal.throwIfCanceled()
                if(!full)scaledFrame(r,edge,signal)else{
                    val w=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toLongOrNull()?:0L
                    val h=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toLongOrNull()?:0L
                    if(!ThumbnailPolicy.canUseFullFrame(w,h))null
                    else r.getFrameAtTime(sampleTime(r),MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?:r.getFrameAtTime(-1,MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }
        }
    private fun sampleTime(r:MediaMetadataRetriever):Long{
        val duration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
        return (duration.coerceAtLeast(0L)/10L).coerceAtMost(1000L)*1000L
    }
    private fun scaledFrame(r:MediaMetadataRetriever,edge:Int,signal:CancellationSignal):Bitmap?{
        val time=sampleTime(r)
        signal.throwIfCanceled()
        for(position in listOf(time,-1L,0L).distinct()){
            signal.throwIfCanceled()
            val bitmap=try{r.getScaledFrameAtTime(position,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,edge,edge)}catch(e:OperationCanceledException){throw e}catch(e:java.util.concurrent.CancellationException){throw e}catch(_:Exception){null}
            if(bitmap!=null)return bitmap
        }
        return null
    }
    /** Query only the currently visible readable file, not the user's general media catalogue. */
    private fun indexedThumbnail(resolver:ContentResolver,file:File,edge:Int,signal:CancellationSignal):Bitmap?{
        val collection=MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val paths=listOf(file.absolutePath,runCatching{file.canonicalPath}.getOrDefault(file.absolutePath)).distinct()
        for(path in paths){
            signal.throwIfCanceled()
            val match=resolver.query(collection,arrayOf(MediaStore.Video.Media._ID,MediaStore.Video.Media.SIZE,MediaStore.Video.Media.VOLUME_NAME,MediaStore.Video.Media.DATE_MODIFIED),"${MediaStore.Video.Media.DATA} = ?",arrayOf(path),null,signal)?.use{c->
                if(c.moveToFirst()&&!c.isNull(1)&&!c.isNull(2)&&c.getLong(1)==file.length()&&ThumbnailPolicy.indexedTimestampMatches(file.lastModified(),if(c.isNull(3))null else c.getLong(3)))c.getLong(0) to c.getString(2)else null
            }?:continue
            signal.throwIfCanceled()
            return resolver.loadThumbnail(ContentUris.withAppendedId(MediaStore.Video.Media.getContentUri(match.second),match.first),Size(edge,edge),signal)
        }
        return null
    }
    fun provider(resolver:ContentResolver,uri:Uri,pixels:Int,signal:CancellationSignal,kind:ThumbnailPolicy.Kind=ThumbnailPolicy.Kind.IMAGE,advertised:Boolean=true):Bitmap?=inspectProvider(resolver,uri,pixels,signal,kind,advertised).value
    fun inspectProvider(resolver:ContentResolver,uri:Uri,pixels:Int,signal:CancellationSignal,kind:ThumbnailPolicy.Kind=ThumbnailPolicy.Kind.IMAGE,advertised:Boolean=true):PreviewAttempts.Outcome<Bitmap>{
        if(!ThumbnailPolicy.isLocalProvider(uri.authority))return PreviewAttempts.Outcome(null,null,listOf("Non-local providers are not previewed"))
        signal.throwIfCanceled()
        val edge=ThumbnailPolicy.edge(pixels)
        val steps=buildList<PreviewAttempts.Step<Bitmap>>{
            if(advertised)add(PreviewAttempts.Step("Local provider thumbnail"){resolver.loadThumbnail(uri,Size(edge,edge),signal)})
            if(kind==ThumbnailPolicy.Kind.VIDEO)add(PreviewAttempts.Step("Local provider descriptor"){resolver.openFileDescriptor(uri,"r",signal)?.use{fd->withRetriever({it.setDataSource(fd.fileDescriptor)}){scaledFrame(it,edge,signal)}}})
            else add(PreviewAttempts.Step("Local provider image"){ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE;val largest=max(info.size.width,info.size.height).coerceAtLeast(1);val scale=min(1.0,edge.toDouble()/largest);decoder.setTargetSize(max(1,(info.size.width*scale).toInt()),max(1,(info.size.height*scale).toInt()))}})
        }
        val result=PreviewAttempts.run(steps,{signal.throwIfCanceled()}){it is OperationCanceledException||it is java.util.concurrent.CancellationException}
        return result.copy(value=result.value?.let{bounded(it,edge,signal)})
    }
}
