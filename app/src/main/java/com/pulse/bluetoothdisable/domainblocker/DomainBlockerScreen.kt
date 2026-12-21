package com.pulse.bluetoothdisable.domainblocker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DomainBlockerScreen(ownerSignal: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val controller = remember(context) { DomainBlockerController(context) }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(DomainBlockerState()) }
    var busy by remember { mutableStateOf(value = true) }
    var search by rememberSaveable { mutableStateOf("") }
    var editOpen by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var input by rememberSaveable { mutableStateOf("") }
    var invalid by rememberSaveable { mutableStateOf(false) }
    var clearOpen by rememberSaveable { mutableStateOf(false) }
    fun submit(operation: () -> DomainBlockerState) {
        if (busy) return
        busy = true
        scope.launch {
            state = try { withContext(Dispatchers.IO) { operation() } }
            finally { busy = false }
        }
    }
    LaunchedEffect(controller, ownerSignal) {
        busy = true
        try { state = withContext(Dispatchers.IO) { controller.refresh() } }
        finally { busy = false }
    }
    BackHandler { if (!busy) onBack() }
    val editable = !busy && state.storageReadable
    val settings = state.settings
    Surface(Modifier.fillMaxSize().testTag("domain_blocker_screen")) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack, enabled = !busy) { Text(stringResource(R.string.domain_back)) }
                Text(stringResource(R.string.domain_title), style = MaterialTheme.typography.titleLarge)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.domain_enable), Modifier.weight(1f))
                Switch(checked = settings.enabled, enabled = editable && (state.owner || settings.enabled),
                    onCheckedChange = { value -> submit { controller.setEnabled(value) } },
                    modifier = Modifier.testTag("domain_enable"))
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(when (state.status) {
                DomainStatus.OFF -> R.string.domain_off
                DomainStatus.NO_OWNER -> R.string.domain_no_owner
                DomainStatus.NO_CHROME -> R.string.domain_no_chrome
                DomainStatus.INCOMPATIBLE -> R.string.domain_old_chrome
                DomainStatus.SENT -> R.string.domain_sent
                DomainStatus.ALLOWLIST_PRESENT -> R.string.domain_allowlist
                DomainStatus.ERROR -> R.string.domain_error
            }), style = MaterialTheme.typography.bodyMedium)
            if (!state.owner) Text(stringResource(R.string.domain_no_owner), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(when (state.chrome) {
                ChromeAvailability.AVAILABLE -> R.string.domain_chrome_available
                ChromeAvailability.NOT_INSTALLED -> R.string.domain_no_chrome
                ChromeAvailability.INCOMPATIBLE -> R.string.domain_old_chrome
            }))
            Text(stringResource(if (state.samsungInstalled) R.string.domain_samsung_unsupported else R.string.domain_samsung_absent),
                style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.domain_scope), style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.domain_count, settings.rules.count { it.enabled }, settings.rules.size))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = editable && (settings.rules.size < ChromePolicyController.MAX_ENTRIES),
                    onClick = { editing = null; input = ""; invalid = false; editOpen = true }) {
                    Text(stringResource(R.string.domain_add))
                }
                TextButton(enabled = editable && settings.rules.isNotEmpty(), onClick = { clearOpen = true }) {
                    Text(stringResource(R.string.domain_clear))
                }
                TextButton(enabled = !busy, onClick = { submit { controller.refresh() } }) {
                    Text(stringResource(R.string.domain_refresh))
                }
            }
            OutlinedTextField(value = search, onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.domain_search)) })
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(settings.rules.filter { it.domain.contains(search.trim(), ignoreCase = true) }, key = { it.domain }) { rule ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.domain)
                            Row {
                                TextButton(enabled = editable, onClick = {
                                    editing = rule.domain; input = rule.domain; invalid = false; editOpen = true
                                }) { Text(stringResource(R.string.domain_edit)) }
                                TextButton(enabled = editable, onClick = { submit { controller.delete(rule.domain) } }) {
                                    Text(stringResource(R.string.domain_delete))
                                }
                            }
                        }
                        Switch(checked = rule.enabled, enabled = editable,
                            onCheckedChange = { value -> submit { controller.toggle(rule.domain, value) } })
                    }
                    HorizontalDivider()
                }
            }
        }
    }
    if (editOpen) AlertDialog(
        onDismissRequest = { editOpen = false },
        title = { Text(stringResource(if (editing == null) R.string.domain_add else R.string.domain_edit)) },
        text = {
            OutlinedTextField(input, { input = it; invalid = false }, singleLine = true,
                label = { Text(stringResource(R.string.domain_input)) }, isError = invalid,
                supportingText = { if (invalid) Text(stringResource(R.string.domain_invalid)) })
        },
        confirmButton = {
            TextButton(onClick = {
                val domain = DomainNormalizer.normalize(input)
                if (domain == null || settings.rules.any { it.domain == domain && it.domain != editing }) invalid = true
                else {
                    val old = editing
                    editOpen = false
                    submit { controller.saveRule(old, domain) }
                }
            }, enabled = editable) { Text(stringResource(R.string.domain_save)) }
        },
        dismissButton = { TextButton(onClick = { editOpen = false }) { Text(stringResource(R.string.domain_cancel)) } },
    )
    if (clearOpen) AlertDialog(
        onDismissRequest = { clearOpen = false },
        title = { Text(stringResource(R.string.domain_clear)) },
        text = { Text(stringResource(R.string.domain_clear_confirm)) },
        confirmButton = { TextButton(enabled = editable, onClick = {
            clearOpen = false; submit { controller.clearRules() }
        }) { Text(stringResource(R.string.domain_clear)) } },
        dismissButton = { TextButton(onClick = { clearOpen = false }) { Text(stringResource(R.string.domain_cancel)) } },
    )
}
