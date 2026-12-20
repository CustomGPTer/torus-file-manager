// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.io.File
import java.nio.file.Files

/** 1.0.15: what Move does to the original after its encrypted copy has been checked, and how the result is worded. */
object VaultImport {
    /** Deletes the original outright (not to the recycle bin). True when it is gone. */
    fun removeOriginal(file:File):Boolean=runCatching{Files.deleteIfExists(file.toPath())}.getOrDefault(false)||!file.exists()
    fun summary(count:Int,move:Boolean,kept:List<String>):String{
        fun files(n:Int)="$n file"+if(n==1)"" else "s"
        if(!move)return "Copied ${files(count)} into the vault. The originals are still where they were."
        val moved=count-kept.size
        return if(kept.isEmpty())"Moved ${files(count)} into the vault. The originals have been deleted."
        else "Encrypted ${files(count)}. ${files(moved)} moved; ${kept.size} original${if(kept.size==1)"" else "s"} could not be deleted and ${if(kept.size==1)"is" else "are"} still in place: ${kept.take(5).joinToString(", ")}${if(kept.size>5)" and ${kept.size-5} more" else ""}. Delete ${if(kept.size==1)"it" else "them"} in Files."
    }
}
