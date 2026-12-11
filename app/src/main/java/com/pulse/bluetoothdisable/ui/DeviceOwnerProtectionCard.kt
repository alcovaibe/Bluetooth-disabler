package com.pulse.bluetoothdisable.ui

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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
    uiState: ProtectionUiState,
    onEnableProtection: () -> Unit,
    onDisableProtection: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
    val switchLabel = stringResource(R.string.owner_bluetooth_switch)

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
            modifier = Modifier.testTag("bluetooth_blocking_switch").semantics {
                contentDescription = switchLabel
                stateDescription = status
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth().testTag("device_owner_bluetooth_card"),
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
                    Surface(shape = RoundedCornerShape(16.dp), color = accent, contentColor = onAccent) {
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(30.dp))
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(
                        stringResource(R.string.owner_bluetooth_title),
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
                            modifier = Modifier.size(20.dp).testTag("bluetooth_blocking_progress"),
                            color = accent,
                            strokeWidth = 2.dp,
                        )
                    }
                    Text(
                        text = status,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.state == ProtectionState.ERROR) scheme.error else scheme.onSurface,
                        modifier = Modifier.weight(1f).testTag("bluetooth_blocking_status")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (compact) BlockingSwitch()
                }
                if (uiState.state == ProtectionState.ERROR || uiState.state == ProtectionState.UNSUPPORTED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(if (uiState.state == ProtectionState.ERROR)
                            errorMessageResource(uiState.error) else R.string.message_unsupported),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (uiState.state == ProtectionState.ERROR || uiState.state == ProtectionState.NOT_PROVISIONED) {
                    TextButton(onClick = onRefresh, modifier = Modifier.testTag("bluetooth_policy_refresh")) {
                        Text(stringResource(R.string.action_refresh))
                    }
                }
            }
        }
    }
}
