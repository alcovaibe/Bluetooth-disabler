package com.pulse.bluetoothdisable.removal.auth

import java.security.PublicKey
import java.security.Signature

/**
 * One attempt, including the exact Signature handed to BiometricPrompt.
 * For API 26–29 system credentials the signer can only be opened after RESULT_OK.
 */
internal class OwnerRemovalProof(
    challenge: ByteArray,
    private val publicKey: PublicKey,
    private val expectedSigner: Signature?,
) {
    private var payload: ByteArray? = null

    init {
        require(challenge.size == CHALLENGE_BYTES)
        payload = PURPOSE + challenge
    }

    /** Consume even on failure. Signing a substituted message must fail verification. */
    fun consume(signer: Signature?, sign: (Signature, ByteArray) -> ByteArray): Boolean {
        val message = payload ?: return false
        payload = null
        return try {
            if (signer == null || (expectedSigner != null && signer !== expectedSigner)) return false
            val verifier = Signature.getInstance(ALGORITHM)
            verifier.initVerify(publicKey)
            verifier.update(message)
            val signature = sign(signer, message)
            try {
                verifier.verify(signature)
            } finally {
                signature.fill(0)
            }
        } catch (_: Exception) {
            false
        } finally {
            message.fill(0)
        }
    }

    fun clear() {
        payload?.fill(0)
        payload = null
    }

    companion object {
        const val CHALLENGE_BYTES = 32
        const val ALGORITHM = "SHA256withECDSA"
        private val PURPOSE = "BluetoothDisable/DeviceOwnerRemoval/v1\u0000".toByteArray(Charsets.UTF_8)
    }
}
