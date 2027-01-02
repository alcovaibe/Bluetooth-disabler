package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.removal.OwnerPolicy

internal enum class RestrictionRoute { ADMIN, GLOBAL, CAMERA }

/** Restore the recorded scope, never silently widen a local restriction. */
internal fun restrictionRoute(api: Int, scope: OwnedScope, policy: OwnerPolicy): RestrictionRoute? {
    if (api < 26 || policy !in setOf(OwnerPolicy.BLUETOOTH, OwnerPolicy.LOCATION, OwnerPolicy.MICROPHONE,
            OwnerPolicy.CAMERA, OwnerPolicy.WIFI) || policy == OwnerPolicy.WIFI && api < 33) return null
    if (scope == OwnedScope.NONE || scope == OwnedScope.BOTH) return null
    if (policy == OwnerPolicy.CAMERA) {
        return if (scope == OwnedScope.CAMERA_ADMIN || api < 34 && scope == OwnedScope.LEGACY_ADMIN ||
            api >= 34 && scope == OwnedScope.GLOBAL) RestrictionRoute.CAMERA else null
    }
    return when {
        api < 34 && scope == OwnedScope.LEGACY_ADMIN -> RestrictionRoute.ADMIN
        api >= 34 && scope == OwnedScope.LOCAL && policy == OwnerPolicy.LOCATION -> RestrictionRoute.ADMIN
        api >= 34 && scope == OwnedScope.GLOBAL -> RestrictionRoute.GLOBAL
        else -> null
    }
}
