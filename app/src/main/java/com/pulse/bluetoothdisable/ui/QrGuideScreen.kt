package com.pulse.bluetoothdisable.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.provisioning.PublishedQr
import com.pulse.bluetoothdisable.provisioning.QrReleaseSource
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val qrSteps = listOf(
    R.string.qr_step_prepare to R.string.qr_step_prepare_detail,
    R.string.qr_step_reset to R.string.qr_step_reset_detail,
    R.string.qr_step_start to R.string.qr_step_start_detail,
    R.string.qr_step_scan to R.string.qr_step_scan_detail,
    R.string.qr_step_finish to R.string.qr_step_finish_detail,
)

internal fun copyProvisioningQr(context: Context, qr: PublishedQr) {
    val directory = File(context.cacheDir, "provisioning-qr")
    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create QR cache")
    val file = File.createTempFile("device-owner-", ".png", directory)
    file.writeBytes(qr.png)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", file)
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver, "Device Owner QR", uri))
}

internal fun writeProvisioningQr(context: Context, uri: Uri, qr: PublishedQr) {
    val stream = context.contentResolver.openOutputStream(uri, "w") ?: throw IOException("Cannot save QR")
    stream.use { it.write(qr.png) }
}

private sealed interface QrLoadState {
    data object Loading : QrLoadState
    data object Failed : QrLoadState
    data class Ready(val qr: PublishedQr) : QrLoadState
}

