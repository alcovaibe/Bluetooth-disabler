package com.pulse.bluetoothdisable.cover.calendar

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import java.time.LocalDate

@Composable
internal fun CalendarNoteViewer(
    note: CalendarNote,
    occurrenceDate: LocalDate,
    busy: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.calendar_note)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("calendar_note_details"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (note.title.isNotBlank()) Text(note.title, style = MaterialTheme.typography.titleLarge)
                val time = if (note.isAllDay) stringResource(R.string.calendar_all_day)
                    else "${note.startTime} – ${note.endTime}"
                Text("${CalendarDates.formatDate(occurrenceDate, locale)} · $time")
                Text(stringResource(calendarCategoryLabel(note.category)), color = MaterialTheme.colorScheme.primary)
                if (note.isPinned) Text(stringResource(R.string.calendar_pinned))
                if (note.repeatRule != "none") {
                    Text(stringResource(R.string.calendar_recurring_from,
                        stringResource(calendarRepeatLabel(note.repeatRule)), CalendarDates.formatDate(note.date, locale)))
                }
                if (note.reminder != "none") {
                    Text(stringResource(R.string.calendar_reminder) + " · " + stringResource(calendarReminderLabel(note.reminder)))
                }
                SelectionContainer {
                    Text(calendarStyledBody(note.body, note.styles, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("calendar_note_view"),
                        style = MaterialTheme.typography.bodyLarge)
                }
                note.styles.filter { it.style == "link" && CalendarTextStyles.validUrl(it.url) }
                    .map { it.url }.distinct().forEach { url ->
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                .onFailure { Toast.makeText(context, R.string.calendar_link_error, Toast.LENGTH_SHORT).show() }
                        }) { Text(url) }
                    }
            }
        },
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.calendar_close)) }
        },
        dismissButton = {
            Row {
                IconButton(onClick = onDelete, enabled = !busy, modifier = Modifier.testTag("calendar_view_delete")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.calendar_delete),
                        tint = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onEdit, enabled = !busy, modifier = Modifier.testTag("calendar_view_edit")) {
                    Text(stringResource(R.string.calendar_edit_short))
                }
            }
        },
    )
}
