// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

import java.util.concurrent.atomic.AtomicBoolean

/** Serialize lifecycle-sensitive jobs across activity instances within this application process. */
object OperationCoordinator {
    private val running=AtomicBoolean(false)
    fun busy()=running.get()
    fun tryBegin()=running.compareAndSet(false,true)
    fun end(){running.set(false)}
}
