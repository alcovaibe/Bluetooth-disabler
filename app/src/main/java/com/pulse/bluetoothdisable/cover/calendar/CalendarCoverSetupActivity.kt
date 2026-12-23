package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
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
        enableEdgeToEdge()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarCoverConfirmationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        Column(
            Modifier.fillMaxWidth().testTag("cover_mode_bottom_sheet").navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(Icons.Rounded.DateRange, contentDescription = null, modifier = Modifier.padding(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    Surface(modifier = Modifier.align(Alignment.BottomEnd), shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(22.dp).padding(4.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.calendar_cover_confirm_title), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.calendar_cover_intro), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Icons.Rounded.DateRange to R.string.calendar_step_date,
                            Icons.Rounded.EditNote to R.string.calendar_step_note,
                            Icons.Rounded.TouchApp to R.string.calendar_step_tap,
                        ).forEach { (icon, label) ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.width(12.dp))
                                Text(stringResource(label))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.calendar_cover_discreet), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
                Button(onClick = onContinue, modifier = Modifier.weight(1.2f), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) { Text(stringResource(R.string.continue_action)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarSetupScreen(
    onCancel: () -> Unit,
    onComplete: (LocalDate, String, (Boolean) -> Unit) -> Unit,
) {
    // Keep the secret in memory only, never in saved-instance-state or preferences.
    var date by remember { mutableStateOf(LocalDate.now()) }
    var text by remember { mutableStateOf("") }
    var choosingDate by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    BackHandler(enabled = saving) { }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.calendar_setup_title)) },
                navigationIcon = { IconButton(onClick = onCancel, enabled = !saving) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.about_back))
                } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.calendar_setup_step), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            Text(stringResource(R.string.calendar_access_date), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(onClick = { choosingDate = true }, enabled = !saving, shape = coverSetupFieldShape(), modifier = Modifier.fillMaxWidth().testTag("calendar_access_date_picker")) {
                Icon(Icons.Rounded.DateRange, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(CalendarDates.formatDate(date, locale))
                    Text(stringResource(R.string.calendar_secret_date_hint), style = MaterialTheme.typography.bodySmall)
                }
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Text(stringResource(R.string.calendar_secret_code_title), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= CalendarAccessPolicy.MAX_LENGTH) text = it; failed = false },
                enabled = !saving,
                label = { Text(stringResource(R.string.calendar_secret_code_title)) },
                supportingText = {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.calendar_code_hint), modifier = Modifier.weight(1f).padding(end = 8.dp))
                        Text("${text.length} / ${CalendarAccessPolicy.MAX_LENGTH}")
                    }
                },
                isError = text.isNotEmpty() && !CalendarAccessPolicy.isValid(text),
                shape = coverSetupFieldShape(), modifier = Modifier.fillMaxWidth().testTag("calendar_access_text"),
            )
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.calendar_how_it_works), style = MaterialTheme.typography.titleMedium)
                    Text(if (text.isBlank()) stringResource(R.string.calendar_preview_hint)
                        else stringResource(R.string.calendar_dynamic_instructions, CalendarDates.formatDate(date, locale), CalendarAccessPolicy.normalize(text)))
                }
            }
            if (failed) Text(stringResource(R.string.calendar_setup_failed), color = MaterialTheme.colorScheme.error)
            Spacer(Modifier.weight(1f, fill = false))
            Button(enabled = CalendarAccessPolicy.isValid(text) && !saving, onClick = {
                saving = true
                failed = false
                onComplete(date, text) { success -> saving = false; failed = !success }
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.calendar_finish_setup)) }
            TextButton(enabled = !saving, onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.cancel)) }
        }
    }
    if (choosingDate) CalendarDateDialog(date, onSelect = { date = it; choosingDate = false }, onDismiss = { choosingDate = false })
}
