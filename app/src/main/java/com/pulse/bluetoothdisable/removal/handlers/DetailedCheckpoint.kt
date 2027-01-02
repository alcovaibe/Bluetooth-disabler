package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import java.util.UUID

internal enum class DetailedDirection { RELEASE, RESTORE }
internal enum class DetailedRecoveryStatus { BEFORE_INTENT, AFTER_INTENT, MATCHED, DIVERGED, OWNER_LOST }

/** The plan is regenerated only by this version's deterministic planner, never from arbitrary commands. */
internal data class DetailedCheckpoint(
    val operationId: String,
    val initial: DetailedPolicyInventory,
    val completed: Int = 0,
    val intent: DetailedDirection? = null,
    val finalization: PermissionFinalization? = null,
    val planRevision: Int = 2,
) {
    val plan get() = PreparedPolicyHandlers.prepare(initial, includeManagedGrant = planRevision >= 2)
    init {
        require(planRevision in 1..2)
        require(UUID.fromString(operationId).toString() == operationId)
        require(completed in 0..plan.changes.size)
        require(intent != DetailedDirection.RELEASE || completed < plan.changes.size)
        require(intent != DetailedDirection.RESTORE || completed > 0)
        require(finalization == null || intent == null && completed == plan.changes.size)
    }

    fun expected(prefix: Int = completed): DetailedPolicyInventory {
        require(prefix in 0..plan.changes.size)
        val details = initial.details.toMutableMap()
        plan.changes.take(prefix).forEach {
            check(details[it.policy] == it.before)
            details[it.policy] = it.after
        }
        return DetailedPolicyInventory(details.toMap())
    }

    fun nextPrefix(): Int = when (intent) {
        DetailedDirection.RELEASE -> completed + 1
        DetailedDirection.RESTORE -> completed - 1
        null -> completed
    }

    fun assess(actual: DetailedPolicyInventory?): DetailedRecoveryStatus = when {
        actual == null -> DetailedRecoveryStatus.OWNER_LOST
        intent == null && actual == expected() -> DetailedRecoveryStatus.MATCHED
        intent != null && actual == expected() -> DetailedRecoveryStatus.BEFORE_INTENT
        intent != null && actual == expected(nextPrefix()) -> DetailedRecoveryStatus.AFTER_INTENT
        else -> DetailedRecoveryStatus.DIVERGED
    }

    override fun toString() = "DetailedCheckpoint(redacted)"
}

internal interface DetailedCheckpointStore {
    fun read(): DetailedCheckpoint?
    fun replace(expected: DetailedCheckpoint?, next: DetailedCheckpoint?)
}

/** No production caller is connected in this stage. All operations require a fresh external proof. */
internal class DetailedRecoveryExecutor(
    private val store: DetailedCheckpointStore,
    private val port: PreparedPolicyPort,
    private val bootCount: () -> Int?,
    private val elapsed: () -> Long,
) {
    private fun actual(): DetailedPolicyInventory? {
        if (!port.assigned()) return null
        val details = OwnerPolicy.entries.associateWith(port::read)
        return if (port.assigned()) DetailedPolicyInventory(details) else null
    }

    fun inspect(record: DetailedCheckpoint): DetailedRecoveryStatus = PolicyTransactions.serialized {
        check(store.read() == record)
        if (record.finalization != null) {
            if (port.assigned()) DetailedRecoveryStatus.DIVERGED else DetailedRecoveryStatus.OWNER_LOST
        } else record.assess(actual())
    }

    fun begin(id: String, initial: DetailedPolicyInventory, authorized: () -> Boolean): DetailedCheckpoint =
        checkNotNull(PolicyTransactions.tryExclusive {
            check(authorized() && store.read() == null && actual() == initial)
            val record = DetailedCheckpoint(id, initial)
            // Refuse non-restorable exceptions and unsupported steps before any write.
            check(record.plan.changes.all { change ->
                port.supports(change) && port.supports(change.inverse()) &&
                    (change.before as? MicrophoneDetail)?.exception?.let {
                        it.kind == ExceptionKind.TIMED && it.bootCount != null &&
                            it.bootCount == bootCount() && elapsed() in 0L until it.elapsedDeadline
                    } != false
            })
            check(authorized())
            store.replace(null, record)
            record
        })

    /** Resolve at most one ambiguous step, then execute at most one next step.
     * Each call rechecks the full inventory, including untouched policies.
     */
    fun advance(id: String, direction: DetailedDirection, authorized: () -> Boolean): DetailedCheckpoint =
        checkNotNull(PolicyTransactions.tryExclusive {
            check(authorized())
            var record = checkNotNull(store.read())
            check(record.operationId == id && record.finalization == null)
            when (record.assess(actual())) {
                DetailedRecoveryStatus.MATCHED -> Unit
                DetailedRecoveryStatus.BEFORE_INTENT, DetailedRecoveryStatus.AFTER_INTENT -> {
                    val status = record.assess(actual())
                    check(status == DetailedRecoveryStatus.BEFORE_INTENT || status == DetailedRecoveryStatus.AFTER_INTENT)
                    val resolved = record.copy(completed = if (status == DetailedRecoveryStatus.AFTER_INTENT)
                        record.nextPrefix() else record.completed, intent = null)
                    check(authorized())
                    store.replace(record, resolved)
                    record = resolved
                }
                else -> error("Recovery state cannot be proved")
            }
            if (direction == DetailedDirection.RELEASE && record.completed == record.plan.changes.size ||
                direction == DetailedDirection.RESTORE && record.completed == 0) return@tryExclusive record
            val forward = record.plan.changes[if (direction == DetailedDirection.RELEASE) record.completed else record.completed - 1]
            val mutation = if (direction == DetailedDirection.RELEASE) forward else forward.inverse()
            check(port.supports(mutation))
            val pending = record.copy(intent = direction)
            val handler = CheckedPolicyHandler(port, object : PreparedChangeJournal {
                override fun intent(change: PolicyChange) {
                    check(change == mutation && authorized() && actual() == record.expected())
                    store.replace(record, pending)
                }

                override fun verified(change: PolicyChange) {
                    check(change == mutation && actual() == pending.expected(pending.nextPrefix()))
                    store.replace(pending, pending.copy(completed = pending.nextPrefix(), intent = null))
                }
            })
            val permitWrite = { authorized() && store.read() == pending && actual() == record.expected() }
            if (direction == DetailedDirection.RELEASE) handler.execute(mutation, permitWrite)
            else handler.executeRollback(forward, bootCount(), elapsed, permitWrite)
            checkNotNull(store.read())
        })

    /** Never clear a fully released checkpoint here: permission/owner finalization is separate. */
    fun finishRestored(id: String, authorized: () -> Boolean): Boolean =
        PolicyTransactions.tryExclusive {
            val record = checkNotNull(store.read())
            check(authorized() && record.operationId == id && record.completed == 0 &&
                record.intent == null && record.finalization == null && actual() == record.initial)
            store.replace(record, null)
            true
        } ?: false
}
