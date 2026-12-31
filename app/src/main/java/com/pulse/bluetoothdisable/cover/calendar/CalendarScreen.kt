package com.pulse.bluetoothdisable.cover.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.window.Popup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.OffsetMapping
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.coverRecoveryHold
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    recoveryEnabled: Boolean = false,
    onRecoveryHold: () -> Unit = {},
    onUnlock: () -> Unit,
) {
    val state = viewModel.uiState
    val locale = LocalConfiguration.current.locales[0]
    var choosingDate by remember { mutableStateOf(false) }
    var searchingDate by remember { mutableStateOf(false) }
    var searchingNotes by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var moving by remember { mutableStateOf<CalendarNote?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                searchingDate = false
                searchingNotes = false
                query = ""
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var deleting by remember { mutableStateOf<CalendarNote?>(null) }
    val listState = rememberLazyListState()
    BackHandler(enabled = searchingNotes && !state.editorOpen && state.viewingNote == null) {
        searchingNotes = false
        query = ""
    }
    LaunchedEffect(searchingNotes) {
        if (searchingNotes) listState.scrollToItem(0)
    }
    val previousDescription = stringResource(R.string.calendar_previous_month)
    val nextDescription = stringResource(R.string.calendar_next_month)
    val addDescription = stringResource(R.string.calendar_add_note)
    val chooseDescription = stringResource(R.string.calendar_choose_date)
    val today = LocalDate.now()

    Scaffold(
        topBar = {
            TopAppBar(
                modifier = Modifier.testTag("calendar_toolbar"),
                title = {
                    Text(
                        stringResource(R.string.launcher_name_calendar),
                        modifier = Modifier.coverRecoveryHold(recoveryEnabled, onRecoveryHold),
                    )
                },
                actions = {
                    IconButton(onClick = { searchingNotes = !searchingNotes; if (!searchingNotes) query = "" }) {
                        Icon(Icons.Rounded.Search, contentDescription = stringResource(R.string.calendar_search_notes))
                    }
                    IconButton(onClick = { searchingDate = true }) {
                        Icon(Icons.Rounded.DateRange, contentDescription = stringResource(R.string.calendar_search_date))
                    }
                    TextButton(onClick = {
                        searchingNotes = false
                        query = ""
                        viewModel.today()
                    }) {
                        Text(
                            stringResource(R.string.calendar_today),
                            modifier = Modifier.coverRecoveryHold(recoveryEnabled, onRecoveryHold),
                        )
                    }
                },
            )
        },
        snackbarHost = {
            // The user can add a note from any scroll position, including the end of a long day.
            if (!state.editorOpen && state.noteError != null) {
                Snackbar(
                    modifier = Modifier.padding(12.dp),
                    action = {
                        TextButton(onClick = viewModel::clearNoteError) {
                            Text(stringResource(R.string.calendar_close), color = MaterialTheme.colorScheme.inversePrimary)
                        }
                    },
                ) { Text(calendarNoteErrorText(state.noteError)) }
            }
        },
        floatingActionButton = {
            if (query.isBlank()) FloatingActionButton(
                onClick = viewModel::add,
                modifier = Modifier.testTag("calendar_add").semantics { contentDescription = addDescription },
            ) {
                Text("+", style = MaterialTheme.typography.headlineMedium)
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).padding(bottom = 80.dp)
                .testTag(if (state.loading) "calendar_loading" else "calendar_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (searchingNotes) item {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().testTag("calendar_query"),
                    label = { Text(stringResource(R.string.calendar_search_notes)) }, singleLine = true)
            }
            if (query.isBlank()) item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.moveMonth(-1) },
                        enabled = !(state.month.year == CalendarDates.YEAR_RANGE.first && state.month.monthValue == 1),
                        modifier = Modifier.semantics { contentDescription = previousDescription },
                    ) {
                        Text("‹", style = MaterialTheme.typography.headlineMedium)
                    }
                    TextButton(
                        onClick = { choosingDate = true },
                        modifier = Modifier.weight(1f).semantics { contentDescription = chooseDescription },
                    ) {
                        Text(CalendarDates.formatMonth(state.month, locale), style = MaterialTheme.typography.titleLarge)
                    }
                    IconButton(
                        onClick = { viewModel.moveMonth(1) },
                        enabled = !(state.month.year == CalendarDates.YEAR_RANGE.last && state.month.monthValue == 12),
                        modifier = Modifier.semantics { contentDescription = nextDescription },
                    ) {
                        Text("›", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    DayOfWeek.entries.forEach { day ->
                        Box(Modifier.weight(1f).height(40.dp), contentAlignment = Alignment.Center) {
                            Text(day.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (query.isBlank()) items(CalendarDates.monthCells(state.month).chunked(7)) { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                            if (date != null) {
                                val selected = date == state.selectedDate
                                Surface(
                                    onClick = { viewModel.select(date) },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = if (date == today) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.padding(horizontal = 2.dp).widthIn(max = 44.dp).aspectRatio(1f)
                                        .testTag("calendar_day_$date")
                                        .semantics {
                                            contentDescription = CalendarDates.formatDate(date, locale)
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.bodyMedium)
                                            if (state.notes.any { CalendarRecurrence.occursOn(it, date) }) Box(Modifier.size(4.dp).background(LocalContentColor.current, CircleShape))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Text(
                    if (query.isBlank()) CalendarDates.formatDate(state.selectedDate, locale)
                    else stringResource(R.string.calendar_search_results),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (state.loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            if (state.storageError) {
                item {
                    Text(
                        stringResource(R.string.calendar_storage_error),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = viewModel::refresh) {
                        Text(stringResource(R.string.calendar_retry))
                    }
                }
            }
            if (state.draftCleanupError) {
                item {
                    Text(stringResource(R.string.calendar_draft_cleanup_error), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::retryDraftCleanup, enabled = !state.busy) {
                        Text(stringResource(R.string.calendar_retry))
                    }
                }
            }
            if (state.reminderError) {
                item {
                    Text(stringResource(R.string.calendar_reminder_error), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::retryReminders, enabled = !state.busy) { Text(stringResource(R.string.calendar_retry)) }
                }
            }
            val notes = state.notes.filter { note ->
                if (query.isBlank()) CalendarRecurrence.occursOn(note, state.selectedDate) else
                    note.matchesSearch(query)
            }
            item { Text(calendarNoteCount(notes.size, locale.language), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!state.loading && !state.storageError && notes.isEmpty()) {
                item {
                    Text(
                        stringResource(if (query.isBlank()) R.string.calendar_no_notes else R.string.calendar_no_search_results),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(notes, key = { it.id }) { note ->
                CalendarNoteCard(
                    note = note,
                    dateLabel = if (query.isBlank()) null else CalendarDates.formatDate(note.date, locale),
                    busy = state.busy,
                    onClick = {
                        if (query.isBlank()) viewModel.click(note, state.selectedDate, onUnlock)
                        else viewModel.preview(note)
                    },
                    onEdit = { viewModel.edit(note) },
                    onDelete = { deleting = note },
                    onMove = { moving = note },
                    onDuplicate = { viewModel.updateNote(note, create = true) },
                    onPin = { viewModel.updateNote(note.copy(isPinned = !note.isPinned)) },
                )
            }
        }
    }

    if (searchingDate) {
        CalendarDateSearch(notes = state.notes, loading = state.loading, failed = state.storageError,
            onDismiss = { searchingDate = false })
    }

    moving?.let { note ->
        CalendarDateDialog(note.date, onSelect = { date ->
            viewModel.updateNote(note.copy(date = date))
            moving = null
        }, onDismiss = { moving = null })
    }

    if (choosingDate) {
        CalendarDateDialog(
            state.selectedDate,
            onSelect = {
                viewModel.select(it)
                choosingDate = false
            },
            onDismiss = { choosingDate = false },
        )
    }

    state.editorNote?.let { editor ->
        CalendarNoteDialog(
            editing = state.editingNote != null,
            repeating = state.editingNote?.let { it.repeatRule != "none" } == true,
            note = editor,
            restoredDraft = state.restoredDraft,
            canDiscard = state.hasChanges || state.restoredDraft,
            busy = state.busy,
            failed = state.storageError,
            noteError = state.noteError,
            onDiscard = viewModel::discardDraft,
            onNoteChange = viewModel::updateEditorNote,
            onSave = viewModel::save,
            onDismiss = viewModel::closeEditor,
        )
    }

    if (deleting == null) state.viewingNote?.let { note ->
        CalendarNoteViewer(
            note = note,
            occurrenceDate = state.viewingDate ?: note.date,
            busy = state.busy,
            onEdit = { viewModel.edit(note) },
            onDelete = { deleting = note },
            onClose = viewModel::closeViewer,
        )
    }

    deleting?.let { note ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.calendar_delete_note)) },
            text = {
                Text(stringResource(if (note.repeatRule == "none") R.string.calendar_delete_confirmation
                    else R.string.calendar_recurring_delete_confirm))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.closeViewer()
                        viewModel.delete(note)
                        deleting = null
                    },
                ) {
                    Text(
                        stringResource(R.string.calendar_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CalendarNoteDialog(
    editing: Boolean,
    repeating: Boolean,
    note: CalendarNote,
    restoredDraft: Boolean,
    canDiscard: Boolean,
    busy: Boolean,
    failed: Boolean,
    noteError: CalendarNotePolicy.Violation?,
    onDiscard: () -> Unit,
    onNoteChange: ((CalendarNote) -> CalendarNote) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val date = note.date
    val validTime = CalendarNotePolicy.validTime(note)
    val bodyLimitMessage = stringResource(R.string.calendar_note_too_long, CalendarNotePolicy.MAX_TEXT_LENGTH)
    val titleLimitMessage = stringResource(R.string.calendar_title_too_long, CalendarNotePolicy.MAX_TITLE_LENGTH)
    var confirmingDiscard by remember { mutableStateOf(false) }
    var bodyValue by remember(note.id) { mutableStateOf(TextFieldValue(note.text, TextRange(note.text.length))) }
    var bodyFocused by remember { mutableStateOf(false) }
    var linkSelection by remember { mutableStateOf<TextRange?>(null) }
    val undo = remember(note.id) { mutableStateListOf<BodySnapshot>() }
    val redo = remember(note.id) { mutableStateListOf<BodySnapshot>() }

    fun snapshot() = BodySnapshot(bodyValue.copy(composition = null), note.styles)
    fun checkpoint() {
        if (undo.size >= 50) undo.removeAt(0)
        undo.add(snapshot())
        redo.clear()
    }
    fun restore(saved: BodySnapshot) {
        bodyValue = saved.value
        onNoteChange { it.copy(text = saved.value.text, styles = saved.styles) }
    }
    fun applyStyle(style: String, range: TextRange, url: String = "") {
        if (range.collapsed) return
        checkpoint()
        val span = CalendarTextSpan(range.min, range.max, style, url)
        onNoteChange { current ->
            val styles = current.styles
            current.copy(styles = when {
                style == "link" -> styles.filterNot {
                    it.style == "link" && it.start < range.max && it.end > range.min
                } + listOfNotNull(span.takeIf { url.isNotBlank() })
                span in styles -> styles - span
                else -> styles + span
            })
        }
    }
    var pendingReminder by remember { mutableStateOf<String?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val selected = pendingReminder
        pendingReminder = null
        if (granted && selected != null && NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            onNoteChange { it.copy(reminder = selected) }
        } else {
            Toast.makeText(context, R.string.calendar_reminder_permission_required, Toast.LENGTH_LONG).show()
        }
    }
    val tagColor = MaterialTheme.colorScheme.primary
    fun updateBody(value: TextFieldValue) {
        if (busy) return
        if (value.text.length > CalendarNotePolicy.MAX_TEXT_LENGTH) {
            Toast.makeText(context, bodyLimitMessage, Toast.LENGTH_LONG).show()
            return
        }
        if (value.text != bodyValue.text) {
            val adjusted = CalendarTextStyles.afterEdit(bodyValue.text, value.text, note.styles)
            checkpoint()
            onNoteChange { it.copy(text = value.text, styles = adjusted) }
        }
        bodyValue = value
    }
    fun insert(token: String) {
        val cursor = bodyValue.selection.max
        val prefix = bodyValue.text.take(cursor)
        val separator = when {
            prefix.isEmpty() || prefix.endsWith("\n") -> ""
            token == "#" -> if (prefix.endsWith(" ")) "" else " "
            else -> "\n"
        }
        val added = separator + token
        val next = prefix + added + bodyValue.text.drop(cursor)
        if (next.length <= CalendarNotePolicy.MAX_TEXT_LENGTH) {
            updateBody(TextFieldValue(next, selection = TextRange(cursor + added.length)))
        }
    }
    if (confirmingDiscard) {
        AlertDialog(
            onDismissRequest = { confirmingDiscard = false },
            title = { Text(stringResource(R.string.calendar_draft_discard)) },
            text = { Text(stringResource(R.string.calendar_draft_discard_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmingDiscard = false; onDiscard() },
                    modifier = Modifier.testTag("calendar_discard_confirm")) {
                    Text(stringResource(R.string.calendar_draft_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDiscard = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    linkSelection?.let { range ->
        val previous = note.styles.firstOrNull { it.style == "link" && it.start < range.max && it.end > range.min }
        val selected = bodyValue.text.substring(range.min, range.max)
        var url by remember(range) { mutableStateOf(previous?.url ?: selected.takeIf(CalendarTextStyles::validUrl).orEmpty()) }
        AlertDialog(
            onDismissRequest = { linkSelection = null },
            title = { Text(stringResource(R.string.calendar_link)) },
            text = {
                Column {
                    OutlinedTextField(value = url, onValueChange = { url = it.take(2048) }, singleLine = true,
                        label = { Text(stringResource(R.string.calendar_url)) }, placeholder = { Text("https://") })
                    if (previous != null) TextButton(onClick = {
                        applyStyle("link", range)
                        linkSelection = null
                    }) { Text(stringResource(R.string.calendar_unlink)) }
                }
            },
            confirmButton = {
                TextButton(enabled = CalendarTextStyles.validUrl(url.trim()), onClick = {
                    applyStyle("link", range, url.trim())
                    linkSelection = null
                }) { Text(stringResource(R.string.calendar_save)) }
            },
            dismissButton = { TextButton(onClick = { linkSelection = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    val formatBar: @Composable () -> Unit = {
        CalendarFormatBar(
            selected = bodyFocused && !bodyValue.selection.collapsed && linkSelection == null, busy = busy,
            remaining = CalendarNotePolicy.MAX_TEXT_LENGTH - bodyValue.text.length,
            canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty(),
            onFormat = { if (it == "link") linkSelection = bodyValue.selection else applyStyle(it, bodyValue.selection) },
            onInsert = ::insert,
            onUndo = { redo.add(snapshot()); restore(undo.removeAt(undo.lastIndex)) },
            onRedo = { undo.add(snapshot()); restore(redo.removeAt(redo.lastIndex)) },
        )
    }
    // A partially expanded sheet clips the fixed action row on smaller windows.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        dragHandle = null,
        sheetGesturesEnabled = !busy,
        sheetState = sheetState,
    ) {
        LaunchedEffect(failed, busy) {
            if (failed && !busy && !sheetState.isVisible) sheetState.show()
        }
        Column(Modifier.fillMaxWidth().imePadding()) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(if (editing) R.string.calendar_edit_note else R.string.calendar_add_note), style = MaterialTheme.typography.titleLarge)
                        Text(CalendarDates.formatDate(date, locale) + " • " + date.dayOfWeek.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (canDiscard) {
                        IconButton(onClick = { confirmingDiscard = true }, enabled = !busy,
                            modifier = Modifier.testTag("calendar_discard")) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.calendar_draft_discard))
                        }
                    }
                }
                if (restoredDraft) Text(stringResource(R.string.calendar_draft_restored),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                if (repeating) Text(stringResource(R.string.calendar_recurring_edit_hint,
                    CalendarDates.formatDate(date, locale)), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = note.title,
                    onValueChange = { value ->
                        if (value.length <= CalendarNotePolicy.MAX_TITLE_LENGTH) onNoteChange { it.copy(title = value) }
                        else Toast.makeText(context, titleLimitMessage, Toast.LENGTH_SHORT).show()
                    },
                    label = { Text(stringResource(R.string.calendar_note_title)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("calendar_note_title"),
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = note.isAllDay, onCheckedChange = { value -> onNoteChange { it.copy(isAllDay = value) } }, enabled = !busy)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.calendar_all_day), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (!note.isAllDay) {
                        var timeMenu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { timeMenu = true }, enabled = !busy,
                                contentPadding = PaddingValues(horizontal = 10.dp)) {
                                Text("${note.startTime} – ${note.endTime}")
                            }
                            DropdownMenu(expanded = timeMenu, onDismissRequest = { timeMenu = false }) {
                                listOf(true, false).forEach { start ->
                                    val time = if (start) note.startTime else note.endTime
                                    val label = stringResource(if (start) R.string.calendar_start else R.string.calendar_end)
                                    DropdownMenuItem(text = { Text("$label $time") }, onClick = {
                                        timeMenu = false
                                        val parts = time.split(":")
                                        TimePickerDialog(context, { _, h, m ->
                                            val selected = "%02d:%02d".format(java.util.Locale.ROOT, h, m)
                                            onNoteChange { if (start) it.copy(startTime = selected) else it.copy(endTime = selected) }
                                        }, parts.getOrNull(0)?.toIntOrNull() ?: 9, parts.getOrNull(1)?.toIntOrNull() ?: 0, true).show()
                                    })
                                }
                            }
                        }
                    }
                    var repeatMenu by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { repeatMenu = true }, enabled = !busy) {
                            Text(stringResource(calendarRepeatLabel(note.repeatRule)))
                        }
                        DropdownMenu(expanded = repeatMenu, onDismissRequest = { repeatMenu = false }) {
                            CalendarRecurrence.rules.forEach { rule ->
                                DropdownMenuItem(text = { Text(stringResource(calendarRepeatLabel(rule))) }, onClick = {
                                    repeatMenu = false
                                    onNoteChange { it.copy(repeatRule = rule) }
                                })
                            }
                        }
                    }
                }
                OutlinedTextField(value = bodyValue, onValueChange = ::updateBody, enabled = !busy,
                    label = { Text(stringResource(R.string.calendar_note_body)) },
                    trailingIcon = {
                        CalendarDictationButton(enabled = !busy, onResult = { recognized ->
                            val selection = bodyValue.selection
                            insertCalendarDictation(bodyValue.text, selection.start, selection.end, recognized)?.let { edit ->
                                updateBody(TextFieldValue(edit.text, TextRange(edit.cursor)))
                            }
                        })
                    },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { bodyFocused = it.isFocused }.testTag("calendar_note_text"), minLines = 3, maxLines = 6,
                    visualTransformation = VisualTransformation { source ->
                        TransformedText(calendarStyledBody(source.text, note.styles, tagColor), OffsetMapping.Identity)
                    },
                    isError = noteError != null || failed,
                    supportingText = { Text("${bodyValue.text.length} / ${CalendarNotePolicy.MAX_TEXT_LENGTH}") })
                if (!bodyFocused) formatBar()
                Text(stringResource(R.string.calendar_category), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("work", "personal", "important", "ideas").forEach { category ->
                        FilterChip(selected = note.category == category, onClick = { onNoteChange { it.copy(category = category) } },
                            label = { Text(stringResource(calendarCategoryLabel(category))) },
                            leadingIcon = { Box(Modifier.size(10.dp).background(categoryColor(category), CircleShape)) }, enabled = !busy)
                    }
                }
                Text(stringResource(R.string.calendar_reminder), style = MaterialTheme.typography.titleSmall)
                var reminderMenu by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { reminderMenu = true }, enabled = !busy) {
                        Icon(Icons.Rounded.NotificationsNone, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(calendarReminderLabel(note.reminder)))
                    }
                    DropdownMenu(expanded = reminderMenu, onDismissRequest = { reminderMenu = false }) {
                        CalendarReminder.options.forEach { option ->
                            DropdownMenuItem(text = { Text(stringResource(calendarReminderLabel(option))) }, onClick = {
                                reminderMenu = false
                                when {
                                    option == "none" -> onNoteChange { it.copy(reminder = option) }
                                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED -> {
                                        pendingReminder = option
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    !NotificationManagerCompat.from(context).areNotificationsEnabled() ->
                                        Toast.makeText(context, R.string.calendar_reminder_permission_required, Toast.LENGTH_LONG).show()
                                    else -> onNoteChange { it.copy(reminder = option) }
                                }
                            })
                        }
                    }
                }
                if (note.reminder != "none") Text(stringResource(R.string.calendar_reminder_approximate), style = MaterialTheme.typography.bodySmall)
                if (!validTime) Text(stringResource(R.string.calendar_time_invalid), color = MaterialTheme.colorScheme.error)
                noteError?.let { Text(calendarNoteErrorText(it), color = MaterialTheme.colorScheme.error) }
                if (failed) Text(stringResource(R.string.calendar_storage_error), color = MaterialTheme.colorScheme.error)
            }
            if (bodyFocused) Box(Modifier.padding(horizontal = 16.dp)) { formatBar() }
            // Keep the actions outside the scrolling content so the keyboard cannot hide them.
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                Button(onClick = onSave, enabled = note.text.isNotBlank() && validTime && !busy, modifier = Modifier.weight(1f).testTag("calendar_note_save")) { Text(stringResource(R.string.calendar_save)) }
            }
        }
    }
}

internal fun calendarReminderLabel(rule: String): Int = when (rule) {
    "at_start" -> R.string.calendar_reminder_at_start
    "15_min" -> R.string.calendar_reminder_15
    "60_min" -> R.string.calendar_reminder_60
    else -> R.string.calendar_reminder_none
}

internal fun calendarRepeatLabel(rule: String): Int = when (rule) {
    "daily" -> R.string.calendar_repeat_daily
    "weekly" -> R.string.calendar_repeat_weekly
    "monthly" -> R.string.calendar_repeat_monthly
    "yearly" -> R.string.calendar_repeat_yearly
    else -> R.string.calendar_repeat_none
}

private fun calendarNoteCount(count: Int, language: String): String {
    if (language != "ru") return "$count " + if (count == 1) "note" else "notes"
    val word = if (count % 100 in 11..14) "заметок" else when (count % 10) { 1 -> "заметка"; 2, 3, 4 -> "заметки"; else -> "заметок" }
    return "$count $word"
}

@Composable
private fun calendarNoteErrorText(error: CalendarNotePolicy.Violation): String =
    when (error) {
        CalendarNotePolicy.Violation.EMPTY -> stringResource(R.string.calendar_note_empty)
        CalendarNotePolicy.Violation.INVALID_TIME -> stringResource(R.string.calendar_time_invalid)
        CalendarNotePolicy.Violation.TOO_LONG -> stringResource(R.string.calendar_note_too_long, CalendarNotePolicy.MAX_TEXT_LENGTH)
        CalendarNotePolicy.Violation.DUPLICATE -> stringResource(R.string.calendar_note_duplicate)
        CalendarNotePolicy.Violation.DATE_LIMIT -> stringResource(R.string.calendar_note_limit)
    }

private data class BodySnapshot(val value: TextFieldValue, val styles: List<CalendarTextSpan>)

@Composable
private fun CalendarFormatBar(
    selected: Boolean,
    busy: Boolean,
    remaining: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onFormat: (String) -> Unit,
    onInsert: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
) {
    val scroll = rememberScrollState()
    val styles = listOf(
        Triple("bold", Icons.Rounded.FormatBold, R.string.calendar_format_bold),
        Triple("italic", Icons.Rounded.FormatItalic, R.string.calendar_format_italic),
        Triple("underline", Icons.Rounded.FormatUnderlined, R.string.calendar_format_underline),
        Triple("strike", Icons.Rounded.FormatStrikethrough, R.string.calendar_format_strike),
        Triple("link", Icons.Rounded.Link, R.string.calendar_link),
    )
    Box(Modifier.fillMaxWidth().testTag("calendar_format_bar"), contentAlignment = Alignment.Center) {
        if (selected) {
            // Reserve the toolbar height so the IME and the text field stay in place.
            Spacer(Modifier.height(48.dp))
            Popup(alignment = Alignment.Center) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 4.dp,
                ) {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        styles.forEach { (style, icon, label) ->
                            IconButton(enabled = !busy, onClick = { onFormat(style) }) {
                                Icon(icon, contentDescription = stringResource(label))
                            }
                        }
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = !busy && remaining >= 3, onClick = { onInsert("• ") }) {
                        Text(stringResource(R.string.calendar_insert_list))
                    }
                    TextButton(enabled = !busy && remaining >= 2, onClick = { onInsert("#") }) {
                        Text(stringResource(R.string.calendar_insert_tag))
                    }
                    IconButton(enabled = canUndo && !busy, onClick = onUndo) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.calendar_undo))
                    }
                    IconButton(enabled = canRedo && !busy, onClick = onRedo) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = stringResource(R.string.calendar_redo))
                    }
                }
            }
        }
    }
}
