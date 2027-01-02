package com.pulse.bluetoothdisable.removal.handlers

import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.domainblocker.DomainRule
import com.pulse.bluetoothdisable.domainblocker.DomainSettings
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState
import org.junit.Assert.*
import org.junit.Test

class PreparedPolicyHandlersTest {
    private fun restriction(policy: OwnerPolicy, active: Boolean = false, radio: RadioState = RadioState.NOT_APPLICABLE) =
        RestrictionDetail(policy, if (active) PolicyState.ACTIVE else PolicyState.INACTIVE,
            if (active) OwnedScope.LEGACY_ADMIN else OwnedScope.NONE, radio)

    private val rules = listOf(DomainRule("owned.example"))
    private val chrome = ChromeDetail(DomainSettings(true, rules, setOf("owned.example")),
        ChromeBlocklist(BlocklistFormat.JSON_STRING, listOf("foreign", "owned.example", "foreign"),
            "[ \"foreign\", \"owned.example\", \"foreign\" ]"), "a".repeat(64))

    private val cover = CoverDetail(CoverMode.NOTES, null, null, LauncherStyle.NOTES,
        LauncherStyle.entries.associateWith {
            when (it) {
                LauncherStyle.DEFAULT -> AliasState.DISABLED
                LauncherStyle.NOTES -> AliasState.ENABLED
                else -> AliasState.DEFAULT
            }
        })

    private val microphone = MicrophoneDetail(restriction(OwnerPolicy.MICROPHONE, true), MicrophoneMode.TIMED, 60, null)

    private fun plan(vararg replacement: PolicyDetail): PreparedPolicyPlan {
        val details = listOf(
            restriction(OwnerPolicy.BLUETOOTH, true, RadioState.OFF),
            restriction(OwnerPolicy.CAMERA, true),
            microphone,
            restriction(OwnerPolicy.LOCATION, true, RadioState.ON),
            restriction(OwnerPolicy.WIFI, true, RadioState.OFF),
            chrome, cover, BluetoothGrantDetail(PolicyState.ACTIVE, true),
        ).associateBy { it.policy } + replacement.associateBy { it.policy }
        return PreparedPolicyHandlers.prepare(DetailedPolicyInventory(details))
    }

    @Test fun ownRestrictionsPreserveRadioAndDeferGrant() {
        val p = plan()
        val restrictions = p.changes.filter { it.before is RestrictionDetail }
        assertEquals(4, restrictions.size)
        for (change in restrictions) {
            val before = change.before as RestrictionDetail
            val after = change.after as RestrictionDetail
            assertEquals(before.radio, after.radio)
            assertEquals(OwnedScope.NONE, after.scope)
            assertEquals(PolicyState.INACTIVE, after.state)
        }
        assertTrue(p.permissionFinalizationRequired)
        assertFalse(p.changes.any { it.policy == OwnerPolicy.BLUETOOTH_GRANT })
    }

    @Test fun chromePreservesForeignDuplicatesAndRestoresOriginalRepresentation() {
        val p = plan()
        val edits = p.changes.filter { it.policy == OwnerPolicy.CHROME }
        assertEquals(2, edits.size)
        val after = edits.last().after as ChromeDetail
        assertEquals(listOf("foreign", "foreign"), after.blocklist.entries)
        assertEquals("[\"foreign\",\"foreign\"]", after.blocklist.rawJson)
        assertEquals(rules, after.settings.rules)
        assertEquals(chrome.otherSettingsDigest, after.otherSettingsDigest)
        assertFalse(after.settings.enabled)
        assertEquals(chrome, p.rollback().last { it.policy == OwnerPolicy.CHROME }.after)
        assertFalse(p.toString().contains("owned.example"))
    }

    @Test fun rejectsAmbiguousOwnershipAndUnobservableActiveRadio() {
        val duplicates = chrome.copy(blocklist = ChromeBlocklist(BlocklistFormat.STRING_ARRAY, listOf("owned.example", "owned.example")))
        assertThrows(IllegalArgumentException::class.java) { plan(duplicates) }
        assertThrows(IllegalArgumentException::class.java) {
            plan(restriction(OwnerPolicy.BLUETOOTH, true, RadioState.UNKNOWN))
        }
        assertThrows(IllegalArgumentException::class.java) {
            plan(restriction(OwnerPolicy.LOCATION, true, RadioState.ON).copy(scope = OwnedScope.BOTH))
        }
    }

    @Test fun coverEnablesNormalAliasFirstAndReversesExactly() {
        val p = plan()
        val edits = p.changes.filter { it.policy == OwnerPolicy.COVER }
        assertEquals(PolicyChangeKind.LAUNCHER_ALIAS, edits.first().kind)
        assertEquals(AliasState.ENABLED, (edits.first().after as CoverDetail).aliases[LauncherStyle.DEFAULT])
        assertEquals(AliasState.ENABLED, (edits.first().after as CoverDetail).aliases[LauncherStyle.NOTES])
        assertEquals(cover, p.rollback().last { it.policy == OwnerPolicy.COVER }.after)
    }

    @Test fun journalBeforeWriteAndVerifyAfterWrite() {
        val p = plan()
        val current = p.inventory.details.toMutableMap()
        val events = mutableListOf<String>()
        val port = object : PreparedPolicyPort {
            override fun assigned() = true
            override fun read(policy: OwnerPolicy) = current.getValue(policy)
            override fun apply(change: PolicyChange) { events += "write"; current[change.policy] = change.after }
        }
        val journal = object : PreparedChangeJournal {
            override fun intent(change: PolicyChange) { events += "intent" }
            override fun verified(change: PolicyChange) { events += "verified" }
        }
        val handler = CheckedPolicyHandler(port, journal)
        val step = p.changes.first()
        assertThrows(IllegalStateException::class.java) { handler.execute(step) { false } }
        assertEquals(listOf("intent"), events)
        events.clear()
        for (edit in p.changes) handler.execute(edit) { true }
        assertEquals(listOf("intent", "write", "verified"), events.take(3))
        for (edit in p.changes.asReversed()) handler.executeRollback(edit, 1, { 1L }) { true }
        assertEquals(p.inventory.details, current)
    }

    @Test fun temporaryMicrophoneRollbackRequiresProvenBootAndUnexpiredTimedException() {
        val detail = microphone.copy(restriction = RestrictionDetail(OwnerPolicy.MICROPHONE,
            PolicyState.TEMPORARY, OwnedScope.NONE), exception = MicrophoneExceptionDetail(ExceptionKind.TIMED, 300, 7, true))
        val edit = plan(detail).changes.single { it.policy == OwnerPolicy.MICROPHONE }
        val handler = CheckedPolicyHandler(
            object : PreparedPolicyPort {
                override fun assigned() = true
                override fun read(policy: OwnerPolicy) = edit.after
                override fun apply(change: PolicyChange) = error("No write expected")
            },
            object : PreparedChangeJournal {
                override fun intent(change: PolicyChange) = error("No intent expected")
                override fun verified(change: PolicyChange) = error("No verify expected")
            },
        )
        assertTrue(handler.canRollback(edit, 7, 299))
        assertFalse(handler.canRollback(edit, 7, 300))
        assertFalse(handler.canRollback(edit, 8, 1))
        assertFalse(handler.canRollback(edit, null, 1))
        assertFalse(handler.canRollback(edit.copy(before = detail.copy(exception = detail.exception!!.copy(bootCount = null))), 7, 1))
        assertThrows(IllegalStateException::class.java) { handler.executeRollback(edit, 8, { 1 }) { true } }
    }
}
