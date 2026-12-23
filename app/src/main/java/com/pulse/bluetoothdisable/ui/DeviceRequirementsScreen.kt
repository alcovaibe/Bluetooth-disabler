package com.pulse.bluetoothdisable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.diagnostics.DeviceRequirements
import com.pulse.bluetoothdisable.diagnostics.DeviceRequirementsSnapshot
import com.pulse.bluetoothdisable.diagnostics.RequirementCompatibility
import com.pulse.bluetoothdisable.diagnostics.readDeviceRequirements
import java.text.Collator

@Composable
internal fun DeviceRequirementsScreen(
    onBack: () -> Unit,
    snapshot: DeviceRequirementsSnapshot? = null,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    // Snapshot once when the screen opens. This screen never runs policy operations.
    val device = snapshot ?: remember(context) { readDeviceRequirements(context) }
    val tools = remember(resources, locale) {
        val collator = Collator.getInstance(locale)
        DeviceRequirements.releasedTools().sortedWith { a, b ->
            collator.compare(resources.getString(a.label), resources.getString(b.label))
        }
    }

    BackHandler(onBack = onBack)
    Surface(
        modifier = Modifier.fillMaxSize().testTag("device_requirements_screen"),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("requirements_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(
                    stringResource(R.string.guide_requirements),
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RequirementsCard(
                    stringResource(R.string.requirements_minimum),
                    "requirements_minimum_card",
                ) {
                    RequirementsValueRow(
                        stringResource(R.string.requirements_app),
                        DeviceRequirements.androidLabel(device.appMinimumApi),
                        "requirements_minimum_app",
                    )
                    tools.forEach { tool ->
                        RequirementsDivider()
                        RequirementsValueRow(
                            stringResource(tool.label),
                            DeviceRequirements.androidLabel(tool.minimumApi),
                            "requirements_minimum_" + tool.restriction.tag,
                        )
                    }
                    RequirementsDivider()
                    RequirementsValueRow(
                        stringResource(R.string.requirements_device_owner),
                        stringResource(R.string.requirements_required),
                        "requirements_device_owner",
                    )
                    RequirementsDivider()
                    Text(
                        stringResource(R.string.requirements_firmware_note),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                RequirementsCard(
                    stringResource(R.string.requirements_recommended),
                    "requirements_recommended_card",
                ) {
                    tools.forEachIndexed { index, tool ->
                        if (index != 0) RequirementsDivider()
                        RequirementsValueRow(
                            stringResource(tool.label),
                            DeviceRequirements.androidLabel(tool.recommendedApi),
                            "requirements_recommended_" + tool.restriction.tag,
                        )
                    }
                }
                RequirementsCard(
                    stringResource(R.string.requirements_compatibility),
                    "requirements_compatibility_card",
                ) {
                    RequirementsValueRow(
                        stringResource(R.string.requirements_android_version),
                        DeviceRequirements.androidLabel(device.sdk, device.androidRelease),
                        "requirements_current_android",
                    )
                    RequirementsDivider()
                    RequirementsValueRow(
                        stringResource(R.string.requirements_manufacturer),
                        device.manufacturer?.takeUnless {
                            it.isBlank() || it.equals("unknown", ignoreCase = true)
                        } ?: stringResource(R.string.requirements_unknown),
                        "requirements_manufacturer",
                    )
                    tools.forEach { tool ->
                        RequirementsDivider()
                        RequirementsCompatibilityRow(
                            label = stringResource(tool.label),
                            tag = tool.restriction.tag,
                            status = DeviceRequirements.compatibility(
                                tool, device.sdk, device.hardware[tool.restriction],
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequirementsCard(
    title: String,
    tag: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(tag),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            Text(
                title,
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun RequirementsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun RequirementsValueRow(label: String, value: String, tag: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag(tag).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            modifier = Modifier.weight(0.7f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun RequirementsCompatibilityRow(
    label: String,
    tag: String,
    status: RequirementCompatibility,
) {
    val compatible = status == RequirementCompatibility.COMPATIBLE
    val reason = when (status) {
        RequirementCompatibility.COMPATIBLE -> null
        RequirementCompatibility.BELOW_MINIMUM -> R.string.requirements_below_minimum
        RequirementCompatibility.HARDWARE_MISSING -> R.string.requirements_hardware_missing
        RequirementCompatibility.HARDWARE_UNKNOWN -> R.string.requirements_hardware_unknown
        RequirementCompatibility.CAMERA_COMPATIBILITY_PATH -> R.string.requirements_camera_compatibility
        RequirementCompatibility.ANDROID_NOT_VERIFIED -> R.string.requirements_android_not_verified
    }
    val green = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        Color(0xFF81C784)
    } else {
        Color(0xFF2E7D32)
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .testTag("requirements_compatibility_" + tag)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (reason != null) {
                Text(
                    stringResource(reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                        .testTag("requirements_reason_" + tag),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(
            imageVector = if (compatible) Icons.Default.Check else Icons.Default.ErrorOutline,
            contentDescription = stringResource(
                if (compatible) R.string.requirements_status_compatible else R.string.requirements_status_warning,
            ),
            tint = if (compatible) green else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(24.dp).testTag("requirements_symbol_" + tag),
        )
    }
}
