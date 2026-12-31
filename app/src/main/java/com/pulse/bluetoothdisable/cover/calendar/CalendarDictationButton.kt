package com.pulse.bluetoothdisable.cover.calendar

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulse.bluetoothdisable.R
import kotlinx.coroutines.delay

@Composable
internal fun CalendarDictationButton(enabled: Boolean, onResult: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    IconButton(enabled = enabled, onClick = { open = true }, modifier = Modifier.testTag("calendar_dictate")) {
        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.calendar_voice_input))
    }
    if (open && enabled) {
        CalendarDictationDialog(onDismiss = { open = false }, onResult = onResult)
    }
}

@Composable
private fun CalendarDictationDialog(onDismiss: () -> Unit, onResult: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val locale = LocalConfiguration.current.locales[0]
    var language by remember { mutableStateOf(if (locale.language == "ru") "ru-RU" else "en-US") }
    val insert by rememberUpdatedState(onResult)
    val dismiss by rememberUpdatedState(onDismiss)
    val session = remember(context, language, lifecycle) {
        CalendarSpeechSession(context, language) { text ->
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) insert(text)
            dismiss()
        }
    }
    fun close() {
        session.close()
        dismiss()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        session.permissionResult(it)
    }
    DisposableEffect(session) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && session.capturing) close()
        }
        lifecycle.addObserver(observer)
        session.check()
        onDispose {
            lifecycle.removeObserver(observer)
            session.close()
        }
    }
    val phase = session.phase
    LaunchedEffect(session, phase, session.progress) {
        val wait = when (phase) {
            SpeechPhase.CHECKING, SpeechPhase.STARTING -> 10_000L
            SpeechPhase.DOWNLOADING -> 90_000L
            SpeechPhase.LISTENING -> 60_000L
            SpeechPhase.PROCESSING -> 15_000L
            else -> return@LaunchedEffect
        }
        delay(wait)
        if (phase == session.phase) session.timeout()
    }
    AlertDialog(
        modifier = Modifier.testTag("calendar_dictation_dialog"),
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.calendar_voice_input)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (tag in listOf("ru-RU", "en-US")) {
                        FilterChip(
                            selected = tag == language, onClick = { language = tag },
                            enabled = !session.capturing && phase != SpeechPhase.DOWNLOADING,
                            label = { Text(if (tag == "ru-RU") "Русский" else "English") },
                        )
                    }
                }
                Text(
                    speechMessage(phase, session.progress),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        },
        confirmButton = {
            when (phase) {
                SpeechPhase.READY, SpeechPhase.UNVERIFIED, SpeechPhase.NO_MATCH, SpeechPhase.DENIED ->
                    TextButton(onClick = {
                        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            session.start { permission.launch(Manifest.permission.RECORD_AUDIO) }
                        }
                    }, modifier = Modifier.testTag("calendar_dictation_start")) {
                        Text(stringResource(R.string.calendar_speech_start))
                    }
                SpeechPhase.MISSING -> TextButton(onClick = session::download) {
                    Text(stringResource(R.string.calendar_speech_download))
                }
                SpeechPhase.LISTENING -> TextButton(onClick = session::stop) {
                    Text(stringResource(R.string.calendar_speech_stop))
                }
                SpeechPhase.PENDING, SpeechPhase.FAILED, SpeechPhase.BLOCKED, SpeechPhase.MANUAL_INSTALL ->
                    TextButton(onClick = session::check) { Text(stringResource(R.string.calendar_speech_check)) }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = ::close, modifier = Modifier.testTag("calendar_dictation_close")) {
                Text(stringResource(if (session.capturing) R.string.cancel else R.string.calendar_close))
            }
        },
    )
}

@Composable
private fun speechMessage(phase: SpeechPhase, progress: Int?): String = when (phase) {
    SpeechPhase.CHECKING -> stringResource(R.string.calendar_speech_checking)
    SpeechPhase.READY -> stringResource(R.string.calendar_speech_ready)
    SpeechPhase.UNVERIFIED -> stringResource(R.string.calendar_speech_unverified)
    SpeechPhase.MISSING -> stringResource(R.string.calendar_speech_missing)
    SpeechPhase.DOWNLOADING -> if (progress == null) stringResource(R.string.calendar_speech_downloading)
        else stringResource(R.string.calendar_speech_progress, progress)
    SpeechPhase.PENDING -> stringResource(R.string.calendar_speech_pending)
    SpeechPhase.UNSUPPORTED -> stringResource(R.string.calendar_speech_unavailable)
    SpeechPhase.BLOCKED -> stringResource(R.string.calendar_speech_blocked)
    SpeechPhase.DENIED -> stringResource(R.string.calendar_speech_denied)
    SpeechPhase.STARTING -> stringResource(R.string.calendar_speech_starting)
    SpeechPhase.LISTENING -> stringResource(R.string.calendar_speech_listening)
    SpeechPhase.PROCESSING -> stringResource(R.string.calendar_speech_processing)
    SpeechPhase.NO_MATCH -> stringResource(R.string.calendar_speech_empty)
    SpeechPhase.FAILED -> stringResource(R.string.calendar_speech_error)
    SpeechPhase.MANUAL_INSTALL -> stringResource(R.string.calendar_speech_manual)
}
