package com.pulse.bluetoothdisable.removal

import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.OwnerPolicy.*
import com.pulse.bluetoothdisable.removal.PolicyState.*
import com.pulse.bluetoothdisable.removal.RemovalStep.*
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class OwnerRemovalCoordinatorTest {
    @get:Rule val temporary = TemporaryFolder()
    private val baseline = OwnerSnapshot(true, OwnerPolicy.entries.associateWith { INACTIVE })

    private class MemoryCheckpoint : RecoveryCheckpointStore {
        var record: RecoveryCheckpoint? = null
        override fun read() = record
        override fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?) {
            check(record == expected)
            record = next
        }
    }

    private class ProcessDeath : Error()

    private inner class Device : OwnerDiagnostics, OwnerRemovalPlatform, RemovalJournal {
        var current = baseline
        var now = 100L
        var readsFail = false
        var removed = 0
        var writes = 0
        val events = mutableListOf<RemovalEvent>()
        var beforeLog: (RemovalEvent) -> Unit = {}
        var onRelease: (OwnerPolicy) -> Unit = {}
        var onRestore: (OwnerPolicy) -> Unit = {}
        var onCommit: () -> Unit = { current = current.copy(assigned = false) }
        var verifyFails: OwnerPolicy? = null
        var restoreFails = false

        fun session(real: Boolean = true, store: RecoveryCheckpointStore = MemoryCheckpoint()) =
            OwnerRemovalCoordinator(this, this, { now }, if (real) this else null, store)

        override fun inspect(): OwnerSnapshot {
            check(!readsFail)
            return current
        }

        override fun append(event: RemovalEvent) {
            beforeLog(event)
            events.add(event)
        }

        override fun removeOwner() {
            removed++
            onCommit()
        }

        fun set(policy: OwnerPolicy, state: PolicyState) {
            current = current.copy(policies = current.policies + (policy to state))
        }

        override var handlers: List<RemovalPolicyHandler> = OwnerPolicy.entries.map { key ->
            object : RemovalPolicyHandler {
                override val policy = key
                override fun prepare(initial: PolicyState) { check(initial == current.state(key)) }
                override fun release() {
                    writes++
                    set(key, INACTIVE)
                    onRelease(key)
                }
                override fun verify(expected: PolicyState) =
                    current.state(key) == expected && (expected != INACTIVE || verifyFails != key)
                override fun restore(initial: PolicyState) {
                    check(!restoreFails)
                    writes++
                    set(key, initial)
                    onRestore(key)
                }
            }
        }
    }

    private fun OwnerRemovalCoordinator.authorize(): ByteArray {
        assertEquals(AWAITING_AUTH, diagnose())
        lateinit var challenge: ByteArray
        authenticate(RemovalAuthentication { bytes, result ->
            challenge = bytes.copyOf()
            result(true)
            true
        }) { assertEquals(AWAITING_CONFIRMATION, it) }
        assertEquals(AWAITING_CONFIRMATION, step)
        return challenge
    }

    @Test fun previewIsReadOnlyAndNeverClaimsRemoval() {
        val device = Device()
        device.set(BLUETOOTH, ACTIVE)
        val preview = device.session(false)
        preview.authorize()
        assertEquals(PREVIEW_COMPLETE, preview.confirm())
        assertEquals(0, device.removed)
        assertEquals(0, device.writes)
        assertTrue(device.current.assigned)
        assertEquals(1, device.events.map { it.operationId }.distinct().size)
    }

    @Test fun everyPolicyMustBeRegisteredAndVerifiedBeforeCommit() {
        val d = Device()
        assertEquals(OwnerPolicy.entries.toSet(), OwnerRemovalPolicyRegistry.policies.toSet())
        OwnerPolicy.entries.forEach { d.set(it, if (it == MICROPHONE) TEMPORARY else ACTIVE) }
        val s = d.session()
        s.authorize()
        assertEquals(0, d.writes)
        assertEquals(COMPLETED, s.confirm())
        assertEquals(COMPLETED, s.confirm())
        assertEquals(1, d.removed)
        val before = d.events.takeWhile { it.step != COMMITTING_OWNER_REMOVAL }
        assertEquals(OwnerPolicy.entries.toList(), before.filter { it.step == POLICY_VERIFIED }.map { it.policy })
        assertEquals(OwnerPolicy.entries.size, d.writes)
        assertEquals(VERIFYING_OWNER_STATUS, d.events[d.events.lastIndex - 1].step)
    }

    @Test fun noAuthenticationNoChangesAndNoLateCallbackAfterCancel() {
        val d = Device()
        val s = d.session()
        assertEquals(IDLE, s.confirm())
        assertEquals(AWAITING_AUTH, s.diagnose())
        assertEquals(AWAITING_AUTH, s.confirm())
        lateinit var late: (Boolean) -> Unit
        s.authenticate(RemovalAuthentication { _, result -> late = result; true }) { fail() }
        s.authenticate(RemovalAuthentication { _, _ -> error("second prompt") }) { fail() }
        assertTrue(s.cancel())
        late(true)
        assertEquals(CANCELLED_WITHOUT_CHANGES, s.confirm())
        assertEquals(0, d.removed)
    }

    @Test fun rejectedFailedAndDuplicateResultsCannotGrantAccess() {
        val d = Device()
        val rejected = d.session()
        rejected.diagnose()
        rejected.authenticate(RemovalAuthentication { _, _ -> false }) {}
        assertEquals(AUTH_FAILED, rejected.confirm())
        val failed = d.session()
        failed.diagnose()
        failed.authenticate(RemovalAuthentication { _, result -> result(false); result(true); true }) {}
        assertEquals(AUTH_FAILED, failed.confirm())
        assertEquals(0, d.removed)
    }

    @Test fun uniqueChallengesAndMonotonicDeadlineAlsoCheckedAfterSlowWrites() {
        val d = Device()
        val a = d.session()
        val first = a.authorize()
        assertEquals(32, first.size)
        d.now += 60_000
        assertEquals(EXPIRED, a.confirm())
        val b = d.session()
        assertFalse(first.contentEquals(b.authorize()))
        d.now--
        assertEquals(EXPIRED, b.confirm())
        val c = d.session()
        c.authorize()
        d.beforeLog = { if (it.step == COMMITTING_OWNER_REMOVAL) d.now += 60_000 }
        assertEquals(EXPIRED, c.confirm())
        assertEquals(0, d.removed)
        d.beforeLog = {}
        val e = d.session()
        e.authorize()
        d.now += 59_999
        assertEquals(COMPLETED, e.confirm())
    }

    @Test fun refuseUnknownMissingAmbiguousOrChangedInventory() {
        val d = Device()
        listOf(
            baseline.copy(unknownPolicies = true),
            baseline.copy(runtimeGrantsKnown = false),
            baseline.copy(policies = baseline.policies - WIFI),
            baseline.copy(policies = baseline.policies + (CAMERA to UNKNOWN)),
        ).forEach {
            d.current = it
            assertEquals(BLOCKED, d.session().diagnose())
        }
        d.current = baseline
        val s = d.session()
        s.authorize()
        d.set(WIFI, ACTIVE)
        assertEquals(BLOCKED, s.confirm())
        d.readsFail = true
        assertEquals(FAILED_BEFORE_REMOVAL, d.session().diagnose())
        assertEquals(0, d.removed)
    }

    @Test fun missingOrDuplicateHandlersBlockBeforeFirstRelease() {
        for (duplicate in listOf(false, true)) {
            val d = Device()
            d.set(CAMERA, ACTIVE)
            d.handlers = if (duplicate) d.handlers + d.handlers.first() else emptyList()
            val s = d.session()
            s.authorize()
            assertEquals(FAILED_BEFORE_REMOVAL, s.confirm())
            assertEquals(0, d.writes)
            assertEquals(0, d.removed)
        }
    }

    @Test fun verificationFailureForAnyPolicyRestoresTheOriginalStateInReverseOrder() {
        for (policy in OwnerPolicy.entries) {
            val d = Device()
            OwnerPolicy.entries.forEach { d.set(it, if (it == MICROPHONE) TEMPORARY else ACTIVE) }
            val initial = d.current
            d.verifyFails = policy
            val s = d.session()
            s.authorize()
            assertEquals(FAILED_BEFORE_REMOVAL, s.confirm())
            assertEquals(0, d.removed)
            assertEquals(initial, d.current)
            val released = d.events.filter { it.step == RELEASING_POLICIES }.map { it.policy }
            assertEquals(released.reversed(), d.events.filter { it.step == POLICY_RESTORED }.map { it.policy })
        }
    }

    @Test fun interruptedReleaseAndFailedRestoreRequireRecovery() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        d.onRelease = { throw IOException() }
        d.restoreFails = true
        val s = d.session()
        s.authorize()
        assertEquals(RECOVERY_REQUIRED, s.confirm())
        assertEquals(0, d.removed)
    }

    @Test fun cancellationRestoresChangesButCannotInterruptTheCommit() {
        val d = Device()
        d.set(MICROPHONE, TEMPORARY)
        val s = d.session()
        s.authorize()
        d.onRelease = { assertTrue(s.cancel()) }
        assertEquals(CANCELLED, s.confirm())
        assertEquals(TEMPORARY, d.current.state(MICROPHONE))
        assertEquals(0, d.removed)
        d.onRelease = {}
        val next = d.session()
        next.authorize()
        d.onCommit = { assertFalse(next.cancel()); d.current = d.current.copy(assigned = false) }
        assertEquals(COMPLETED, next.confirm())
    }

    @Test fun journalFailureStopsAtEachBoundaryWithoutBlindWrites() {
        for (step in listOf(DIAGNOSTICS, AWAITING_AUTH, AWAITING_CONFIRMATION, PREPARING,
            RELEASING_POLICIES, POLICY_VERIFIED, VERIFYING_PRECONDITIONS, COMMITTING_OWNER_REMOVAL)) {
            val d = Device()
            d.set(CAMERA, ACTIVE)
            d.beforeLog = { if (it.step == step) throw IOException() }
            val s = d.session()
            if (step == DIAGNOSTICS || step == AWAITING_AUTH) {
                assertEquals(JOURNAL_ERROR, s.diagnose())
            } else {
                s.authorize()
                val changed = step in setOf(POLICY_VERIFIED, VERIFYING_PRECONDITIONS, COMMITTING_OWNER_REMOVAL)
                assertEquals(if (changed) RECOVERY_REQUIRED else JOURNAL_ERROR, s.confirm())
                assertEquals(if (changed) 1 else 0, d.writes)
            }
            assertEquals(0, d.removed)
        }
    }

    @Test fun externalLossStopsBeforeAnyFurtherWrite() {
        for (at in listOf(RELEASING_POLICIES, COMMITTING_OWNER_REMOVAL)) {
            val d = Device()
            d.set(CAMERA, ACTIVE)
            val s = d.session()
            s.authorize()
            d.beforeLog = { if (it.step == at) d.current = d.current.copy(assigned = false) }
            assertEquals(EXTERNAL_OWNER_LOSS, s.confirm())
            assertEquals(if (at == RELEASING_POLICIES) 0 else 1, d.writes)
            assertEquals(0, d.removed)
        }
    }

    @Test fun throwingCommitAlwaysUsesObservedStateAndIsNeverRepeated() {
        val d = Device()
        for (outcome in listOf(COMPLETED, RECOVERY_REQUIRED, PARTIAL_COMPLETION)) {
            d.current = baseline
            val s = d.session()
            s.authorize()
            d.onCommit = {
                d.current = baseline.copy(assigned = outcome == RECOVERY_REQUIRED,
                    runtimeGrants = if (outcome == PARTIAL_COMPLETION) setOf("test") else emptySet())
                throw IOException()
            }
            assertEquals(outcome, s.confirm())
            assertEquals(outcome, s.confirm())
        }
        assertEquals(3, d.removed)
    }

    @Test fun unreadableOwnerAfterCommitIsNeverSuccess() {
        val d = Device()
        val s = d.session()
        s.authorize()
        d.onCommit = { d.readsFail = true }
        assertEquals(RECOVERY_REQUIRED, s.confirm())
        assertEquals(1, d.removed)
    }

    @Test fun ordinaryWriterRejectsConfirmationAndRequiresFreshAuthorization() {
        val d = Device()
        val attempt = d.session()
        attempt.authorize()
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val writer = thread {
            PolicyTransactions.serialized {
                entered.countDown()
                check(proceed.await(5, TimeUnit.SECONDS))
                d.set(CAMERA, ACTIVE)
            }
        }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertEquals(BUSY, attempt.confirm())
            assertEquals(0, d.writes)
            assertEquals(0, d.removed)
        } finally {
            proceed.countDown()
            writer.join(5_000)
        }
        assertEquals(BUSY, attempt.confirm())
        val fresh = d.session(false)
        fresh.authorize()
        assertEquals(ACTIVE, fresh.snapshot?.state(CAMERA))
        assertEquals(PREVIEW_COMPLETE, fresh.confirm())
        assertEquals(0, d.removed)
    }

    @Test fun missingInactiveOrUnsupportedHandlerAlsoBlocksBeforeAnyRelease() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        d.set(WIFI, UNSUPPORTED)
        d.handlers = d.handlers.filterNot { it.policy == WIFI }
        val s = d.session()
        s.authorize()
        assertEquals(FAILED_BEFORE_REMOVAL, s.confirm())
        assertEquals(0, d.writes)
        assertEquals(0, d.removed)
    }

    @Test fun crashAfterReleaseRequiresFreshAuthenticationAndCanRollback() {
        val d = Device()
        val store = MemoryCheckpoint()
        d.set(CAMERA, ACTIVE)
        val before = d.current
        val first = d.session(store = store)
        first.authorize()
        d.onRelease = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { first.confirm() }
        assertEquals(RecoveryIntent(RecoveryMutation.RELEASE, CAMERA), store.read()?.intent)
        assertEquals(INACTIVE, d.current.state(CAMERA))
        d.onRelease = {}

        val reopened = d.session(store = store)
        assertEquals(AWAITING_AUTH, reopened.diagnose())
        assertEquals(AWAITING_AUTH, reopened.confirm(RecoveryAction.ROLLBACK))
        assertEquals(1, d.writes)
        reopened.authenticate(RemovalAuthentication { _, result -> result(true); true }) {}
        assertEquals(CANCELLED, reopened.confirm(RecoveryAction.ROLLBACK))
        assertEquals(before, d.current)
        assertEquals(2, d.writes)
        assertEquals(0, d.removed)
        assertNull(store.read())
    }

    @Test fun crashAfterIntentBeforeReleaseContinuesOnlyOnceAfterNewConfirmation() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val disk = MemoryCheckpoint()
        val crash = object : RecoveryCheckpointStore by disk {
            override fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?) {
                disk.replace(expected, next)
                if (next?.intent?.mutation == RecoveryMutation.RELEASE) throw ProcessDeath()
            }
        }
        val s = d.session(store = crash)
        s.authorize()
        assertThrows(ProcessDeath::class.java) { s.confirm() }
        assertEquals(0, d.writes)
        val resumed = d.session(store = disk)
        resumed.authorize()
        assertEquals(COMPLETED, resumed.confirm(RecoveryAction.CONTINUE))
        assertEquals(1, d.writes)
        assertEquals(1, d.removed)
        assertNull(disk.read())
    }

    @Test fun crashDuringRollbackReconcilesTheObservedRestoreWithoutRepeatingIt() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val store = MemoryCheckpoint()
        val first = d.session(store = store)
        first.authorize()
        d.onRelease = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { first.confirm() }
        d.onRelease = {}
        val rollback = d.session(store = store)
        rollback.authorize()
        d.onRestore = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { rollback.confirm(RecoveryAction.ROLLBACK) }
        assertEquals(RecoveryIntent(RecoveryMutation.RESTORE, CAMERA), store.read()?.intent)
        assertEquals(ACTIVE, d.current.state(CAMERA))
        d.onRestore = {}
        val reopened = d.session(store = store)
        reopened.authorize()
        assertEquals(CANCELLED, reopened.confirm(RecoveryAction.ROLLBACK))
        assertEquals(2, d.writes)
        assertNull(store.read())
    }

    @Test fun commitBoundaryIsNeverRetriedWhetherOwnerIsStillAssignedOrLost() {
        for (loseOwner in listOf(false, true)) {
            val d = Device()
            val store = MemoryCheckpoint()
            val first = d.session(store = store)
            first.authorize()
            d.onCommit = {
                if (loseOwner) d.current = d.current.copy(assigned = false)
                throw ProcessDeath()
            }
            assertThrows(ProcessDeath::class.java) { first.confirm() }
            assertEquals(RecoveryMutation.COMMIT_OWNER, store.read()?.intent?.mutation)
            val reopened = d.session(store = store)
            val expected = if (loseOwner) PARTIAL_COMPLETION else RECOVERY_REQUIRED
            assertEquals(expected, reopened.diagnose())
            assertEquals(expected, reopened.confirm(RecoveryAction.CONTINUE))
            assertEquals(expected, reopened.confirm(RecoveryAction.ROLLBACK))
            assertEquals(1, d.removed)
            assertNotNull(store.read())
        }
    }

    @Test fun failedCheckpointIntentPreventsTheSystemWrite() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val disk = MemoryCheckpoint()
        val failing = object : RecoveryCheckpointStore by disk {
            override fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?) {
                if (next?.intent?.mutation == RecoveryMutation.RELEASE) throw IOException()
                disk.replace(expected, next)
            }
        }
        val s = d.session(store = failing)
        s.authorize()
        assertEquals(RECOVERY_REQUIRED, s.confirm())
        assertEquals(0, d.writes)
        assertEquals(0, d.removed)
        assertNotNull(disk.read())
    }

    @Test fun existingCheckpointBlocksPreviewAndUnexpectedChangesBlockRecovery() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val store = MemoryCheckpoint()
        val s = d.session(store = store)
        s.authorize()
        d.onRelease = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { s.confirm() }
        assertEquals(RECOVERY_REQUIRED, d.session(false, store).diagnose())
        d.set(BLUETOOTH, ACTIVE)
        assertEquals(RECOVERY_REQUIRED, d.session(store = store).diagnose())
        assertEquals(1, d.writes)
        assertEquals(0, d.removed)
    }

    @Test fun resumedAttemptCannotUseExpiredOrMissingConfirmation() {
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val store = MemoryCheckpoint()
        val first = d.session(store = store)
        first.authorize()
        d.onRelease = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { first.confirm() }
        val withoutChoice = d.session(store = store)
        withoutChoice.authorize()
        assertEquals(RECOVERY_REQUIRED, withoutChoice.confirm())
        val expired = d.session(store = store)
        expired.authorize()
        d.now += 60_000
        assertEquals(EXPIRED, expired.confirm(RecoveryAction.ROLLBACK))
        assertEquals(1, d.writes)
        assertNotNull(store.read())
    }

    @Test fun actualFileStoreReopensAfterAbruptProcessDeathAndDoesNotPersistAuthority() {
        val dir = temporary.newFolder()
        fun reopen(): RecoveryCheckpointFile = RecoveryCheckpointFile(dir, { bytes, _ ->
            Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(ByteArray(32) { 7 }, "HmacSHA256"))
                doFinal(bytes)
            }
        }, {})
        val d = Device()
        d.set(CAMERA, ACTIVE)
        val before = d.current
        val first = d.session(store = reopen())
        first.authorize()
        d.onRelease = { throw ProcessDeath() }
        assertThrows(ProcessDeath::class.java) { first.confirm() }
        assertTrue(RecoveryCheckpointFile.hasArtifacts(dir))
        assertEquals(RecoveryIntent(RecoveryMutation.RELEASE, CAMERA), reopen().read()?.intent)
        val recovered = d.session(store = reopen())
        assertEquals(AWAITING_AUTH, recovered.diagnose())
        assertEquals(AWAITING_AUTH, recovered.confirm(RecoveryAction.ROLLBACK))
        recovered.authenticate(RemovalAuthentication { _, result -> result(true); true }) {}
        assertEquals(CANCELLED, recovered.confirm(RecoveryAction.ROLLBACK))
        assertEquals(before, d.current)
        assertFalse(RecoveryCheckpointFile.hasArtifacts(dir))
    }

    @Test fun onlyOneExecutionAcrossConcurrentSessions() {
        val a = Device()
        val first = a.session()
        val second = Device().session()
        first.authorize()
        second.authorize()
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        a.onCommit = {
            entered.countDown()
            check(proceed.await(5, TimeUnit.SECONDS))
            a.current = a.current.copy(assigned = false)
        }
        val worker = thread { first.confirm() }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertEquals(BUSY, second.confirm())
            assertEquals(COMMITTING_OWNER_REMOVAL, first.confirm())
        } finally {
            proceed.countDown()
            worker.join(5_000)
        }
        assertEquals(COMPLETED, first.step)
        assertEquals(1, a.removed)
    }
}
