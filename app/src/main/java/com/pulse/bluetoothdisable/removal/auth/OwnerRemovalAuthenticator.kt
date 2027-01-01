package com.pulse.bluetoothdisable.removal.auth

import android.os.Build
import androidx.annotation.MainThread
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.removal.RemovalAuthentication
import java.util.concurrent.Executors

/**
 * Construct once during onCreate. A successful callback is scoped to the supplied
 * operation challenge. The coordinator is responsible for expiring the resulting grant.
 */
internal class OwnerRemovalAuthenticator(private val activity: FragmentActivity) : RemovalAuthentication {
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
    // Keep a cancelled prompt's slot until its terminal callback.
    private var awaiting = false
    private var closed = false

    init {
        // Sweep keys orphaned by process death, including when the wizard is never
        // reopened. A failed sweep is retried and must succeed before generating a key.
        worker.execute { runCatching { OwnerRemovalSigningKey.sweepOrphans() } }
    }

    private val prompt = BiometricPrompt(
        activity,
        main,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                val attempt = terminal() ?: return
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
                terminal() ?: return
                finish(false)
            }

            override fun onAuthenticationFailed() {
                if (!awaiting) return
                val callback = pending?.callback ?: return
                cancel()
                callback(false)
            }
        },
    )

    /** False means the request was not accepted. Otherwise the result arrives on main. */
    @MainThread
    override fun authenticate(challenge: ByteArray, result: (Boolean) -> Unit): Boolean {
        if (pending != null || awaiting || !isActive() ||
            challenge.size != OwnerRemovalProof.CHALLENGE_BYTES
        ) return false
        val supported = try {
            BiometricManager.from(activity).canAuthenticate(allowedAuthenticators(Build.VERSION.SDK_INT)) ==
                BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            return false
        }
        if (!supported) return false
        val attempt = Attempt(challenge.copyOf(), result)
        pending = attempt
        prepare(attempt)
        return true
    }

    private fun prepare(attempt: Attempt) {
        // Key generation and cleanup can block on Keystore IPC. Only the main
        // executor owns mutable request state and launches the system UI.
        worker.execute {
            val key = try {
                OwnerRemovalSigningKey.create()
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
                    val signer = key.newSigner()
                    attempt.proof = OwnerRemovalProof(attempt.challenge, key.publicKey, signer)
                    val info = promptInfo()
                    awaiting = true
                    prompt.authenticate(info, BiometricPrompt.CryptoObject(signer))
                } catch (_: Exception) {
                    // Launch exceptions can leave an unidentifiable callback in flight.
                    if (awaiting) {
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
                setNegativeButtonText(activity.getString(R.string.owner_removal_auth_cancel))
            }
        }
        .build()

    private fun isActive() = !closed && !activity.isFinishing && !activity.isDestroyed &&
        activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)

    private fun terminal(): Attempt? {
        if (!awaiting) return null
        awaiting = false
        return pending
    }

    private fun finish(result: Boolean?) {
        val attempt = pending ?: return
        pending = null
        attempt.challenge.fill(0)
        attempt.releaseKey()
        if (result != null) attempt.callback(result && isActive())
    }

    /** Invalidate before cancelling the UI, which may deliver a synchronous callback. */
    @MainThread
    fun cancel() {
        finish(null)
        if (awaiting) {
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
