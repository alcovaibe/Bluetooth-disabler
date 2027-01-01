package com.pulse.bluetoothdisable.cover

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CoverRecoveryKeyInstrumentedTest {
    @Test fun perOperationKeyCannotEncryptWithoutSystemAuthentication() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val modern = Build.VERSION.SDK_INT >= 30
        val mode = if (modern) CoverRecoveryKey.Mode.MODERN
            else CoverRecoveryKey.Mode.LEGACY_BIOMETRIC
        val biometric = BiometricManager.from(context).canAuthenticate(
            CoverDeviceAuthenticator.allowedAuthenticators(Build.VERSION.SDK_INT),
        ) == BiometricManager.BIOMETRIC_SUCCESS
        val credential = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        // Require key generation on supported devices; otherwise the provider may
        // reject generation due to missing enrollment, which also fails closed.
        val result = runCatching { CoverRecoveryKey.create(mode) }
        val key = result.getOrNull()
        if (key == null) {
            assertFalse("Key generation failed despite available authentication: ${result.exceptionOrNull()}",
                biometric || (modern && credential))
            return
        }
        try {
            assertFalse(
                "An auth-per-use key must not complete encryption without a system prompt",
                runCatching { key.newCipher().doFinal(ByteArray(32)) }.isSuccess,
            )
        } finally {
            key.delete()
        }
    }
}
