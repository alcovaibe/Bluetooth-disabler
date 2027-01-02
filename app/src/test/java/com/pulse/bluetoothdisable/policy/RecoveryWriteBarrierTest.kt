package com.pulse.bluetoothdisable.policy

import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class RecoveryWriteBarrierTest {
    @Test fun ordinaryWriterDoesNotRunWhileGuardIsPendingButInspectionRemainsPossible() {
        var pending = true
        var writes = 0
        PolicyTransactions.installRecoveryGuard { pending }
        try {
            assertEquals(0, PolicyTransactions.serialized { writes })
            assertFalse(PolicyTransactions.mutateOrElse(false) { writes++; true })
            assertThrows(RecoveryWriteBlocked::class.java) { PolicyTransactions.mutate { writes++ } }
            assertEquals(0, writes)
            pending = false
            assertTrue(PolicyTransactions.mutateOrElse(false) { writes++; true })
            assertEquals(1, writes)
        } finally {
            PolicyTransactions.installRecoveryGuard { false }
        }
    }

    @Test fun presenceAndUnreadabilityBlockButProvenAbsenceAllowsWrites() {
        var present = false
        val barrier = RecoveryWriteBarrier { present }
        barrier.requireWritable()
        present = true
        assertTrue(barrier.blocked())
        assertThrows(RecoveryWriteBlocked::class.java) { barrier.requireWritable() }
        val unreadable = RecoveryWriteBarrier { throw IOException() }
        assertTrue(unreadable.blocked())
        assertThrows(RecoveryWriteBlocked::class.java) { unreadable.requireWritable() }
    }
}
