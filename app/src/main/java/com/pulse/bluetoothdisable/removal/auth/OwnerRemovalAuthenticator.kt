package com.pulse.bluetoothdisable.removal.auth

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.MainThread
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.removal.RemovalAuthentication
import java.security.Signature
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Construct once during onCreate. A successful callback is scoped to the supplied
 * operation challenge. The coordinator is responsible for expiring the resulting grant.
 */
internal class OwnerRemovalAuthenticator(private val activity: FragmentActivity) : RemovalAuthentication {
    private enum class Prompt { BIOMETRIC, LEGACY_CREDENTIAL }

    private class Attempt(val challenge: ByteArray, val callback: (Boolean) -> Unit) {
        var key: OwnerRemovalSigningKey? = null
        var proof: OwnerRemovalProof? = null

        fun releaseKey() {
            proof?.clear()
            proof = null
            key?.let { worker.execute(it::delete) }
            key = null
        }
    }

    private val main = ContextCompat.getMainExecutor(activity)
    private var pending: Attempt? = null
    // Keep a cancelled BiometricPrompt slot until its terminal callback. Legacy
    // credentials have an independent registration and key for every launch.
    private var awaiting: Prompt? = null
    private var closed = false

    init {
        // Sweep keys orphaned by process death, including when the wizard is never
        // reopened. A failed sweep is retried and must succeed before generating a key.
        worker.execute { runCatching { OwnerRemovalSigningKey.sweepOrphans() } }
    }

    private var credentials: ActivityResultLauncher<Intent>? = null

    private fun onCredentialResult(resultCode: Int) {
        val attempt = terminal(Prompt.LEGACY_CREDENTIAL) ?: return
        if (resultCode != Activity.RESULT_OK || !isActive()) {
            finish(false)
            return
        }
        // Only a new system unlock can make this attempt's previously locked key usable.
        val signer = try {
            attempt.key?.newSigner()
        } catch (_: Exception) {
            null
        }
        finish(attempt.proof?.consume(signer) { operation, message ->
            operation.update(message)
            operation.sign()
        } == true)
    }

