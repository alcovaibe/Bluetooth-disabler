package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState

/** Closed operations: no radio toggle, foreign policy, arbitrary setting or data reset. */
internal enum class PolicyChangeKind {
    OWNER_RESTRICTION, CAMERA_DISABLED, MICROPHONE_RESTRICTION, MICROPHONE_EXCEPTION,
    CHROME_BLOCKLIST, CHROME_JOURNAL, LAUNCHER_ALIAS, LAUNCHER_PREFERENCE, COVER_METADATA, BLUETOOTH_GRANT_UNFIX,
}

internal data class PolicyChange internal constructor(
    val kind: PolicyChangeKind,
    val before: PolicyDetail,
    val after: PolicyDetail,
) {
    init { require(before.policy == after.policy && before != after) }
    val policy get() = before.policy
    fun inverse() = copy(before = after, after = before)
    override fun toString() = "PolicyChange($policy, $kind)"
}

internal data class PreparedPolicyPlan(
    val inventory: DetailedPolicyInventory,
    val changes: List<PolicyChange>,
    val permissionFinalizationRequired: Boolean,
) {
    fun rollback(): List<PolicyChange> = changes.asReversed().map(PolicyChange::inverse)
    override fun toString() = "PreparedPolicyPlan(redacted)"
}

/**
 * Exact typed release/restore plans. No Android mutator is reachable from this registry.
 * In particular, never call the normal enable/disable, Cover reset or Chrome refresh paths.
 */
internal object PreparedPolicyHandlers {
    fun prepare(inventory: DetailedPolicyInventory, includeManagedGrant: Boolean = false): PreparedPolicyPlan {
        val changes = mutableListOf<PolicyChange>()
        for (policy in OwnerPolicy.entries) {
            when (val detail = inventory.details.getValue(policy)) {
                is RestrictionDetail -> restriction(detail, changes)
                is MicrophoneDetail -> microphone(detail, changes)
                is ChromeDetail -> chrome(detail, changes)
                is CoverDetail -> cover(detail, changes)
                is BluetoothGrantDetail -> if (includeManagedGrant && detail.state == PolicyState.ACTIVE) {
                    changes += PolicyChange(PolicyChangeKind.BLUETOOTH_GRANT_UNFIX, detail, detail.copy(state = PolicyState.INACTIVE))
                } else Unit
            }
        }
        val grant = inventory.details.getValue(OwnerPolicy.BLUETOOTH_GRANT) as BluetoothGrantDetail
        return PreparedPolicyPlan(inventory, changes.toList(), grant.state == PolicyState.ACTIVE || grant.runtimeGranted)
    }

    private fun restriction(detail: RestrictionDetail, changes: MutableList<PolicyChange>) {
        require(detail.policy != OwnerPolicy.MICROPHONE)
        require(detail.state != PolicyState.TEMPORARY)
        if (detail.state != PolicyState.ACTIVE) return
        require(detail.scope != OwnedScope.BOTH)
        if (detail.policy in setOf(OwnerPolicy.BLUETOOTH, OwnerPolicy.WIFI, OwnerPolicy.LOCATION)) {
            require(detail.radio in setOf(RadioState.ON, RadioState.OFF, RadioState.NOT_PRESENT))
        }
        val kind = if (detail.policy == OwnerPolicy.CAMERA) PolicyChangeKind.CAMERA_DISABLED else PolicyChangeKind.OWNER_RESTRICTION
        changes += PolicyChange(kind, detail, detail.copy(state = PolicyState.INACTIVE, scope = OwnedScope.NONE))
    }

    private fun microphone(detail: MicrophoneDetail, changes: MutableList<PolicyChange>) {
        require(detail.restriction.scope != OwnedScope.BOTH)
        if (detail.restriction.state == PolicyState.ACTIVE) {
            val after = detail.copy(restriction = detail.restriction.copy(state = PolicyState.INACTIVE, scope = OwnedScope.NONE))
            changes += PolicyChange(PolicyChangeKind.MICROPHONE_RESTRICTION, detail, after)
        }
        if (detail.exception != null) {
            // Journal and alarm cancellation are one logical phase; an Android adapter must
            // split/qualify its actual writes before live use. No new temporary exception.
            changes += PolicyChange(PolicyChangeKind.MICROPHONE_EXCEPTION, detail,
                detail.copy(restriction = detail.restriction.copy(state = PolicyState.INACTIVE), exception = null))
        }
    }

