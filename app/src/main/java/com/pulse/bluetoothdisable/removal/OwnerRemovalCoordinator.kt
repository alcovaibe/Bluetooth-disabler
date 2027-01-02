package com.pulse.bluetoothdisable.removal

import com.pulse.bluetoothdisable.removal.RemovalStep.*
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.handlers.PreparedPolicyPlan
import com.pulse.bluetoothdisable.removal.handlers.DetailedRecoveryController
import com.pulse.bluetoothdisable.removal.handlers.DetailedRecoveryView
import com.pulse.bluetoothdisable.removal.handlers.PermissionOutcome

/**
 * One instance per attempt. Only diagnostics and confirmation run on a worker.
 * The monitor protects short transitions, never platform calls, prompts or disk I/O.
 * Only the authenticated checkpoint metadata survives recreation, never a proof or grant.
 */
internal class OwnerRemovalCoordinator(
    private val diagnostics: OwnerDiagnostics,
    private val journal: RemovalJournal,
    private val elapsedMillis: () -> Long,
    private val platform: OwnerRemovalPlatform? = null,
    private val checkpoints: RecoveryCheckpointStore? = null,
    private val detailedPreparation: ((OwnerSnapshot) -> PreparedPolicyPlan)? = null,
    private val detailedRecoveryPending: () -> Boolean = { false },
    private val detailedRecovery: DetailedRecoveryController? = null,
) {
    init { require(platform == null || checkpoints != null) }
    companion object {
        const val AUTH_WINDOW_MS = 60_000L
        private val executing = AtomicReference<OwnerRemovalCoordinator?>()
        private val challengeRandom = SecureRandom()
    }

    private val id = UUID.randomUUID().toString()
    private var authorizedAt: Long? = null
    private var cancelled = false
    private var irreversible = false
    private var recovery: RecoveryCheckpoint? = null
    private var prepared: PreparedPolicyPlan? = null
    @Volatile private var detailedView: DetailedRecoveryView? = null
    val hasDetailedRecovery: Boolean get() = detailedView?.recoverable == true
    @Volatile var permissionOutcome: PermissionOutcome? = null
        private set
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
    private class CheckpointFailure(cause: Exception) : Exception(cause)

    private fun readCheckpoint(): RecoveryCheckpoint? = try {
        checkpoints?.read()
    } catch (failure: Exception) {
        throw CheckpointFailure(failure)
    }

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
            val saved = readCheckpoint()
            recovery = saved
            when {
                detailedRecoveryPending() -> {
                    if (!initial.assigned) {
                        permissionOutcome = runCatching { detailedRecovery?.permissionOutcome() }.getOrNull()
                        PARTIAL_COMPLETION
                    }
                    else if (saved != null) RECOVERY_REQUIRED
                    else {
                        detailedView = runCatching { detailedRecovery?.inspect() }.getOrNull()
                        if (hasDetailedRecovery) AWAITING_AUTH else RECOVERY_REQUIRED
                    }
                }
                saved != null && !initial.assigned -> PARTIAL_COMPLETION
                saved != null -> if (platform != null &&
                    RecoveryPlanner.assess(saved, initial).condition == RecoveryCondition.MATCHED
                ) AWAITING_AUTH else RECOVERY_REQUIRED
                !initial.assigned -> EXTERNAL_OWNER_LOSS
                !OwnerRemovalPolicyRegistry.accepts(initial) -> BLOCKED
                !prepareDetails(initial) -> BLOCKED
                else -> AWAITING_AUTH
            }
        } catch (_: CheckpointFailure) {
            JOURNAL_ERROR
        } catch (_: JournalFailure) {
            JOURNAL_ERROR
        } catch (_: Exception) {
            FAILED_BEFORE_REMOVAL
        }
        return publish(outcome)
    }

    private fun prepareDetails(initial: OwnerSnapshot): Boolean {
        val prepare = detailedPreparation ?: return true
        prepared = try { prepare(initial) } catch (_: Exception) { return false }
        return true
    }

    private fun detailsUnchanged(current: OwnerSnapshot): Boolean {
        val prepare = detailedPreparation ?: return true
        return try { prepared != null && prepared == prepare(current) } catch (_: Exception) { false }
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
            hash.update("BluetoothDisable/DeviceOwnerRemoval/v1/$id/${detailedView?.checkpoint?.operationId ?: recovery?.operationId.orEmpty()}".toByteArray())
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
        prepared = null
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
    fun confirm(action: RecoveryAction? = null): RemovalStep {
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
            val detail = detailedView
            if (detail != null) {
                val controller = checkNotNull(detailedRecovery)
                val result = if (action == null || !detail.recoverable || !detailedRecoveryPending())
                    RECOVERY_REQUIRED else controller.recover(detail, action) { authorizationProblem() == null }
                return publish(result)
            }
            val result = PolicyTransactions.tryExclusive {
                val initial = requireNotNull(snapshot)
                val current = diagnostics.inspect()
                val saved = readCheckpoint()
                when {
                    detailedRecoveryPending() -> if (current.assigned) RECOVERY_REQUIRED else PARTIAL_COMPLETION
                    saved != recovery -> RECOVERY_REQUIRED
                    saved != null && !current.assigned -> PARTIAL_COMPLETION
                    !current.assigned -> EXTERNAL_OWNER_LOSS
                    current != initial || !OwnerRemovalPolicyRegistry.accepts(current) -> BLOCKED
                    saved != null && (platform == null || action == null ||
                        RecoveryPlanner.assess(saved, current).condition != RecoveryCondition.MATCHED) -> RECOVERY_REQUIRED
                    saved != null -> execute(saved.initial, requireNotNull(platform), saved, action)
                    action != null || !detailsUnchanged(current) -> BLOCKED
                    platform == null -> consume() ?: PREVIEW_COMPLETE
                    else -> execute(initial, platform, null, null)
                }
            } ?: BUSY
            publish(result)
        } catch (_: CheckpointFailure) {
            publish(JOURNAL_ERROR)
        } catch (_: JournalFailure) {
            publish(JOURNAL_ERROR)
        } catch (_: Exception) {
            publish(FAILED_BEFORE_REMOVAL)
        } finally {
            synchronized(this) { authorizedAt = null; prepared = null }
            executing.compareAndSet(this, null)
        }
    }

    @Synchronized
    private fun authorizationProblem(): RemovalStep? = when {
        cancelled -> CANCELLED_WITHOUT_CHANGES
        !fresh() -> EXPIRED
        else -> null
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

    /** Only a JVM test backend exists. Production cannot enter this method. */
    private fun execute(
        initial: OwnerSnapshot,
        backend: OwnerRemovalPlatform,
        previous: RecoveryCheckpoint?,
        action: RecoveryAction?,
    ): RemovalStep {
        val store = requireNotNull(checkpoints)
        val plan = OwnerRemovalPolicyRegistry.plan(initial, backend.handlers)
        var saved = previous
        var consumed = false

        fun persist(next: RecoveryCheckpoint?) {
            try {
                store.replace(saved, next)
                saved = next
            } catch (failure: Exception) {
                throw CheckpointFailure(failure)
            }
        }

        fun checkpoint() = requireNotNull(saved)
        fun readExpected() = check(diagnostics.inspect() == checkpoint().expected())
        fun permit(): RemovalStep? {
            if (consumed) return null
            val denied = consume()
            if (denied == null) consumed = true
            return denied
        }

        // Reconcile an interrupted intent only after a new successful confirmation, not on startup.
        // The normalized state is limited to the exact before/after snapshots of that one intent.
        fun reconcile(): RecoveryCondition {
            val result = RecoveryPlanner.assess(checkpoint(), diagnostics.inspect())
            if (result.condition == RecoveryCondition.MATCHED && result.normalized != saved) {
                persist(requireNotNull(result.normalized))
            }
            return result.condition
        }

        fun rollback(): RemovalStep {
            if (reconcile() != RecoveryCondition.MATCHED) return RECOVERY_REQUIRED
            for (policy in checkpoint().released.asReversed()) {
                if (previous != null && isCancelled()) return RECOVERY_REQUIRED
                val handler = plan.first { it.policy == policy }
                readExpected()
                record(ROLLING_BACK, policy)
                persist(checkpoint().copy(intent = RecoveryIntent(RecoveryMutation.RESTORE, policy)))
                readExpected()
                permit()?.let { return it }
                val before = initial.state(policy)
                handler.restore(before)
                val verified = checkpoint().verifiedIntent()
                check(diagnostics.inspect() == verified.expected() && handler.verify(before))
                persist(verified)
                record(POLICY_RESTORED, policy)
            }
            check(diagnostics.inspect() == initial)
            // Even a no-op recovery dismissal requires an explicit, fresh authorization.
            if (previous != null) permit()?.let { return it }
            persist(null)
            return CANCELLED
        }

        try {
            if (previous != null) {
                // Check the deadline before changing durable recovery metadata. No old grant is reused.
                authorizationProblem()?.let { return it }
                if (reconcile() != RecoveryCondition.MATCHED) return RECOVERY_REQUIRED
                if (action == RecoveryAction.ROLLBACK) return rollback()
            } else {
                // Prepare is a read-only contract. In production, exact module snapshots
                // (not merely enum states) must be implemented and verified separately.
                for (handler in plan) handler.prepare(initial.state(handler.policy))
                persist(RecoveryCheckpoint(id, initial))
            }
            for (handler in plan.filterNot { it.policy in checkpoint().released }) {
                readExpected()
                if (previous != null) handler.prepare(initial.state(handler.policy))
                record(RELEASING_POLICIES, handler.policy)
                readExpected()
                persist(checkpoint().copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, handler.policy)))
                readExpected()
                permit()?.let { denied ->
                    // This process knows the first mutation has not been issued.
                    if (previous == null && checkpoint().released.isEmpty() && diagnostics.inspect() == initial) persist(null)
                    return denied
                }
                check(!isCancelled())
                handler.release()
                val verified = checkpoint().verifiedIntent()
                check(diagnostics.inspect() == verified.expected() && handler.verify(PolicyState.INACTIVE))
                persist(verified)
                record(POLICY_VERIFIED, handler.policy)
            }
            record(VERIFYING_PRECONDITIONS)
            readExpected()
            check(OwnerRemovalPolicyRegistry.active(checkpoint().expected()).isEmpty())
            record(COMMITTING_OWNER_REMOVAL)
            readExpected()
            persist(checkpoint().copy(intent = RecoveryIntent(RecoveryMutation.COMMIT_OWNER)))
            readExpected()
            val denied = synchronized(this) {
                val result = permit()
                if (result == null && !cancelled) {
                    irreversible = true
                    step = COMMITTING_OWNER_REMOVAL
                    null
                } else result ?: CANCELLED_WITHOUT_CHANGES
            }
            if (denied != null) {
                // No commit call has taken place. Remove only this known unissued intent.
                persist(checkpoint().copy(intent = null))
                if (checkpoint().released.isEmpty() && previous == null) {
                    persist(null)
                    return denied
                }
                if (consumed) return rollback()
                return denied
            }
        } catch (_: CheckpointFailure) {
            // A failed acknowledgement may still have reached disk. Never guess or write again.
            return RECOVERY_REQUIRED
        } catch (failure: Exception) {
            return try {
                if (!diagnostics.inspect().assigned) return EXTERNAL_OWNER_LOSS
                if (saved == null) return if (failure is JournalFailure) JOURNAL_ERROR else FAILED_BEFORE_REMOVAL
                if (failure is JournalFailure) {
                    if (previous == null && checkpoint().released.isEmpty() && checkpoint().intent == null &&
                        diagnostics.inspect() == initial) {
                        persist(null)
                        return JOURNAL_ERROR
                    }
                    return RECOVERY_REQUIRED
                }
                // A failed/cancelled recovery itself must use a fresh attempt, not recursively retry.
                if (previous != null) return RECOVERY_REQUIRED
                val hadWrites = checkpoint().released.isNotEmpty() || checkpoint().intent != null
                if (checkpoint().intent?.mutation == RecoveryMutation.COMMIT_OWNER) {
                    // The call is known unissued in this catch, so do not mark it as attempted.
                    persist(checkpoint().copy(intent = null))
                }
                val result = rollback()
                if (result != CANCELLED) result else when {
                    !isCancelled() -> FAILED_BEFORE_REMOVAL
                    hadWrites -> CANCELLED
                    else -> CANCELLED_WITHOUT_CHANGES
                }
            } catch (_: Exception) {
                RECOVERY_REQUIRED
            }
        }

        // An issued commit is never retried, even when it throws or the process dies.
        try {
            backend.removeOwner()
        } catch (_: Exception) {
            // Resolve the uncertain outcome only by observing the system.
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
                    } -> PARTIAL_COMPLETION
                else -> {
                    persist(null)
                    COMPLETED
                }
            }
        } catch (_: Exception) {
            if (after.assigned) RECOVERY_REQUIRED else PARTIAL_COMPLETION
        }
    }

    @Synchronized private fun isCancelled() = cancelled
}
