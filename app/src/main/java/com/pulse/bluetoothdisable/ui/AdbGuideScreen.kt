package com.pulse.bluetoothdisable.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver

private val adbSteps = listOf(
    R.string.adb_step_tools to R.string.adb_step_tools_detail,
    R.string.adb_step_developer to R.string.adb_step_developer_detail,
    R.string.adb_step_usb to R.string.adb_step_usb_detail,
    R.string.adb_step_connect to R.string.adb_step_connect_detail,
    R.string.adb_step_owner to R.string.adb_step_owner_detail,
)

/** Use the actual installed application ID and receiver class, including internal builds. */
internal fun deviceOwnerAdbCommand(packageName: String): String =
    "adb shell dpm set-device-owner " + packageName + "/" + AppDeviceAdminReceiver::class.java.name

@Composable
internal fun AdbGuideScreen(
    onBack: () -> Unit,
    showToast: (Context, String) -> Unit = { context, message ->
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    },
    copyText: (Context, String) -> Unit = { context, text ->
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(ClipData.newPlainText("ADB", text))
    },
) {
    val context = LocalContext.current
    val command = remember(context.packageName) { deviceOwnerAdbCommand(context.packageName) }
    val copied = stringResource(R.string.adb_copied)
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val accent = if (dark) Color(0xFF90CAF9) else Color(0xFF1976D2)
    val brand = colorResource(R.color.ic_launcher_background)
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize().testTag("adb_guide_screen"), color = scheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("adb_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(stringResource(R.string.guide_adb),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(12.dp), color = brand) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_guide_adb), null,
                                    Modifier.size(26.dp), tint = Color.White)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.adb_header),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.adb_intro),
                                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                Text(stringResource(R.string.adb_steps),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Column {
                    adbSteps.forEachIndexed { index, (title, detail) ->
                        AdbStep(index + 1, title, detail, index == 0, index == adbSteps.lastIndex, accent, brand)
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_guide_adb), null, Modifier.size(24.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.adb_command_title),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (dark) Color(0xFF202A36) else Color(0xFFE6EFFB),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(command, modifier = Modifier.testTag("adb_command"),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = scheme.onSurface)
                                TextButton(
                                    onClick = { copyText(context, command); showToast(context, copied) },
                                    modifier = Modifier.align(Alignment.End).testTag("adb_copy"),
                                    colors = ButtonDefaults.textButtonColors(contentColor = accent),
                                ) {
                                    Icon(Icons.Default.ContentCopy, null, Modifier.size(20.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.adb_copy))
                                }
                            }
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(30.dp), tint = accent)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.adb_important),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.adb_warning), style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdbStep(
    number: Int, title: Int, detail: Int, first: Boolean, last: Boolean,
    accent: Color, brand: Color,
) {
    var expanded by rememberSaveable(number) { mutableStateOf(false) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "step-chevron")
    val stateLabel = stringResource(if (expanded) R.string.adb_expanded else R.string.adb_collapsed)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(36.dp).fillMaxHeight()) {
            Canvas(Modifier.matchParentSize()) {
                val center = 26.dp.toPx()
                drawLine(accent, Offset(size.width / 2, if (first) center else 0f),
                    Offset(size.width / 2, if (last) center else size.height), strokeWidth = 2.dp.toPx())
            }
            Surface(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(28.dp),
                shape = CircleShape, color = brand, contentColor = Color.White) {
                Box(contentAlignment = Alignment.Center) {
                    Text(number.toString(), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            Modifier.weight(1f).padding(bottom = if (last) 0.dp else 8.dp),
            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                Modifier.fillMaxWidth().animateContentSize().testTag("adb_step_" + number)
                    .semantics { stateDescription = stateLabel }
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(Modifier.heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(title), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.ExpandMore, null, Modifier.size(24.dp).rotate(angle))
                }
                if (expanded) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(detail), Modifier.testTag("adb_detail_" + number),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