    private fun chrome(detail: ChromeDetail, changes: MutableList<PolicyChange>) {
        val settings = detail.settings
        val list = detail.blocklist
        require(settings.owned.all { owned -> list.entries.count { it == owned } == 1 })
        require(!settings.createdKey || list.format != BlocklistFormat.ABSENT)
        val remaining = list.entries.filterNot { it in settings.owned }
        val targetList = when {
            settings.createdKey && remaining.isEmpty() -> ChromeBlocklist(BlocklistFormat.ABSENT, emptyList())
            remaining == list.entries -> list
            list.format == BlocklistFormat.STRING_ARRAY -> ChromeBlocklist(BlocklistFormat.STRING_ARRAY, remaining)
            else -> ChromeBlocklist(BlocklistFormat.JSON_STRING, remaining, jsonArray(remaining))
        }
        var current = detail
        if (targetList != list) {
            val after = current.copy(blocklist = targetList)
            changes += PolicyChange(PolicyChangeKind.CHROME_BLOCKLIST, current, after)
            current = after
        }
        val targetSettings = settings.copy(enabled = false, owned = emptySet(), createdKey = false)
        if (targetSettings != settings) {
            changes += PolicyChange(PolicyChangeKind.CHROME_JOURNAL, current, current.copy(settings = targetSettings))
        }
    }

    private fun cover(detail: CoverDetail, changes: MutableList<PolicyChange>) {
        // Do not discard an unjournaled or incomplete transition. The raw original
        // metadata is retained in the plan, never interpreted as an authorization.
        require(detail.pending == null || detail.opaqueRollback != null)
        var current = detail
        // Restore a normal launcher first. On older Android, each alias is a separate step.
        val ordinary = listOf(LauncherStyle.DEFAULT) + LauncherStyle.entries.filter { it != LauncherStyle.DEFAULT }
        for (alias in ordinary) {
            val target = if (alias == LauncherStyle.DEFAULT) AliasState.ENABLED else AliasState.DISABLED
            val existing = current.aliases.getValue(alias)
            // Default manifest settings already provide the right effective state.
            val enabled = existing == AliasState.ENABLED || existing == AliasState.DEFAULT && alias.enabledByDefault
            if (enabled == (alias == LauncherStyle.DEFAULT)) continue
            val after = current.copy(aliases = current.aliases + (alias to target))
            changes += PolicyChange(PolicyChangeKind.LAUNCHER_ALIAS, current, after)
            current = after
        }
        if (current.preferred != null && current.preferred != LauncherStyle.DEFAULT) {
            val after = current.copy(preferred = LauncherStyle.DEFAULT)
            changes += PolicyChange(PolicyChangeKind.LAUNCHER_PREFERENCE, current, after)
            current = after
        }
        val target = current.copy(active = current.active?.let { CoverMode.DEFAULT } ?: if (current.pending != null) CoverMode.DEFAULT else null,
            pending = null, opaqueRollback = null)
        if (target != current) changes += PolicyChange(PolicyChangeKind.COVER_METADATA, current, target)
    }

    /** Deterministic JSON string-list representation; exact original text survives in before. */
    private fun jsonArray(entries: List<String>): String = entries.joinToString(",", "[", "]") { entry ->
        buildString {
            append('"')
            for (c in entry) when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                else -> if (c.code < 32 || c.code in 0xD800..0xDFFF) append("\\u").append(c.code.toString(16).padStart(4, '0')) else append(c)
            }
            append('"')
        }
    }
}

/** The state-specific writer is deliberately only a contract in this PR. */
internal interface PreparedPolicyPort {
    fun assigned(): Boolean
    fun supports(change: PolicyChange): Boolean = true
    fun read(policy: OwnerPolicy): PolicyDetail
    fun apply(change: PolicyChange)
}

/** A real implementation must durably persist exact per-step intent/result, not enum-only v1. */
internal interface PreparedChangeJournal {
    fun intent(change: PolicyChange)
    fun verified(change: PolicyChange)
}

/** Execute one verified step; never guess whether a throwing port call has taken effect. */
internal class CheckedPolicyHandler(
    private val port: PreparedPolicyPort,
    private val journal: PreparedChangeJournal,
) {
    fun execute(change: PolicyChange, authorized: () -> Boolean) {
        check((change.after as? MicrophoneDetail)?.exception == null)
        applyVerified(change, authorized)
    }

    fun executeRollback(forward: PolicyChange, bootCount: Int?, elapsed: () -> Long, authorized: () -> Boolean) {
        check(canRollback(forward, bootCount, elapsed()))
        applyVerified(forward.inverse()) { authorized() && canRollback(forward, bootCount, elapsed()) }
    }

    private fun applyVerified(change: PolicyChange, authorized: () -> Boolean) {
        check(port.assigned() && port.read(change.policy) == change.before)
        journal.intent(change)
        check(authorized())
        check(port.assigned() && port.read(change.policy) == change.before)
        port.apply(change)
        check(port.assigned() && port.read(change.policy) == change.after)
        journal.verified(change)
    }

    /** Reject an old temporary unblocking rather than rearming it after reboot or expiry. */
    fun canRollback(change: PolicyChange, bootCount: Int?, elapsed: Long): Boolean {
        val exception = (change.before as? MicrophoneDetail)?.exception ?: return true
        // Caller passes the forward change. Only rollback may reintroduce the old exception.
        return exception.kind == ExceptionKind.TIMED && bootCount != null &&
            bootCount == exception.bootCount && elapsed >= 0 && elapsed < exception.elapsedDeadline
    }
}
