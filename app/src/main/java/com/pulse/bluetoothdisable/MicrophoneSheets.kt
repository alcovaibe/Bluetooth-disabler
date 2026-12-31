package com.pulse.bluetoothdisable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.quicksettings.MicrophoneTileAction
import com.pulse.bluetoothdisable.ui.CoverModeBottomSheet
import com.pulse.bluetoothdisable.ui.CoverModeDialogActions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MicrophoneOptionsSheet(
    modeLabel: String,
    showCallAction: Boolean,
    showTimedAction: Boolean,
    tileAction: MicrophoneTileAction,
    canRequestTile: Boolean,
    onDismiss: () -> Unit,
    onChooseMode: () -> Unit,
    onCall: () -> Unit,
    onTimed: () -> Unit,
    onAddTile: () -> Unit,
) {
    var showTilePrompt by remember(tileAction) { mutableStateOf(false) }
    if (tileAction == MicrophoneTileAction.ADD && showTilePrompt) {
        MicrophoneTilePrompt(
            canRequestTile = canRequestTile,
            onDismiss = { showTilePrompt = false },
            onContinue = {
                showTilePrompt = false
                onAddTile()
            },
        )
        return
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer, dragHandle = null) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.mic_options), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            MicrophoneActionRow(Icons.Default.Mic, stringResource(R.string.mic_choose_mode, modeLabel), onChooseMode)
            if (showCallAction) MicrophoneActionRow(Icons.Default.Call, stringResource(R.string.mic_call_action), onCall)
            if (showTimedAction) MicrophoneActionRow(Icons.Default.Timer, stringResource(R.string.mic_timed_action), onTimed)
            when (tileAction) {
                MicrophoneTileAction.ADD -> MicrophoneActionRow(Icons.Default.AddBox, stringResource(R.string.mic_add_tile)) {
                    showTilePrompt = true
                }
                MicrophoneTileAction.CHECK_AFTER_UPDATE -> {
                    Text(stringResource(R.string.mic_tile_check_after_update), modifier = Modifier.padding(vertical = 12.dp),
                        style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.mic_tile_explanation), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (canRequestTile) {
                        TextButton(onClick = onAddTile, modifier = Modifier.align(Alignment.End)) {
                            Text(stringResource(R.string.mic_tile_add_if_missing))
                        }
                    } else {
                        Text(stringResource(R.string.mic_tile_manual_add), modifier = Modifier.padding(top = 12.dp))
                    }
                }
                MicrophoneTileAction.HIDDEN -> Unit
            }
        }
    }
}

@Composable
private fun MicrophoneTilePrompt(canRequestTile: Boolean, onDismiss: () -> Unit, onContinue: () -> Unit) {
    CoverModeBottomSheet(onDismiss = onDismiss, testTag = "microphone_tile_prompt") {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.mic_add_tile), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.mic_tile_explanation), modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (canRequestTile) {
                CoverModeDialogActions(onCancel = onDismiss, onContinue = onContinue, continueEnabled = true)
            } else {
                Text(stringResource(R.string.mic_tile_manual_add), modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        }
    }
}

@Composable
private fun MicrophoneIcon(icon: ImageVector) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun MicrophoneActionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MicrophoneIcon(icon)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MicrophoneModeSheet(
    currentMode: MicrophoneMode,
    hasActiveException: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (MicrophoneMode) -> Unit,
) {
    var selected by rememberSaveable(currentMode) { mutableStateOf(currentMode) }
    // Applying even the current mode would terminate a running timer or call exception.
    val changed = selected != currentMode
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer, dragHandle = null) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.mic_mode_title), modifier = Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.titleLarge)
            HorizontalDivider()
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).selectableGroup()) {
                MicrophoneMode.entries.forEach { mode ->
                    val (label, description, icon) = when (mode) {
                        MicrophoneMode.STRICT -> Triple(R.string.mic_mode_strict, R.string.mic_mode_strict_description, Icons.Default.Apps)
                        MicrophoneMode.CALLS -> Triple(R.string.mic_mode_calls, R.string.mic_mode_calls_description, Icons.Default.Call)
                        MicrophoneMode.TIMED -> Triple(R.string.mic_mode_timed, R.string.mic_mode_timed_description, Icons.Default.Timer)
                        MicrophoneMode.MANUAL -> Triple(R.string.mic_mode_manual, R.string.mic_mode_manual_description, Icons.Default.TouchApp)
                    }
                    Row(Modifier.fillMaxWidth().testTag("mic_mode_${mode.name}")
                        .selectable(selected = selected == mode, role = Role.RadioButton, onClick = { selected = mode }).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MicrophoneIcon(icon)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        RadioButton(selected = selected == mode, onClick = null)
                    }
                    HorizontalDivider()
                }
            }
            if (changed && hasActiveException) {
                Text(
                    stringResource(R.string.mic_mode_change_ends_exception),
                    modifier = Modifier.padding(top = 8.dp).testTag("mic_mode_warning")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.testTag("mic_mode_cancel")) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    enabled = changed,
                    onClick = { if (selected != currentMode) onConfirm(selected) },
                    modifier = Modifier.testTag("mic_mode_confirm"),
                ) { Text(stringResource(android.R.string.ok)) }
            }
        }
    }
}
