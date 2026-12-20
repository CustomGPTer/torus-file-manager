// SPDX-License-Identifier: GPL-3.0-only
// Torus File Manager – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.torusfilemanager

/** Process-local gate for UI delivery. Every background transition invalidates prior authentication tickets. */
class SessionAuthorization {
    private var generation=0L
    private var foreground=false
    private var authorised=false
    @Synchronized fun enter(){foreground=true}
    @Synchronized fun leave(){foreground=false;authorised=false;generation++}
    @Synchronized fun invalidate(){authorised=false;generation++}
    @Synchronized fun ticket()=generation
    @Synchronized fun accept(ticket:Long):Boolean{if(!foreground||ticket!=generation)return false;authorised=true;return true}
    @Synchronized fun allows(lockEnabled:Boolean):Boolean=foreground&&(!lockEnabled||authorised)
    @Synchronized fun current(ticket:Long):Boolean=foreground&&ticket==generation
}
