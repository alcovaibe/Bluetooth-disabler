package com.pulse.bluetoothdisable.cover.calendar

import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarTextStylesTest {
    @Test fun trimmingMovesSpansWithoutChangingPlainText() {
        val input = "  secret  "
        val spans = listOf(CalendarTextSpan(2, 8, "bold"), CalendarTextSpan(0, 2, "italic"))
        assertEquals(listOf(CalendarTextSpan(0, 6, "bold")), CalendarTextStyles.trim(input, spans))
        assertEquals("secret", CalendarAccessPolicy.normalize(input))
    }

    @Test fun editingShiftsUnaffectedSpansAndDropsIntersectedOnes() {
        val spans = listOf(CalendarTextSpan(0, 2, "bold"), CalendarTextSpan(4, 6, "italic"))
        assertEquals(listOf(CalendarTextSpan(0, 2, "bold"), CalendarTextSpan(5, 7, "italic")),
            CalendarTextStyles.afterEdit("abcdef", "abcXdef", spans))
        assertEquals(listOf(CalendarTextSpan(0, 2, "bold")),
            CalendarTextStyles.afterEdit("abcdef", "abcdeXf", spans))
    }

    @Test fun rejectsUnknownAndOutOfBoundsStyles() {
        assertEquals(listOf(CalendarTextSpan(0, 1, "bold")), CalendarTextStyles.valid(
            listOf(CalendarTextSpan(0, 1, "bold"), CalendarTextSpan(-1, 2, "bold"),
                CalendarTextSpan(0, 9, "italic"), CalendarTextSpan(0, 1, "unknown")), 2))
    }
}
