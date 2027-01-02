package com.pulse.bluetoothdisable.removal

internal enum class OwnerPolicy {
    BLUETOOTH, CAMERA, MICROPHONE, LOCATION, WIFI, CHROME, COVER, BLUETOOTH_GRANT,
}

internal enum class PolicyState { ACTIVE, INACTIVE, TEMPORARY, UNSUPPORTED, UNKNOWN }

internal data class OwnerSnapshot(
    val assigned: Boolean,
    val policies: Map<OwnerPolicy, PolicyState>,
    val runtimeGrants: Set<String> = emptySet(),
    val unknownPolicies: Boolean = false,
    val runtimeGrantsKnown: Boolean = true,
) {
    fun state(policy: OwnerPolicy) = policies[policy] ?: PolicyState.UNKNOWN
}

internal fun interface OwnerDiagnostics {
    fun inspect(): OwnerSnapshot
}

internal enum class RemovalStep {
    IDLE, DIAGNOSTICS, BLOCKED, AWAITING_AUTH, AUTHENTICATING, AUTH_FAILED,
    AWAITING_CONFIRMATION, EXPIRED, PREPARING, PREVIEW_COMPLETE,
    RELEASING_POLICIES, POLICY_VERIFIED, VERIFYING_PRECONDITIONS,
    COMMITTING_OWNER_REMOVAL, VERIFYING_OWNER_STATUS, COMPLETED,
    CANCELLED_WITHOUT_CHANGES, ROLLING_BACK, POLICY_RESTORED, CANCELLED,
    FAILED_BEFORE_REMOVAL, RECOVERY_REQUIRED, EXTERNAL_OWNER_LOSS,
    PARTIAL_COMPLETION, BUSY, JOURNAL_ERROR,
}

internal data class RemovalEvent(
    val operationId: String,
    val step: RemovalStep,
    val policy: OwnerPolicy? = null,
)

internal fun interface RemovalJournal {
    fun append(event: RemovalEvent)
}

/** The implementation owns the system prompt and verifies the operation-bound proof. */
internal fun interface RemovalAuthentication {
    fun authenticate(challenge: ByteArray, result: (Boolean) -> Unit): Boolean
}

/** No mutation handler or owner operation is implemented by Android in stage I. */
internal interface RemovalPolicyHandler {
    val policy: OwnerPolicy
    fun prepare(initial: PolicyState)
    fun release()
    fun verify(expected: PolicyState): Boolean
    fun restore(initial: PolicyState)
}

internal interface OwnerRemovalPlatform {
    val handlers: List<RemovalPolicyHandler>
    fun removeOwner()
}

/** Enumerate every reviewed policy explicitly. A new enum value is blocked until registered. */
internal object OwnerRemovalPolicyRegistry {
    val policies = listOf(
        OwnerPolicy.BLUETOOTH, OwnerPolicy.CAMERA, OwnerPolicy.MICROPHONE,
        OwnerPolicy.LOCATION, OwnerPolicy.WIFI, OwnerPolicy.CHROME,
        OwnerPolicy.COVER, OwnerPolicy.BLUETOOTH_GRANT,
    )

    fun accepts(snapshot: OwnerSnapshot): Boolean =
        snapshot.assigned && snapshot.runtimeGrantsKnown && !snapshot.unknownPolicies &&
            policies.toSet() == OwnerPolicy.entries.toSet() &&
            snapshot.policies.keys == policies.toSet() &&
            policies.all { snapshot.state(it) != PolicyState.UNKNOWN }

    fun active(snapshot: OwnerSnapshot) = policies.filter {
        when (snapshot.state(it)) {
            PolicyState.ACTIVE, PolicyState.TEMPORARY -> true
            else -> false
        }
    }

    fun plan(snapshot: OwnerSnapshot, handlers: List<RemovalPolicyHandler>): List<RemovalPolicyHandler> {
        require(accepts(snapshot))
        val byPolicy = handlers.associateBy { it.policy }
        require(byPolicy.size == handlers.size)
        // Even inactive/unsupported entries must have an explicit handler contract.
        require(byPolicy.keys == policies.toSet())
        return active(snapshot).map { byPolicy.getValue(it) }
    }
}
