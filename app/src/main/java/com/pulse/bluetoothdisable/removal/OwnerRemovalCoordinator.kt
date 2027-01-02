package com.pulse.bluetoothdisable.removal

import com.pulse.bluetoothdisable.removal.RemovalStep.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import com.pulse.bluetoothdisable.policy.PolicyTransactions

/**
 * One instance per attempt. Only diagnostics and confirmation run on a worker.
 * The monitor protects short transitions, never platform calls, prompts or disk I/O.
 * No operation, proof or grant survives recreation.
 */
internal class OwnerRemovalCoordinator(
    private val diagnostics: OwnerDiagnostics,
    private val journal: RemovalJournal,
    private val elapsedMillis: () -> Long,
    private val platform: OwnerRemovalPlatform? = null,
) {
    companion object {
        const val AUTH_WINDOW_MS = 60_000L
        private val executing = AtomicReference<OwnerRemovalCoordinator?>()
        private val challengeRandom = SecureRandom()
    }

    private val id = UUID.randomUUID().toString()
    private var authorizedAt: Long? = null
    private var cancelled = false
    private var irreversible = false
    @Volatile var step = IDLE
        private set
    @Volatile var snapshot: OwnerSnapshot? = null
        private set

    private fun record(event: RemovalStep, policy: OwnerPolicy? = null) {
        try {
            journal.append(RemovalEvent(id, event, policy))
        } catch (failure: Exception) {
            throw JournalFailure(failure)
        }
    }

    private class JournalFailure(cause: Exception) : Exception(cause)

    fun diagnose(): RemovalStep {
        synchronized(this) {
            if (step != IDLE) return step
            step = DIAGNOSTICS
        }
        val outcome = try {
            record(DIAGNOSTICS)
            val read = diagnostics.inspect()
            val initial = read.copy(policies = read.policies.toMap(), runtimeGrants = read.runtimeGrants.toSet())
            snapshot = initial
            when {
                !initial.assigned -> EXTERNAL_OWNER_LOSS
                !OwnerRemovalPolicyRegistry.accepts(initial) -> BLOCKED
                else -> AWAITING_AUTH
            }
        } catch (_: JournalFailure) {
            JOURNAL_ERROR
        } catch (_: Exception) {
            FAILED_BEFORE_REMOVAL
        }
        return publish(outcome)
    }

    fun authenticate(auth: RemovalAuthentication, onResult: (RemovalStep) -> Unit) {
        synchronized(this) {
            if (step != AWAITING_AUTH) return
            step = AUTHENTICATING
        }
        fun complete(verified: Boolean) {
            val result = synchronized(this) {
                if (step != AUTHENTICATING) return
                if (verified) authorizedAt = elapsedMillis()
                step = if (verified) AWAITING_CONFIRMATION else AUTH_FAILED
                step
            }
            onResult(result)
        }
        val started = try {
            val hash = MessageDigest.getInstance("SHA-256")
            hash.update("BluetoothDisable/DeviceOwnerRemoval/v1/$id".toByteArray())
            auth.authenticate(hash.digest(ByteArray(32).also { challengeRandom.nextBytes(it) }), ::complete)
        } catch (_: Exception) {
            false
        }
        if (!started) complete(false)
    }

    @Synchronized
    fun expireIfNeeded(): RemovalStep {
        if (step == AWAITING_CONFIRMATION && !fresh()) {
            authorizedAt = null
            step = EXPIRED
        }
        return step
    }

    @Synchronized
    fun cancel(): Boolean {
        if (irreversible) return false
        cancelled = true
        authorizedAt = null
        when (step) {
            IDLE, DIAGNOSTICS, AWAITING_AUTH, AUTHENTICATING, AWAITING_CONFIRMATION ->
                step = CANCELLED_WITHOUT_CHANGES
            else -> Unit
        }
        return true
    }

    /** Persist UI-only outcomes on a worker. No authority is ever read from the log. */
    fun logExit() {
        val result = step
        if (result in setOf(AUTH_FAILED, EXPIRED, CANCELLED_WITHOUT_CHANGES)) {
            try {
                record(result)
            } catch (_: JournalFailure) {
                // Already cancelled. An unavailable journal also blocks the next diagnosis.
            }
        }
    }

    private fun fresh(): Boolean {
        val start = authorizedAt ?: return false
        return elapsedMillis() - start in 0L until AUTH_WINDOW_MS
    }

    private fun publish(result: RemovalStep): RemovalStep {
        val logged = try {
            record(result)
            result
        } catch (_: JournalFailure) {
            when {
                result == EXTERNAL_OWNER_LOSS -> result
                result == COMPLETED || result == PARTIAL_COMPLETION -> PARTIAL_COMPLETION
                irreversible -> RECOVERY_REQUIRED
                result == RECOVERY_REQUIRED -> result
                else -> JOURNAL_ERROR
            }
        }
        return synchronized(this) {
            if (step != CANCELLED_WITHOUT_CHANGES) step = logged
            step
        }
    }

    /** Only the explicit, separate confirmation button calls this method. */
    fun confirm(): RemovalStep {
        synchronized(this) {
            if (expireIfNeeded() != AWAITING_CONFIRMATION) return step
            if (!executing.compareAndSet(null, this)) {
                authorizedAt = null
                step = BUSY
                return step
            }
            step = PREPARING
        }
        return try {
            record(AWAITING_CONFIRMATION)
            record(PREPARING)
            val result = PolicyTransactions.tryExclusive {
                val initial = requireNotNull(snapshot)
                val current = diagnostics.inspect()
                when {
                    !current.assigned -> EXTERNAL_OWNER_LOSS
                    current != initial || !OwnerRemovalPolicyRegistry.accepts(current) -> BLOCKED
                    platform == null -> consume() ?: PREVIEW_COMPLETE
                    else -> execute(initial, platform)
                }
            } ?: BUSY
            publish(result)
        } catch (_: JournalFailure) {
            publish(JOURNAL_ERROR)
        } catch (_: Exception) {
            publish(FAILED_BEFORE_REMOVAL)
        } finally {
            synchronized(this) { authorizedAt = null }
            executing.compareAndSet(this, null)
        }
    }

    @Synchronized
    private fun consume(): RemovalStep? {
        val valid = fresh()
        authorizedAt = null
        return when {
            cancelled -> CANCELLED_WITHOUT_CHANGES
            !valid -> EXPIRED
            else -> null
        }
    }

    /** Only a test backend exists. A durable recovery barrier is required before integration. */
    private fun execute(initial: OwnerSnapshot, backend: OwnerRemovalPlatform): RemovalStep {
        val plan = OwnerRemovalPolicyRegistry.plan(initial, backend.handlers)
        val changed = mutableListOf<RemovalPolicyHandler>()
        var expected = initial
        var consumed = false
        try {
            for (handler in plan) handler.prepare(initial.state(handler.policy))
            for (handler in plan) {
                check(diagnostics.inspect() == expected)
                record(RELEASING_POLICIES, handler.policy)
                check(diagnostics.inspect() == expected)
                if (!consumed) {
                    consume()?.let { return it }
                    consumed = true
                }
                check(!isCancelled())
                changed.add(handler)
                handler.release()
                expected = expected.copy(policies = expected.policies + (handler.policy to PolicyState.INACTIVE))
                check(diagnostics.inspect() == expected && handler.verify(PolicyState.INACTIVE))
                record(POLICY_VERIFIED, handler.policy)
            }
            record(VERIFYING_PRECONDITIONS)
            check(diagnostics.inspect() == expected && OwnerRemovalPolicyRegistry.active(expected).isEmpty())
            record(COMMITTING_OWNER_REMOVAL)
            check(diagnostics.inspect() == expected)
            synchronized(this) {
                if (!consumed) consume()?.let { return it }
                check(!cancelled)
                irreversible = true
                step = COMMITTING_OWNER_REMOVAL
            }
        } catch (failure: Exception) {
            return recover(initial, changed, failure)
        }

        // Even a throwing call may have taken effect. Never retry it or use owner-only APIs here.
        try {
            backend.removeOwner()
        } catch (_: Exception) {
            // Resolve the uncertain outcome by observing the system below.
        }
        val after = try {
            diagnostics.inspect()
        } catch (_: Exception) {
            return RECOVERY_REQUIRED
        }
        return try {
            record(VERIFYING_OWNER_STATUS)
            when {
                after.assigned -> RECOVERY_REQUIRED
                !after.runtimeGrantsKnown || after.runtimeGrants.isNotEmpty() || after.unknownPolicies ||
                    OwnerRemovalPolicyRegistry.policies.any {
                        after.state(it) != PolicyState.INACTIVE &&
                            !(after.state(it) == PolicyState.UNSUPPORTED && initial.state(it) == PolicyState.UNSUPPORTED)
                    } ->
                    PARTIAL_COMPLETION
                else -> COMPLETED
            }
        } catch (_: JournalFailure) {
            if (after.assigned) RECOVERY_REQUIRED else PARTIAL_COMPLETION
        }
    }

    @Synchronized private fun isCancelled() = cancelled

    private fun recover(
        initial: OwnerSnapshot,
        changed: List<RemovalPolicyHandler>,
        failure: Exception,
    ): RemovalStep {
        return try {
            if (!diagnostics.inspect().assigned) return EXTERNAL_OWNER_LOSS
            if (failure is JournalFailure) return if (changed.isEmpty()) JOURNAL_ERROR else RECOVERY_REQUIRED
            for (handler in changed.asReversed()) {
                val before = initial.state(handler.policy)
                record(ROLLING_BACK, handler.policy)
                if (!diagnostics.inspect().assigned) return EXTERNAL_OWNER_LOSS
                handler.restore(before)
                check(diagnostics.inspect().assigned && handler.verify(before))
                record(POLICY_RESTORED, handler.policy)
            }
            if (changed.isNotEmpty()) check(diagnostics.inspect() == initial)
            when {
                !isCancelled() -> FAILED_BEFORE_REMOVAL
                changed.isEmpty() -> CANCELLED_WITHOUT_CHANGES
                else -> CANCELLED
            }
        } catch (_: Exception) {
            RECOVERY_REQUIRED
        }
    }
}
