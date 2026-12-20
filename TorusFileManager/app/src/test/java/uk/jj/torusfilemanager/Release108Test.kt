// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.FileTime
import org.junit.Assert.*
import org.junit.Test

class Release108Test {
    @Test fun samsungScreenRecordingMp4IsClassifiedAsVideo(){
        val name="Screen_Recording_20260626_142409_Chrome.mp4"
        assertEquals(ThumbnailPolicy.Kind.VIDEO,ThumbnailPolicy.classify(name))
        assertEquals(ThumbnailPolicy.Kind.VIDEO,ThumbnailPolicy.classify(name.uppercase()))
    }
    @Test fun commonVideoContainersAndMimeTypesAreEligible(){
        listOf("mp4","m4v","mov","mkv","webm","avi","3gp","mpeg","ts","mts").forEach{
            assertEquals(ThumbnailPolicy.Kind.VIDEO,ThumbnailPolicy.classify("recording.$it"))
        }
        assertEquals(ThumbnailPolicy.Kind.VIDEO,ThumbnailPolicy.classify("untitled","video/mp4"))
    }
    @Test fun imageEligibilityAndNonMediaFallbackArePreserved(){
        listOf("jpg","JPEG","png","webp","heic","gif","avif").forEach{
            assertEquals(ThumbnailPolicy.Kind.IMAGE,ThumbnailPolicy.classify("image.$it"))
        }
        listOf("pdf","txt","zip","apk","mp3","wav").forEach{assertNull(ThumbnailPolicy.classify("document.$it"))}
    }
    @Test fun thumbnailSizeIsBoundedForSmallAndLargeScreens(){
        assertEquals(96,ThumbnailPolicy.edge(32));assertEquals(200,ThumbnailPolicy.edge(200));assertEquals(320,ThumbnailPolicy.edge(4000))
    }
    @Test fun excludingFolderDoesNotExcludeSimilarlyNamedSibling(){
        val dir=Files.createTempDirectory("torus-thumbs-policy").toFile()
        try{val excluded=File(dir,"private").path;val roots=setOf(excluded)
            assertTrue(ThumbnailPolicy.excluded(File(dir,"private/video.mp4").path,roots))
            assertTrue(ThumbnailPolicy.excluded(File(dir,"private").path,roots))
            assertFalse(ThumbnailPolicy.excluded(File(dir,"private-photos/video.mp4").path,roots))
        }finally{dir.deleteRecursively()}
    }
    @Test fun excludedPathNormalizationIncludesDotSegments(){
        val dir=Files.createTempDirectory("torus-thumbs-path").toFile()
        try{val roots=setOf(File(dir,"hidden").path)
            assertTrue(ThumbnailPolicy.excluded(File(dir,"regular/../hidden/frame.mp4").path,roots))
        }finally{dir.deleteRecursively()}
    }
    @Test fun changedFileMetadataAndTargetSizeInvalidateCacheKey(){
        val dir=Files.createTempDirectory("torus-thumbs-key").toFile()
        try{val media=File(dir,"video.mp4").apply{writeText("one")}
            Files.setLastModifiedTime(media.toPath(),FileTime.fromMillis(1600000000000L))
            val initial=FileOps.identity(media)
            val before=ThumbnailPolicy.key(media,initial,128,ThumbnailPolicy.Kind.VIDEO)
            assertNotEquals(before,ThumbnailPolicy.key(media,initial,256,ThumbnailPolicy.Kind.VIDEO))
            media.writeText("longer content")
            Files.setLastModifiedTime(media.toPath(),FileTime.fromMillis(1600000000000L))
            assertNotEquals(before,ThumbnailPolicy.key(media,FileOps.identity(media),128,ThumbnailPolicy.Kind.VIDEO))
        }finally{dir.deleteRecursively()}
    }
    @Test fun providerPreviewsAreLocalOnlyAndRefreshInvalidatesKey(){
        assertTrue(ThumbnailPolicy.isLocalProvider("com.android.externalstorage.documents"))
        assertTrue(ThumbnailPolicy.isLocalProvider("com.android.providers.media.documents"))
        assertFalse(ThumbnailPolicy.isLocalProvider("com.example.cloud.documents"))
        assertFalse(ThumbnailPolicy.isLocalProvider(null))
        val a=ThumbnailPolicy.providerKey("content://local/document/1",1,100L,128,ThumbnailPolicy.Kind.VIDEO)
        val b=ThumbnailPolicy.providerKey("content://local/document/1",2,100L,128,ThumbnailPolicy.Kind.VIDEO)
        assertNotEquals(a,b)
    }
    @Test fun fullArchiveVerificationHandlesOrdinaryTarAndSevenZip(){
        val dir=Files.createTempDirectory("torus-archive-check108").toFile()
        try{val f=File(dir,"note.txt").apply{writeText("ordinary")}
            for(ext in listOf("tar","7z")){
                val a=File(dir,"note.$ext");ArchiveOps.create(listOf(f),a)
                val result=ArchiveOps.verify(a);assertEquals(1,result.entries);assertEquals(8L,result.bytes)
            }
        }finally{dir.deleteRecursively()}
    }
    @Test fun fullArchiveVerificationRejectsIncompleteOrdinaryGzip(){
        val dir=Files.createTempDirectory("torus-archive-check108").toFile()
        try{val archive=File(dir,"note.gz");java.util.zip.GZIPOutputStream(archive.outputStream()).use{it.write("ordinary note".toByteArray())}
            java.io.RandomAccessFile(archive,"rw").use{it.setLength(it.length()-5)}
            assertTrue(runCatching{ArchiveOps.verify(archive)}.isFailure)
            assertEquals(listOf("note.gz"),dir.list()!!.toList())
        }finally{dir.deleteRecursively()}
    }
}
