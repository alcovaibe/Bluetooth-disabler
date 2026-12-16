package com.pulse.bluetoothdisable.privacy

import org.junit.Assert.*
import org.junit.Test
import java.time.ZonedDateTime

class PolicyManagerTest {
    @Test fun explicitAcceptanceNotViewing() {
        assertTrue(PolicyManager.needsAcceptance(0, 4))
        assertTrue(PolicyManager.needsAcceptance(4, 5))
        assertFalse(PolicyManager.needsAcceptance(5, 5))
        assertFalse(PolicyManager.needsAcceptance(6, 5))
    }
    @Test fun sundaySchedule() {
        assertEquals(3600000L, PolicyUpdateCoordinator.delayUntilSunday(ZonedDateTime.parse("2026-12-20T08:00:00Z")))
        assertEquals(604800000L, PolicyUpdateCoordinator.delayUntilSunday(ZonedDateTime.parse("2026-12-20T09:00:00Z")))
    }
}
