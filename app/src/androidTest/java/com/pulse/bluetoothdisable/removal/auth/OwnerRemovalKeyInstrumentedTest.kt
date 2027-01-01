package com.pulse.bluetoothdisable.removal.auth

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OwnerRemovalKeyInstrumentedTest {
    @Test
    fun aPerOperationKeyCannotSignWithoutTheSystemPrompt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sdk = Build.VERSION.SDK_INT
        val available = BiometricManager.from(context).canAuthenticate(
            OwnerRemovalAuthenticator.allowedAuthenticators(sdk),
        ) == BiometricManager.BIOMETRIC_SUCCESS
        val credential = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        // An emulator with no enrolled secure method may reject key generation itself.
        val key = try {
            OwnerRemovalSigningKey.create(legacyCredential = false)
        } catch (_: Exception) {
            assertFalse("Expected an auth-per-use signing key", available || (sdk >= 30 && credential))
            return
        }
        try {
            val signed = runCatching {
                val signer = key.newSigner()
                signer.update(ByteArray(OwnerRemovalProof.CHALLENGE_BYTES))
                signer.sign()
            }
            assertFalse("Signing succeeded without system verification", signed.isSuccess)
        } finally {
            key.delete()
        }
    }
}
