package com.pulse.bluetoothdisable.cover.calendar

import java.time.LocalDate

/** Validation and ordering rules shared by the Calendar UI and persistent repository. */
object CalendarNotePolicy {
    const val MAX_TEXT_LENGTH = 4096
    const val MAX_TITLE_LENGTH = 100
    const val MAX_NOTES_PER_DATE = 25

    enum class Violation {
        EMPTY,
        INVALID_TIME,
        TOO_LONG,
        DUPLICATE,
        DATE_LIMIT,
    }

    fun normalize(text: String): String = text.trim()

    private val clockTime = Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")

    fun validTime(note: CalendarNote): Boolean = note.isAllDay ||
        (clockTime.matches(note.startTime) && clockTime.matches(note.endTime) && note.startTime < note.endTime)

    private val hashtag = Regex("#[\\p{L}\\p{N}_]+")
    fun tags(text: String): List<String> = hashtag.findAll(text).map { it.value }.distinct().toList()

    /** Older notes may store tags separately from their body. Only replace inline hashtags. */
    fun tagsAfterEdit(previous: CalendarNote?, text: String): List<String> {
        val current = tags(text)
        if (previous == null || previous.tags.isEmpty()) return current
        val removed = tags(previous.text).toSet() - current.toSet()
        return (previous.tags.filterNot { it in removed } + current).distinct()
    }

    fun validate(
        date: LocalDate,
        text: String,
        notes: List<CalendarNote>,
        editingId: String? = null,
    ): Violation? {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return Violation.EMPTY
        if (normalized.length > MAX_TEXT_LENGTH) return Violation.TOO_LONG

        val otherNotesOnDate = notes.filter { note ->
            note.date == date && note.id != editingId
        }
        if (otherNotesOnDate.size >= MAX_NOTES_PER_DATE) {
            return Violation.DATE_LIMIT
        }
        return null
    }

    fun sorted(notes: List<CalendarNote>): List<CalendarNote> =
        notes.sortedWith(
            compareByDescending<CalendarNote> { it.isPinned }
                .thenByDescending { it.updatedAt }
                .thenByDescending { it.createdAt }
                .thenBy { it.id },
        )
}

class CalendarNoteValidationException(
    val violation: CalendarNotePolicy.Violation,
) : IllegalArgumentException(violation.name)
