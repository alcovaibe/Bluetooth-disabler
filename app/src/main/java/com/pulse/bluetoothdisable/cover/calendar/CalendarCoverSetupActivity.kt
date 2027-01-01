package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
import com.pulse.bluetoothdisable.cover.enableCoverEdgeToEdge
import com.pulse.bluetoothdisable.ui.CoverModeConfirmationDialog
import com.pulse.bluetoothdisable.ui.CoverSetupActions
import com.pulse.bluetoothdisable.ui.CoverSetupInstructions
import com.pulse.bluetoothdisable.ui.CoverSetupScaffold
import com.pulse.bluetoothdisable.ui.CoverSetupStep
import com.pulse.bluetoothdisable.ui.coverSetupFieldShape
import com.pulse.bluetoothdisable.localization.LanguageManager
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CalendarCoverSetupActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableCoverEdgeToEdge()
        setContent {
            CalendarCoverTheme(this) {
                CalendarSetupScreen(onCancel = ::finish) { date, text, onResult ->
                    lifecycleScope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                CoverModeManager(this@CalendarCoverSetupActivity)
                                    .activateCalendar(date, text)
                            }
                        }
                        if (result.isSuccess) {
                            Toast.makeText(this@CalendarCoverSetupActivity,
                                R.string.calendar_setup_completed, Toast.LENGTH_SHORT).show()
                            CoverModeNavigator.openCover(this@CalendarCoverSetupActivity, CoverMode.CALENDAR)
                        } else {
                            Log.e(
                                "CalendarCoverSetup",
                                "Calendar Cover Mode activation failed",
                                result.exceptionOrNull(),
                            )
                            onResult(false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarCoverConfirmationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    CoverModeConfirmationDialog(
        titleRes = R.string.calendar_cover_confirm_title,
        messageRes = R.string.calendar_cover_confirm_message,
        onContinue = onContinue,
        onDismiss = onDismiss,
    )
}

@Composable
private fun CalendarSetupScreen(
    onCancel: () -> Unit,
    onComplete: (LocalDate, String, (Boolean) -> Unit) -> Unit,
) {
    // Keep the secret in memory only, never in saved-instance-state or preferences.
    var date by remember { mutableStateOf(LocalDate.now()) }
    var text by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var choosingDate by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val valid = CalendarAccessPolicy.isValid(text)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { reveal = false }
    CoverSetupScaffold(
        title = stringResource(R.string.calendar_setup_title),
        busy = saving,
        onBack = onCancel,
    ) { modifier ->
        Column(
            modifier = modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverSetupStep(stringResource(R.string.calendar_setup_step))
            Text(stringResource(R.string.calendar_access_date), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { reveal = false; choosingDate = true }, enabled = !saving, shape = coverSetupFieldShape(), modifier = Modifier.fillMaxWidth().testTag("calendar_access_date_picker")) {
                Icon(Icons.Rounded.DateRange, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(CalendarDates.formatDate(date, locale))
                    Text(stringResource(R.string.calendar_secret_date_hint), style = MaterialTheme.typography.bodySmall)
                }
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            OutlinedTextField(
                value = text,
                // Show oversized pastes as invalid instead of leaving an old, valid phrase ready to save.
                onValueChange = {
                    if (it.isEmpty()) reveal = false
                    text = it
                    failed = false
                },
                enabled = !saving,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                label = { Text(stringResource(R.string.calendar_secret_code_title)) },
                trailingIcon = {
                    IconButton(enabled = !saving && text.isNotEmpty(), onClick = { reveal = !reveal },
                        modifier = Modifier.testTag("calendar_access_visibility")) {
                        Icon(
                            if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(if (reveal) R.string.calendar_hide_phrase else R.string.calendar_show_phrase),
                        )
                    }
                },
                supportingText = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.calendar_text_length), modifier = Modifier.weight(1f).padding(end = 8.dp))
                        Text("${CalendarAccessPolicy.normalize(text).length} / ${CalendarAccessPolicy.MAX_LENGTH}")
                    }
                },
                isError = text.isNotEmpty() && !valid,
                shape = coverSetupFieldShape(), modifier = Modifier.fillMaxWidth().testTag("calendar_access_text"),
            )
            CoverSetupInstructions(
                title = stringResource(R.string.calendar_how_it_works),
                text = stringResource(R.string.calendar_dynamic_instructions, CalendarDates.formatDate(date, locale)),
            )
            if (failed) Text(stringResource(R.string.calendar_setup_failed), color = MaterialTheme.colorScheme.error)
            CoverSetupActions(
                primary = stringResource(R.string.calendar_finish_setup),
                enabled = valid,
                busy = saving,
                onConfirm = {
                    if (!saving && CalendarAccessPolicy.isValid(text)) {
                        saving = true
                        reveal = false
                        failed = false
                        onComplete(date, CalendarAccessPolicy.normalize(text)) { success ->
                            saving = false
                            failed = !success
                        }
                    }
                },
                onCancel = onCancel,
                confirmTag = "calendar_setup_save",
            )
        }
    }
    if (choosingDate) CalendarDateDialog(date, onSelect = { date = it; failed = false; choosingDate = false }, onDismiss = { choosingDate = false })
}
