package com.pulse.bluetoothdisable.cover.calendar

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class CalendarReminderTest {
    private val zone = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 12, 23)
    private fun note(rule: String = "none", reminder: String = "15_min") = CalendarNote(
        "note", day, "secret", 1, 1, isAllDay = false, startTime = "14:00", repeatRule = rule, reminder = reminder,
    )

    @Test fun schedulesBeforeStartAndDoesNotPersistSecretInPlan() {
        val plan = CalendarReminder.plan(note(), Instant.parse("2026-12-23T12:00:00Z"), zone)!!
        assertEquals(day, plan.date)
        assertEquals(Instant.parse("2026-12-23T13:45:00Z"), plan.due)
        assertFalse(plan.toString().contains("secret"))
    }

    @Test fun skipsPastReminderAndUsesNextRecurringOccurrence() {
        val now = Instant.parse("2026-12-23T13:46:00Z")
        assertNull(CalendarReminder.plan(note(), now, zone))
        val plan = CalendarReminder.plan(note("daily"), now, zone)!!
        assertEquals(day.plusDays(1), plan.date)
        assertEquals(Instant.parse("2026-12-24T13:45:00Z"), plan.due)
        assertNull(CalendarReminder.plan(note(reminder = "none"), now, zone))
    }

    @Test fun allDayStartsAtNineInLocalTime() {
        val plan = CalendarReminder.plan(note().copy(isAllDay = true), Instant.parse("2026-12-23T06:00:00Z"), zone)!!
        assertEquals(Instant.parse("2026-12-23T08:45:00Z"), plan.due)
    }
}
