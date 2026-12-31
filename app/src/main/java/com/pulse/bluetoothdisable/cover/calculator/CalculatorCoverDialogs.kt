package com.pulse.bluetoothdisable.cover.calculator

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.CoverModeConfirmationDialog
import com.pulse.bluetoothdisable.ui.CoverSetupActions
import com.pulse.bluetoothdisable.ui.CoverSetupInstructions
import com.pulse.bluetoothdisable.ui.CoverSetupScaffold
import com.pulse.bluetoothdisable.ui.CoverSetupStep
import com.pulse.bluetoothdisable.ui.coverSetupFieldShape

@Composable
fun CalculatorCoverConfirmationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    CoverModeConfirmationDialog(
        titleRes = R.string.calculator_cover_confirm_title,
        messageRes = R.string.calculator_cover_confirm_message,
        onContinue = onContinue,
        onDismiss = onDismiss,
    )
}

@Composable
fun CalculatorCoverSetupDialog(onComplete: (String) -> Boolean, onDismiss: () -> Unit) {
    // Match the other full-screen setup flows while retaining MainActivity's existing navigation.
    var code by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var setupFailed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val matches = CalculatorAccessCodePolicy.matches(code, confirmation)

    Dialog(
        onDismissRequest = { if (!busy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        CoverSetupScaffold(stringResource(R.string.calculator_setup_title), busy, onDismiss) { modifier ->
            Column(
                modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CoverSetupStep(stringResource(R.string.calculator_setup_step))
                AccessCodeField(
                    value = code, label = stringResource(R.string.calculator_access_code),
                    onValueChange = { code = it; setupFailed = false },
                    tag = "calculator_access_code", enabled = !busy, imeAction = ImeAction.Next,
                )
                AccessCodeField(
                    value = confirmation, label = stringResource(R.string.calculator_repeat_code),
                    onValueChange = { confirmation = it; setupFailed = false },
                    tag = "calculator_repeat_code", enabled = !busy, imeAction = ImeAction.Done,
                    mismatch = CalculatorAccessCodePolicy.isValid(confirmation) &&
                        CalculatorAccessCodePolicy.isValid(code) && !matches,
                )
                CoverSetupInstructions(
                    stringResource(R.string.calculator_setup_how),
                    stringResource(R.string.calculator_setup_description),
                )
                if (setupFailed) Text(
                    stringResource(R.string.calculator_setup_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("calculator_setup_failed"),
                )
                CoverSetupActions(
                    primary = stringResource(R.string.calculator_setup_finish),
                    enabled = matches, busy = busy,
                    onConfirm = {
                        if (!busy && CalculatorAccessCodePolicy.matches(code, confirmation)) {
                            busy = true
                            if (!onComplete(code)) {
                                setupFailed = true
                                busy = false
                            }
                        }
                    },
                    onCancel = onDismiss, confirmTag = "calculator_setup_save",
                )
            }
        }
    }
}

@Composable
private fun AccessCodeField(
    value: String,
    label: String,
    onValueChange: (String) -> Unit,
    tag: String,
    enabled: Boolean,
    imeAction: ImeAction,
    mismatch: Boolean = false,
) {
    var reveal by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { reveal = false }
    val invalid = value.isNotEmpty() && !CalculatorAccessCodePolicy.isValid(value)
    OutlinedTextField(
        value = value,
        // Never silently turn a longer paste or a non-digit input into a different valid code.
        onValueChange = { if (it.isEmpty()) reveal = false; onValueChange(it) },
        label = { Text(label) },
        enabled = enabled,
        visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = imeAction),
        singleLine = true,
        isError = invalid || mismatch,
        shape = coverSetupFieldShape(),
        trailingIcon = {
            IconButton(
                enabled = enabled && value.isNotEmpty(),
                onClick = { reveal = !reveal },
                modifier = Modifier.testTag("${tag}_visibility"),
            ) {
                Icon(
                    if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(
                        if (reveal) R.string.calculator_setup_hide else R.string.calculator_setup_show, label,
                    ),
                )
            }
        },
        supportingText = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(if (mismatch) R.string.calculator_code_mismatch else R.string.calculator_code_length_error),
                    modifier = Modifier.weight(1f),
                )
                Text("${value.length} / ${CalculatorAccessCodePolicy.CODE_LENGTH}")
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
