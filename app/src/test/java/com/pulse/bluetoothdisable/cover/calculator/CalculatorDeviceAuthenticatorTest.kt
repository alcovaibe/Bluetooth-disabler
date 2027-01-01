package com.pulse.bluetoothdisable.cover.calculator

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import com.pulse.bluetoothdisable.cover.CoverDeviceAuthenticator
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculatorDeviceAuthenticatorTest {
    @Test
    fun oldAndroidUsesStrongBiometricsWithSeparateCredentialFlow() {
        for (sdk in 26..29) {
            assertEquals(
                BIOMETRIC_STRONG,
                CoverDeviceAuthenticator.allowedAuthenticators(sdk),
            )
        }
    }

    @Test
    fun modernAndroidVersionsAllowStrongBiometricsAndSystemCredentials() {
        for (sdk in 30..37) {
            assertEquals(
                BIOMETRIC_STRONG or DEVICE_CREDENTIAL,
                CoverDeviceAuthenticator.allowedAuthenticators(sdk),
            )
        }
    }
}
