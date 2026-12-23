package com.pulse.bluetoothdisable.cover.calendar

import java.time.LocalDate

data class CalendarNote(
    val id: String,
    val date: LocalDate,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String = "",
    val isAllDay: Boolean = true,
    val startTime: String = "09:00",
    val endTime: String = "10:00",
    val repeatRule: String = "none",
    val category: String = "personal",
    val tags: List<String> = emptyList(),
    val reminder: String = "none",
    val isPinned: Boolean = false,
    val styles: List<CalendarTextSpan> = emptyList(),
) {
    val body: String get() = text
}

interface CalendarNotesRepository {
    fun notes(): List<CalendarNote>
    fun save(date: LocalDate, text: String, id: String? = null): CalendarNote
    fun saveNote(note: CalendarNote, create: Boolean = false): CalendarNote
    fun delete(id: String)
    fun clear()
}
