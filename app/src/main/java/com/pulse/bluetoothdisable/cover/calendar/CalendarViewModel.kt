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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CalendarUiState(
    val selectedDate: LocalDate = LocalDate.now(),
    val month: YearMonth = YearMonth.from(selectedDate),
    val notes: List<CalendarNote> = emptyList(),
    val loading: Boolean = true,
    val storageError: Boolean = false,
    val reminderError: Boolean = false,
    val draftCleanupError: Boolean = false,
    val restoredDraft: Boolean = false,
    val editingNote: CalendarNote? = null,
    val editorNote: CalendarNote? = null,
    val viewingNote: CalendarNote? = null,
    val viewingDate: LocalDate? = null,
    val noteError: CalendarNotePolicy.Violation? = null,
    val busy: Boolean = false,
) {
    val editorOpen: Boolean get() = editorNote != null
    val hasChanges: Boolean get() = editorNote != null &&
        editorNote != (editingNote ?: CalendarNote("", editorNote.date, "", 0, 0))

    fun withoutEditor() = copy(
        editingNote = null, editorNote = null, restoredDraft = false, noteError = null, busy = false,
    )
}

class CalendarViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: CalendarNotesRepository = LocalCalendarNotesRepository(application)
    private val access = CalendarAccessManager(application)
    private val drafts = CalendarDraftStore(application)
    private var draftWriteJob: Job? = null
    private var refreshJob: Job? = null
    private val storageLock = Mutex()
    private val pendingReminders = mutableSetOf<String>()
    private val pendingCleanup = mutableSetOf<DraftKey>()

    var uiState by mutableStateOf(CalendarUiState())
        private set

    init {
        refresh()
    }

    // Cancellation cannot interrupt AtomicFile writes already in progress. Hold the lock until the
    // IO dispatcher returns so a queued read, save, discard or delete cannot be overtaken by a draft.
    private suspend fun <T> storage(block: () -> T): Result<T> = storageLock.withLock {
        withContext(Dispatchers.IO) { runCatching(block) }
    }

    fun select(date: LocalDate) {
        uiState = uiState.copy(selectedDate = date, month = YearMonth.from(date), noteError = null)
    }

    fun moveMonth(amount: Long) {
        val month = uiState.month.plusMonths(amount)
        if (month.year !in CalendarDates.YEAR_RANGE) return
        select(month.atDay(1))
    }

    fun today() = select(LocalDate.now())

    fun add() = openEditor(note = null, date = uiState.selectedDate)

    fun edit(note: CalendarNote) = openEditor(note = note, date = note.date)

    private fun openEditor(note: CalendarNote?, date: LocalDate) {
        if (uiState.busy || uiState.editorOpen) return
        uiState = uiState.copy(busy = true, noteError = null, viewingNote = null, viewingDate = null)
        viewModelScope.launch {
            if (uiState.loading) refreshJob?.join()
            if (note == null && uiState.notes.count { it.date == date } >= CalendarNotePolicy.MAX_NOTES_PER_DATE) {
                uiState = uiState.copy(busy = false, noteError = CalendarNotePolicy.Violation.DATE_LIMIT)
                return@launch
            }
            val key = draftKey(date, note?.id)
            val needsCleanup = key in pendingCleanup
            val draft = storage {
                if (needsCleanup) drafts.remove(date, note?.id)
                drafts.draft(date, note?.id)
            }
            if (draft.isFailure) {
                uiState = uiState.copy(busy = false, storageError = true)
                return@launch
            }
            pendingCleanup.remove(key)
            val base = note ?: CalendarNote("", date, "", 0, 0)
            val stored = draft.getOrNull()
            // Pin and date can be changed on the card while an edit is still in draft.
            val restored = stored?.editor?.let { editor ->
                base.copy(text = stored.text, title = editor.title, isAllDay = editor.isAllDay,
                    startTime = editor.startTime, endTime = editor.endTime, repeatRule = editor.repeatRule,
                    category = editor.category, reminder = editor.reminder, styles = editor.styles,
                    isPinned = note?.isPinned ?: editor.isPinned)
            } ?: stored?.let {
                base.copy(text = it.text, styles = CalendarTextStyles.afterEdit(base.text, it.text, base.styles))
            } ?: base
            uiState = uiState.copy(
                busy = false, editingNote = note, editorNote = restored, restoredDraft = stored != null,
                draftCleanupError = pendingCleanup.isNotEmpty(),
            )
        }
    }

    fun updateEditorNote(change: (CalendarNote) -> CalendarNote) {
        if (uiState.busy) return
        val note = uiState.editorNote ?: return
        val next = change(note)
        if (next.text.length > CalendarNotePolicy.MAX_TEXT_LENGTH) {
            uiState = uiState.copy(noteError = CalendarNotePolicy.Violation.TOO_LONG)
            return
        }
        uiState = uiState.copy(editorNote = next, noteError = null)
        scheduleDraftWrite(DRAFT_WRITE_DELAY_MILLIS)
    }

    fun closeEditor() = finishEditor(discard = false)

    fun discardDraft() = finishEditor(discard = true)

    private fun finishEditor(discard: Boolean) {
        val state = uiState
        val editor = state.editorNote ?: return
        if (state.busy) return
        if (!state.hasChanges && !state.restoredDraft && draftWriteJob == null) {
            uiState = state.withoutEditor()
            return
        }
        draftWriteJob?.cancel()
        uiState = state.copy(busy = true)
        viewModelScope.launch {
            val result = storage {
                if (discard) drafts.remove(editor.date, state.editingNote?.id) else writeDraft(state)
            }
            draftWriteJob = null
            // Leave all fields intact for a retry if the final write failed.
            uiState = if (result.isSuccess) uiState.withoutEditor()
                else uiState.copy(busy = false, storageError = true)
        }
    }

    fun persistOpenDraft() {
        if (uiState.editorOpen && !uiState.busy) scheduleDraftWrite(0L)
    }

    fun closeViewer() {
        uiState = uiState.copy(viewingNote = null, viewingDate = null)
    }

    /** Text search can open a preview directly. Only an explicit tap on a day checks access. */
    fun preview(note: CalendarNote) {
        if (!uiState.busy) uiState = uiState.copy(viewingNote = note, viewingDate = note.date)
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
            if (uiState.selectedDate != occurrenceDate) return@launch
            if (matches) onUnlock()
            else uiState = uiState.copy(viewingNote = note, viewingDate = occurrenceDate)
        }
    }

    fun save() {
        val editor = uiState.editorNote ?: return
        if (uiState.busy) return
        val previous = uiState.editingNote
        val violation = if (!CalendarNotePolicy.validTime(editor)) CalendarNotePolicy.Violation.INVALID_TIME
            else CalendarNotePolicy.validate(editor.date, editor.text, uiState.notes, previous?.id)
        if (violation != null) {
            uiState = uiState.copy(noteError = violation)
            return
        }
        commit(previous, editor.copy(tags = CalendarNotePolicy.tagsAfterEdit(previous, editor.text)), fromEditor = true)
    }

    fun updateNote(note: CalendarNote, create: Boolean = false) {
        val previous = if (create) null else uiState.notes.firstOrNull { it.id == note.id } ?: return
        commit(previous, note)
    }

    fun delete(note: CalendarNote) = commit(previous = note, next = null)

    /** Once the encrypted note file is committed, retries must only repeat outstanding side effects. */
    private fun commit(previous: CalendarNote?, next: CalendarNote?, fromEditor: Boolean = false) {
        if (uiState.busy || (uiState.editorOpen && !fromEditor)) return
        val draft = when {
            fromEditor -> draftKey(requireNotNull(next).date, previous?.id)
            next == null -> draftKey(requireNotNull(previous).date, previous.id)
            else -> null
        }
        val needsReminder = (previous != null && (previous.reminder != "none" || previous.id in pendingReminders)) ||
            (next != null && next.reminder != "none")
        draftWriteJob?.cancel()
        draftWriteJob = null
        uiState = uiState.copy(busy = true, noteError = null)
        viewModelScope.launch {
            val result = storage {
                val saved = if (next != null) repository.saveNote(next, create = previous == null) else {
                    repository.delete(requireNotNull(previous).id)
                    null
                }
                val id = saved?.id ?: requireNotNull(previous).id
                val cleared = draft == null || runCatching { drafts.remove(draft.date, draft.noteId) }.isSuccess
                val scheduled = !needsReminder || updateReminder(id, saved)
                CommittedChange(id, saved, cleared, scheduled)
            }
            val change = result.getOrElse { error ->
                uiState = if (error is CalendarNoteValidationException)
                    uiState.copy(busy = false, noteError = error.violation)
                else uiState.copy(busy = false, storageError = true)
                if (fromEditor) persistOpenDraft()
                return@launch
            }
            if (draft != null) {
                if (change.cleared) pendingCleanup.remove(draft) else pendingCleanup.add(draft)
            }
            if (change.scheduled) pendingReminders.remove(change.id) else pendingReminders.add(change.id)
            val updated = uiState.notes.filterNot { it.id == change.id } + listOfNotNull(change.saved)
            uiState = uiState.withoutEditor().copy(
                notes = CalendarNotePolicy.sorted(updated), storageError = false,
                reminderError = pendingReminders.isNotEmpty(), draftCleanupError = pendingCleanup.isNotEmpty(),
                viewingNote = null, viewingDate = null,
            )
            if (previous != null && next != null && previous.date != next.date) select(next.date)
        }
    }

    private fun updateReminder(id: String, note: CalendarNote?): Boolean = runCatching {
        if (note == null || note.reminder == "none") CalendarReminder.cancel(getApplication<Application>(), id)
        else CalendarReminder.update(getApplication<Application>(), note)
    }.isSuccess

    fun retryReminders() {
        if (uiState.busy) return
        val notes = uiState.notes.associateBy { it.id }
        val pending = pendingReminders.toList()
        uiState = uiState.copy(busy = true)
        viewModelScope.launch {
            val retried = storage { pending.filter { updateReminder(it, notes[it]) } }
            pendingReminders.removeAll(retried.getOrNull().orEmpty().toSet())
            uiState = uiState.copy(busy = false, reminderError = pendingReminders.isNotEmpty())
        }
    }

    fun retryDraftCleanup() {
        if (uiState.busy) return
        val pending = pendingCleanup.toList()
        uiState = uiState.copy(busy = true)
        viewModelScope.launch {
            val retried = storage { pending.filter { runCatching { drafts.remove(it.date, it.noteId) }.isSuccess } }
            pendingCleanup.removeAll(retried.getOrNull().orEmpty().toSet())
            uiState = uiState.copy(busy = false, draftCleanupError = pendingCleanup.isNotEmpty())
        }
    }

    fun refresh() {
        refreshJob = viewModelScope.launch {
            val result = storage { repository.notes() }
            uiState = if (result.isSuccess) {
                uiState.copy(notes = result.getOrThrow(), loading = false, storageError = false)
            } else {
                uiState.copy(loading = false, storageError = true)
            }
        }
    }

    private fun scheduleDraftWrite(waitMillis: Long) {
        val state = uiState
        draftWriteJob?.cancel()
        draftWriteJob = viewModelScope.launch {
            delay(waitMillis)
            if (storage { writeDraft(state) }.isFailure) uiState = uiState.copy(storageError = true)
        }
    }

    private fun writeDraft(state: CalendarUiState) {
        val editor = requireNotNull(state.editorNote)
        if (state.hasChanges) drafts.putRich(editor.date, state.editingNote?.id, editor.text, editor)
        else drafts.remove(editor.date, state.editingNote?.id)
    }

    // CalendarDraftStore keys edits by ID even after a move. Resolve that same pending removal
    // before editing again, so a later retry can never remove a fresh draft on the new date.
    private fun draftKey(date: LocalDate, noteId: String?): DraftKey =
        pendingCleanup.firstOrNull { it.noteId == noteId && (noteId != null || it.date == date) }
            ?: DraftKey(date, noteId)

    private data class DraftKey(val date: LocalDate, val noteId: String?)
    private data class CommittedChange(
        val id: String,
        val saved: CalendarNote?,
        val cleared: Boolean,
        val scheduled: Boolean,
    )

    companion object {
        private const val DRAFT_WRITE_DELAY_MILLIS = 250L
    }
}
