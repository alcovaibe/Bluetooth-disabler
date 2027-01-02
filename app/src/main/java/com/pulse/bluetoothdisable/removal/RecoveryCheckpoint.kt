package com.pulse.bluetoothdisable.removal

import java.util.UUID

/** Durable metadata, never a proof of authentication or a complete module rollback snapshot. */
internal enum class RecoveryMutation { RELEASE, RESTORE, COMMIT_OWNER }
internal enum class RecoveryAction { CONTINUE, ROLLBACK }

internal data class RecoveryIntent(val mutation: RecoveryMutation, val policy: OwnerPolicy? = null)

internal data class RecoveryCheckpoint(
    val operationId: String,
    val initial: OwnerSnapshot,
    val released: List<OwnerPolicy> = emptyList(),
    val intent: RecoveryIntent? = null,
) {
    init {
        require(operationId.length == 36 && UUID.fromString(operationId).toString() == operationId)
        require(OwnerRemovalPolicyRegistry.accepts(initial))
        val active = OwnerRemovalPolicyRegistry.active(initial)
        require(released == active.take(released.size))
        intent?.let {
            when (it.mutation) {
                RecoveryMutation.RELEASE -> require(it.policy != null && it.policy == active.getOrNull(released.size))
                RecoveryMutation.RESTORE -> require(it.policy != null && it.policy == released.lastOrNull())
                RecoveryMutation.COMMIT_OWNER -> require(it.policy == null && released == active)
            }
        }
    }

    fun expected(): OwnerSnapshot = initial.copy(
        policies = initial.policies + released.associateWith { PolicyState.INACTIVE },
    )

    fun verifiedIntent(): RecoveryCheckpoint {
        val pending = requireNotNull(intent)
        val next = when (pending.mutation) {
            RecoveryMutation.RELEASE -> released + requireNotNull(pending.policy)
            RecoveryMutation.RESTORE -> released.dropLast(1)
            RecoveryMutation.COMMIT_OWNER -> error("Commit cannot be replayed")
        }
        return copy(released = next, intent = null)
    }
}

internal interface RecoveryCheckpointStore {
    /** Null only when absence is established. Unreadable/invalid storage must throw. */
    fun read(): RecoveryCheckpoint?

    /** Compare-and-replace; null next clears only the specified verified record. */
    fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?)
}

internal enum class RecoveryCondition { MATCHED, OWNER_LOST, AMBIGUOUS, COMMIT_UNCERTAIN }
internal data class RecoveryAssessment(
    val condition: RecoveryCondition,
    val normalized: RecoveryCheckpoint? = null,
)

/** Pure reconciliation: no automatic mutation, checkpoint write or resumption on startup. */
internal object RecoveryPlanner {
    fun assess(saved: RecoveryCheckpoint, observed: OwnerSnapshot): RecoveryAssessment {
        if (!observed.assigned) return RecoveryAssessment(RecoveryCondition.OWNER_LOST)
        if (!OwnerRemovalPolicyRegistry.accepts(observed)) return RecoveryAssessment(RecoveryCondition.AMBIGUOUS)
        // The commit call may have been issued even if the current read still says assigned.
        // Never repeat or rollback this ambiguous boundary automatically.
        if (saved.intent?.mutation == RecoveryMutation.COMMIT_OWNER) {
            return RecoveryAssessment(RecoveryCondition.COMMIT_UNCERTAIN)
        }
        if (observed == saved.expected()) {
            return RecoveryAssessment(RecoveryCondition.MATCHED, saved.copy(intent = null))
        }
        if (saved.intent != null) {
            val applied = saved.verifiedIntent()
            if (observed == applied.expected()) return RecoveryAssessment(RecoveryCondition.MATCHED, applied)
        }
        return RecoveryAssessment(RecoveryCondition.AMBIGUOUS)
    }
}
