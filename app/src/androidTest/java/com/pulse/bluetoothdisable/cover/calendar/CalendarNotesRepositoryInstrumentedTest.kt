package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.LocalDate
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarNotesRepositoryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val repository = LocalCalendarNotesRepository(context)
    private val date = LocalDate.of(2024, 2, 29)

    @Before fun before() = repository.clear()
    @After fun after() = repository.clear()

    @Test fun notesPersistTrimSortEditMoveAndDelete() {
        val first = repository.save(date, "  Купить хлеб\n")
        val second = repository.save(date, "Позвонить")
        val other = repository.save(date.plusDays(1), "Документ")
        val reopened = LocalCalendarNotesRepository(context)

        assertEquals(2, reopened.notes().count { it.date == date })
        assertEquals(date.plusDays(1), reopened.notes().single { it.id == other.id }.date)
        assertEquals("Купить хлеб", reopened.notes().single { it.id == first.id }.text)
        assertEquals(second.id, reopened.notes().first { it.date == date }.id)

        val edited = reopened.save(date, "Купить молоко", first.id)
        assertEquals(first.id, edited.id)
        assertEquals(first.createdAt, edited.createdAt)
        assertEquals(date, edited.date)
        assertEquals(first.id, reopened.notes().first { it.date == date }.id)
        assertEquals(date.plusDays(2), reopened.save(date.plusDays(2), "Купить молоко", first.id).date)

        reopened.delete(second.id)
        assertFalse(repository.notes().any { it.id == second.id })
        val encrypted = File(context.filesDir, LocalCalendarNotesRepository.FILE_NAME).readText()
        assertFalse(encrypted.contains("Купить молоко"))
        assertFalse(encrypted.contains("2024-02-29"))
    }

    @Test fun validationRejectsBlankTooLongAndTwentySixthNote() {
        var error = assertThrows(CalendarNoteValidationException::class.java) {
            repository.save(date, "  \n ")
        }
        assertEquals(CalendarNotePolicy.Violation.EMPTY, error.violation)

        error = assertThrows(CalendarNoteValidationException::class.java) {
            repository.save(date, "x".repeat(CalendarNotePolicy.MAX_TEXT_LENGTH + 1))
        }
        assertEquals(CalendarNotePolicy.Violation.TOO_LONG, error.violation)

        repository.save(date, "Same")
        repository.save(date, "  Same  ")
        repository.save(date, "same")

        repository.clear()
        repeat(CalendarNotePolicy.MAX_NOTES_PER_DATE) { index ->
            repository.save(date, "note-$index")
        }
        error = assertThrows(CalendarNoteValidationException::class.java) {
            repository.save(date, "one-too-many")
        }
        assertEquals(CalendarNotePolicy.Violation.DATE_LIMIT, error.violation)
        assertEquals(CalendarNotePolicy.MAX_NOTES_PER_DATE, repository.notes().count { it.date == date })
        repository.save(date.plusDays(1), "allowed on another date")
    }

    @Test fun longStyledBodyRoundTripsAndInvalidTimeCannotOverwriteIt() {
        val text = "З".repeat(CalendarNotePolicy.MAX_TEXT_LENGTH - 6) + " #урок"
        val end = text.length
        val note = repository.saveNote(CalendarNote("", date, text, 0, 0,
            title = "Занятие", isAllDay = false, styles = listOf(CalendarTextSpan(end - 5, end, "bold"))),
            create = true)
        val error = assertThrows(CalendarNoteValidationException::class.java) {
            repository.saveNote(note.copy(startTime = "12:00", endTime = "11:00"))
        }
        assertEquals(CalendarNotePolicy.Violation.INVALID_TIME, error.violation)
        assertEquals(note, LocalCalendarNotesRepository(context).notes().single())
        assertFalse(File(context.filesDir, LocalCalendarNotesRepository.FILE_NAME).readText().contains("#урок"))
        val edited = repository.save(date, "Новый текст #экзамен", note.id)
        assertEquals(listOf("#экзамен"), edited.tags)
        assertEquals(note.title, edited.title)
    }

    @Test fun legacyNotesLoadAndExtendedFieldsPersist() {
        val json = """[{"id":"old","date":"2024-02-29","text":"secret","createdAt":1,"updatedAt":2}]"""
        File(context.filesDir, LocalCalendarNotesRepository.FILE_NAME).writeBytes(CalendarNotesCipher.encrypt(json))
        val old = repository.notes().single()
        assertEquals("secret", old.body)
        assertEquals("", old.title)
        val changed = repository.saveNote(old.copy(title = "Title", category = "work", tags = listOf("#tag"), isPinned = true,
            styles = listOf(CalendarTextSpan(0, 6, "bold"), CalendarTextSpan(0, 6, "link", "https://example.org"))))
        val restored = LocalCalendarNotesRepository(context).notes().single()
        assertEquals(changed, restored)
    }

    @Test fun oldTextRecordsUpgradeOnlyOnWriteAndKeepLegacyFieldsAndNeighbouringNotes() {
        val oldText = "Я".repeat(120)
        val rows = """[
            {"id":"one","date":"2024-02-29","text":"$oldText","createdAt":11,"updatedAt":12},
            {"id":"two","date":"2024-03-01","text":"Keep me","createdAt":21,"updatedAt":22}
        ]"""
        val file = File(context.filesDir, LocalCalendarNotesRepository.FILE_NAME)
        val original = CalendarNotesCipher.encrypt(rows)
        file.writeBytes(original)
        val loaded = repository.notes()
        assertArrayEquals(original, file.readBytes())
        val neighbour = loaded.single { it.id == "two" }
        val old = loaded.single { it.id == "one" }
        assertEquals(CalendarNote("one", date, oldText, 11, 12), old)
        val edited = repository.save(date, old.text + " #новое", old.id)
        assertEquals(old.id, edited.id)
        assertEquals(old.createdAt, edited.createdAt)
        assertEquals(oldText + " #новое", edited.text)
        assertEquals(listOf(edited, neighbour), LocalCalendarNotesRepository(context).notes())
        val saved = JSONArray(CalendarNotesCipher.decrypt(file.readText())).getJSONObject(0)
        assertEquals(edited.text, saved.getString("text"))
        assertEquals(edited.text, saved.getString("body"))
    }

    @Test fun oldTextDraftsRemainSeparateByDateAndIdAfterOneIsUpdated() {
        val rows = """[
            {"date":"2024-02-29","noteId":"","text":"  Unfinished  "},
            {"date":"2024-02-29","noteId":"one","text":"Edited"},
            {"date":"2024-03-01","text":"Next day"},
            {"date":"2024-03-02","noteId":null,"text":"Later"}
        ]"""
        val file = File(context.filesDir, CalendarDraftStore.FILE_NAME)
        val original = CalendarNotesCipher.encrypt(rows)
        file.writeBytes(original)
        val store = CalendarDraftStore(context)
        assertEquals(CalendarDraft(date, null, "  Unfinished  "), store.draft(date))
        assertEquals(CalendarDraft(date, "one", "Edited"), store.draft(date, "one"))
        assertArrayEquals(original, file.readBytes())
        val editor = CalendarNote("one", date, "Edited again", 0, 0, title = "Added title")
        store.putRich(date, "one", editor.text, editor)
        val reopened = CalendarDraftStore(context)
        assertEquals(editor, reopened.draft(date, "one")?.editor)
        assertEquals("  Unfinished  ", reopened.text(date))
        assertEquals("Next day", reopened.text(date.plusDays(1)))
        assertEquals("Later", reopened.text(date.plusDays(2)))
        assertNull(reopened.text(date.plusDays(2), "null"))
    }

    @Test fun duplicateMoveAndPinPreserveMetadata() {
        val original = repository.saveNote(
            CalendarNote("", date, "  body #project  ", 0, 0, title = "Title", isAllDay = false,
                startTime = "14:00", endTime = "15:00", category = "work", tags = listOf("#project")),
            create = true,
        )
        val copy = repository.saveNote(original, create = true)
        assertTrue(original.id != copy.id)
        assertEquals(original.text, copy.text)
        assertEquals(original.title, copy.title)
        assertEquals(original.tags, copy.tags)
        assertEquals(original.startTime, copy.startTime)
        assertEquals(original.endTime, copy.endTime)

        val moved = repository.saveNote(copy.copy(date = date.plusDays(1), isPinned = true))
        val reopened = LocalCalendarNotesRepository(context).notes()
        assertEquals(date, reopened.single { it.id == original.id }.date)
        assertEquals(date.plusDays(1), reopened.single { it.id == copy.id }.date)
        assertTrue(reopened.first().isPinned)
        assertEquals(moved, reopened.single { it.id == copy.id })
    }

    @Test fun movingToFullDayKeepsOriginalNoteUnchanged() {
        val note = repository.save(date, "Keep me")
        val target = date.plusDays(1)
        repeat(CalendarNotePolicy.MAX_NOTES_PER_DATE) { index -> repository.save(target, "target-$index") }
        val error = assertThrows(CalendarNoteValidationException::class.java) {
            repository.saveNote(note.copy(date = target))
        }
        assertEquals(CalendarNotePolicy.Violation.DATE_LIMIT, error.violation)
        assertEquals(note, repository.notes().single { it.id == note.id })
    }

    @Test fun richDraftRestoresMetadataAndKeepsItEncrypted() {
        val drafts = CalendarDraftStore(context)
        val editor = CalendarNote("", date, "draft", 0, 0, title = "Private title",
            isAllDay = false, startTime = "14:00", endTime = "15:00", repeatRule = "weekly",
            category = "work", reminder = "15_min", styles = listOf(CalendarTextSpan(0, 5, "bold"), CalendarTextSpan(0, 5, "link", "https://example.org")))
        drafts.putRich(date, null, "draft", editor)
        val reopened = CalendarDraftStore(context).draft(date)!!
        assertEquals("draft", reopened.text)
        assertEquals(editor, reopened.editor)
        val raw = File(context.filesDir, CalendarDraftStore.FILE_NAME).readText()
        assertFalse(raw.contains("Private title"))
        assertFalse(raw.contains("draft"))
    }

    @Test fun encryptedFileCannotBeReadAfterDeviceKeyIsLost() {
        repository.save(date, "открой меня")
        val file = File(context.filesDir, LocalCalendarNotesRepository.FILE_NAME)
        assertFalse(file.readText().contains("открой меня"))
        CalendarNotesCipher.clearKey()
        assertThrows(IllegalStateException::class.java) { repository.notes() }
    }

    @Test fun draftsAreEncryptedPersistByDateAndAreClearedWithCalendarData() {
        val drafts = CalendarDraftStore(context)
        drafts.put(date, text = "  draft\ntext  ")
        assertEquals("  draft\ntext  ", CalendarDraftStore(context).text(date))

        val draftFile = File(context.filesDir, CalendarDraftStore.FILE_NAME)
        assertTrue(draftFile.exists())
        assertFalse(draftFile.readText().contains("draft"))
        assertNull(CalendarDraftStore(context).text(date.plusDays(1)))

        val note = repository.save(date, "saved")
        drafts.put(date, note.id, "edited draft")
        assertEquals("edited draft", CalendarDraftStore(context).text(date, note.id))

        repository.clear()
        assertFalse(draftFile.exists())
        assertNull(CalendarDraftStore(context).text(date))
        assertTrue(repository.notes().isEmpty())
    }
}
