package com.pulse.bluetoothdisable.removal.auth

import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerRemovalProofTest {
    private val challenge = ByteArray(32) { it.toByte() }
    private val pair = newPair()
    private val signer = newSigner(pair)

    private fun newPair() = KeyPairGenerator.getInstance("EC").run {
        initialize(ECGenParameterSpec("secp256r1"))
        generateKeyPair()
    }

    private fun newSigner(keys: KeyPair) = Signature.getInstance(OwnerRemovalProof.ALGORITHM).apply {
        initSign(keys.private)
    }

    private fun sign(operation: Signature, bytes: ByteArray): ByteArray {
        operation.update(bytes)
        return operation.sign()
    }

    private fun proof() = OwnerRemovalProof(challenge, pair.public, signer)

    @Test
    fun promptNeverOffersWeakBiometricsOrUnsupportedCombinations() {
        for (api in 26..37) {
            val expected = if (api < 30) BIOMETRIC_STRONG else BIOMETRIC_STRONG or DEVICE_CREDENTIAL
            assertEquals(expected, OwnerRemovalAuthenticator.allowedAuthenticators(api))
        }
    }

    @Test
    fun bindsPurposeAndOriginalChallengeOnceAndClearsBuffers() {
        val attempt = proof()
        val expected = "BluetoothDisable/DeviceOwnerRemoval/v1\u0000".toByteArray() + challenge
        challenge.fill(0)
        lateinit var message: ByteArray
        lateinit var output: ByteArray
        assertTrue(attempt.consume(signer) { operation, bytes ->
            assertArrayEquals(expected, bytes)
            message = bytes
            output = sign(operation, bytes)
            output
        })
        assertArrayEquals(ByteArray(expected.size), message)
        assertArrayEquals(ByteArray(output.size), output)
        assertFalse(attempt.consume(signer, ::sign))
    }

    @Test
    fun rejectsMissingOrSubstitutedCryptoObjectEvenForSameKey() {
        for (wrong in listOf(null, newSigner(pair), newSigner(newPair()))) {
            val attempt = proof()
            assertFalse(attempt.consume(wrong) { _, _ -> throw AssertionError("must not sign") })
            assertFalse(attempt.consume(signer, ::sign))
        }
    }

    @Test
    fun aValidSignatureForAnotherChallengeOrPurposeIsRejected() {
        for (index in listOf(0, -1)) {
            val attempt = proof()
            assertFalse(attempt.consume(signer) { operation, bytes ->
                bytes[if (index < 0) bytes.lastIndex else index] = 42
                sign(operation, bytes)
            })
            assertFalse(attempt.consume(signer, ::sign))
        }
    }

    @Test
    fun aSuccessfulCallbackWithoutTheOriginalSignerCannotAuthorize() {
        val missing = proof()
        assertFalse(missing.consume(null, ::sign))
        assertFalse(missing.consume(signer, ::sign))
        val nextSigner = newSigner(pair)
        val next = OwnerRemovalProof(challenge, pair.public, nextSigner)
        assertFalse(next.consume(signer, ::sign))
        assertFalse(next.consume(nextSigner, ::sign))
    }

    @Test
    fun cancellationOrProviderFailureDiscardsTheChallenge() {
        val cancelled = proof()
        cancelled.clear()
        assertFalse(cancelled.consume(signer, ::sign))
        val failed = proof()
        assertFalse(failed.consume(signer) { _, _ -> throw java.security.SignatureException() })
        assertFalse(failed.consume(signer, ::sign))
        assertFalse(proof().consume(signer) { _, _ -> ByteArray(64) })
    }

    @Test
    fun rejectsMalformedChallenges() {
        for (size in listOf(0, 31, 33)) {
            assertThrows(IllegalArgumentException::class.java) {
                OwnerRemovalProof(ByteArray(size), pair.public, signer)
            }
        }
    }
}
