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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.policy.MicrophoneMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MicrophoneOptionsSheet(
    modeLabel: String,
    showCallAction: Boolean,
    showTimedAction: Boolean,
    onDismiss: () -> Unit,
    onChooseMode: () -> Unit,
    onCall: () -> Unit,
    onTimed: () -> Unit,
    onAddTile: () -> Unit,
) {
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
            MicrophoneActionRow(Icons.Default.AddBox, stringResource(R.string.mic_add_tile), onAddTile)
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
internal fun MicrophoneModeSheet(currentMode: MicrophoneMode, onDismiss: () -> Unit, onConfirm: (MicrophoneMode) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(currentMode) }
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
                    Row(Modifier.fillMaxWidth().selectable(selected = selected == mode, role = Role.RadioButton, onClick = { selected = mode }).padding(vertical = 12.dp),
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
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
                TextButton(onClick = { onConfirm(selected) }) { Text(stringResource(android.R.string.ok)) }
            }
        }
    }
}
