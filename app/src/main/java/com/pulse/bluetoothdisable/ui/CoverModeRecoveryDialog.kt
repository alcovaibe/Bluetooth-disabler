package com.pulse.bluetoothdisable.ui

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.AppColors

@Composable
internal fun CoverModeRecoveryDialog(
    @StringRes descriptionRes: Int,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    CoverSetupSheet(
        onDismiss = onDismiss, busy = false,
        confirmLabel = stringResource(R.string.cover_recovery_reset),
        confirmEnabled = true, onConfirm = onReset,
        confirmColor = AppColors.CoverRecoveryReset, confirmContentColor = Color.White,
        testTag = "cover_recovery_dialog", actionTagPrefix = "cover_recovery", confirmTag = "cover_recovery_reset",
    ) {
        CoverSetupIcon(Icons.Rounded.Restore)
        Text(stringResource(R.string.cover_recovery_title), style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center)
        Text(stringResource(descriptionRes), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
