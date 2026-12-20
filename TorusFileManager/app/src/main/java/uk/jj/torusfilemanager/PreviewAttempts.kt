// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

/** Ordered preview fallback chain. An empty result is a failed attempt, not a successful decode. */
object PreviewAttempts {
    data class Step<T>(val name:String,val load:()->T?)
    data class Outcome<T>(val value:T?,val method:String?,val details:List<String>)
    fun <T> run(steps:List<Step<T>>,checkpoint:()->Unit={},isCancellation:(Exception)->Boolean={it is java.util.concurrent.CancellationException}):Outcome<T>{
        val details=mutableListOf<String>()
        for(step in steps){
            checkpoint()
            try{
                val value=step.load()
                if(value!=null)return Outcome(value,step.name,details.toList())
                details.add("${step.name}: no frame returned")
            }catch(e:Exception){
                if(isCancellation(e))throw e
                details.add("${step.name}: ${e.javaClass.simpleName}")
            }
        }
        checkpoint()
        return Outcome(null,null,details.toList())
    }
}
