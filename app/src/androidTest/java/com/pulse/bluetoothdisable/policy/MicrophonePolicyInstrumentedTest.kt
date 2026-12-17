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
    @Test fun timedExceptionAndModeChangeRestoreRestriction() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixture = DeviceOwnerFixture(context)
        fixture.requireUnmanaged()
        try {
            fixture.provision()
            CallMicrophonePolicy.setBlocked(context, true)
            assertTrue(CallMicrophonePolicy.setMode(context, MicrophoneMode.STRICT))
            assertFalse(CallMicrophonePolicy.allowTemporarily(context, 60))
            assertTrue(CallMicrophonePolicy.isBlocked(context))
            assertTrue(CallMicrophonePolicy.setMode(context, MicrophoneMode.TIMED))
            assertFalse(CallMicrophonePolicy.allowTemporarily(context, 31))
            assertTrue(CallMicrophonePolicy.setTimedSeconds(context, 30))
            assertTrue(CallMicrophonePolicy.allowTemporarily(context, 30))
            assertFalse(CallMicrophonePolicy.isBlocked(context))
            CallMicrophonePolicy.receive(context, android.content.Intent(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED))
            assertFalse(CallMicrophonePolicy.isBlocked(context))
            assertTrue(CallMicrophonePolicy.setMode(context, MicrophoneMode.MANUAL))
            assertTrue(CallMicrophonePolicy.isBlocked(context))
            assertTrue(CallMicrophonePolicy.setMode(context, MicrophoneMode.TIMED))
            assertTrue(CallMicrophonePolicy.allowTemporarily(context, 60))
            CallMicrophonePolicy.recoverOnStartup(context)
            assertTrue(CallMicrophonePolicy.isBlocked(context))
        } finally {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            if (dpm.isDeviceOwnerApp(context.packageName)) {
                try {
                    CallMicrophonePolicy.setMode(context, MicrophoneMode.CALLS)
                    CallMicrophonePolicy.setTimedSeconds(context, 60)
                    CallMicrophonePolicy.setBlocked(context, false)
                } finally { fixture.clear() }
            } else fixture.clear()
        }
    }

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