/** The instructions are local; opening this guide or refreshing retrieves the current stable QR. */
@Composable
internal fun QrGuideScreen(
    onBack: () -> Unit,
    showToast: (Context, String) -> Unit = { context, message ->
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    },
    loadLatest: suspend () -> PublishedQr = { QrReleaseSource.latest() },
    copyQr: (Context, PublishedQr) -> Unit = ::copyProvisioningQr,
    saveRequest: ((PublishedQr) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<QrLoadState>(QrLoadState.Loading) }
    var refreshRequest by remember { mutableIntStateOf(0) }
    val qr = (state as? QrLoadState.Ready)?.qr
    val loading = state == QrLoadState.Loading
    // A new guide instance always starts from Latest; never fall back to a
    // bundled or previously retrieved release on an error.
    LaunchedEffect(refreshRequest) {
        state = QrLoadState.Loading
        state = try {
            QrLoadState.Ready(loadLatest())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            QrLoadState.Failed
        }
    }
    var pendingSave by remember { mutableStateOf<PublishedQr?>(null) }
    val copied = stringResource(R.string.qr_copied)
    val saved = stringResource(R.string.qr_saved)
    val exportFailed = stringResource(R.string.qr_export_failed)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val snapshot = pendingSave
        pendingSave = null
        if (uri != null) {
            scope.launch {
                try {
                    if (snapshot == null) throw IOException("QR export expired")
                    withContext(Dispatchers.IO) { writeProvisioningQr(context, uri, snapshot) }
                    showToast(context, saved)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    showToast(context, exportFailed)
                }
            }
        }
    }
    val scheme = MaterialTheme.colorScheme
    val accent = if (scheme.surface.luminance() < 0.5f) Color(0xFF90CAF9) else Color(0xFF1976D2)
    val brand = colorResource(R.color.ic_launcher_background)
    BackHandler(onBack = onBack)
    Surface(Modifier.fillMaxSize().testTag("qr_guide_screen"), color = scheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("qr_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(stringResource(R.string.guide_qr),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(12.dp), color = brand) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_guide_qr), null, Modifier.size(26.dp), tint = Color.White)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.qr_header),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Text(stringResource(R.string.adb_steps), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                Column {
                    qrSteps.forEachIndexed { index, (title, detail) ->
                        QrStep(index + 1, title, detail, index == qrSteps.lastIndex, accent, brand) {
                            if (index == 0) {
                                Spacer(Modifier.height(12.dp))
                                if (qr != null) {
                                    val bitmap = remember(qr) {
                                        BitmapFactory.decodeByteArray(qr.png, 0, qr.png.size)?.asImageBitmap()
                                    }
                                    bitmap?.let {
                                        Image(bitmap = it, contentDescription = stringResource(R.string.qr_image_description),
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                                .widthIn(max = 240.dp).fillMaxWidth().aspectRatio(1f).testTag("qr_image"),
                                            filterQuality = FilterQuality.None)
                                    }
                                    Text(stringResource(R.string.qr_version, qr.tag), Modifier.testTag("qr_version"),
                                        style = MaterialTheme.typography.labelLarge)
                                    Text(stringResource(R.string.qr_checked),
                                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                }
                                if (loading) Text(stringResource(R.string.qr_loading),
                                    Modifier.testTag("qr_loading"), style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant)
                                if (state == QrLoadState.Failed) {
                                    Text(stringResource(R.string.qr_refresh_failed),
                                        Modifier.testTag("qr_refresh_error"), color = scheme.error,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                TextButton(
                                    enabled = !loading,
                                    onClick = {
                                        if (state != QrLoadState.Loading) {
                                            state = QrLoadState.Loading
                                            refreshRequest++
                                        }
                                    },
                                    modifier = Modifier.testTag("qr_refresh"),
                                    colors = ButtonDefaults.textButtonColors(contentColor = accent),
                                ) {
                                    if (loading) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text(stringResource(R.string.qr_refresh))
                                }
                                val saveAction: () -> Unit = save@{
                                    val snapshot = (state as? QrLoadState.Ready)?.qr ?: return@save
                                    try {
                                        if (saveRequest != null) saveRequest(snapshot)
                                        else {
                                            pendingSave = snapshot
                                            saver.launch("bluetooth-disable-device-owner-${snapshot.tag}.png")
                                        }
                                    } catch (_: Exception) {
                                        pendingSave = null
                                        showToast(context, exportFailed)
                                    }
                                }
                                val copyAction: () -> Unit = copy@{
                                    val snapshot = (state as? QrLoadState.Ready)?.qr ?: return@copy
                                    try {
                                        copyQr(context, snapshot)
                                        showToast(context, copied)
                                    } catch (_: Exception) { showToast(context, exportFailed) }
                                }
                                val wide = LocalConfiguration.current.screenWidthDp >= 360 &&
                                    LocalDensity.current.fontScale <= 1.1f
                                if (wide) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        QrExportButton(Modifier.weight(1f), "qr_save", R.string.qr_save,
                                            Icons.Default.Download, accent, qr != null, saveAction)
                                        QrExportButton(Modifier.weight(1f), "qr_copy", R.string.adb_copy,
                                            Icons.Default.ContentCopy, accent, qr != null, copyAction)
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        QrExportButton(Modifier.fillMaxWidth(), "qr_save", R.string.qr_save,
                                            Icons.Default.Download, accent, qr != null, saveAction)
                                        QrExportButton(Modifier.fillMaxWidth(), "qr_copy", R.string.adb_copy,
                                            Icons.Default.ContentCopy, accent, qr != null, copyAction)
                                    }
                                }
                            }
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(16.dp), color = scheme.surfaceContainer) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.Info, null, Modifier.size(30.dp), tint = accent)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.adb_important), style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold)
                            Text(stringResource(R.string.qr_warning), style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrExportButton(
    modifier: Modifier, tag: String, title: Int, icon: ImageVector,
    accent: Color, enabled: Boolean, onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.testTag(tag),
        border = BorderStroke(1.dp, accent),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(title))
    }
}

@Composable
private fun QrStep(number: Int, title: Int, detail: Int, last: Boolean,
                   accent: Color, brand: Color, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(number) { mutableStateOf(number == 1) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "qr-chevron")
    val stateLabel = stringResource(if (expanded) R.string.adb_expanded else R.string.adb_collapsed)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(36.dp).fillMaxHeight()) {
            Canvas(Modifier.matchParentSize()) {
                val center = 26.dp.toPx()
                drawLine(accent, Offset(size.width / 2, if (number == 1) center else 0f),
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
        Surface(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 8.dp),
            shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                Row(Modifier.fillMaxWidth().testTag("qr_step_$number").semantics { stateDescription = stateLabel }
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 14.dp, vertical = 12.dp).heightIn(min = 28.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.ExpandMore, null, Modifier.size(24.dp).rotate(angle))
                }
                if (expanded) {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        Text(stringResource(detail), Modifier.testTag("qr_detail_$number"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        content()
                    }
                }
            }
        }
    }
}
