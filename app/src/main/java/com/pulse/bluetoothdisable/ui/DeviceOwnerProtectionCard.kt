package com.pulse.bluetoothdisable.ui

import com.pulse.bluetoothdisable.policy.Restriction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.domain.ProtectionState

/** UI only: all policy changes still go through the existing ViewModel callbacks. */
@Composable
internal fun DeviceOwnerProtectionCard(
    kind: Restriction,
    title: String,
    uiState: ProtectionUiState,
    onEnableProtection: () -> Unit,
    onDisableProtection: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    microphoneCallPaused: Boolean = false,
    onMicrophoneCallAction: (() -> Unit)? = null,
) {
    var descriptionExpanded by rememberSaveable(kind) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val accent = if (dark) Color(0xFF90CAF9) else Color(0xFF1976D2)
    val onAccent = if (dark) Color(0xFF003258) else Color.White
    val active = uiState.state == ProtectionState.PROTECTED
    val busy = uiState.state == ProtectionState.ENABLING || uiState.state == ProtectionState.DISABLING
    val canToggle = uiState.state == ProtectionState.READY || active
    val checked = active || uiState.state == ProtectionState.ENABLING
    val status = stringResource(when (uiState.state) {
        ProtectionState.READY -> R.string.owner_blocking_inactive
        ProtectionState.PROTECTED -> R.string.owner_blocking_active
        ProtectionState.ENABLING -> R.string.owner_blocking_enabling
        ProtectionState.DISABLING -> R.string.owner_blocking_disabling
        ProtectionState.ERROR -> R.string.owner_blocking_error
        ProtectionState.NOT_PROVISIONED -> R.string.owner_blocking_unknown
        ProtectionState.UNSUPPORTED -> R.string.status_unsupported
    })
    val switchLabel = if (kind == Restriction.BLUETOOTH) stringResource(R.string.owner_bluetooth_switch)
        else stringResource(R.string.owner_switch_label, title)

    @Composable fun BlockingSwitch() {
        Switch(
            checked = checked,
            enabled = canToggle,
            onCheckedChange = { requested ->
                if (requested && uiState.state == ProtectionState.READY) onEnableProtection()
                else if (!requested && active) onDisableProtection()
            },
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent,
                checkedThumbColor = onAccent,
                uncheckedTrackColor = scheme.surfaceVariant,
                uncheckedThumbColor = scheme.onSurfaceVariant,
                uncheckedBorderColor = scheme.outline,
            ),
            modifier = Modifier.testTag("${kind.tag}_blocking_switch").semantics {
                contentDescription = switchLabel
                stateDescription = status
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("device_owner_${kind.tag}_card"),
        shape = RoundedCornerShape(24.dp),
        color = if (active || busy) {
            if (dark) Color(0xFF173857) else Color(0xFFDCEBFF)
        } else scheme.surfaceContainer,
        contentColor = scheme.onSurface,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(20.dp)) {
            val compact = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (kind in setOf(Restriction.BLUETOOTH, Restriction.CAMERAS, Restriction.MICROPHONE))
                            androidx.compose.ui.res.colorResource(R.color.ic_launcher_background) else accent,
                        contentColor = if (kind in setOf(Restriction.CAMERAS, Restriction.MICROPHONE)) Color.White else onAccent,
                    ) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            if (kind == Restriction.BLUETOOTH) {
                                Image(painterResource(R.mipmap.ic_launcher_foreground), null,
                                    Modifier.size(48.dp).testTag("bluetooth_app_icon"))
                            } else {
                                val icon = when (kind) {
                                    Restriction.CAMERAS -> Icons.Default.CameraAlt
                                    Restriction.MICROPHONE -> Icons.Default.Mic
                                    Restriction.LOCATION -> Icons.Default.LocationOn
                                    Restriction.WIFI -> Icons.Default.Wifi
                                    else -> error("Not a switch")
                                }
                                Icon(icon, contentDescription = null, modifier = Modifier.size(30.dp))
                            }
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (!compact) {
                        Spacer(Modifier.width(12.dp))
                        BlockingSwitch()
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp).testTag("${kind.tag}_blocking_progress"),
                            color = accent,
                            strokeWidth = 2.dp,
                        )
                    }
                    Text(
                        text = status,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.state == ProtectionState.ERROR) scheme.error else scheme.onSurface,
                        modifier = Modifier.weight(1f).testTag("${kind.tag}_blocking_status")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (compact) BlockingSwitch()
                }
                if (kind == Restriction.MICROPHONE && uiState.state != ProtectionState.UNSUPPORTED) {
                    if (canToggle && onMicrophoneCallAction != null) {
                        TextButton(onClick = onMicrophoneCallAction, modifier = Modifier.testTag("microphone_call_action")) {
                            Text(stringResource(R.string.mic_options), color = accent)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { descriptionExpanded = !descriptionExpanded },
                        modifier = Modifier.size(36.dp).testTag("${kind.tag}_info_toggle"),
                    ) {
                        Surface(
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color = accent.copy(alpha = 0.12f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, accent),
                            modifier = Modifier.size(24.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("i", color = accent, style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (descriptionExpanded) {
                    Text(
                        text = stringResource(when (kind) {
                            Restriction.BLUETOOTH -> R.string.owner_bluetooth_description
                            Restriction.CAMERAS -> R.string.owner_camera_description
                            Restriction.MICROPHONE -> R.string.owner_microphone_description
                            else -> R.string.owner_card_placeholder
                        }),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            .testTag("${kind.tag}_description"),
                    )
                }
                if (uiState.state == ProtectionState.ERROR || uiState.state == ProtectionState.UNSUPPORTED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (kind != Restriction.BLUETOOTH) stringResource(R.string.owner_policy_unavailable)
                        else stringResource(if (uiState.state == ProtectionState.ERROR)
                            errorMessageResource(uiState.error) else R.string.message_unsupported),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (uiState.state == ProtectionState.ERROR ||
                    (kind == Restriction.BLUETOOTH && uiState.state == ProtectionState.NOT_PROVISIONED)) {
                    TextButton(onClick = onRefresh, modifier = Modifier.testTag("${kind.tag}_policy_refresh")) {
                        Text(stringResource(R.string.action_refresh))
                    }
                }
            }
        }
    }
}
