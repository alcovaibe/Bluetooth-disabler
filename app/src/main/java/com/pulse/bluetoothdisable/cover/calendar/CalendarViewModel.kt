package com.pulse.bluetoothdisable.cover.calendar

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CalendarUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val month: YearMonth = YearMonth.from(selectedDate),
    val notes: List<CalendarNote> = emptyList(),
    val loading: Boolean = true,
    val storageError: Boolean = false,
    val reminderError: Boolean = false,
    val editorOpen: Boolean = false,
    val editingNote: CalendarNote? = null,
    val editorDate: LocalDate? = null,
    val editorText: String = "",
    val editorNote: CalendarNote? = null,
    val viewingNote: CalendarNote? = null,
    val noteError: CalendarNotePolicy.Violation? = null,
    val busy: Boolean = false,
)

class CalendarViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: CalendarNotesRepository = LocalCalendarNotesRepository(application)
    private val access = CalendarAccessManager(application)
    private val drafts = CalendarDraftStore(application)
    private var draftWriteJob: Job? = null

    var uiState by mutableStateOf(CalendarUiState())
        private set

    init {
        refresh()
    }

    fun select(date: LocalDate) {
        uiState = uiState.copy(
            selectedDate = date,
            month = YearMonth.from(date),
            noteError = null,
        )
    }

    fun moveMonth(amount: Long) {
        val month = uiState.month.plusMonths(amount)
        if (month.year !in CalendarDates.YEAR_RANGE) return
        select(month.atDay(1))
    }

    fun today() = select(LocalDate.now())

    fun add() {
        if (uiState.busy) return
        if (uiState.notes.count { it.date == uiState.selectedDate } >= CalendarNotePolicy.MAX_NOTES_PER_DATE) {
            uiState = uiState.copy(noteError = CalendarNotePolicy.Violation.DATE_LIMIT)
            return
        }
        openEditor(note = null, date = uiState.selectedDate)
    }

    fun edit(note: CalendarNote) {
        if (uiState.busy) return
        openEditor(note = note, date = note.date)
    }

    private fun openEditor(note: CalendarNote?, date: LocalDate) {
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            val draft = withContext(Dispatchers.IO) {
                runCatching { drafts.draft(date, note?.id) }
            }
            uiState = if (draft.isSuccess) {
                val stored = draft.getOrNull()
                val draftText = stored?.text ?: note?.text.orEmpty()
                val base = note ?: CalendarNote("", date, "", 0, 0)
                val restored = stored?.editor?.let { editor ->
                    base.copy(title = editor.title, isAllDay = editor.isAllDay, startTime = editor.startTime,
                        endTime = editor.endTime, repeatRule = editor.repeatRule, category = editor.category,
                        reminder = editor.reminder, isPinned = editor.isPinned, styles = editor.styles)
                } ?: base.copy(styles = CalendarTextStyles.afterEdit(base.text, draftText, base.styles))
                uiState.copy(
                    busy = false,
                    editorOpen = true,
                    editingNote = note,
                    editorDate = date,
                    editorText = draftText,
                    editorNote = restored,
                    noteError = null,
                )
            } else {
                uiState.copy(busy = false, storageError = true)
            }
        }
    }

    fun updateEditorText(value: String) {
        if (!uiState.editorOpen || uiState.busy) return
        val limited = value.take(CalendarNotePolicy.MAX_TEXT_LENGTH)
        uiState = uiState.copy(
            editorText = limited,
            noteError = if (value.length > CalendarNotePolicy.MAX_TEXT_LENGTH) {
                CalendarNotePolicy.Violation.TOO_LONG
            } else {
                null
            },
        )
        scheduleDraftWrite()
    }

    fun updateEditorNote(change: (CalendarNote) -> CalendarNote) {
        if (!uiState.editorOpen || uiState.busy) return
        val note = uiState.editorNote ?: return
        uiState = uiState.copy(editorNote = change(note))
        scheduleDraftWrite()
    }

    fun closeEditor() {
        if (uiState.busy || !uiState.editorOpen) return
        persistDraftNow()
        uiState = uiState.copy(
            editorOpen = false,
            editingNote = null,
            editorDate = null,
            editorText = "",
            editorNote = null,
            noteError = null,
        )
    }

    fun persistOpenDraft() {
        if (uiState.editorOpen && !uiState.busy) persistDraftNow()
    }

    fun closeViewer() {
        uiState = uiState.copy(viewingNote = null)
    }

    fun clearNoteError() {
        uiState = uiState.copy(noteError = null)
    }

    fun click(note: CalendarNote, occurrenceDate: LocalDate = note.date, onUnlock: () -> Unit) {
        if (uiState.busy) return
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            val matches = withContext(Dispatchers.IO) { access.verify(occurrenceDate, note.text) }
            uiState = uiState.copy(busy = false)
            if (matches) {
                onUnlock()
            } else {
                uiState = uiState.copy(viewingNote = note)
            }
        }
    }

    fun save() {
        if (uiState.busy || !uiState.editorOpen) return
        val date = uiState.editorDate ?: return
        val editingId = uiState.editingNote?.id
        val text = uiState.editorText
        val editorNote = uiState.editorNote ?: return
        val oldReminder = uiState.editingNote?.reminder ?: "none"
        val violation = CalendarNotePolicy.validate(date, text, uiState.notes, editingId)
        if (violation != null) {
            uiState = uiState.copy(noteError = violation)
            return
        }

        val previousDraftWrite = draftWriteJob
        previousDraftWrite?.cancel()
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            previousDraftWrite?.join()
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val edited = editorNote.copy(
                        date = date, text = text,
                        tags = Regex("#[\\p{L}\\p{N}_]+").findAll(text).map { it.value }.distinct().toList(),
                    )
                    val saved = repository.saveNote(edited, create = editingId == null)
                    val scheduled = if (oldReminder != "none" || saved.reminder != "none")
                        runCatching { CalendarReminder.update(getApplication<Application>(), saved) }.isSuccess else true
                    drafts.remove(date, editingId)
                    repository.notes() to scheduled
                }
            }
            val error = result.exceptionOrNull()
            uiState = when {
                result.isSuccess -> uiState.copy(
                    notes = result.getOrThrow().first,
                    busy = false,
                    storageError = false,
                    reminderError = uiState.reminderError || !result.getOrThrow().second,
                    editorOpen = false,
                    editingNote = null,
                    editorDate = null,
                    editorText = "",
                    editorNote = null,
                    noteError = null,
                )
                error is CalendarNoteValidationException -> uiState.copy(
                    busy = false,
                    noteError = error.violation,
                )
                else -> uiState.copy(busy = false, storageError = true)
            }
        }
    }

    fun updateNote(note: CalendarNote, create: Boolean = false) {
        if (uiState.busy) return
        val oldReminder = if (create) "none" else uiState.notes.firstOrNull { it.id == note.id }?.reminder ?: "none"
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val saved = repository.saveNote(note, create)
                    val scheduled = if (oldReminder != "none" || saved.reminder != "none")
                        runCatching { CalendarReminder.update(getApplication<Application>(), saved) }.isSuccess else true
                    repository.notes() to scheduled
                }
            }
            val error = result.exceptionOrNull()
            uiState = when {
                result.isSuccess -> uiState.copy(notes = result.getOrThrow().first, busy = false, storageError = false,
                    reminderError = uiState.reminderError || !result.getOrThrow().second)
                error is CalendarNoteValidationException -> uiState.copy(busy = false, noteError = error.violation)
                else -> uiState.copy(busy = false, storageError = true)
            }
        }
    }

    fun delete(note: CalendarNote) {
        if (uiState.busy) return
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    repository.delete(note.id)
                    val cancelled = if (note.reminder != "none")
                        runCatching { CalendarReminder.cancel(getApplication<Application>(), note.id) }.isSuccess else true
                    drafts.remove(note.date, note.id)
                    repository.notes() to cancelled
                }
            }
            uiState = if (result.isSuccess) {
                uiState.copy(
                    notes = result.getOrThrow().first,
                    busy = false,
                    storageError = false,
                    reminderError = uiState.reminderError || !result.getOrThrow().second,
                    viewingNote = uiState.viewingNote?.takeUnless { it.id == note.id },
                )
            } else {
                uiState.copy(busy = false, storageError = true)
            }
        }
    }

    fun retryReminders() {
        if (uiState.busy) return
        val notes = uiState.notes
        uiState = uiState.copy(busy = true)
        viewModelScope.launch {
            val success = withContext(Dispatchers.IO) {
                notes.filter { it.reminder != "none" }.all { note ->
                    runCatching { CalendarReminder.update(getApplication<Application>(), note) }.isSuccess
                }
            }
            uiState = uiState.copy(busy = false, reminderError = !success)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { repository.notes() } }
            uiState = if (result.isSuccess) {
                uiState.copy(
                    notes = result.getOrThrow(),
                    loading = false,
                    storageError = false,
                )
            } else {
                uiState.copy(loading = false, storageError = true)
            }
        }
    }

    private fun scheduleDraftWrite() {
        val snapshot = draftSnapshot() ?: return
        draftWriteJob?.cancel()
        draftWriteJob = viewModelScope.launch {
            delay(DRAFT_WRITE_DELAY_MILLIS)
            val result = withContext(Dispatchers.IO) {
                runCatching { writeDraft(snapshot) }
            }
            if (result.isFailure) uiState = uiState.copy(storageError = true)
        }
    }

    private fun persistDraftNow() {
        val snapshot = draftSnapshot() ?: return
        draftWriteJob?.cancel()
        draftWriteJob = viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { writeDraft(snapshot) }
            }
            if (result.isFailure) uiState = uiState.copy(storageError = true)
        }
    }

    private fun draftSnapshot(): DraftSnapshot? {
        if (!uiState.editorOpen) return null
        val date = uiState.editorDate ?: return null
        return DraftSnapshot(date, uiState.editingNote, uiState.editorText, uiState.editorNote ?: return null)
    }

    private fun writeDraft(snapshot: DraftSnapshot) {
        val original = snapshot.note ?: CalendarNote("", snapshot.date, "", 0, 0)
        val unchanged = snapshot.text == original.text && snapshot.editor.copy(text = original.text) == original
        if (unchanged) {
            drafts.remove(snapshot.date, snapshot.note?.id)
        } else {
            drafts.putRich(snapshot.date, snapshot.note?.id, snapshot.text, snapshot.editor)
        }
    }

    private data class DraftSnapshot(
        val date: LocalDate,
        val note: CalendarNote?,
        val text: String,
        val editor: CalendarNote,
    )

    companion object {
        private const val DRAFT_WRITE_DELAY_MILLIS = 250L
    }
}
