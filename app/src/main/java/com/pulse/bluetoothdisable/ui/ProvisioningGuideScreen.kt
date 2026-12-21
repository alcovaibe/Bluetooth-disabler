package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R

private data class GuideItem(
    val tag: String,
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
)

private val setupItems = listOf(
    GuideItem("adb", R.drawable.ic_guide_adb, R.string.guide_adb),
    GuideItem("qr", R.drawable.ic_guide_qr, R.string.guide_qr),
)
private val informationItems = listOf(
    GuideItem("requirements", R.drawable.ic_guide_device, R.string.guide_requirements),
    GuideItem("troubleshooting", R.drawable.ic_guide_help, R.string.guide_troubleshooting),
    GuideItem("verify", R.drawable.ic_guide_verify, R.string.guide_verify),
)

/** Offline guide; troubleshooting uses temporary local UI data until config integration. */
@Composable
internal fun ProvisioningGuideScreen(
    onBack: () -> Unit,
    showToast: (Context, String) -> Unit = { context, message ->
        Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT).show()
    },
) {
    val context = LocalContext.current
    val pending = stringResource(R.string.guide_section_pending)
    var adbOpen by rememberSaveable { mutableStateOf(false) }
    var qrOpen by rememberSaveable { mutableStateOf(false) }
    var requirementsOpen by rememberSaveable { mutableStateOf(false) }
    var verificationOpen by rememberSaveable { mutableStateOf(false) }
    var troubleshootingOpen by rememberSaveable { mutableStateOf(false) }
    if (troubleshootingOpen) {
        TroubleshootingScreen(
            questions = troubleshootingPlaceholderQuestions(),
            onBack = { troubleshootingOpen = false },
        )
        return
    }
    if (verificationOpen) {
        DeviceOwnerVerificationScreen(onBack = { verificationOpen = false })
        return
    }
    if (requirementsOpen) {
        DeviceRequirementsScreen(onBack = { requirementsOpen = false })
        return
    }
    if (qrOpen) {
        QrGuideScreen(onBack = { qrOpen = false }, showToast = showToast)
        return
    }
    if (adbOpen) {
        AdbGuideScreen(onBack = { adbOpen = false }, showToast = showToast)
        return
    }
    BackHandler(onBack = onBack)
    Surface(
        modifier = Modifier.fillMaxSize().testTag("provisioning_guide_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("guide_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(
                    stringResource(R.string.guide_title),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                GuideCard(setupItems, "guide_setup_card") { item ->
                    when (item.tag) {
                        "adb" -> adbOpen = true
                        "qr" -> qrOpen = true
                        else -> showToast(context, pending)
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    stringResource(R.string.guide_information),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))
                GuideCard(informationItems, "guide_information_card") { item ->
                    when (item.tag) {
                        "requirements" -> requirementsOpen = true
                        "verify" -> verificationOpen = true
                        "troubleshooting" -> troubleshootingOpen = true
                        else -> showToast(context, pending)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideCard(items: List<GuideItem>, tag: String, onSelect: (GuideItem) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(tag),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .testTag("guide_${item.tag}")
                        .clickable(role = Role.Button, onClick = { onSelect(item) })
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(item.icon), null, Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(20.dp))
                    Text(
                        stringResource(item.title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.ChevronRight, null, Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
