package com.pulse.bluetoothdisable.cover.calendar

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pulse.bluetoothdisable.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive

/** No provider is configured in the app. A future adapter must be passed explicitly. */
@Composable
internal fun CalendarDictationButton(
    enabled: Boolean,
    session: CalendarSpeechSession? = null,
    onResult: (String) -> Unit,
) {
    var open by remember(session, enabled) { mutableStateOf(false) }
    IconButton(enabled = enabled, onClick = { open = true }, modifier = Modifier.testTag("calendar_dictate")) {
        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.calendar_voice_input))
    }
    if (!open) return

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val insert by rememberUpdatedState(onResult)
    var phase by remember(session) {
        mutableStateOf(if (session == null) SpeechPhase.UNAVAILABLE else SpeechPhase.CHECKING)
    }
    var progress by remember(session) { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { open = false }
    if (session != null) {
        LaunchedEffect(session, phase) {
            try {
                when (phase) {
                    SpeechPhase.CHECKING -> phase = session.check()
                    SpeechPhase.DOWNLOADING -> {
                        progress = 0
                        session.download { progress = it }
                        phase = SpeechPhase.READY
                    }
                    SpeechPhase.PROCESSING -> {
                        val text = session.transcribe()
                        ensureActive()
                        if (open && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            open = false
                            insert(text)
                        }
                    }
                    else -> Unit
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                phase = SpeechPhase.FAILED
            }
        }
    }
    AlertDialog(
        modifier = Modifier.testTag("calendar_dictation_dialog"),
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.calendar_voice_input)) },
        text = {
            Text(when (phase) {
                SpeechPhase.UNAVAILABLE -> stringResource(R.string.calendar_speech_unavailable)
                SpeechPhase.CHECKING -> stringResource(R.string.calendar_speech_checking)
                SpeechPhase.MISSING -> stringResource(R.string.calendar_speech_missing)
                SpeechPhase.DOWNLOADING -> stringResource(R.string.calendar_speech_progress, progress)
                SpeechPhase.READY -> stringResource(R.string.calendar_speech_ready)
                SpeechPhase.PROCESSING -> stringResource(R.string.calendar_speech_processing)
                SpeechPhase.FAILED -> stringResource(R.string.calendar_speech_error)
            })
        },
        confirmButton = {
            when (phase) {
                SpeechPhase.MISSING -> TextButton(
                    onClick = { phase = SpeechPhase.DOWNLOADING },
                    modifier = Modifier.testTag("calendar_dictation_download"),
                ) { Text(stringResource(R.string.calendar_speech_download)) }
                SpeechPhase.READY -> TextButton(
                    onClick = { phase = SpeechPhase.PROCESSING },
                    modifier = Modifier.testTag("calendar_dictation_start"),
                ) { Text(stringResource(R.string.calendar_speech_start)) }
                SpeechPhase.FAILED -> TextButton(onClick = { phase = SpeechPhase.CHECKING }) {
                    Text(stringResource(R.string.calendar_speech_check))
                }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = { open = false }, modifier = Modifier.testTag("calendar_dictation_close")) {
                Text(stringResource(R.string.calendar_close))
            }
        },
    )
}
