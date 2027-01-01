package com.pulse.bluetoothdisable.cover

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Test

class CoverRecoveryChallengeTest {
    private fun cipher(): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        // JVM-only key: production uses an authentication-bound Android Keystore key.
        init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(32), "AES"))
    }

    @Test fun missingOrSubstitutedCryptoObjectConsumesAndRejectsChallenge() {
        val expected = cipher()
        for (returned in listOf(null, cipher())) {
            val challenge = CoverRecoveryChallenge(expected)
            assertNull(challenge.take(returned))
            assertNull(challenge.take(expected))
        }
    }

    @Test fun exactOperationCanFinishOnlyOnce() {
        val operation = cipher()
        val challenge = CoverRecoveryChallenge(operation)
        val input = requireNotNull(challenge.take(operation))
        assertEquals(32, input.size)
        assertTrue(CoverRecoveryChallenge.validOutput(input, operation.doFinal(input)))
        assertNull(challenge.take(operation))
    }

    @Test fun cancellationInvalidatesChallengeAndMalformedProofIsRejected() {
        val operation = cipher()
        val challenge = CoverRecoveryChallenge(operation)
        challenge.clear()
        assertNull(challenge.take(operation))
        assertFalse(CoverRecoveryChallenge.validOutput(ByteArray(32), ByteArray(32)))
        assertFalse(CoverRecoveryChallenge.validOutput(ByteArray(8), ByteArray(24)))
    }

    @Test fun separateCredentialOperationStillRequiresCipherAndSingleUse() {
        val rejected = CoverRecoveryChallenge(null)
        assertNull(rejected.take(null))
        assertNull(rejected.take(cipher()))

        val operation = cipher()
        val challenge = CoverRecoveryChallenge(null)
        val input = requireNotNull(challenge.take(operation))
        assertTrue(CoverRecoveryChallenge.validOutput(input, operation.doFinal(input)))
        assertNull(challenge.take(operation))
    }

    @Test fun legacyCredentialWindowIsShort() {
        assertEquals(5, CoverRecoveryKey.LEGACY_CREDENTIAL_SECONDS)
    }
}
