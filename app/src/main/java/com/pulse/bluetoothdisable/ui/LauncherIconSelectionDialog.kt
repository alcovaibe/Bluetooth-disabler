package com.pulse.bluetoothdisable.ui

import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.launcher.LauncherStyle

@Composable
fun LauncherIconSelectionDialog(
    selectedStyle: LauncherStyle,
    onStyleSelected: (LauncherStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    CoverSetupSheet(
        onDismiss = onDismiss, busy = false,
        confirmLabel = null, confirmEnabled = false, onConfirm = {},
        testTag = "cover_mode_picker", actionTagPrefix = "cover_mode_picker", showConfirm = false,
    ) {
        CoverSetupIcon(Icons.Rounded.Apps)
        Text(stringResource(R.string.change_launcher_icon_title),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (style in LauncherStyle.entries) {
                val label = when (style) {
                    LauncherStyle.DEFAULT -> R.string.launcher_option_default
                    LauncherStyle.CALCULATOR -> R.string.launcher_name_calculator
                    LauncherStyle.NOTES -> R.string.launcher_name_notes
                    LauncherStyle.CALENDAR -> R.string.launcher_name_calendar
                    LauncherStyle.GALLERY -> R.string.launcher_name_gallery
                }
                LauncherOptionCard(style, style == selectedStyle, stringResource(label)) { onStyleSelected(style) }
            }
        }
    }
}

@Composable
private fun LauncherOptionCard(
    style: LauncherStyle,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("cover_option_${style.preferenceValue}")
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LauncherOptionIcon(style)
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            RadioButton(
                selected = selected,
                onClick = null,
            )
        }
    }
}

@Composable
private fun LauncherOptionIcon(style: LauncherStyle) {
    val iconResource = when (style) {
        LauncherStyle.DEFAULT -> R.mipmap.ic_launcher
        LauncherStyle.CALCULATOR -> R.mipmap.ic_launcher_calculator
        LauncherStyle.NOTES -> R.mipmap.ic_launcher_notes
        LauncherStyle.CALENDAR -> R.mipmap.ic_launcher_calendar
        LauncherStyle.GALLERY -> R.mipmap.ic_launcher_gallery
    }
    AndroidView(
        factory = { context ->
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_INSIDE
            }
        },
        update = { imageView -> imageView.setImageResource(iconResource) },
        modifier = Modifier.size(48.dp),
    )
}
