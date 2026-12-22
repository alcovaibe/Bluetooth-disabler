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
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R

internal fun calendarCategoryLabel(category: String): Int = when (category) {
    "work" -> R.string.calendar_category_work
    "important" -> R.string.calendar_category_important
    "ideas" -> R.string.calendar_category_ideas
    else -> R.string.calendar_category_personal
}

internal fun calendarCategorySearchName(category: String): String = when (category) {
    "work" -> "work работа"
    "important" -> "important важное"
    "ideas" -> "ideas идеи"
    else -> "personal личное"
}

private fun categoryColor(category: String): Color = when (category) {
    "work" -> Color(0xFF4F86F7)
    "important" -> Color(0xFFFFCB44)
    "ideas" -> Color(0xFFAB67E6)
    else -> Color(0xFF52BE82)
}

@Composable
internal fun CalendarNoteCard(
    note: CalendarNote,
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
                Text(stringResource(calendarCategoryLabel(note.category)), color = categoryColor(note.category), style = MaterialTheme.typography.labelMedium)
                if (note.title.isNotBlank()) Text(note.title, style = MaterialTheme.typography.titleMedium)
                Text(note.body, style = MaterialTheme.typography.bodyLarge)
                Text(if (note.isAllDay) stringResource(R.string.calendar_all_day) else "${note.startTime} – ${note.endTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onEdit, enabled = !busy) { Text(stringResource(R.string.calendar_edit_short)) }
                    TextButton(onClick = onDelete, enabled = !busy) { Text(stringResource(R.string.calendar_delete)) }
                    Box {
                        TextButton(onClick = { expanded = true }, enabled = !busy) { Text("•••") }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.calendar_copy_text)) }, onClick = {
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("", note.body))
                                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show(); expanded = false
                            })
                            DropdownMenuItem(text = { Text(stringResource(R.string.calendar_move)) }, onClick = { expanded = false; onMove() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.calendar_duplicate)) }, onClick = { expanded = false; onDuplicate() })
                            DropdownMenuItem(text = { Text(stringResource(if (note.isPinned) R.string.calendar_unpin else R.string.calendar_pin)) }, onClick = { expanded = false; onPin() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.calendar_share)) }, onClick = {
                                expanded = false
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, note.body), null))
                            })
                        }
                    }
                }
            }
        }
    }
}
