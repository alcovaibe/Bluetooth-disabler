package com.pulse.bluetoothdisable.cover.notes

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.coerceIn
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
import com.pulse.bluetoothdisable.cover.CoverTheme
import com.pulse.bluetoothdisable.cover.enableCoverEdgeToEdge
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.ui.CoverModeConfirmationDialog
import com.pulse.bluetoothdisable.ui.CoverSetupActions
import com.pulse.bluetoothdisable.ui.CoverSetupInstructions
import com.pulse.bluetoothdisable.ui.CoverSetupScaffold
import com.pulse.bluetoothdisable.ui.CoverSetupStep
import com.pulse.bluetoothdisable.ui.coverSetupFieldShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotesCoverSetupActivity : ComponentActivity() {
    private lateinit var setupData: NotesSetupData

    // Expose the non-sensitive load phase for lifecycle/instrumentation diagnostics.
    internal val notesLoadPhase: NotesSetupLoadPhase
        get() = when {
            setupData.state.loading -> NotesSetupLoadPhase.LOADING
            setupData.state.storageError -> NotesSetupLoadPhase.ERROR
            else -> NotesSetupLoadPhase.READY
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableCoverEdgeToEdge()
        val repository = LocalNotesRepository(this)
        setupData = NotesSetupData(repository)
        // The initial load belongs to the Activity, not to the Compose frame clock.
        // Start it even if the first composition is delayed or recreated.
        lifecycleScope.launch { setupData.reload() }
        setContent {
            CoverTheme(this) {
                NotesSetupScreen(
                    repository = repository,
                    setupData = setupData,
                    scope = lifecycleScope,
                    onCancel = ::finish,
                    onComplete = { note, start, end, onResult ->
                        lifecycleScope.launch {
                            val success = withContext(Dispatchers.IO) {
                                runCatching {
                                    CoverModeManager(this@NotesCoverSetupActivity)
                                        .activateNotes(note.id, start, end, note.body)
                                }.isSuccess
                            }
                            if (success) {
                                Toast.makeText(
                                    this@NotesCoverSetupActivity,
                                    R.string.notes_setup_completed,
                                    Toast.LENGTH_SHORT,
                                ).show()
                                CoverModeNavigator.openCover(this@NotesCoverSetupActivity, CoverMode.NOTES)
                            } else {
                                onResult(false)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun NotesCoverConfirmationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    CoverModeConfirmationDialog(
        titleRes = R.string.notes_cover_confirm_title,
        messageRes = R.string.notes_cover_confirm_message,
        onContinue = onContinue,
        onDismiss = onDismiss,
    )
}

private enum class NotesSetupStep { NOTES, SECRET }
internal enum class NotesSetupLoadPhase { LOADING, READY, ERROR }

private data class NotesSetupListState(
    val notes: List<LocalNote> = emptyList(),
    val loading: Boolean = true,
    val storageError: Boolean = false,
)

/** Activity-owned snapshot; publication of the list and loading result is atomic. */
private class NotesSetupData(private val repository: LocalNotesRepository) {
    var state by mutableStateOf(NotesSetupListState())
        private set

    suspend fun reload() {
        state = state.copy(loading = true, storageError = false)
        val result = withContext(Dispatchers.IO) {
            // Access taps only work on text notes, not checklist rows.
            runCatching { repository.notes().filter { it.type == NoteType.TEXT } }
        }
        state = NotesSetupListState(
            notes = result.getOrDefault(emptyList()),
            loading = false,
            storageError = result.isFailure,
        )
    }

    fun reportStorageError() {
        state = state.copy(storageError = true)
    }
}

@Composable
private fun NotesSetupScreen(
    repository: LocalNotesRepository,
    setupData: NotesSetupData,
    scope: CoroutineScope,
    onCancel: () -> Unit,
    onComplete: (LocalNote, Int, Int, (Boolean) -> Unit) -> Unit,
) {
    val language = LocalConfiguration.current.locales[0].language
    val (notes, loading, storageError) = setupData.state
    var selectedId by remember { mutableStateOf<String?>(null) }
    var step by remember { mutableStateOf(NotesSetupStep.NOTES) }
    var editing by remember { mutableStateOf<LocalNote?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showGenerate by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var setupFailed by remember { mutableStateOf(false) }
    var editorError by remember { mutableStateOf(false) }
    val pageScroll = rememberScrollState()
    val noteList = rememberLazyListState()

    suspend fun reload() {
        setupData.reload()
        if (selectedId != null && setupData.state.notes.none { it.id == selectedId }) selectedId = null
    }

    fun goBack() {
        if (saving) return
        if (step == NotesSetupStep.SECRET) {
            setupFailed = false
            step = NotesSetupStep.NOTES
        } else onCancel()
    }

    val selected = selectedId?.let { id -> notes.firstOrNull { it.id == id } }
    CoverSetupScaffold(
        title = stringResource(R.string.notes_setup_title),
        busy = saving,
        onBack = ::goBack,
    ) { content ->
        if (step == NotesSetupStep.NOTES) {
            Column(
                content.testTag("notes_setup_screen").verticalScroll(pageScroll).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CoverSetupStep(stringResource(R.string.notes_setup_choose_step))
                CoverSetupInstructions(
                    title = stringResource(R.string.notes_select_access_note),
                    text = stringResource(R.string.notes_setup_description),
                )
                OutlinedButton(
                    onClick = { creating = true; editing = null; editorError = false },
                    enabled = !saving && !loading,
                    shape = coverSetupFieldShape(),
                    modifier = Modifier.fillMaxWidth().testTag("notes_setup_add"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.notes_add))
                }
                OutlinedButton(
                    onClick = { showGenerate = true },
                    enabled = !saving && !loading,
                    shape = coverSetupFieldShape(),
                    modifier = Modifier.fillMaxWidth().testTag("notes_setup_generate"),
                ) {
                    Icon(Icons.Rounded.LibraryAdd, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.notes_generate))
                }
                if (storageError) {
                    Text(
                        stringResource(R.string.notes_storage_error),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("notes_setup_storage_error"),
                    )
                    TextButton(
                        onClick = { if (!setupData.state.loading && !saving) scope.launch { reload() } },
                        enabled = !loading && !saving,
                        modifier = Modifier.testTag("notes_setup_retry"),
                    ) {
                        Text(stringResource(R.string.notes_retry))
                    }
                }
                if (loading) {
                    CircularProgressIndicator(
                        Modifier.align(Alignment.CenterHorizontally).testTag("notes_setup_loading"),
                    )
                } else if (notes.isEmpty()) {
                    if (!storageError) Text(stringResource(R.string.notes_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    // Constrain the inner list so a large library cannot push the controls off screen.
                    LazyColumn(
                        state = noteList,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp)
                            .selectableGroup().testTag("notes_setup_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(notes, key = { it.id }) { note ->
                            SetupNoteRow(
                                note = note,
                                selected = selectedId == note.id,
                                enabled = !saving,
                                onSelect = { selectedId = note.id },
                                onEdit = { editing = note; creating = false; editorError = false },
                            )
                        }
                    }
                }
                if (selected != null && selected.body.isBlank()) {
                    Text(stringResource(R.string.notes_setup_needs_text), color = MaterialTheme.colorScheme.error)
                }
                NotesRecoveryWarning()
                CoverSetupActions(
                    primary = stringResource(R.string.continue_action),
                    enabled = !loading && selected?.body?.isNotBlank() == true,
                    busy = saving,
                    onConfirm = {
                        if (!saving && selected?.body?.isNotBlank() == true) {
                            step = NotesSetupStep.SECRET
                            setupFailed = false
                        }
                    },
                    onCancel = ::goBack,
                    confirmTag = "notes_setup_continue",
                )
            }
        } else if (selected != null) {
            SecretSelectionStep(
                modifier = content,
                note = selected,
                saving = saving,
                failed = setupFailed,
                onBack = ::goBack,
                onFinish = { start, end ->
                    if (!saving && NotesPolicy.isValidSecretRange(selected.body, start, end)) {
                        saving = true
                        setupFailed = false
                        onComplete(selected, start, end) { success ->
                            saving = false
                            setupFailed = !success
                        }
                    }
                },
            )
        }
    }

    if (creating || editing != null) {
        NoteEditorDialog(
            note = editing,
            busy = saving,
            failed = editorError,
            onSave = { title, body ->
                if (!saving) {
                    val current = editing
                    saving = true
                    editorError = false
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { repository.save(title, body, current?.id, current?.pinned) }
                        }
                        if (result.isSuccess) {
                            selectedId = result.getOrThrow().id
                            reload()
                            creating = false
                            editing = null
                        } else {
                            editorError = true
                        }
                        saving = false
                    }
                }
            },
            onDismiss = { if (!saving) { creating = false; editing = null } },
        )
    }

    if (showGenerate) {
        GenerateNotesDialog(
            onGenerate = { count ->
                if (!saving) {
                    showGenerate = false
                    saving = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                NotesGenerator.generate(count, language).forEach { generated ->
                                    repository.save(generated.title, generated.body)
                                }
                            }
                        }
                        reload()
                        if (result.isFailure) setupData.reportStorageError()
                        saving = false
                    }
                }
            },
            onDismiss = { showGenerate = false },
        )
    }
}

@Composable
private fun SetupNoteRow(
    note: LocalNote,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = coverSetupFieldShape(),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                .testTag("notes_setup_note_${note.id}").padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, enabled = enabled, onClick = null)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    note.title.ifBlank { stringResource(R.string.notes_note) },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (note.body.isNotBlank()) {
                    Text(note.body, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onEdit, enabled = enabled, modifier = Modifier.testTag("notes_setup_edit_${note.id}")) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.notes_edit))
            }
        }
    }
}

