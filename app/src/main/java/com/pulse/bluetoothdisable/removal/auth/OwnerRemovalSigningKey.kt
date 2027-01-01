package com.pulse.bluetoothdisable.removal.auth

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Collections
import java.util.UUID

/** An ephemeral signing-only key, isolated from Cover Mode and user data. */
internal class OwnerRemovalSigningKey private constructor(
    private val alias: String,
    private val pair: KeyPair,
) {
    val publicKey get() = pair.public

    fun newSigner(): Signature = Signature.getInstance(OwnerRemovalProof.ALGORITHM).apply {
        initSign(pair.private)
    }

    /** Do not accept a recent screen unlock as authorization for this request. */
    fun requiresFreshCredential(): Boolean = try {
        newSigner()
        false
    } catch (_: UserNotAuthenticatedException) {
        true
    }

    fun delete() = release(alias)

    companion object {
        private const val PROVIDER = "AndroidKeyStore"
        private const val PREFIX = "owner_removal_sign_v1_"
        private const val LEGACY_WINDOW_SECONDS = 5
        private val ownedAlias = Regex("${PREFIX}[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")
        private val live = mutableSetOf<String>()
        private var sweepPending = true

        private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

        /** All owning activities share the same process. Never sweep a live request on rotation. */
        @Synchronized
        fun sweepOrphans() {
            if (!sweepPending) return
            val keyStore = store()
            Collections.list(keyStore.aliases())
                .filter { ownedAlias.matches(it) && it !in live }
                .forEach { keyStore.deleteEntry(it) }
            sweepPending = false
        }

        @Synchronized
        private fun release(alias: String) {
            live.remove(alias)
            try {
                store().deleteEntry(alias)
            } catch (_: Exception) {
                // Never reuse the key. Retry cleanup even if the process stays alive.
                sweepPending = true
            }
        }

        @Synchronized
        fun create(legacyCredential: Boolean): OwnerRemovalSigningKey {
            require(!legacyCredential || Build.VERSION.SDK_INT < 30)
            sweepOrphans()
            val alias = PREFIX + UUID.randomUUID()
            try {
                val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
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
                                if (legacyCredential) LEGACY_WINDOW_SECONDS else -1,
                            )
                        }
                    }
                    .build()
                val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, PROVIDER)
                generator.initialize(spec)
                val key = OwnerRemovalSigningKey(alias, generator.generateKeyPair())
                live.add(alias)
                return key
            } catch (e: Exception) {
                release(alias)
                throw e
            }
        }
    }
}
