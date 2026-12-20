// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.app.Activity
import android.graphics.Bitmap
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.LruCache
import android.view.View
import android.widget.ImageView
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Bounded memory-only thumbnails. Only the main thread accesses views; bindings are never reused. */
class MediaThumbnailLoader(private val activity:Activity,private val motion:()->Boolean={false}){
    private val epoch=AtomicLong()
    private val active=ConcurrentHashMap.newKeySet<CancellationSignal>()
    private val cache=object:LruCache<ThumbnailPolicy.Key,Bitmap>(16*1024*1024){
        override fun sizeOf(key:ThumbnailPolicy.Key,value:Bitmap)=value.byteCount
    }
    private val failures=LruCache<ThumbnailPolicy.Key,Long>(512)
    private class Binding(val key:ThumbnailPolicy.Key,val epoch:Long,val signal:CancellationSignal)
    private inner class Task(val binding:Binding,val defer:()->Unit,val work:()->Unit):Runnable{
        fun cancel(){binding.signal.cancel();active.remove(binding.signal)}
        fun reschedule(){active.remove(binding.signal);activity.runOnUiThread{if(!binding.signal.isCanceled&&binding.epoch==epoch.get())defer()}}
        override fun run(){try{if(!binding.signal.isCanceled&&binding.epoch==epoch.get())work()}finally{active.remove(binding.signal)}}
    }
    private val workers=ThreadPoolExecutor(2,2,10,TimeUnit.SECONDS,ArrayBlockingQueue<Runnable>(60)).apply{
        rejectedExecutionHandler=java.util.concurrent.RejectedExecutionHandler{task,pool->
            if(pool.isShutdown){(task as? Task)?.cancel()}
            else{
                (pool.queue.poll() as? Task)?.reschedule()
                if(!pool.queue.offer(task))(task as? Task)?.reschedule()
            }
        }
    }
    fun reset(target:ImageView,fallback:View,badge:View?=null){
        (target.tag as? Binding)?.signal?.cancel()
        target.animate().cancel();target.alpha=1f;target.tag=null;target.contentDescription=null;target.setImageDrawable(null);target.visibility=View.INVISIBLE;fallback.alpha=1f;fallback.visibility=View.VISIBLE;badge?.visibility=View.GONE;(badge as? android.widget.TextView)?.text="▶"
    }
    /** A diagnostic uses a distinct copy because its dialog owns and recycles the original. */
    fun seed(key:ThumbnailPolicy.Key,bitmap:Bitmap){
        val copy=try{bitmap.copy(Bitmap.Config.ARGB_8888,false)}catch(_:Exception){null}catch(_:OutOfMemoryError){null}?:return
        failures.remove(key);cache.put(key,copy)
    }
    fun bind(target:ImageView,fallback:View,badge:View?,key:ThumbnailPolicy.Key,allowed:()->Boolean,decode:(CancellationSignal)->Bitmap?){
        reset(target,fallback,badge)
        if(!runCatching{allowed()}.getOrDefault(false))return
        val binding=Binding(key,epoch.get(),CancellationSignal());target.tag=binding
        fun valid()=binding.epoch==epoch.get()&&!binding.signal.isCanceled&&target.tag===binding&&runCatching{allowed()}.getOrDefault(false)
        fun display(bitmap:Bitmap,animate:Boolean=false){if(valid()){target.setImageBitmap(bitmap);target.visibility=View.VISIBLE;fallback.visibility=View.INVISIBLE;fallback.alpha=1f;(badge as? android.widget.TextView)?.text="▶";badge?.visibility=if(key.kind==ThumbnailPolicy.Kind.VIDEO)View.VISIBLE else View.GONE;if(animate&&motion()&&android.animation.ValueAnimator.areAnimatorsEnabled()){target.alpha=0.35f;target.animate().alpha(1f).setDuration(140).start()}}}
        (cache.get(key)?:cache.get(key.copy(pixels=320)))?.let{display(it);return}
        val failed=failures.get(key)
        if(failed!=null&&SystemClock.elapsedRealtime()-failed<30_000L){target.contentDescription="Preview unavailable";return}
        var displaced=0
        fun schedule(attempt:Int){
            if(!valid())return
            target.contentDescription="Preparing preview";fallback.alpha=0.68f
            fun unavailable(){if(valid()){fallback.alpha=1f;target.contentDescription="Preview unavailable";badge?.visibility=View.GONE}}
            active.add(binding.signal)
            workers.execute(Task(binding,{if(displaced++<20)target.postDelayed({if(valid()&&target.isAttachedToWindow&&fallback.isShown&&fallback.getGlobalVisibleRect(android.graphics.Rect()))schedule(attempt)else unavailable()},450)else unavailable()}){
                val bitmap=try{decode(binding.signal)}catch(_:Exception){null}catch(_:OutOfMemoryError){null}
                if(binding.signal.isCanceled||binding.epoch!=epoch.get()){bitmap?.recycle();return@Task}
                activity.runOnUiThread{
                    if(!valid()){bitmap?.recycle();return@runOnUiThread}
                    if(bitmap==null){
                        if(attempt==0&&target.isAttachedToWindow)target.postDelayed({if(valid()&&target.isAttachedToWindow)schedule(1)},700)
                        else {failures.put(key,SystemClock.elapsedRealtime());unavailable()}
                        return@runOnUiThread
                    }
                    failures.remove(key);cache.put(key,bitmap);target.contentDescription=null;display(bitmap,true)
                }
            })
        }
        schedule(0)
    }
    fun clear(){
        epoch.incrementAndGet()
        active.toList().forEach{it.cancel()};active.clear()
        workers.queue.clear();cache.evictAll();failures.evictAll()
    }
    fun shutdown(){clear();workers.shutdownNow()}
    /** Release cached pixels without permanently cancelling the currently visible requests. */
    fun trimMemory(){cache.trimToSize(4*1024*1024)}
}
