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
import androidx.compose.material.icons.rounded.Mic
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
                    TextButton(onClick = viewModel::today) {
                        Text(
                            stringResource(R.string.calendar_today),
                            modifier = Modifier.coverRecoveryHold(recoveryEnabled, onRecoveryHold),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = viewModel::add,
                modifier = Modifier.semantics { contentDescription = addDescription },
            ) {
                Text("+", style = MaterialTheme.typography.headlineMedium)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (searchingNotes) item {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.calendar_search_notes)) }, singleLine = true)
            }
            item {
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
            items(CalendarDates.monthCells(state.month).chunked(7)) { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                            if (date != null) {
                                val selected = date == state.selectedDate
                                Surface(
                                    onClick = { viewModel.select(date) },
                                    shape = CircleShape,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    border = if (date == today) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.size(44.dp)
                                        .testTag("calendar_day_$date")
                                        .semantics {
                                            contentDescription = CalendarDates.formatDate(date, locale)
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(date.dayOfMonth.toString())
                                            if (state.notes.any { CalendarRecurrence.occursOn(it, date) }) Text("•", style = MaterialTheme.typography.labelSmall)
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
            if (state.reminderError) {
                item {
                    Text(stringResource(R.string.calendar_reminder_error), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::retryReminders, enabled = !state.busy) { Text(stringResource(R.string.calendar_retry)) }
                }
            }
            if (!state.editorOpen && state.noteError != null) {
                item {
                    Text(
                        calendarNoteErrorText(state.noteError),
                        color = MaterialTheme.colorScheme.error,
                    )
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
                        else { viewModel.select(note.date); query = ""; searchingNotes = false }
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

    if (state.editorOpen) {
        CalendarNoteDialog(
            editing = state.editingNote != null,
            note = requireNotNull(state.editorNote),
            date = requireNotNull(state.editorDate),
            text = state.editorText,
            busy = state.busy,
            failed = state.storageError,
            noteError = state.noteError,
            onTextChange = viewModel::updateEditorText,
            onNoteChange = viewModel::updateEditorNote,
            onSave = viewModel::save,
            onDismiss = viewModel::closeEditor,
        )
    }

    state.viewingNote?.let { note ->
        AlertDialog(
            onDismissRequest = viewModel::closeViewer,
            title = { Text(stringResource(R.string.calendar_note)) },
            text = {
                Text(
                    note.text,
                    modifier = Modifier.fillMaxWidth().testTag("calendar_note_view"),
                )
            },
            confirmButton = {
                TextButton(onClick = viewModel::closeViewer) {
                    Text(stringResource(R.string.calendar_close))
                }
            },
        )
    }

    deleting?.let { note ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.calendar_delete_note)) },
            text = { Text(stringResource(R.string.calendar_delete_confirmation)) },
            confirmButton = {
                TextButton(
                    onClick = {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarNoteDialog(
    editing: Boolean,
    note: CalendarNote,
    date: LocalDate,
    text: String,
    busy: Boolean,
    failed: Boolean,
    noteError: CalendarNotePolicy.Violation?,
    onTextChange: (String) -> Unit,
    onNoteChange: ((CalendarNote) -> CalendarNote) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val context = LocalContext.current
    val validTime = note.isAllDay || note.startTime < note.endTime
    var bodyValue by remember(note.id) { mutableStateOf(TextFieldValue(text)) }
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
        val limited = value.text.take(CalendarNotePolicy.MAX_TEXT_LENGTH)
        val adjusted = CalendarTextStyles.afterEdit(bodyValue.text, limited, note.styles)
        if (limited != bodyValue.text) onNoteChange { it.copy(styles = adjusted) }
        bodyValue = value.copy(
            annotatedString = androidx.compose.ui.text.AnnotatedString(limited),
            selection = TextRange(value.selection.start.coerceIn(0, limited.length), value.selection.end.coerceIn(0, limited.length)),
            composition = if (value.text.length == limited.length) value.composition else null,
        )
        if (limited != text) onTextChange(limited)
    }
    // A partially expanded sheet clips the fixed action row on smaller windows.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DateRange, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(if (editing) R.string.calendar_edit_note else R.string.calendar_add_note), style = MaterialTheme.typography.titleLarge)
                        Text(CalendarDates.formatDate(date, locale) + " • " + date.dayOfWeek.getDisplayName(TextStyle.FULL, locale), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(
                    value = note.title,
                    onValueChange = { value -> onNoteChange { it.copy(title = value.take(100)) } },
                    label = { Text(stringResource(R.string.calendar_note_title)) },
                    trailingIcon = {
                        IconButton(
                            onClick = { Toast.makeText(context, R.string.calendar_voice_input_soon, Toast.LENGTH_SHORT).show() },
                            enabled = !busy,
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.calendar_voice_input))
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = note.isAllDay, onCheckedChange = { value -> onNoteChange { it.copy(isAllDay = value) } }, enabled = !busy)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.calendar_all_day))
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
                if (!note.isAllDay) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(true, false).forEach { start ->
                            val time = if (start) note.startTime else note.endTime
                            OutlinedButton(onClick = {
                                val parts = time.split(":")
                                TimePickerDialog(context, { _, h, m ->
                                    val selected = "%02d:%02d".format(java.util.Locale.ROOT, h, m)
                                    onNoteChange { if (start) it.copy(startTime = selected) else it.copy(endTime = selected) }
                                }, parts.getOrNull(0)?.toIntOrNull() ?: 9, parts.getOrNull(1)?.toIntOrNull() ?: 0, true).show()
                            }) { Text((if (start) stringResource(R.string.calendar_start) else stringResource(R.string.calendar_end)) + " " + time) }
                        }
                    }
                }
                OutlinedTextField(value = bodyValue, onValueChange = ::updateBody, enabled = !busy,
                    label = { Text(stringResource(R.string.calendar_note_body)) },
                    modifier = Modifier.fillMaxWidth().testTag("calendar_note_text"), minLines = 3, maxLines = 6,
                    visualTransformation = VisualTransformation { source ->
                        TransformedText(calendarStyledBody(source.text, note.styles, tagColor), OffsetMapping.Identity)
                    },
                    isError = noteError != null || failed,
                    supportingText = { Text("${bodyValue.text.length} / ${CalendarNotePolicy.MAX_TEXT_LENGTH}") })
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    val formats = listOf(
                        Triple("bold", Icons.Rounded.FormatBold, R.string.calendar_format_bold),
                        Triple("italic", Icons.Rounded.FormatItalic, R.string.calendar_format_italic),
                        Triple("underline", Icons.Rounded.FormatUnderlined, R.string.calendar_format_underline),
                        Triple("strike", Icons.Rounded.FormatStrikethrough, R.string.calendar_format_strike),
                    )
                    formats.forEach { (style, icon, label) ->
                        IconButton(enabled = !busy && !bodyValue.selection.collapsed, onClick = {
                            val start = bodyValue.selection.min
                            val end = bodyValue.selection.max
                            onNoteChange { current ->
                                val span = CalendarTextSpan(start, end, style)
                                current.copy(styles = if (span in current.styles) current.styles - span else current.styles + span)
                            }
                        }) { Icon(icon, contentDescription = stringResource(label)) }
                    }
                    TextButton(onClick = {
                        val insert = if (bodyValue.text.isEmpty() || bodyValue.text.endsWith("\n")) "• " else "\n• "
                        val next = bodyValue.text + insert
                        updateBody(TextFieldValue(next, selection = TextRange(next.length)))
                    }, enabled = !busy && bodyValue.text.length <= CalendarNotePolicy.MAX_TEXT_LENGTH - 3) {
                        Text(stringResource(R.string.calendar_insert_list))
                    }
                    TextButton(onClick = {
                        val next = bodyValue.text + if (bodyValue.text.isEmpty() || bodyValue.text.endsWith(" ")) "#" else " #"
                        updateBody(TextFieldValue(next, selection = TextRange(next.length)))
                    }, enabled = !busy && bodyValue.text.length <= CalendarNotePolicy.MAX_TEXT_LENGTH - 2) {
                        Text(stringResource(R.string.calendar_insert_tag))
                    }
                }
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
            // Keep the actions outside the scrolling content so the keyboard cannot hide them.
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                Button(onClick = onSave, enabled = text.trim().isNotEmpty() && validTime && !busy, modifier = Modifier.weight(1f).testTag("calendar_note_save")) { Text(stringResource(R.string.calendar_save)) }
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

private fun calendarRepeatLabel(rule: String): Int = when (rule) {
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
    stringResource(
        when (error) {
            CalendarNotePolicy.Violation.EMPTY -> R.string.calendar_note_empty
            CalendarNotePolicy.Violation.TOO_LONG -> R.string.calendar_note_too_long
            CalendarNotePolicy.Violation.DUPLICATE -> R.string.calendar_note_duplicate
            CalendarNotePolicy.Violation.DATE_LIMIT -> R.string.calendar_note_limit
        },
    )
