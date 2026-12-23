package com.pulse.bluetoothdisable.cover.calendar

import java.time.LocalDate

/** A recurring note belongs to its original date and matching later calendar dates. */
internal object CalendarRecurrence {
    val rules = listOf("none", "daily", "weekly", "monthly", "yearly")

    fun occursOn(note: CalendarNote, date: LocalDate): Boolean {
        if (date < note.date) return false
        return when (note.repeatRule) {
            "daily" -> true
            "weekly" -> date.dayOfWeek == note.date.dayOfWeek
            "monthly" -> date.dayOfMonth == note.date.dayOfMonth
            "yearly" -> date.monthValue == note.date.monthValue && date.dayOfMonth == note.date.dayOfMonth
            else -> date == note.date
        }
    }

    /** Strictly after [date]; null for a one-off or when the supported date range ends. */
    fun nextAfter(note: CalendarNote, date: LocalDate): LocalDate? {
        if (note.repeatRule !in rules || note.repeatRule == "none") return null
        if (date < note.date) return note.date
        var candidate = date
        // Leap-day recurrences may cross a non-leap century (eight years between occurrences).
        repeat(366 * 9) {
            if (candidate >= LocalDate.of(CalendarDates.YEAR_RANGE.last, 12, 31)) return null
            candidate = candidate.plusDays(1)
            if (occursOn(note, candidate)) return candidate
        }
        return null
    }
}
