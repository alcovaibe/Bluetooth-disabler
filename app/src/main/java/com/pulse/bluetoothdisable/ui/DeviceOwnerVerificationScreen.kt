package com.pulse.bluetoothdisable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveModerator
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.admin.DeviceOwnerManager
import com.pulse.bluetoothdisable.domain.DeviceOwnerStatus
import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme

/** Read-only check of this application's Device Owner assignment. */
@Composable
internal fun DeviceOwnerVerificationScreen(
    onBack: () -> Unit,
    deviceOwnerStatus: DeviceOwnerStatus? = null,
) {
    val context = LocalContext.current
    val status = remember(context, deviceOwnerStatus) {
        deviceOwnerStatus ?: DeviceOwnerManager(context)
    }
    var assigned by remember(status) { mutableStateOf(status.isDeviceOwner()) }
    var wizardOpen by remember(status) { mutableStateOf(false) }
    var recoveryPending by remember(status) { mutableStateOf(PolicyTransactions.recoveryPending()) }
    if (wizardOpen) {
        OwnerRemovalWizard(onClose = {
            assigned = status.isDeviceOwner()
            recoveryPending = PolicyTransactions.recoveryPending()
            wizardOpen = false
        })
        return
    }

    BackHandler(onBack = onBack)
    DeviceOwnerVerificationContent(
        assigned = assigned,
        onBack = onBack,
        onRefresh = {
            assigned = status.isDeviceOwner()
            recoveryPending = PolicyTransactions.recoveryPending()
        },
        recoveryPending = recoveryPending,
        onRemove = {
            assigned = status.isDeviceOwner()
            wizardOpen = assigned
        },
    )
}

@Composable
private fun DeviceOwnerVerificationContent(
    assigned: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRemove: () -> Unit,
    recoveryPending: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    // Follow the app-selected theme (which may differ from the system theme).
    val dark = scheme.background.luminance() < 0.5f
    val background = if (dark) Color.Black else Color(0xFFF6F6F8)
    val card = if (dark) scheme.surfaceContainer else Color(0xFFEEEEF1)

    Surface(
        modifier = Modifier.fillMaxSize().testTag("device_owner_verification_screen"),
        color = background,
        contentColor = scheme.onBackground,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("owner_verification_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(
                    stringResource(R.string.guide_verify),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Keep the status and its single action together in the scrollable content.
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("owner_verification_card")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    color = card,
                    contentColor = scheme.onSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = if (dark) null else BorderStroke(1.dp, Color(0xFFD8D8DE)),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OwnerVerificationIcon(assigned, dark)
                        Spacer(Modifier.height(20.dp))
                        Text(
                            stringResource(
                                if (assigned) R.string.owner_verification_assigned
                                else R.string.owner_verification_not_assigned,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("owner_verification_status"),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 26.sp, lineHeight = 32.sp,
                            ),
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            stringResource(
                                if (assigned) R.string.owner_verification_assigned_message
                                else R.string.owner_verification_not_assigned_message,
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("owner_verification_message"),
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (recoveryPending) {
                    Text(
                        stringResource(if (assigned) R.string.removal_recovery_blocked else R.string.removal_recovery_owner_lost),
                        modifier = Modifier.testTag("owner_verification_recovery_pending"),
                        color = scheme.error,
                    )
                    Spacer(Modifier.height(16.dp))
                }
                SettingsMenuCard {
                    if (assigned) {
                        SettingsMenuRow(
                            rememberVectorPainter(Icons.Default.RemoveModerator),
                            stringResource(R.string.owner_verification_remove),
                            "owner_verification_remove",
                            onClick = onRemove,
                        )
                    } else {
                        SettingsMenuRow(
                            rememberVectorPainter(Icons.Default.Refresh),
                            stringResource(R.string.owner_verification_refresh),
                            "owner_verification_refresh",
                            onClick = onRefresh,
                        )
                    }
                }
            }
        }
    }
}

/** Two-tone phone/check or phone/warning glyph drawn at a normalized 56-unit size. */
@Composable
private fun OwnerVerificationIcon(assigned: Boolean, dark: Boolean) {
    val circle = when {
        assigned && dark -> Color(0xFF293B30)
        assigned -> Color(0xFFCDE7D8)
        dark -> Color(0xFF3B3325)
        else -> Color(0xFFFFE9CF)
    }
    val phone = when {
        assigned && dark -> Color(0xFF8DD6A5)
        assigned -> Color(0xFF276B42)
        dark -> Color(0xFFFFBD73)
        else -> Color(0xFF965000)
    }
    val warning = if (dark) Color(0xFFFF827B) else Color(0xFFB3261E)

    Surface(modifier = Modifier.size(96.dp), color = circle, shape = CircleShape) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(56.dp)) {
                val unit = size.width / 56f
                fun point(x: Float, y: Float) = Offset(x * unit, y * unit)
                val width = 3.5f * unit
                fun segment(color: Color, x1: Float, y1: Float, x2: Float, y2: Float) {
                    drawLine(color, point(x1, y1), point(x2, y2), width, StrokeCap.Round)
                }
                drawRoundRect(
                    color = phone,
                    topLeft = point(13f, 6f),
                    size = Size(27f * unit, 44f * unit),
                    cornerRadius = CornerRadius(4f * unit),
                    style = Stroke(width),
                )
                segment(phone, 13f, 13f, 40f, 13f)
                segment(phone, 13f, 43f, 25f, 43f)
                // Clear the lower right of the phone so the status stays legible.
                drawCircle(circle, radius = 15f * unit, center = point(39f, 40f))
                if (assigned) {
                    segment(phone, 30f, 40f, 36f, 46f)
                    segment(phone, 36f, 46f, 48f, 34f)
                } else {
                    drawCircle(warning, radius = 10.5f * unit, center = point(40f, 41f), style = Stroke(2.6f * unit))
                    segment(warning, 40f, 36f, 40f, 41f)
                    drawCircle(warning, radius = 1.7f * unit, center = point(40f, 46f))
                }
            }
        }
    }
}

@Preview(name = "Assigned – light", locale = "ru", widthDp = 393, heightDp = 852)
@Composable
private fun AssignedLightPreview() = VerificationPreview(true, false)

@Preview(name = "Assigned – dark", locale = "ru", widthDp = 393, heightDp = 852)
@Composable
private fun AssignedDarkPreview() = VerificationPreview(true, true)

@Preview(name = "Not assigned – light", locale = "ru", widthDp = 393, heightDp = 852)
@Composable
private fun NotAssignedLightPreview() = VerificationPreview(false, false)

@Preview(name = "Not assigned – dark", locale = "ru", widthDp = 393, heightDp = 852)
@Composable
private fun NotAssignedDarkPreview() = VerificationPreview(false, true)

@Composable
private fun VerificationPreview(assigned: Boolean, dark: Boolean) {
    BluetoothDisableTheme(darkTheme = dark) {
        DeviceOwnerVerificationContent(assigned = assigned, onBack = {}, onRefresh = {}, onRemove = {})
    }
}
