// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.ImageView
import kotlin.math.min

class ZoomImageView(context:Context):ImageView(context){
    private val transform=Matrix();private var magnification=1f;private var image:Bitmap?=null
    private val scaler=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){override fun onScale(detector:ScaleGestureDetector):Boolean{val next=(magnification*detector.scaleFactor).coerceIn(1f,6f);val factor=next/magnification;transform.postScale(factor,factor,detector.focusX,detector.focusY);magnification=next;constrain();return true}})
    private val gestures=GestureDetector(context,object:GestureDetector.SimpleOnGestureListener(){override fun onDown(event:MotionEvent)=true;override fun onScroll(e1:MotionEvent?,e2:MotionEvent,distanceX:Float,distanceY:Float):Boolean{if(!scaler.isInProgress&&magnification>1f){transform.postTranslate(-distanceX,-distanceY);constrain()};return true};override fun onDoubleTap(e:MotionEvent):Boolean{fit();return true}})
    init{scaleType=ScaleType.MATRIX;contentDescription="Preview; pinch to zoom, double tap to reset"}
    fun display(bitmap:Bitmap){image=bitmap;setImageBitmap(bitmap);fit()}
    private fun constrain(){val b=image?:return;val bounds=android.graphics.RectF(0f,0f,b.width.toFloat(),b.height.toFloat());transform.mapRect(bounds);val dx=if(bounds.width()<=width)(width-bounds.width())/2-bounds.left else if(bounds.left>0)-bounds.left else if(bounds.right<width)width-bounds.right else 0f;val dy=if(bounds.height()<=height)(height-bounds.height())/2-bounds.top else if(bounds.top>0)-bounds.top else if(bounds.bottom<height)height-bounds.bottom else 0f;transform.postTranslate(dx,dy);imageMatrix=transform}
    private fun fit(){val b=image?:return;if(width<=0||height<=0)return;val scale=min(width.toFloat()/b.width,height.toFloat()/b.height);magnification=1f;transform.reset();transform.postScale(scale,scale);transform.postTranslate((width-b.width*scale)/2,(height-b.height*scale)/2);imageMatrix=transform}
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int){super.onSizeChanged(w,h,oldw,oldh);fit()}
    override fun onTouchEvent(event:MotionEvent):Boolean{scaler.onTouchEvent(event);gestures.onTouchEvent(event);if(event.actionMasked==MotionEvent.ACTION_UP)performClick();return true}
    override fun performClick():Boolean{super.performClick();return true}
}
