package com.pulse.bluetoothdisable.cover

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Collections
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * A fresh, authentication-bound Android Keystore key for one recovery attempt.
 * No application data or user credentials are encrypted, exported or persisted.
 */
internal class CoverRecoveryKey private constructor(
    private val alias: String,
    private val key: SecretKey,
) {
    fun newCipher(): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(Cipher.ENCRYPT_MODE, key)
    }

    /** Legacy timed keys must not already be usable before the system credential prompt. */
    fun requiresFreshCredential(): Boolean = try {
        newCipher()
        false
    } catch (_: UserNotAuthenticatedException) {
        true
    }

    fun delete() {
        // An orphaned key is still authentication-bound, never reused and swept next process.
        runCatching { keyStore().deleteEntry(alias) }
    }

    enum class Mode { MODERN, LEGACY_BIOMETRIC, LEGACY_CREDENTIAL }

    companion object {
        private const val PREFIX = "cover_recovery_ephemeral_v1_"
        internal const val LEGACY_CREDENTIAL_SECONDS = 5
        private var staleKeysSwept = false

        private fun keyStore(): KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

        @Synchronized
        fun create(mode: Mode): CoverRecoveryKey {
            require((mode == Mode.MODERN) == (Build.VERSION.SDK_INT >= 30))
            val store = keyStore()
            if (!staleKeysSwept) {
                // App components use the same process. Only sweep our namespace, before
                // the first attempt in this process; never delete another live attempt's key.
                Collections.list(store.aliases()).filter { it.startsWith(PREFIX) }
                    .forEach { store.deleteEntry(it) }
                staleKeysSwept = true
            }
            val alias = PREFIX + UUID.randomUUID()
            try {
                val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .apply {
                        if (Build.VERSION.SDK_INT >= 30) {
                            setUserAuthenticationParameters(
                                0,
                                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            setUserAuthenticationValidityDurationSeconds(
                                if (mode == Mode.LEGACY_CREDENTIAL) LEGACY_CREDENTIAL_SECONDS else -1,
                            )
                        }
                    }
                    .build()
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                generator.init(spec)
                return CoverRecoveryKey(alias, generator.generateKey())
            } catch (e: Exception) {
                runCatching { store.deleteEntry(alias) }
                throw e
            }
        }
    }
}

/** A one-shot random challenge scoped to the current cryptographic operation. */
internal class CoverRecoveryChallenge(private val expectedCipher: Cipher?) {
    private var bytes: ByteArray? = ByteArray(32).also { SecureRandom().nextBytes(it) }

    /**
     * For the biometric path, the returned Cipher must be the one passed to the OS.
     * For legacy credentials, a fresh cipher is initialized only after RESULT_OK.
     * Either way, attempting to consume the challenge invalidates it.
     */
    fun take(cipher: Cipher?): ByteArray? {
        val challenge = bytes ?: return null
        bytes = null
        if (cipher == null || (expectedCipher != null && cipher !== expectedCipher)) {
            challenge.fill(0)
            return null
        }
        return challenge
    }

    fun clear() {
        bytes?.fill(0)
        bytes = null
    }

    companion object {
        // AES-GCM encrypts the 32-byte challenge and appends its 128-bit tag.
        fun validOutput(challenge: ByteArray, output: ByteArray): Boolean =
            challenge.size == 32 && output.size == challenge.size + 16
    }
}
