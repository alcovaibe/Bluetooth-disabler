package com.pulse.bluetoothdisable.removal

import android.app.admin.DevicePolicyManager
import org.junit.Assert.assertEquals
import org.junit.Test

class OwnerDiagnosticsTest {
    @Test fun matchingOwnerAndEffectiveReadIdentifyRestrictions() {
        assertEquals(PolicyState.ACTIVE, restrictionState(owned = true, effective = true, supported = true))
        assertEquals(PolicyState.INACTIVE, restrictionState(owned = false, effective = false, supported = true))
    }

    @Test fun aggregateBlockIsNeverClaimedAndUnconfirmedOwnerBlockIsNeverCleared() {
        for (supported in listOf(false, true)) {
            assertEquals(PolicyState.UNKNOWN, restrictionState(owned = false, effective = true, supported = supported))
            assertEquals(PolicyState.UNKNOWN, restrictionState(owned = true, effective = false, supported = supported))
        }
    }

    @Test fun unsupportedHardwareDoesNotHideAnExistingPolicy() {
        assertEquals(PolicyState.UNSUPPORTED, restrictionState(owned = false, effective = false, supported = false))
        assertEquals(PolicyState.ACTIVE, restrictionState(owned = true, effective = true, supported = false))
    }

    @Test fun pendingMicrophoneRestoreIsVisibleEvenWhenRestrictionIsCurrentlyAbsent() {
        assertEquals(PolicyState.TEMPORARY, restrictionState(false, false, true, pending = true))
        assertEquals(PolicyState.UNKNOWN, restrictionState(true, true, true, pending = true))
        assertEquals(PolicyState.UNKNOWN, restrictionState(false, true, true, pending = true))
    }

    @Test fun runtimeGrantDoesNotProveAdministrativeOwnership() {
        val default = DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
        assertEquals(PolicyState.INACTIVE, bluetoothGrantState(default, granted = true))
        assertEquals(PolicyState.INACTIVE, bluetoothGrantState(default, granted = false))
        val fixed = DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
        assertEquals(PolicyState.ACTIVE, bluetoothGrantState(fixed, granted = true))
        assertEquals(PolicyState.UNKNOWN, bluetoothGrantState(fixed, granted = false))
        assertEquals(PolicyState.UNKNOWN, bluetoothGrantState(fixed, granted = null))
        assertEquals(PolicyState.UNKNOWN,
            bluetoothGrantState(DevicePolicyManager.PERMISSION_GRANT_STATE_DENIED, granted = false))
        assertEquals(PolicyState.UNKNOWN, bluetoothGrantState(-1, granted = true))
    }
}