@Composable
private fun NotesRecoveryWarning() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null)
            Text(stringResource(R.string.notes_setup_delete_warning), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SecretSelectionStep(
    modifier: Modifier,
    note: LocalNote,
    saving: Boolean,
    failed: Boolean,
    onBack: () -> Unit,
    onFinish: (Int, Int) -> Unit,
) {
    // Keep only the selection in memory. Do not copy the fragment to a separate label or saved state.
    var selection by remember(note.id, note.body) { mutableStateOf(TextRange.Zero) }
    val start = selection.min
    val end = selection.max
    val valid = NotesPolicy.isValidSecretRange(note.body, start, end)
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CoverSetupStep(stringResource(R.string.notes_setup_fragment_step))
        Text(note.title.ifBlank { stringResource(R.string.notes_note) }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.notes_secret_instruction), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = TextFieldValue(text = note.body, selection = selection),
            onValueChange = { changed -> selection = changed.selection.coerceIn(0, note.body.length) },
            readOnly = true,
            enabled = !saving,
            label = { Text(stringResource(R.string.notes_body_label)) },
            supportingText = {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.notes_secret_hint), modifier = Modifier.weight(1f))
                    Text("${end - start} / ${NotesPolicy.MAX_SECRET_LENGTH}", Modifier.testTag("notes_setup_count"))
                }
            },
            minLines = 4,
            maxLines = 9,
            isError = !selection.collapsed && !valid,
            shape = coverSetupFieldShape(),
            modifier = Modifier.fillMaxWidth().testTag("notes_setup_fragment"),
        )
        CoverSetupInstructions(
            title = stringResource(R.string.notes_setup_entry_title),
            text = stringResource(R.string.notes_setup_entry_description),
        )
        NotesRecoveryWarning()
        if (failed) Text(stringResource(R.string.notes_setup_failed), color = MaterialTheme.colorScheme.error)
        CoverSetupActions(
            primary = stringResource(R.string.notes_finish_setup),
            enabled = valid,
            busy = saving,
            onConfirm = { if (valid && !saving) onFinish(start, end) },
            onCancel = onBack,
            confirmTag = "notes_setup_save",
            cancel = stringResource(R.string.notes_back),
        )
    }
}