    private val prompt = BiometricPrompt(
        activity,
        main,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val attempt = terminal(Prompt.BIOMETRIC) ?: return
                val signer = result.cryptoObject?.signature
                if (!isActive() || signer == null) {
                    finish(false)
                    return
                }
                finish(attempt.proof?.consume(signer) { _, message ->
                    signer.update(message)
                    signer.sign()
                } == true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                val attempt = terminal(Prompt.BIOMETRIC) ?: return
                if (Build.VERSION.SDK_INT < 30 && errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    isActive()
                ) {
                    // Android 8–10 require a separate, explicitly chosen credential prompt.
                    attempt.releaseKey()
                    prepare(attempt, legacyCredential = true)
                } else {
                    finish(false)
                }
            }

            override fun onAuthenticationFailed() {
                if (awaiting != Prompt.BIOMETRIC) return
                val callback = pending?.callback ?: return
                cancel()
                callback(false)
            }
        },
    )

    /** False means the request was not accepted. Otherwise the result arrives on main. */
    @MainThread
    override fun authenticate(challenge: ByteArray, result: (Boolean) -> Unit): Boolean {
        if (pending != null || awaiting != null || !isActive() ||
            challenge.size != OwnerRemovalProof.CHALLENGE_BYTES
        ) return false
        val supported = try {
            BiometricManager.from(activity).canAuthenticate(allowedAuthenticators(Build.VERSION.SDK_INT)) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            return false
        }
        if (!supported && Build.VERSION.SDK_INT >= 30) return false
        val attempt = Attempt(challenge.copyOf(), result)
        pending = attempt
        prepare(attempt, legacyCredential = !supported)
        return true
    }

    private fun prepare(attempt: Attempt, legacyCredential: Boolean) {
        // Key generation and cleanup can block on Keystore IPC. Only the main
        // executor owns mutable request state and launches the system UI.
        worker.execute {
            val key = try {
                OwnerRemovalSigningKey.create(legacyCredential)
            } catch (_: Exception) {
                null
            }
            main.execute launch@ {
                if (pending !== attempt) {
                    key?.let { worker.execute(it::delete) }
                    return@launch
                }
                attempt.key = key
                if (key == null || !isActive() || activity.supportFragmentManager.isStateSaved) {
                    finish(false)
                    return@launch
                }
                try {
                    val signer = if (legacyCredential) null else key.newSigner()
                    attempt.proof = OwnerRemovalProof(attempt.challenge, key.publicKey, signer)
                    if (signer != null) {
                        val info = promptInfo()
                        awaiting = Prompt.BIOMETRIC
                        prompt.authenticate(info, BiometricPrompt.CryptoObject(signer))
                    } else {
                        launchCredential(key)
                    }
                } catch (_: Exception) {
                    // Launch exceptions can leave an unidentifiable callback in flight.
                    if (awaiting != null) {
                        closed = true
                        runCatching { prompt.cancelAuthentication() }
                    }
                    finish(false)
                }
            }
        }
    }

    private fun promptInfo() = BiometricPrompt.PromptInfo.Builder()
        .setTitle(activity.getString(R.string.owner_removal_auth_title))
        .setDescription(activity.getString(R.string.owner_removal_auth_description))
        .setAllowedAuthenticators(allowedAuthenticators(Build.VERSION.SDK_INT))
        .apply {
            if (Build.VERSION.SDK_INT < 30) {
                setNegativeButtonText(activity.getString(R.string.owner_removal_auth_credential))
            }
        }
        .build()

    @Suppress("DEPRECATION")
    private fun launchCredential(key: OwnerRemovalSigningKey) {
        check(Build.VERSION.SDK_INT < 30)
        val guard = checkNotNull(activity.getSystemService(KeyguardManager::class.java))
        check(guard.isDeviceSecure)
        val intent = checkNotNull(
            guard.createConfirmDeviceCredentialIntent(
                activity.getString(R.string.owner_removal_auth_title),
                activity.getString(R.string.owner_removal_auth_description),
            ),
        )
        check(key.requiresFreshCredential())
        // Register only for this launch. Recreating the Activity must not route a
        // previous request's RESULT_OK into a different timed credential attempt.
        val launcher = activity.activityResultRegistry.register(
            "owner-removal-credential-${UUID.randomUUID()}",
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            if (pending?.key === key) onCredentialResult(result.resultCode)
        }
        credentials = launcher
        awaiting = Prompt.LEGACY_CREDENTIAL
        launcher.launch(intent)
    }

    private fun isActive() = !closed && !activity.isFinishing && !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun terminal(source: Prompt): Attempt? {
        if (awaiting != source) return null
        awaiting = null
        return pending
    }

    private fun finish(result: Boolean?) {
        val attempt = pending ?: return
        pending = null
        attempt.challenge.fill(0)
        attempt.releaseKey()
        credentials?.let { launcher ->
            awaiting = null
            credentials = null
            // Unregister after ActivityResultRegistry has finished result dispatch.
            main.execute { launcher.unregister() }
        }
        if (result != null) attempt.callback(result && isActive())
    }

    /** Invalidate before cancelling the UI, which may deliver a synchronous callback. */
    @MainThread
    fun cancel() {
        finish(null)
        if (awaiting == Prompt.BIOMETRIC) {
            try {
                prompt.cancelAuthentication()
            } catch (_: Exception) {
                closed = true
            }
        }
    }

    @MainThread
    fun close() {
        closed = true
        cancel()
    }

    companion object {
        private val worker = Executors.newSingleThreadExecutor()

        internal fun allowedAuthenticators(sdk: Int): Int =
            if (sdk >= 30) {
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            } else {
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            }
    }
}
