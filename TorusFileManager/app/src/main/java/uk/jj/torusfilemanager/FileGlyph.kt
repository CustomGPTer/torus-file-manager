// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import java.io.File
import kotlin.math.min

class FileGlyph @JvmOverloads constructor(context:Context,attrs:AttributeSet?=null,style:Int=0):View(context,attrs,style){
    constructor(context:Context,file:File,accent:Int,selected:Boolean):this(context){bind(file,accent,selected)}
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG);private val body=Path();private val fold=Path();private var directory=false;private var checked=false;private var tint=0xFF63B0FF.toInt();private var light=tint;private var dark=tint;private var highlight=tint;private var gradient:LinearGradient?=null;private var extension="FILE";private val labelTypeface=Typeface.create("sans-serif-condensed",Typeface.BOLD)
    private fun mix(c:Int,other:Int,w:Float)=Color.rgb((Color.red(c)*(1-w)+Color.red(other)*w).toInt(),(Color.green(c)*(1-w)+Color.green(other)*w).toInt(),(Color.blue(c)*(1-w)+Color.blue(other)*w).toInt())
    fun bind(file:File,accent:Int,selected:Boolean){directory=file.isDirectory;checked=selected;tint=accent;light=mix(tint,Color.WHITE,.23f);dark=mix(tint,Color.BLACK,.36f);highlight=mix(tint,Color.WHITE,.6f);extension=file.extension.uppercase().take(4).ifBlank{"FILE"};body.reset();fold.reset();if(directory){body.moveTo(3f,12f);body.quadTo(3f,8f,7f,8f);body.lineTo(21f,8f);body.lineTo(26f,13f);body.lineTo(41f,13f);body.quadTo(45f,13f,45f,17f);body.lineTo(45f,38f);body.quadTo(45f,42f,41f,42f);body.lineTo(7f,42f);body.quadTo(3f,42f,3f,38f);body.close();gradient=LinearGradient(0f,18f,0f,42f,light,tint,Shader.TileMode.CLAMP)}else{body.moveTo(10f,4f);body.lineTo(30f,4f);body.lineTo(39f,13f);body.lineTo(39f,42f);body.quadTo(39f,45f,35f,45f);body.lineTo(10f,45f);body.quadTo(6f,45f,6f,41f);body.lineTo(6f,8f);body.quadTo(6f,4f,10f,4f);body.close();fold.moveTo(30f,4f);fold.lineTo(30f,13f);fold.lineTo(39f,13f);fold.close();gradient=LinearGradient(6f,4f,39f,45f,mix(tint,Color.WHITE,.72f),mix(tint,Color.WHITE,.22f),Shader.TileMode.CLAMP)};contentDescription=(if(checked)"Selected " else "")+if(directory)"Folder" else "$extension file";invalidate()}
    override fun onDraw(canvas:Canvas){super.onDraw(canvas);val size=min(width,height)*.85f;if(size<=0)return;canvas.save();canvas.translate((width-size)/2,(height-size)/2);canvas.scale(size/48,size/48);paint.shader=null;paint.style=Paint.Style.FILL;paint.alpha=255
        if(checked){paint.color=tint;canvas.drawCircle(24f,24f,19f,paint);paint.color=if(ThemeValues.contrast(Color.WHITE,tint)>=4.5)Color.WHITE else Color.BLACK;paint.style=Paint.Style.STROKE;paint.strokeWidth=3.5f;paint.strokeCap=Paint.Cap.ROUND;canvas.drawLine(15f,25f,22f,32f,paint);canvas.drawLine(22f,32f,34f,17f,paint);paint.style=Paint.Style.FILL}
        else if(directory){paint.color=dark;canvas.drawPath(body,paint);paint.shader=gradient;canvas.drawRoundRect(3f,17f,45f,42f,5f,5f,paint);paint.shader=null;paint.color=highlight;paint.alpha=130;canvas.drawRoundRect(7f,19f,41f,21f,2f,2f,paint);paint.alpha=255}
        else{paint.shader=gradient;canvas.drawPath(body,paint);paint.shader=null;paint.color=dark;canvas.drawPath(fold,paint);canvas.drawRoundRect(10f,25f,36f,37f,3f,3f,paint);paint.color=if(ThemeValues.contrast(Color.WHITE,dark)>=4.5)Color.WHITE else Color.BLACK;paint.typeface=labelTypeface;paint.textSize=if(extension.length>3)8f else 10f;paint.textAlign=Paint.Align.CENTER;canvas.drawText(extension,23f,34f,paint);paint.color=highlight;canvas.drawRoundRect(12f,17f,33f,19f,1f,1f,paint)};canvas.restore()}
}
