package com.pulse.bluetoothdisable.cover.calendar

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CalendarRecurrenceTest {
    private val date = LocalDate.of(2024, 2, 29)
    private fun note(rule: String) = CalendarNote("1", date, "body", 1, 1, repeatRule = rule)

    @Test fun occurrencesStartOnTheOriginalDay() {
        assertFalse(CalendarRecurrence.occursOn(note("daily"), date.minusDays(1)))
        assertTrue(CalendarRecurrence.occursOn(note("daily"), date.plusDays(1)))
        assertTrue(CalendarRecurrence.occursOn(note("weekly"), date.plusWeeks(1)))
        assertFalse(CalendarRecurrence.occursOn(note("weekly"), date.plusDays(1)))
        assertFalse(CalendarRecurrence.occursOn(note("none"), date.plusDays(1)))
    }

    @Test fun monthlyAndLeapYearRulesDoNotInventDates() {
        assertFalse(CalendarRecurrence.occursOn(note("monthly"), LocalDate.of(2024, 3, 28)))
        assertTrue(CalendarRecurrence.occursOn(note("monthly"), LocalDate.of(2024, 3, 29)))
        assertEquals(LocalDate.of(2028, 2, 29), CalendarRecurrence.nextAfter(note("yearly"), date))
        assertNull(CalendarRecurrence.nextAfter(note("none"), date))
    }
}
