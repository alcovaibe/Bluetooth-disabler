package com.pulse.bluetoothdisable.cover.calendar

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.Alignment
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.pulse.bluetoothdisable.R

internal fun calendarCategoryLabel(category: String): Int = when (category) {
    "work" -> R.string.calendar_category_work
    "important" -> R.string.calendar_category_important
    "ideas" -> R.string.calendar_category_ideas
    else -> R.string.calendar_category_personal
}

internal fun categoryColor(category: String): Color = when (category) {
    "work" -> Color(0xFF4F86F7)
    "important" -> Color(0xFFFFCB44)
    "ideas" -> Color(0xFFAB67E6)
    else -> Color(0xFF52BE82)
}

@Composable
internal fun CalendarNoteCard(
    note: CalendarNote,
    dateLabel: String?,
    busy: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: () -> Unit,
    onDuplicate: () -> Unit,
    onPin: () -> Unit,
) {
    var expanded by remember(note.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val copied = stringResource(R.string.calendar_copied)
    OutlinedCard(onClick = onClick, enabled = !busy, shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Spacer(Modifier.width(4.dp).fillMaxHeight().background(categoryColor(note.category)))
            Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(50), color = categoryColor(note.category).copy(alpha = 0.16f)) {
                        Text(stringResource(calendarCategoryLabel(note.category)),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium)
                    }
                    if (note.isPinned) {
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Rounded.PushPin, contentDescription = stringResource(R.string.calendar_pinned),
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                if (dateLabel != null) Text(dateLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (note.title.isNotBlank()) Text(note.title, style = MaterialTheme.typography.titleMedium,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(calendarStyledBody(note.body, note.styles, MaterialTheme.colorScheme.primary),
                    style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Text(if (note.isAllDay) stringResource(R.string.calendar_all_day) else "${note.startTime} – ${note.endTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (note.repeatRule != "none") Text(stringResource(calendarRepeatLabel(note.repeatRule)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (note.reminder != "none") Text(stringResource(calendarReminderLabel(note.reminder)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(modifier = Modifier.weight(1f, fill = false), onClick = onEdit, enabled = !busy, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.calendar_edit_short))
                    }
                    IconButton(onClick = onDelete, enabled = !busy) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = stringResource(R.string.calendar_delete))
                    }
                    Box {
                        IconButton(onClick = { expanded = true }, enabled = !busy, modifier = Modifier.testTag("calendar_more")) {
                            Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(R.string.calendar_show_note_actions))
                        }
                        DropdownMenu(shape = RoundedCornerShape(16.dp), expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) }, text = { Text(stringResource(R.string.calendar_copy_text)) }, onClick = {
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", note.body))
                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show(); expanded = false
                            })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null) }, text = { Text(stringResource(R.string.calendar_move)) }, onClick = { expanded = false; onMove() })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) }, text = { Text(stringResource(R.string.calendar_duplicate)) }, onClick = { expanded = false; onDuplicate() })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) }, text = { Text(stringResource(if (note.isPinned) R.string.calendar_unpin else R.string.calendar_pin)) }, onClick = { expanded = false; onPin() })
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) }, text = { Text(stringResource(R.string.calendar_share)) }, onClick = {
                                expanded = false
                                val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, note.body)
                                runCatching { context.startActivity(Intent.createChooser(share, null)) }
                                    .onFailure { Toast.makeText(context, R.string.calendar_share_failed, Toast.LENGTH_SHORT).show() }
                            })
                        }
                    }
                }
            }
        }
    }
}
