package com.pulse.bluetoothdisable.removal

import com.pulse.bluetoothdisable.removal.OwnerPolicy.*
import com.pulse.bluetoothdisable.removal.PolicyState.*
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecoveryCheckpointFileTest {
    @get:Rule val temporary = TemporaryFolder()

    private val initial = OwnerSnapshot(true, OwnerPolicy.entries.associateWith {
        if (it == CAMERA || it == MICROPHONE) ACTIVE else INACTIVE
    }, setOf("android.permission.BLUETOOTH_CONNECT"))
    private val baseline = RecoveryCheckpoint(UUID.randomUUID().toString(), initial)

    private fun sign(bytes: ByteArray, create: Boolean): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(ByteArray(32) { 5 }, "HmacSHA256"))
        doFinal(bytes)
    }

    private fun open(dir: File, sync: (File) -> Unit = {}) = RecoveryCheckpointFile(dir, ::sign, sync)

    @Test fun atomicReopenIntentResultAndVerifiedClear() {
        val dir = temporary.newFolder()
        val store = open(dir)
        assertFalse(RecoveryCheckpointFile.hasArtifacts(dir))
        assertNull(store.read())
        store.replace(null, baseline)
        assertTrue(RecoveryCheckpointFile.hasArtifacts(dir))
        val intent = baseline.copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, CAMERA))
        open(dir).replace(baseline, intent)
        assertEquals(intent, open(dir).read())
        val verified = intent.verifiedIntent()
        open(dir).replace(intent, verified)
        assertEquals(verified, open(dir).read())
        assertThrows(IllegalStateException::class.java) { open(dir).replace(baseline, null) }
        open(dir).replace(verified, null)
        assertNull(open(dir).read())
        assertFalse(RecoveryCheckpointFile.hasArtifacts(dir))
    }

    @Test fun orphanedPendingIsNotPromotedOrTreatedAsAbsence() {
        val dir = temporary.newFolder()
        val pending = File(dir, RecoveryCheckpointFile.PENDING_NAME)
        pending.writeText("interrupted")
        assertTrue(RecoveryCheckpointFile.hasArtifacts(dir))
        assertThrows(IllegalStateException::class.java) { open(dir).read() }
        assertThrows(IllegalStateException::class.java) { open(dir).replace(null, baseline) }
        assertEquals("interrupted", pending.readText())
    }

    @Test fun validCommittedPredecessorSurvivesInterruptedReplacement() {
        val dir = temporary.newFolder()
        open(dir).replace(null, baseline)
        val pending = File(dir, RecoveryCheckpointFile.PENDING_NAME)
        pending.writeText("uncommitted")
        assertEquals(baseline, open(dir).read())
        assertEquals("uncommitted", pending.readText())
        val next = baseline.copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, CAMERA))
        open(dir).replace(baseline, next)
        assertFalse(pending.exists())
        assertEquals(next, open(dir).read())
    }

    @Test fun tamperingAndWrongKeyCannotAuthorizeAnything() {
        val dir = temporary.newFolder()
        open(dir).replace(null, baseline)
        val path = File(dir, RecoveryCheckpointFile.FILE_NAME)
        val before = path.readBytes()
        path.writeBytes(before.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() })
        assertThrows(IllegalStateException::class.java) { open(dir).read() }
        assertThrows(IllegalStateException::class.java) { open(dir).replace(null, baseline) }
        path.writeBytes(before)
        val wrong = RecoveryCheckpointFile(dir, { _, _ -> ByteArray(32) }, {})
        assertThrows(IllegalStateException::class.java) { wrong.read() }
        assertTrue(RecoveryCheckpointFile.hasArtifacts(dir))
    }

    @Test fun directorySyncFailureNeverAcknowledgesALaterMutation() {
        val dir = temporary.newFolder()
        open(dir).replace(null, baseline)
        val intent = baseline.copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, CAMERA))
        assertThrows(IOException::class.java) {
            open(dir) { throw IOException("fsync failure") }.replace(baseline, intent)
        }
        // The rename may have happened. Recovery must use the observed committed state.
        assertEquals(intent, open(dir).read())
        assertTrue(RecoveryCheckpointFile.hasArtifacts(dir))
    }

    @Test fun malformedOrderAndCommitBeforePoliciesAreReleasedAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { baseline.copy(released = listOf(MICROPHONE)) }
        assertThrows(IllegalArgumentException::class.java) {
            baseline.copy(intent = RecoveryIntent(RecoveryMutation.COMMIT_OWNER))
        }
        assertThrows(IllegalArgumentException::class.java) {
            baseline.copy(intent = RecoveryIntent(RecoveryMutation.RESTORE, CAMERA))
        }
    }

    @Test fun reconciliationOnlyAcceptsExactBeforeOrAfterIntent() {
        val record = baseline.copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, CAMERA))
        assertEquals(baseline, RecoveryPlanner.assess(record, initial).normalized)
        val after = record.verifiedIntent()
        assertEquals(after, RecoveryPlanner.assess(record, after.expected()).normalized)
        val unrelated = after.expected().copy(runtimeGrants = emptySet())
        assertEquals(RecoveryCondition.AMBIGUOUS, RecoveryPlanner.assess(record, unrelated).condition)
        assertEquals(RecoveryCondition.OWNER_LOST, RecoveryPlanner.assess(record, initial.copy(assigned = false)).condition)
    }
}
