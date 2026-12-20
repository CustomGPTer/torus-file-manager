// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max

/** Native offline help screens that follow the current Torus theme and system text scaling. */
class HelpScreens(private val activity:Activity,private val palette:Palette){
    data class Palette(val background:Int,val surface:Int,val accent:Int,val text:Int,val secondary:Int,val selection:Int,val fontScale:Float,val family:String,val motion:Boolean,val duration:Long)
    private val match=LinearLayout.LayoutParams.MATCH_PARENT
    private val wrap=LinearLayout.LayoutParams.WRAP_CONTENT
    private fun dp(value:Int)=(value*activity.resources.displayMetrics.density+0.5f).toInt()
    private fun readable(colour:Int,background:Int)=if(ThemeValues.contrast(colour,background)>=4.5)colour else if(ThemeValues.luminance(background)>.18)Color.BLACK else Color.WHITE
    private fun blend(a:Int,b:Int,amount:Float):Int{
        fun channel(x:Int,y:Int)=(x+(y-x)*amount).toInt().coerceIn(0,255)
        return Color.rgb(channel(Color.red(a),Color.red(b)),channel(Color.green(a),Color.green(b)),channel(Color.blue(a),Color.blue(b)))
    }
    private fun shape(colour:Int,radius:Int=16,border:Int?=null)=GradientDrawable().apply{setColor(colour);cornerRadius=dp(radius).toFloat();border?.let{setStroke(dp(1),it)}}
    private fun text(value:String,size:Int=15,colour:Int=palette.text,background:Int=palette.background,bold:Boolean=false)=TextView(activity).apply{
        text=value;textSize=size*palette.fontScale;setTextColor(readable(colour,background))
        typeface=Typeface.create(palette.family,if(bold)Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding=true;setLineSpacing(dp(2).toFloat(),1.04f)
    }
    private fun column()=LinearLayout(activity).apply{orientation=LinearLayout.VERTICAL}
    private fun row()=LinearLayout(activity).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
    private fun LinearLayout.addSpace(height:Int){addView(View(activity),LinearLayout.LayoutParams(1,dp(height)))}
    private fun button(label:String,primary:Boolean=false,onTap:()->Unit):TextView{
        val surface=if(primary)palette.accent else palette.surface
        val ink=if(primary)readable(palette.background,surface)else readable(palette.accent,surface)
        return text(label,15,ink,surface,true).apply{
            gravity=Gravity.CENTER;minimumHeight=dp(48);setPadding(dp(12),dp(10),dp(12),dp(10))
            background=RippleDrawable(ColorStateList.valueOf(blend(surface,ink,.18f)),shape(surface,12),null)
            isFocusable=true;isClickable=true;contentDescription=label;setOnClickListener{onTap()}
        }
    }
    private fun heading(parent:LinearLayout,value:String,size:Int=24){parent.addView(text(value,size,palette.text,bold=true).apply{isAccessibilityHeading=true},LinearLayout.LayoutParams(match,wrap))}
    private fun label(parent:LinearLayout,value:String,background:Int=palette.background){parent.addView(text(value,11,palette.accent,background,true).apply{letterSpacing=.11f;isAccessibilityHeading=true},LinearLayout.LayoutParams(match,wrap))}
    private fun card(parent:LinearLayout,tip:HelpContent.Tip,index:Int?=null){
        val card=row().apply{background=shape(palette.surface,16,blend(palette.surface,palette.accent,.15f));setPadding(dp(14),dp(13),dp(14),dp(13));gravity=Gravity.TOP}
        val badge=text(index?.let{(it+1).toString().padStart(2,'0')}?:"✓",12,palette.accent,palette.surface,true).apply{gravity=Gravity.CENTER;background=shape(blend(palette.surface,palette.accent,.15f),10);minWidth=dp(34);minimumHeight=dp(34)}
        card.addView(badge,LinearLayout.LayoutParams(dp(38),dp(38)).apply{rightMargin=dp(12)})
        val body=column();body.addView(text(tip.label,16,palette.text,palette.surface,true).apply{isAccessibilityHeading=true})
        body.addSpace(3);body.addView(text(tip.explanation,14,palette.secondary,palette.surface))
        card.addView(body,LinearLayout.LayoutParams(0,wrap,1f))
        parent.addView(card,LinearLayout.LayoutParams(match,wrap).apply{bottomMargin=dp(8)})
    }
    private fun dialog(secure:Boolean):Pair<Dialog,LinearLayout>{
        val style=if(ThemeValues.luminance(palette.background)>.45)android.R.style.Theme_Material_Light_NoActionBar else android.R.style.Theme_Material_NoActionBar
        val d=Dialog(activity,style)
        d.setCancelable(true)
        val root=column().apply{setBackgroundColor(palette.background)}
        d.setContentView(root)
        d.window?.let{w->
            w.setBackgroundDrawableResource(android.R.color.transparent)
            w.setDecorFitsSystemWindows(false)
            if(secure)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            w.statusBarColor=palette.background
            w.navigationBarColor=palette.background
            val light=if(ThemeValues.luminance(palette.background)>.45)WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0
            w.insetsController?.setSystemBarsAppearance(light,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        }
        root.setOnApplyWindowInsetsListener{v,ins->val bars=ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);ins}
        return d to root
    }
    private fun present(d:Dialog,root:View){d.show();d.window?.setLayout(match,match);root.requestApplyInsets()}
    private fun topBar(root:LinearLayout,caption:String,close:String,onClose:()->Unit){
        val line=row().apply{setPadding(dp(20),dp(8),dp(12),dp(8))}
        val logo=ImageView(activity).apply{setImageResource(R.drawable.torus_icon);contentDescription=null;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
        line.addView(logo,LinearLayout.LayoutParams(dp(36),dp(36)).apply{rightMargin=dp(10)})
        line.addView(text(caption,12,palette.accent,bold=true).apply{letterSpacing=.10f},LinearLayout.LayoutParams(0,wrap,1f))
        line.addView(button(close,onTap=onClose),LinearLayout.LayoutParams(wrap,wrap))
        root.addView(line,LinearLayout.LayoutParams(match,wrap))
    }
    private fun preview(parent:LinearLayout,page:HelpContent.Page){
        val box=column().apply{background=shape(palette.surface,20,blend(palette.surface,palette.accent,.20f));setPadding(dp(16),dp(14),dp(16),dp(14))}
        fun caption(s:String){box.addView(text(s,11,palette.secondary,palette.surface,true).apply{letterSpacing=.09f})}
        fun chips(vararg values:String,highlight:Int=-1){
            val line=row()
            values.forEachIndexed{i,v->
                val fill=if(i==highlight)palette.selection else blend(palette.surface,palette.background,.44f)
                val chip=text(v,13,if(i==highlight)palette.text else palette.accent,fill,true).apply{
                    gravity=Gravity.CENTER;minimumHeight=dp(42);setPadding(dp(6),dp(7),dp(6),dp(7));background=shape(fill,9)
                    // This is an illustration, not an actual navigation control.
                    isClickable=false;isFocusable=false
                }
                line.addView(chip,LinearLayout.LayoutParams(0,wrap,1f).apply{if(i>0)leftMargin=dp(6)})
            }
            box.addView(line,LinearLayout.LayoutParams(match,wrap))
        }
        when(page.visual){
            "welcome"->{
                val hero=ImageView(activity).apply{setImageResource(R.drawable.torus_icon);contentDescription="Torus logo"}
                box.addView(hero,LinearLayout.LayoutParams(dp(86),dp(86)).apply{gravity=Gravity.CENTER_HORIZONTAL})
                box.addView(text("Privacy by design",17,palette.accent,palette.surface,true).apply{gravity=Gravity.CENTER})
                box.addSpace(6);chips("Offline","Private","Your files")
            }
            "storage"->{caption("HOME · LOCATIONS");box.addSpace(8);chips("Private workspace","Internal storage",highlight=0);box.addSpace(8);chips("Choose a folder")}
            "navigation"->{caption("TABS · SWITCH LOCATIONS");box.addSpace(6);chips("● Downloads","Documents","+ ",highlight=0);box.addSpace(14);caption("PATH · CURRENT LOCATION");box.addSpace(6);chips("↑","Storage","Downloads",highlight=2)}
            "controls"->{caption("FILES · TOOLBAR");box.addSpace(6);chips("Search","⋮");box.addSpace(8);chips("New","Sort","Grid","Split")}
            "transfer"->{caption("COPY OR CUT → DESTINATION");box.addSpace(8);chips("Selected files","→","Paste",highlight=0);box.addSpace(8);chips("Downloads","Documents")}
            "tools"->{caption("TOOLS · LOCAL UTILITIES");box.addSpace(8);chips("Storage","Duplicates");box.addSpace(8);chips("Archives","Compare")}
            "vault"->{
                caption("PRIVATE VAULT");box.addSpace(8);box.addView(text("◆  AES-256-GCM",23,palette.accent,palette.surface,true).apply{gravity=Gravity.CENTER});box.addSpace(8);chips("Create vault","ⓘ Information")
            }
            "customise"->{caption("SETTINGS · APPEARANCE");box.addSpace(8);chips("Theme","Text","Motion");box.addSpace(9);val swatches=row();listOf(0xFF63B0FF.toInt(),0xFF1EBC9D.toInt(),0xFFAD91FF.toInt(),0xFFF5B85F.toInt(),palette.accent).forEach{c->swatches.addView(View(activity).apply{background=shape(c,8)},LinearLayout.LayoutParams(0,dp(22),1f).apply{setMargins(dp(2),0,dp(2),0)})};box.addView(swatches)}
            else->{caption("NAVIGATION");box.addSpace(8);chips("Home","Files","Vault");box.addSpace(8);chips("Tools","Settings")}
        }
        box.addSpace(8);box.addView(text("Illustration · example controls",11,palette.secondary,palette.surface).apply{gravity=Gravity.CENTER})
        parent.addView(box,LinearLayout.LayoutParams(match,wrap))
    }
    fun tour(start:Int,firstRun:Boolean,allowStorageChoice:Boolean,secure:Boolean,onStep:(Int)->Unit,onFinish:(Boolean)->Unit):Dialog{
        val (d,root)=dialog(secure)
        var index=start.coerceIn(0,HelpContent.pages.lastIndex)
        fun finish(choose:Boolean){d.dismiss();onFinish(choose)}
        fun display(){
            root.removeAllViews()
            val page=HelpContent.page(index)
            onStep(index)
            topBar(root,"TORUS · QUICK START",if(firstRun)"Skip" else "Close"){finish(false)}
            val progress=ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal).apply{max=HelpContent.pages.size;progress=index+1;progressTintList=ColorStateList.valueOf(palette.accent);contentDescription="Step ${index+1} of ${HelpContent.pages.size}"}
            root.addView(progress,LinearLayout.LayoutParams(match,dp(5)).apply{leftMargin=dp(20);rightMargin=dp(20)})
            val scroll=ScrollView(activity).apply{isFillViewport=false;clipToPadding=false}
            val body=column().apply{setPadding(dp(20),dp(17),dp(20),dp(18))}
            label(body,page.eyebrow);body.addSpace(5);heading(body,page.title,30);body.addSpace(7)
            body.addView(text(page.intro,16,palette.secondary));body.addSpace(18);preview(body,page);body.addSpace(17)
            label(body,"HOW IT WORKS");body.addSpace(8)
            page.tips.forEachIndexed{n,tip->card(body,tip,n)}
            body.addSpace(5);body.addView(text(page.takeaway,14,palette.accent,bold=true).apply{setPadding(dp(8),dp(8),dp(8),dp(8))})
            scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(match,0,1f))
            val footer=column().apply{setBackgroundColor(palette.background);setPadding(dp(20),dp(10),dp(20),dp(12))}
            val step=text("STEP ${index+1} / ${HelpContent.pages.size}",11,palette.secondary,bold=true).apply{gravity=Gravity.CENTER;letterSpacing=.12f}
            footer.addView(step)
            footer.addSpace(7)
            val controls=row()
            val back=button(if(index==0)"Close" else "Back"){if(index>0){index--;display()}else finish(false)}
            controls.addView(back,LinearLayout.LayoutParams(0,wrap,1f).apply{rightMargin=dp(8)})
            val last=index==HelpContent.pages.lastIndex
            val choose=last&&firstRun&&allowStorageChoice
            controls.addView(button(if(last){if(choose)"Choose storage" else "Get started"}else "Next",true){if(last)finish(choose)else{index++;display()}},LinearLayout.LayoutParams(0,wrap,2f))
            footer.addView(controls)
            if(choose){footer.addSpace(6);footer.addView(button("Keep private workspace"){finish(false)},LinearLayout.LayoutParams(match,wrap))}
            root.addView(footer,LinearLayout.LayoutParams(match,wrap))
            if(palette.motion&&ValueAnimator.areAnimatorsEnabled()){body.alpha=.78f;body.translationY=dp(8).toFloat();body.animate().alpha(1f).translationY(0f).setDuration(palette.duration.coerceIn(100,300)).start()}
            scroll.post{scroll.scrollTo(0,0)}
        }
        d.setOnCancelListener{onFinish(false)}
        display();present(d,root)
        return d
    }
    fun security(secure:Boolean=true):Dialog{
        val (d,root)=dialog(secure)
        topBar(root,"TORUS · VAULT SECURITY","Close"){d.dismiss()}
        val scroll=ScrollView(activity)
        val body=column().apply{setPadding(dp(20),dp(14),dp(20),dp(20))}
        label(body,"ENCRYPTION EXPLAINED");body.addSpace(5);heading(body,"Protection you can trust",28);body.addSpace(12)
        val hero=column().apply{background=shape(palette.surface,20,blend(palette.surface,palette.accent,.25f));setPadding(dp(18),dp(19),dp(18),dp(19))}
        hero.addView(text("◆",32,palette.accent,palette.surface,true).apply{gravity=Gravity.CENTER})
        hero.addView(text(VaultSecurityInfo.title,30,palette.accent,palette.surface,true).apply{gravity=Gravity.CENTER;isAccessibilityHeading=true})
        hero.addSpace(5);hero.addView(text(VaultSecurityInfo.summary,14,palette.secondary,palette.surface).apply{gravity=Gravity.CENTER})
        body.addView(hero,LinearLayout.LayoutParams(match,wrap));body.addSpace(16)
        VaultSecurityInfo.sections.forEach{card(body,it)}
        body.addSpace(4);body.addView(text("Technical standards: NIST FIPS 197 · SP 800-38D · RFC 9106 (Argon2). These identify the algorithms and guidance, not a certification of Torus.",12,palette.secondary))
        scroll.addView(body);root.addView(scroll,LinearLayout.LayoutParams(match,0,1f))
        val footer=column().apply{setPadding(dp(20),dp(10),dp(20),dp(12))}
        footer.addView(button("Got it",true){d.dismiss()},LinearLayout.LayoutParams(match,wrap))
        root.addView(footer)
        present(d,root)
        return d
    }
}
