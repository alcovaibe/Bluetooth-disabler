package com.pulse.bluetoothdisable.cover.calendar

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarNotePolicyTest {
    private val date = LocalDate.of(2026, 10, 3)

    @Test fun trimsEdgesKeepsInternalLinesAndCountsUtf16Units() {
        assertEquals("one\ntwo", CalendarNotePolicy.normalize("  one\ntwo\n "))
        val limit = CalendarNotePolicy.MAX_TEXT_LENGTH
        assertEquals(4096, limit)
        assertNull(CalendarNotePolicy.validate(date, "a".repeat(limit), emptyList()))
        assertEquals(
            CalendarNotePolicy.Violation.TOO_LONG,
            CalendarNotePolicy.validate(date, "a".repeat(limit + 1), emptyList()),
        )
        assertEquals(2, "😀".length)
        assertNull(CalendarNotePolicy.validate(date, "😀".repeat(limit / 2), emptyList()))
        assertEquals(
            CalendarNotePolicy.Violation.TOO_LONG,
            CalendarNotePolicy.validate(date, "😀".repeat(limit / 2 + 1), emptyList()),
        )
    }

    @Test fun enforcesClockRangeOnlyForTimedNotesAndIndexesTagsInOrder() {
        val note = note("t", date, "Body", 1, 1).copy(isAllDay = false)
        assertEquals(true, CalendarNotePolicy.validTime(note.copy(startTime = "00:00", endTime = "23:59")))
        assertEquals(false, CalendarNotePolicy.validTime(note.copy(endTime = note.startTime)))
        assertEquals(false, CalendarNotePolicy.validTime(note.copy(startTime = "11:00")))
        assertEquals(false, CalendarNotePolicy.validTime(note.copy(startTime = "09:60")))
        assertEquals(false, CalendarNotePolicy.validTime(note.copy(endTime = "24:00")))
        assertEquals(true, CalendarNotePolicy.validTime(note.copy(isAllDay = true, endTime = "00:00")))
        assertEquals(listOf("#Урок_1", "#exam"), CalendarNotePolicy.tags("Тема #Урок_1 #exam. #Урок_1"))
    }

    @Test fun editingLegacyTextPreservesIndependentTagsAndReindexesOnlyInlineTags() {
        val legacy = note("id", date, "Class #old", 1, 2).copy(tags = listOf("#old", "#archive"))
        assertEquals(legacy.tags, CalendarNotePolicy.tagsAfterEdit(legacy, legacy.text))
        assertEquals(listOf("#archive", "#new"), CalendarNotePolicy.tagsAfterEdit(legacy, "Class #new #new"))
        assertEquals(listOf("#archive"), CalendarNotePolicy.tagsAfterEdit(legacy, "Class"))
        assertEquals(listOf("#new"), CalendarNotePolicy.tagsAfterEdit(null, "Class #new"))
    }

    @Test fun dictationReplacesOnlySelectedTextAndUsesUtf16Cursor() {
        assertEquals(CalendarBodyEdit("Привет, мир!", 11),
            insertCalendarDictation("Привет, всем!", 12, 8, " мир "))
        assertEquals(CalendarBodyEdit("😀 hello", 8), insertCalendarDictation("😀", 2, 2, "hello"))
        assertEquals(CalendarBodyEdit("one two three", 8), insertCalendarDictation("one three", 4, 4, "two"))
        assertEquals(CalendarBodyEdit("#дела", 5), insertCalendarDictation("#", 1, 1, "дела"))
        assertNull(insertCalendarDictation("keep me", 0, 7, "  "))
        assertNull(insertCalendarDictation("keep me", 0, 8, "words"))
    }

    @Test fun longSpeechIsRejectedAsAWholeWithoutTruncatingTheOriginal() {
        val full = "a".repeat(CalendarNotePolicy.MAX_TEXT_LENGTH)
        val edit = requireNotNull(insertCalendarDictation(full, full.length, full.length, "extra"))
        assertEquals(full + " extra", edit.text)
        assertEquals(CalendarNotePolicy.Violation.TOO_LONG,
            CalendarNotePolicy.validate(date, edit.text, emptyList()))
        val replacement = requireNotNull(insertCalendarDictation(full, 0, full.length, "new"))
        assertEquals(CalendarBodyEdit("new", 3), replacement)
    }

    @Test fun rejectsBlankAndTwentySixthNote() {
        assertEquals(
            CalendarNotePolicy.Violation.EMPTY,
            CalendarNotePolicy.validate(date, " \n ", emptyList()),
        )
        val existing = note("1", date, "Same text", 1L, 1L)
        assertNull(CalendarNotePolicy.validate(date, "  Same text  ", listOf(existing)))
        assertNull(CalendarNotePolicy.validate(date, "same text", listOf(existing)))

        val fullDate = (1..25).map { index ->
            note(index.toString(), date, "note $index", index.toLong(), index.toLong())
        }
        assertEquals(
            CalendarNotePolicy.Violation.DATE_LIMIT,
            CalendarNotePolicy.validate(date, "note 26", fullDate),
        )
        assertNull(
            CalendarNotePolicy.validate(
                date,
                "updated note",
                fullDate,
                editingId = fullDate.first().id,
            ),
        )
    }

    @Test fun ordersByMostRecentlyUpdatedThenCreated() {
        val oldest = note("a", date, "a", created = 1L, updated = 1L)
        val newer = note("b", date, "b", created = 2L, updated = 2L)
        val edited = note("c", date, "c", created = 0L, updated = 3L)
        assertEquals(listOf("c", "b", "a"), CalendarNotePolicy.sorted(listOf(oldest, edited, newer)).map { it.id })
    }

    @Test fun pinnedNotesSortFirst() {
        val normal = note("normal", date, "normal", 5, 5)
        val pinned = note("pinned", date, "pinned", 1, 1).copy(isPinned = true)
        assertEquals(listOf("pinned", "normal"), CalendarNotePolicy.sorted(listOf(normal, pinned)).map { it.id })
    }

    @Test fun searchesTitleBodyCategoryAndTagsWithoutChangingStoredText() {
        val entry = note("s", date, "A message", 1, 1).copy(title = "Meeting", category = "work", tags = listOf("#проект"))
        assertEquals(true, entry.matchesSearch(" MEETING "))
        assertEquals(true, entry.matchesSearch("MESSAGE"))
        assertEquals(true, entry.matchesSearch("работа"))
        assertEquals(true, entry.matchesSearch("#ПРОЕКТ"))
        assertEquals(false, entry.matchesSearch("other"))
        assertEquals("A message", entry.text)
    }

    private fun note(
        id: String,
        date: LocalDate,
        text: String,
        created: Long,
        updated: Long,
    ) = CalendarNote(id, date, text, created, updated)
}
