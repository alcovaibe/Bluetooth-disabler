package com.pulse.bluetoothdisable.policy

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.UserManager
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.testing.DeviceOwnerFixture
import org.junit.Assert.*
import org.junit.Test

class MicrophonePolicyInstrumentedTest {
    @Test fun ownRestrictionRoundTripAndCallExceptionRequiresAnActiveCall() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = DeviceOwnerFixture(context)
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(context, AppDeviceAdminReceiver::class.java)
        fixture.requireUnmanaged()
        try {
            fixture.provision()
            CallMicrophonePolicy.setBlocked(context, true)
            assertTrue(dpm.getUserRestrictions(admin).getBoolean(UserManager.DISALLOW_UNMUTE_MICROPHONE))
            assertTrue(CallMicrophonePolicy.isBlocked(context))
            assertFalse(CallMicrophonePolicy.inCall(context))
            assertFalse(CallMicrophonePolicy.allowForCall(context))
            assertTrue(CallMicrophonePolicy.isBlocked(context))
            CallMicrophonePolicy.setBlocked(context, false)
            assertFalse(CallMicrophonePolicy.isBlocked(context))
        } finally {
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                try { CallMicrophonePolicy.setBlocked(context, false) } finally { fixture.clear() }
            } else fixture.clear()
        }
    }
}
