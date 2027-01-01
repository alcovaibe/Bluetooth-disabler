package com.pulse.bluetoothdisable.cover.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.CoverSetupIcon
import com.pulse.bluetoothdisable.ui.CoverSetupSheet
import com.pulse.bluetoothdisable.ui.coverSetupFieldShape

/** The setup editor changes title and body; the repository retains the other note fields. */
@Composable
internal fun NoteEditorDialog(
    note: LocalNote?,
    busy: Boolean,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
    failed: Boolean = false,
) {
    var title by remember(note?.id) { mutableStateOf(note?.title.orEmpty()) }
    var body by remember(note?.id) { mutableStateOf(note?.body.orEmpty()) }
    CoverSetupSheet(
        onDismiss = onDismiss,
        busy = busy,
        confirmLabel = stringResource(R.string.notes_save),
        confirmEnabled = NotesPolicy.isValid(title, body),
        onConfirm = { if (!busy && NotesPolicy.isValid(title, body)) onSave(title, body) },
        testTag = "notes_setup_editor",
        actionTagPrefix = "notes_setup_editor",
    ) {
        CoverSetupIcon(Icons.Rounded.EditNote)
        Text(
            text = stringResource(if (note == null) R.string.notes_add else R.string.notes_edit_note),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= NotesPolicy.MAX_TITLE_LENGTH) title = it },
            enabled = !busy,
            label = { Text(stringResource(R.string.notes_title_label)) },
            supportingText = { Text("${title.length} / ${NotesPolicy.MAX_TITLE_LENGTH}") },
            singleLine = true,
            shape = coverSetupFieldShape(),
            modifier = Modifier.fillMaxWidth().testTag("notes_setup_title"),
        )
        OutlinedTextField(
            value = body,
            onValueChange = { if (it.length <= NotesPolicy.MAX_BODY_LENGTH) body = it },
            enabled = !busy,
            label = { Text(stringResource(R.string.notes_body_label)) },
            supportingText = { Text("${body.length} / ${NotesPolicy.MAX_BODY_LENGTH}") },
            minLines = 4,
            maxLines = 9,
            shape = coverSetupFieldShape(),
            modifier = Modifier.fillMaxWidth().testTag("notes_setup_body"),
        )
        if (failed) Text(
            stringResource(R.string.notes_storage_error),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("notes_setup_editor_error"),
        )
    }
}

@Composable
internal fun GenerateNotesDialog(onGenerate: (Int) -> Unit, onDismiss: () -> Unit) {
    CoverSetupSheet(
        onDismiss = onDismiss,
        busy = false,
        confirmLabel = null,
        confirmEnabled = false,
        onConfirm = {},
        testTag = "notes_setup_generator",
        actionTagPrefix = "notes_setup_generator",
    ) {
        CoverSetupIcon(Icons.Rounded.LibraryAdd)
        Text(
            text = stringResource(R.string.notes_generate_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.notes_generate_description),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        listOf(2, 5, 7, 10).chunked(2).forEach { counts ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                counts.forEach { count ->
                    val label = pluralStringResource(R.plurals.notes_setup_generate_count, count, count)
                    OutlinedButton(
                        onClick = { onGenerate(count) },
                        shape = coverSetupFieldShape(),
                        modifier = Modifier.weight(1f).testTag("notes_setup_generate_$count")
                            .semantics { contentDescription = label },
                    ) { Text(count.toString()) }
                }
            }
        }
    }
}
