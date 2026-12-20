// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Test

class Release109Test {
    @Test fun anEmptyNativeFrameContinuesToTheNextDecoder(){
        val attempted=mutableListOf<String>()
        val result=PreviewAttempts.run(listOf(
            PreviewAttempts.Step<String>("Platform"){attempted.add("Platform");null},
            PreviewAttempts.Step("Descriptor"){attempted.add("Descriptor");"frame"}))
        assertEquals("frame",result.value);assertEquals("Descriptor",result.method)
        assertEquals(listOf("Platform","Descriptor"),attempted)
        assertEquals(listOf("Platform: no frame returned"),result.details)
    }
    @Test fun decoderExceptionDoesNotPreventAWorkingAlternative(){
        val result=PreviewAttempts.run(listOf(
            PreviewAttempts.Step<String>("File path"){throw IOException("local details")},
            PreviewAttempts.Step("Descriptor"){"frame"}))
        assertEquals("frame",result.value);assertEquals(listOf("File path: IOException"),result.details)
    }
    @Test fun cancellationStopsTheChainImmediately(){
        var fallback=false
        assertThrows(CancellationException::class.java){
            PreviewAttempts.run(listOf(PreviewAttempts.Step<String>("First"){throw CancellationException()},PreviewAttempts.Step("Second"){fallback=true;"frame"}))
        }
        assertFalse(fallback)
    }
    @Test fun allFailedMethodsReturnAnHonestDiagnostic(){
        val result=PreviewAttempts.run(listOf(PreviewAttempts.Step<String>("First"){null},PreviewAttempts.Step<String>("Second"){throw IllegalStateException()}))
        assertNull(result.value);assertNull(result.method);assertEquals(2,result.details.size)
    }
    @Test fun readableFileCanBePreviewedWhenDetailedFilesystemAttributesFail(){
        val directory=Files.createTempDirectory("torus109").toFile()
        try{val f=File(directory,"recording.mp4").apply{writeText("ordinary")}
            val signature=ThumbnailPolicy.signature(f){throw IOException("attributes unavailable")}!!
            assertEquals(f.length(),signature.size);assertEquals(f.lastModified(),signature.modified);assertNull(signature.key)
            assertTrue(ThumbnailPolicy.matches(signature,FileOps.identity(f)))
        }finally{directory.deleteRecursively()}
    }
    @Test fun thumbnailSignatureRejectsDirectoriesAndMissingFiles(){
        val directory=Files.createTempDirectory("torus109").toFile()
        try{assertNull(ThumbnailPolicy.signature(directory));assertNull(ThumbnailPolicy.signature(File(directory,"missing.mp4")))}finally{directory.deleteRecursively()}
    }
    @Test fun knownDifferentFilesAreNotAcceptedAsTheSamePreview(){
        val a=FileOps.Identity(100,50,false,"a")
        assertFalse(ThumbnailPolicy.matches(a,FileOps.Identity(100,50,false,"b")))
        assertFalse(ThumbnailPolicy.matches(a,FileOps.Identity(101,50,false,"a")))
        assertFalse(ThumbnailPolicy.matches(a,FileOps.Identity(100,51,false,"a")))
        assertTrue(ThumbnailPolicy.matches(a,FileOps.Identity(100,50,false,null)))
    }
    @Test fun unscaledDecoderFallbackHasAConservativePixelBudget(){
        assertTrue(ThumbnailPolicy.canUseFullFrame(1080,2340))
        assertTrue(ThumbnailPolicy.canUseFullFrame(1920,1080))
        assertFalse(ThumbnailPolicy.canUseFullFrame(3840,2160))
        assertFalse(ThumbnailPolicy.canUseFullFrame(Long.MAX_VALUE,Long.MAX_VALUE))
        assertFalse(ThumbnailPolicy.canUseFullFrame(0,100))
    }
}
