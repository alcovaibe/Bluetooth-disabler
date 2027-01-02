package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.policy.PolicyTransactions

internal enum class PermissionPhase { OWNER_INTENT, OWNER_LOST, REVOKE_INTENT, MANUAL_REQUIRED, VERIFIED }
internal data class PermissionFinalization(
    val phase: PermissionPhase,
    val requested: Set<String> = emptySet(),
) {
    init {
        require(requested.size <= 128 && requested.all { it.length in 1..256 && it.all { c ->
            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '_'
        } })
        require(phase != PermissionPhase.OWNER_INTENT || requested.isEmpty())
    }
    fun canFollow(before: PermissionFinalization?): Boolean = when (before?.phase) {
        null -> phase == PermissionPhase.OWNER_INTENT
        PermissionPhase.OWNER_INTENT -> phase == PermissionPhase.OWNER_LOST
        PermissionPhase.OWNER_LOST -> phase in setOf(PermissionPhase.REVOKE_INTENT, PermissionPhase.MANUAL_REQUIRED, PermissionPhase.VERIFIED)
        PermissionPhase.REVOKE_INTENT, PermissionPhase.MANUAL_REQUIRED ->
            phase == PermissionPhase.VERIFIED || phase == PermissionPhase.REVOKE_INTENT || phase == PermissionPhase.MANUAL_REQUIRED
        PermissionPhase.VERIFIED -> false
    }
}

internal enum class PermissionOutcome { OWNER_STILL_ASSIGNED, AWAITING_REVOKE, MANUAL_REQUIRED, REVOKE_SCHEDULED, VERIFIED, UNKNOWN }

internal interface PermissionFinalizationPort {
    fun assigned(): Boolean
    fun runtimeGrants(): Set<String>
    fun fixedPermissions(): Set<String>
    fun supportsSelfRevocation(): Boolean
    fun scheduleSelfRevocation(permissions: Set<String>)
}

/** Future owner-boundary integration. This class never calls owner removal or kills the process.
 * A stored owner intent is not authority for replaying an irreversible owner call.
 */
internal class PermissionFinalizer(
    private val store: DetailedCheckpointStore,
    private val port: PermissionFinalizationPort,
) {
    fun prepareOwnerIntent(id: String, releasedVerified: () -> Boolean, authorized: () -> Boolean) =
        checkNotNull(PolicyTransactions.tryExclusive {
            val current = checkNotNull(store.read())
            check(current.operationId == id && current.completed == current.plan.changes.size &&
                current.intent == null && current.finalization == null && port.assigned() &&
                authorized() && releasedVerified() && port.fixedPermissions().isEmpty())
            check(authorized())
            current.copy(finalization = PermissionFinalization(PermissionPhase.OWNER_INTENT)).also {
                store.replace(current, it)
            }
        })

    /** Read-only inspection is safe after restart; no new authorization is inferred. */
    fun inspect(id: String): PermissionOutcome = try {
        val record = checkNotNull(store.read())
        check(record.operationId == id && record.finalization != null)
        if (port.assigned()) PermissionOutcome.OWNER_STILL_ASSIGNED
        else if (port.runtimeGrants().isEmpty()) PermissionOutcome.VERIFIED
        else when (record.finalization.phase) {
            PermissionPhase.REVOKE_INTENT -> PermissionOutcome.REVOKE_SCHEDULED
            PermissionPhase.MANUAL_REQUIRED -> PermissionOutcome.MANUAL_REQUIRED
            PermissionPhase.VERIFIED -> PermissionOutcome.UNKNOWN
            else -> PermissionOutcome.AWAITING_REVOKE
        }
    } catch (_: Exception) { PermissionOutcome.UNKNOWN }

    /** Explicit fresh authorization for every request, including retry after process death. */
    fun advance(id: String, authorized: () -> Boolean): PermissionOutcome =
        PolicyTransactions.tryExclusive {
            check(authorized())
            var record = checkNotNull(store.read())
            check(record.operationId == id && record.finalization != null)
            if (port.assigned()) return@tryExclusive PermissionOutcome.OWNER_STILL_ASSIGNED
            fun save(state: PermissionFinalization) {
                val next = record.copy(finalization = state)
                store.replace(record, next)
                record = next
            }
            if (record.finalization?.phase == PermissionPhase.OWNER_INTENT) {
                check(authorized())
                save(PermissionFinalization(PermissionPhase.OWNER_LOST, port.runtimeGrants()))
            }
            val grants = port.runtimeGrants()
            if (grants.isEmpty()) {
                if (record.finalization?.phase != PermissionPhase.VERIFIED) {
                    check(authorized())
                    save(PermissionFinalization(PermissionPhase.VERIFIED))
                }
                return@tryExclusive PermissionOutcome.VERIFIED
            }
            if (record.finalization?.phase == PermissionPhase.VERIFIED) return@tryExclusive PermissionOutcome.UNKNOWN
            if (!port.supportsSelfRevocation()) {
                check(authorized())
                save(PermissionFinalization(PermissionPhase.MANUAL_REQUIRED, grants))
                return@tryExclusive PermissionOutcome.MANUAL_REQUIRED
            }
            check(authorized())
            save(PermissionFinalization(PermissionPhase.REVOKE_INTENT, grants))
            check(authorized() && !port.assigned() && port.runtimeGrants() == grants)
            port.scheduleSelfRevocation(grants)
            // API 33+ revocation is asynchronous. Never equate a returned call with success.
            PermissionOutcome.REVOKE_SCHEDULED
        } ?: PermissionOutcome.UNKNOWN
}
