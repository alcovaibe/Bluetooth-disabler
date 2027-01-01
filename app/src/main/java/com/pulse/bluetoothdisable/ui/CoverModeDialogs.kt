package com.pulse.bluetoothdisable.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pulse.bluetoothdisable.R

internal fun coverSetupFieldShape(): RoundedCornerShape = RoundedCornerShape(20.dp)

@Composable
internal fun CoverModeConfirmationDialog(
    @StringRes titleRes: Int,
    @StringRes messageRes: Int,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val guide = remember(messageRes) { confirmationGuide(messageRes) }
    var continuing by remember(messageRes) { mutableStateOf(false) }
    CoverSetupSheet(
        onDismiss = { if (!continuing) onDismiss() },
        busy = continuing,
        confirmLabel = stringResource(R.string.continue_action),
        confirmEnabled = true,
        onConfirm = {
            if (!continuing) {
                continuing = true
                onContinue()
            }
        },
        testTag = "cover_mode_bottom_sheet",
        actionTagPrefix = "${guide.prefix}_confirm",
    ) {
        CoverSetupIcon(guide.icon)
        Text(stringResource(titleRes), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(guide.intro), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (guide.steps.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp).testTag("${guide.prefix}_confirm_steps"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    guide.steps.forEach { (icon, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(stringResource(label))
                        }
                    }
                }
            }
        }
        guide.footnote?.let {
            Text(stringResource(it), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class ConfirmationGuide(
    val prefix: String,
    val icon: ImageVector,
    @StringRes val intro: Int,
    val steps: List<Pair<ImageVector, Int>>,
    @StringRes val footnote: Int?,
)

private fun confirmationGuide(@StringRes messageRes: Int): ConfirmationGuide = when (messageRes) {
    R.string.calendar_cover_confirm_message -> ConfirmationGuide(
        "calendar", Icons.Rounded.DateRange, R.string.calendar_cover_intro,
        listOf(
            Icons.Rounded.DateRange to R.string.calendar_step_date,
            Icons.Rounded.EditNote to R.string.calendar_step_note,
            Icons.Rounded.TouchApp to R.string.calendar_step_tap,
        ),
        R.string.calendar_cover_discreet,
    )
    R.string.calculator_cover_confirm_message -> ConfirmationGuide(
        "calculator", Icons.Rounded.Calculate, R.string.setup_calculator_intro,
        listOf(
            Icons.Rounded.Password to R.string.setup_calculator_code,
            Icons.Rounded.Pin to R.string.setup_calculator_enter,
            Icons.Rounded.TouchApp to R.string.setup_calculator_equals,
        ),
        R.string.setup_calculator_recovery,
    )
    R.string.notes_cover_confirm_message -> ConfirmationGuide(
        "notes", Icons.Rounded.NoteAlt, R.string.setup_notes_intro,
        listOf(
            Icons.Rounded.EditNote to R.string.setup_notes_choose,
            Icons.Rounded.TextFields to R.string.setup_notes_select,
            Icons.Rounded.TouchApp to R.string.setup_notes_tap,
        ),
        R.string.setup_notes_recovery,
    )
    R.string.gallery_cover_confirm_message -> ConfirmationGuide(
        "gallery", Icons.Rounded.PhotoLibrary, R.string.setup_gallery_intro,
        listOf(
            Icons.Rounded.TouchApp to R.string.setup_gallery_hold,
            Icons.Rounded.Fingerprint to R.string.setup_gallery_authenticate,
            Icons.Rounded.RestartAlt to R.string.setup_gallery_reset,
        ),
        R.string.setup_gallery_kept,
    )
    else -> ConfirmationGuide("cover", Icons.Rounded.Lock, messageRes, emptyList(), null)
}

@Composable
internal fun CoverModeBottomSheet(
    onDismiss: () -> Unit,
    testTag: String = "cover_mode_bottom_sheet",
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .testTag(testTag)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {},
                shape = RoundedCornerShape(
                    topStart = 32.dp,
                    topEnd = 32.dp,
                ),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(24.dp)
                        .fillMaxWidth(),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun CoverModeDialogActions(
    onCancel: () -> Unit,
    onContinue: () -> Unit,
    continueEnabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onCancel) {
            Text(
                text = stringResource(R.string.cancel),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
        TextButton(
            onClick = onContinue,
            enabled = continueEnabled,
        ) {
            Text(
                text = stringResource(R.string.continue_action),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }
}
