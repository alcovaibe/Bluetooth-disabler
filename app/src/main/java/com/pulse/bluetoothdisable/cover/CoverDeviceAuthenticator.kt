package com.pulse.bluetoothdisable.cover

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.pulse.bluetoothdisable.R
import javax.crypto.Cipher

/** One lifecycle-bound system prompt and one Keystore proof per recovery attempt. */
internal class CoverDeviceAuthenticator(private val activity: FragmentActivity) {
    private class Attempt(
        val key: CoverRecoveryKey,
        val cipher: Cipher?,
        val completion: (Boolean) -> Unit,
    ) {
        val challenge = CoverRecoveryChallenge(cipher)
        var rejected = false

        fun dispose() {
            challenge.clear()
            key.delete()
        }
    }

    private var pending: Attempt? = null
    private var closed = false
    private val prompt: BiometricPrompt
    private val credentialLauncher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val attempt = pending?.takeIf { it.cipher == null }
            ?: return@registerForActivityResult
        if (result.resultCode != Activity.RESULT_OK || !isUsable(attempt)) {
            complete(false)
            return@registerForActivityResult
        }
        // API 26–29: a credential result alone is insufficient. The system must have
        // unlocked this attempt's short-lived key, which was unusable before the prompt.
        val verified = try {
            val cipher = attempt.key.newCipher()
            val challenge = attempt.challenge.take(cipher)
            if (challenge == null) false else {
                try {
                    val output = cipher.doFinal(challenge)
                    try { CoverRecoveryChallenge.validOutput(challenge, output) }
                    finally { output.fill(0) }
                } finally { challenge.fill(0) }
            }
        } catch (_: Exception) {
            false
        }
        complete(verified)
    }

    init {
        // Construct once in onCreate, so AndroidX attaches its callback to this Activity.
        prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val attempt = pending?.takeIf { it.cipher != null } ?: return
                    if (!isUsable(attempt)) {
                        complete(false)
                        return
                    }

                    // A callback or boolean is not proof of authentication. Only the exact
                    // CryptoObject passed to the prompt can complete the Keystore operation.
                    val cipher = result.cryptoObject?.cipher
                    val challenge = attempt.challenge.take(cipher)
                    val verified = if (cipher == null || challenge == null) false else {
                        try {
                            val output = cipher.doFinal(challenge)
                            try { CoverRecoveryChallenge.validOutput(challenge, output) }
                            finally { output.fill(0) }
                        } catch (_: Exception) {
                            false
                        } finally {
                            challenge.fill(0)
                        }
                    }
                    complete(verified)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val attempt = pending?.takeIf { it.cipher != null } ?: return
                    if (Build.VERSION.SDK_INT < 30 &&
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON && isUsable(attempt)
                    ) {
                        // Explicitly selected by the user. Never continue with a weak
                        // biometric or an unauthenticated callback on older Android.
                        pending = null
                        attempt.dispose()
                        if (!startLegacyCredential(attempt.completion)) {
                            attempt.completion(false)
                            if (!activity.isFinishing && !activity.isDestroyed) {
                                Toast.makeText(activity, R.string.cover_recovery_auth_unavailable, Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        complete(false)
                    }
                }

                override fun onAuthenticationFailed() {
                    val attempt = pending?.takeIf { it.cipher != null } ?: return
                    // Keep the attempt occupied until the cancellation's terminal callback.
                    attempt.rejected = true
                    try {
                        prompt.cancelAuthentication()
                    } catch (_: Exception) {
                        closed = true
                        complete(false)
                    }
                }
            },
        )
    }

    fun authenticate(onResult: (Boolean) -> Unit): Boolean {
        if (closed || pending != null || activity.isFinishing || activity.isDestroyed) return false
        val sdk = Build.VERSION.SDK_INT
        val authenticators = allowedAuthenticators(sdk)
        val supportsBiometric = runCatching {
            BiometricManager.from(activity).canAuthenticate(authenticators) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
        if (supportsBiometric) {
            if (startBiometric(onResult, authenticators)) return true
        }
        // Android 8–10 cannot combine a per-operation CryptoObject with a device
        // credential prompt. Use the system credential path with a separate key.
        return !closed && sdk < 30 && startLegacyCredential(onResult)
    }

    private fun startBiometric(onResult: (Boolean) -> Unit, authenticators: Int): Boolean {
        val key = try {
            CoverRecoveryKey.create(
                if (Build.VERSION.SDK_INT >= 30) CoverRecoveryKey.Mode.MODERN
                else CoverRecoveryKey.Mode.LEGACY_BIOMETRIC,
            )
        } catch (_: Exception) {
            return false
        }
        var promptInvoked = false
        return try {
            val cipher = key.newCipher()
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(activity.getString(R.string.cover_recovery_auth_title))
                .setDescription(activity.getString(R.string.cover_recovery_auth_description))
                .setAllowedAuthenticators(authenticators)
                .apply {
                    if (Build.VERSION.SDK_INT < 30) {
                        setNegativeButtonText(activity.getString(R.string.cover_recovery_use_device_credential))
                    }
                }
                .build()
            pending = Attempt(key, cipher, onResult)
            promptInvoked = true
            prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
            true
        } catch (_: Exception) {
            val attempt = pending
            pending = null
            if (attempt != null) attempt.dispose() else key.delete()
            if (promptInvoked) {
                // An exception during prompt launch may still leave callbacks in flight.
                // Fail closed for this Activity rather than attributing one to a later attempt.
                closed = true
                runCatching { prompt.cancelAuthentication() }
            }
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun startLegacyCredential(onResult: (Boolean) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT >= 30 || pending != null || closed ||
            activity.isFinishing || activity.isDestroyed
        ) return false
        val intent = try {
            val guard = activity.getSystemService(KeyguardManager::class.java) ?: return false
            if (!guard.isDeviceSecure) return false
            guard.createConfirmDeviceCredentialIntent(
                activity.getString(R.string.cover_recovery_auth_title),
                activity.getString(R.string.cover_recovery_auth_description),
            ) ?: return false
        } catch (_: Exception) {
            return false
        }
        val key = try {
            CoverRecoveryKey.create(CoverRecoveryKey.Mode.LEGACY_CREDENTIAL)
        } catch (_: Exception) {
            return false
        }
        return try {
            // Refuse to reuse an already-authorized window (e.g. a recent device unlock).
            // A new recovery request may be made after that short window expires.
            if (!key.requiresFreshCredential()) {
                key.delete()
                return false
            }
            pending = Attempt(key, null, onResult)
            credentialLauncher.launch(intent)
            true
        } catch (_: Exception) {
            val attempt = pending
            pending = null
            // A thrown launch can leave a result in flight. Prevent a second attempt.
            if (attempt != null) {
                closed = true
                attempt.dispose()
            } else key.delete()
            false
        }
    }

    fun close() {
        closed = true
        val attempt = pending
        pending = null
        attempt?.dispose()
        runCatching { prompt.cancelAuthentication() }
        credentialLauncher.unregister()
    }

    private fun isUsable(attempt: Attempt): Boolean =
        pending === attempt && !attempt.rejected && !closed &&
            !activity.isFinishing && !activity.isDestroyed

    private fun complete(success: Boolean) {
        val attempt = pending ?: return
        val authorized = success && isUsable(attempt)
        pending = null
        attempt.dispose()
        attempt.completion(authorized)
    }

    companion object {
        internal fun allowedAuthenticators(sdk: Int): Int =
            if (sdk >= 30) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            }
    }
}
