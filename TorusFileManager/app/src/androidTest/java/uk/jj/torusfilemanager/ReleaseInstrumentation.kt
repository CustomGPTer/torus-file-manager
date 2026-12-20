// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

/** Device smoke suite. Run only on a disposable test install, never a personal vault. */
class ReleaseInstrumentation:Instrumentation(){
    override fun onCreate(arguments:Bundle?){super.onCreate(arguments);start()}
    override fun onStart(){
        val report=Bundle();var activity:Activity?=null
        try{
            val app=targetContext
            val info=app.packageManager.getPackageInfo(app.packageName,PackageManager.GET_PERMISSIONS)
            check(app.packageName=="uk.jj.torusfilemanager");check(info.longVersionCode>=11)
            check(info.requestedPermissions.orEmpty().none{it=="android.permission.INTERNET"})
            check(app.packageManager.queryIntentActivities(Intent("uk.jj.torusapps.TORUS_APP").setPackage(app.packageName),0).isNotEmpty())
            android.database.sqlite.SQLiteDatabase.create(null).use{db->
                db.execSQL("CREATE TABLE entries(path TEXT PRIMARY KEY, name TEXT NOT NULL)")
                val prefix="/storage/Photos/📷/"
                db.execSQL("INSERT INTO entries VALUES(?,?)",arrayOf(prefix+"holiday.jpg","holiday.jpg"))
                db.rawQuery("SELECT path FROM entries WHERE substr(path,1,?)=? AND instr(name,?)>0 ORDER BY name,path",arrayOf(SearchScope.characters(prefix).toString(),prefix,"holiday")).use{check(it.moveToFirst());check(it.getString(0)==prefix+"holiday.jpg");check(!it.moveToNext())}
            }
            val probe=java.io.File(app.cacheDir,"integration-"+java.util.UUID.randomUUID());check(probe.mkdir())
            try{
                val source=java.io.File(probe,"test.txt").apply{writeText("Device smoke test")}
                val copy=java.io.File(probe,"copy.txt");FileOps.copy(source,copy);check(source.readText()==copy.readText())
                val archive=java.io.File(probe,"files.zip");ArchiveOps.create(listOf(source),archive)
                val out=java.io.File(probe,"extracted");ArchiveOps.extract(archive,out);check(java.io.File(out,source.name).readText()==source.readText())
                val share=ShareProvider.uri(source);check(app.contentResolver.openInputStream(share)?.use{it.readBytes().contentEquals(source.readBytes())}==true)
                val vault=Vault(java.io.File(probe,"vault"));vault.unlock("device-smoke-password".toCharArray());vault.add(source)
                val backup=vault.backup(java.io.File(probe,"vault.zip"));vault.lock()
                val restored=Vault(java.io.File(probe,"restore"));restored.restoreBackup(backup,"device-smoke-password".toCharArray())
                restored.unlock("device-smoke-password".toCharArray());check(restored.verifyIntegrity()==Pair(1,0));restored.lock()
                val imageFile=java.io.File(probe,"image.png")
                val bitmap=android.graphics.Bitmap.createBitmap(64,48,android.graphics.Bitmap.Config.ARGB_8888);bitmap.eraseColor(android.graphics.Color.CYAN)
                imageFile.outputStream().use{check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it))};bitmap.recycle()
                val decoded=android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(imageFile));check(decoded.width==64&&decoded.height==48);decoded.recycle()
                for(asset in listOf("thumbnail-fixture.mp4","thumbnail-portrait.mp4")){val video=java.io.File(probe,asset);context.assets.open(asset).use{input->video.outputStream().use{output->input.copyTo(output)}};val result=MediaThumbnailDecoder.inspect(video,ThumbnailPolicy.Kind.VIDEO,160,resolver=app.contentResolver);val frame=result.value?:error("Video thumbnail unavailable for $asset: ${result.details}");check(result.method!=null);try{check(frame.width in 1..160&&frame.height in 1..160);val colours=mutableSetOf<Int>();for(y in 0 until frame.height step (frame.height/6).coerceAtLeast(1))for(x in 0 until frame.width step (frame.width/6).coerceAtLeast(1))colours.add(frame.getPixel(x,y));check(colours.size>1){"Video thumbnail did not contain a useful frame"}}finally{frame.recycle()}}
                val pdfFile=java.io.File(probe,"preview.pdf")
                val doc=android.graphics.pdf.PdfDocument();try{val page=doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(100,140,1).create());page.canvas.drawColor(android.graphics.Color.WHITE);doc.finishPage(page);pdfFile.outputStream().use{doc.writeTo(it)}}finally{doc.close()}
                val descriptor=android.os.ParcelFileDescriptor.open(pdfFile,android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                android.graphics.pdf.PdfRenderer(descriptor).use{pdf->check(pdf.pageCount==1);pdf.openPage(0).use{page->check(page.width==100&&page.height==140)}}
                val wav=java.io.File(probe,"tone.wav");val samples=8000;val raw=java.nio.ByteBuffer.allocate(44+samples*2).order(java.nio.ByteOrder.LITTLE_ENDIAN);raw.put("RIFF".toByteArray()).putInt(36+samples*2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16).put("data".toByteArray()).putInt(samples*2);repeat(samples){raw.putShort(0)};wav.writeBytes(raw.array());val player=android.media.MediaPlayer();try{player.setDataSource(wav.path);player.prepare();check(player.duration in 900..1100)}finally{player.release()}
                val duplicates=DuplicateScan.scan(probe,app.cacheDir,true){};check(duplicates.groups.any{group->source in group&&copy in group})
                val ledgerContext=object:android.content.ContextWrapper(app){override fun getFilesDir():java.io.File=java.io.File(probe,"ledger-test").apply{mkdirs()}};val journal=TransferLedger(ledgerContext);val moved=java.io.File(probe,"ledger-moved.txt");val id=journal.start("Move");journal.item(id,copy,moved,"planned");check(journal.record(id).items.single().plannedFingerprint!=null);FileOps.move(copy,moved);journal.item(id,copy,moved,"committed");journal.finish(id,"complete");check(TransferLedger(ledgerContext).record(id).items.single().committedFingerprint!=null);val interrupted=journal.start("Copy");journal.item(interrupted,source,java.io.File(probe,"planned.txt"),"planned");val journalFile=java.io.File(ledgerContext.filesDir,"transfer-ledger/$interrupted.events");journalFile.appendText("{unfinished");val reopened=TransferLedger(ledgerContext);val retained=reopened.record(interrupted);check(retained.state=="retained-review"&&retained.items.size==1);check(reopened.unreadableRecords().contains(journalFile.name));check(journalFile.readText().endsWith("{unfinished"));val reviewId=journal.start("Copy");val plannedDest=java.io.File(probe,"planned-review.txt");journal.item(reviewId,source,plannedDest,"planned");journal.item(reviewId,source,plannedDest,"both-retained-review");journal.addWarnings(reviewId,source,plannedDest,listOf("Timestamp difference: document"));journal.finish(reviewId,"needs-review");journal.reconcileInterrupted(true);val review=journal.record(reviewId).items.single();check(review.state=="planned"&&review.warnings.isNotEmpty());check(journal.summaries().any{it.id==reviewId&&it.count==1});val session=SessionAuthorization();session.enter();val ticket=session.ticket();check(session.accept(ticket));session.leave();session.enter();check(!session.current(ticket))
            }finally{FileOps.delete(probe)}
            activity=startActivitySync(Intent(app,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            waitForIdleSync();Thread.sleep(2300);waitForIdleSync()
            fun checkLayout(){
                val root=activity!!.window.decorView;var found=false
                runOnMainSync{fun walk(v:View){if(v is TextView&&v.text.toString().contains("Torus",true))found=true;if(v is ViewGroup)for(i in 0 until v.childCount)walk(v.getChildAt(i))};walk(root)}
                check(found){"Torus opening/home layout was not visible"}
            }
            checkLayout()
            runOnMainSync{
                val colours=ThemeValues.paletteDefaults
                val helper=HelpScreens(activity!!,HelpScreens.Palette(colours[0],colours[1],colours[2],colours[3],colours[4],colours[5],1f,"sans-serif",false,180))
                fun findText(root:View,value:String):TextView?{if(root is TextView&&root.text.toString()==value)return root;if(root is ViewGroup)for(i in 0 until root.childCount){val result=findText(root.getChildAt(i),value);if(result!=null)return result};return null}
                var visited=0;var finished=false
                val tutorial=helper.tour(0,false,false,false,{visited=it},{finished=true})
                try{val root=tutorial.window!!.decorView;check(findText(root,"Meet Torus")!=null);check(findText(root,"Next")!!.performClick());check(visited==1);check(findText(root,"Choose where to browse")!=null);check(findText(root,"Back")!!.performClick());check(visited==0);check(findText(root,"Close")!!.performClick());check(finished)}finally{tutorial.dismiss()}
                val infoScreen=helper.security();try{val root=infoScreen.window!!.decorView;check(findText(root,"AES-256-GCM")!=null);check(findText(root,"Password protection")!=null);check(findText(root,"Got it")!!.performClick())}finally{infoScreen.dismiss()}
            }
            val previewFixture=java.io.File(app.cacheDir,"thumbnail-binding-"+java.util.UUID.randomUUID()+".mp4");context.assets.open("thumbnail-fixture.mp4").use{input->previewFixture.outputStream().use{output->input.copyTo(output)}}
            val loader=MediaThumbnailLoader(activity!!);var target:android.widget.ImageView?=null;var fallback:View?=null;var badge:View?=null
            try{
                runOnMainSync{target=android.widget.ImageView(activity!!);fallback=View(activity!!);badge=View(activity!!);val identity=ThumbnailPolicy.signature(previewFixture)!!;val key=ThumbnailPolicy.key(previewFixture,identity,160,ThumbnailPolicy.Kind.VIDEO);loader.bind(target!!,fallback!!,badge!!,key,{true}){signal->MediaThumbnailDecoder.local(previewFixture,ThumbnailPolicy.Kind.VIDEO,160,signal,app.contentResolver)}}
                var shown=false;for(attempt in 0 until 40){waitForIdleSync();runOnMainSync{shown=target!!.visibility==View.VISIBLE&&target!!.drawable!=null&&fallback!!.visibility==View.INVISIBLE&&badge!!.visibility==View.VISIBLE};if(shown)break;Thread.sleep(150)};check(shown){"Asynchronous video row binding did not display a thumbnail"}
                runOnMainSync{loader.reset(target!!,fallback!!,badge!!);check(target!!.visibility==View.INVISIBLE&&fallback!!.visibility==View.VISIBLE&&badge!!.visibility==View.GONE)}
            }finally{runOnMainSync{loader.shutdown()};previewFixture.delete()}
            runOnMainSync{activity!!.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE};waitForIdleSync();checkLayout()
            runOnMainSync{activity!!.requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT};waitForIdleSync();checkLayout()
            report.putString("stream","PASS: identity, permissions, Torus filter, private copy/archive/share, vault backup, PNG/PDF/WAV, duplicate scan, durable ledger, intact-prefix journal review, session generation, walkthrough navigation, encryption information, local landscape and portrait H.264 thumbnails, asynchronous video row binding, and layout checks\\n")
            finish(Activity.RESULT_OK,report)
        }catch(e:Throwable){report.putString("stream","FAIL: ${e.message}\\n");finish(Activity.RESULT_CANCELED,report)}
        finally{activity?.let{a->runOnMainSync{a.finish()}}}
    }
}

