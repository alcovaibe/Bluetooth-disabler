package com.pulse.bluetoothdisable.ui

import android.content.Intent
import android.net.Uri
import com.pulse.bluetoothdisable.removal.handlers.PermissionOutcome
import android.os.SystemClock
import android.os.Build
import com.pulse.bluetoothdisable.removal.adb.AdbCompatibility
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.pulse.bluetoothdisable.MainActivity
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.removal.*
import com.pulse.bluetoothdisable.removal.RemovalStep.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OwnerRemovalWizard(onClose: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val auth = (LocalActivity.current as? MainActivity)?.removalAuthenticator
    RemovalWizardSession(
        create = {
            OwnerRemovalCoordinator(
                AndroidOwnerDiagnostics(context),
                AndroidRemovalJournal(context),
                SystemClock::elapsedRealtime,
                checkpoints = AndroidRecoveryCheckpointStore(context),
                detailedRecovery = com.pulse.bluetoothdisable.removal.handlers.AndroidDetailedRecoveryController(context),
                detailedRecoveryPending = { com.pulse.bluetoothdisable.removal.handlers.DetailedCheckpointFile.hasArtifacts(context.noBackupFilesDir) },
                detailedPreparation = com.pulse.bluetoothdisable.removal.handlers.AndroidPolicyPreparation(context)::prepare,
            )
        },
        auth = auth ?: RemovalAuthentication { _, _ -> false },
        cancelPrompt = { auth?.cancel() },
        onClose = onClose,
    )
}

/** Keep only the current screen instance. Recreating the Activity never restores a grant. */
@Composable
internal fun RemovalWizardSession(
    create: () -> OwnerRemovalCoordinator,
    auth: RemovalAuthentication,
    cancelPrompt: () -> Unit,
    onClose: () -> Unit,
) {
    val host = LocalActivity.current
    val lifecycle = host as? LifecycleOwner
    var attempt by remember { mutableIntStateOf(0) }
    val session = remember(attempt) { create() }
    var stage by remember(session) { mutableStateOf(DIAGNOSTICS) }
    val scope = rememberCoroutineScope()
    val cancelCurrent by rememberUpdatedState(cancelPrompt)
    var settingsFailed by remember(session) { mutableStateOf(false) }

    fun exit() {
        if (session.cancel()) onClose()
    }
    BackHandler { exit() }
    DisposableEffect(session, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            // The system credential prompt itself can pause the Activity. Invalidate
            // an issued grant on pause, leaving an outstanding system prompt to finish.
            if (event == Lifecycle.Event.ON_PAUSE &&
                session.step in setOf(AWAITING_CONFIRMATION, PREPARING)
            ) {
                session.cancel()
                stage = if (session.hasDetailedRecovery) RECOVERY_REQUIRED else CANCELLED_WITHOUT_CHANGES
            }
        }
        lifecycle?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.lifecycle?.removeObserver(observer)
            session.cancel()
            cancelCurrent()
            lifecycle?.lifecycleScope?.launch(Dispatchers.IO) { session.logExit() }
        }
    }
    LaunchedEffect(session) {
        stage = withContext(Dispatchers.IO) { session.diagnose() }
    }
    LaunchedEffect(session, stage) {
        if (stage == AWAITING_CONFIRMATION) {
            delay(OwnerRemovalCoordinator.AUTH_WINDOW_MS)
            stage = session.expireIfNeeded()
        }
    }

    // Keep the layout node and its scroll modifier mounted across asynchronous stage
    // changes. Reset the position independently of the composition's identity.
    val scrollState = rememberScrollState()
    LaunchedEffect(session, stage) { scrollState.scrollTo(0) }
    Surface(Modifier.fillMaxSize().testTag("removal_wizard")) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::exit, modifier = Modifier.testTag("removal_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(stringResource(R.string.owner_verification_remove), style = MaterialTheme.typography.titleLarge)
            }
            val progress = when (stage) {
                DIAGNOSTICS, BLOCKED, AWAITING_AUTH -> 1
                AUTHENTICATING, AUTH_FAILED -> 2
                else -> 3
            }
            Text(stringResource(R.string.removal_step, progress), style = MaterialTheme.typography.labelLarge)
            if (stage in setOf(DIAGNOSTICS, AUTHENTICATING, PREPARING)) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Text(
                stringResource(stage.message()),
                Modifier.testTag("removal_status").semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(if (session.hasDetailedRecovery) R.string.removal_recovery_preview else R.string.removal_preview),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (stage == AWAITING_AUTH || stage == BLOCKED || stage == RECOVERY_REQUIRED || stage == PARTIAL_COMPLETION) {
                session.snapshot?.let { RemovalInventory(it) }
            }
            if (stage == PARTIAL_COMPLETION) {
                val outcome = session.permissionOutcome
                if (outcome != null) {
                    Text(stringResource(when (outcome) {
                        PermissionOutcome.VERIFIED -> R.string.removal_permissions_verified
                        PermissionOutcome.REVOKE_SCHEDULED -> R.string.removal_permissions_pending
                        PermissionOutcome.MANUAL_REQUIRED -> R.string.removal_permissions_manual
                        else -> R.string.removal_permissions_unverified
                    }))
                    if (outcome != PermissionOutcome.VERIFIED) {
                        OutlinedButton(onClick = {
                            try {
                                val activity = checkNotNull(host)
                                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", activity.packageName, null)))
                            } catch (_: RuntimeException) { settingsFailed = true }
                        }) { Text(stringResource(R.string.removal_permissions_settings)) }
                        if (settingsFailed) Text(stringResource(R.string.removal_settings_error))
                    }
                }
            }
            when (stage) {
                AWAITING_AUTH -> {
                    Text(stringResource(R.string.removal_manual))
                    Button(
                        modifier = Modifier.fillMaxWidth().testTag("removal_authenticate"),
                        onClick = {
                            if (session.step == AWAITING_AUTH) {
                                stage = AUTHENTICATING
                                session.authenticate(auth) { stage = it }
                            }
                        },
                    ) { Text(stringResource(R.string.removal_identify)) }
                }
                AWAITING_CONFIRMATION -> {
                    Text(stringResource(if (session.hasDetailedRecovery) R.string.removal_recovery_preview else R.string.removal_consequences))
                    Text(stringResource(R.string.removal_expiry))
                    val actions = if (session.hasDetailedRecovery) listOf(RecoveryAction.CONTINUE, RecoveryAction.ROLLBACK) else listOf(null)
                    for (action in actions) {
                        Button(
                            modifier = Modifier.fillMaxWidth().testTag(if (action == RecoveryAction.ROLLBACK) "removal_rollback" else "removal_confirm"),
                            onClick = {
                                if (stage == AWAITING_CONFIRMATION) {
                                    stage = PREPARING
                                    scope.launch {
                                        val result = withContext(Dispatchers.IO) { session.confirm(action) }
                                        if (stage == PREPARING) stage = result
                                    }
                                }
                            },
                        ) {
                            Text(stringResource(when (action) {
                                RecoveryAction.CONTINUE -> R.string.removal_recovery_continue
                                RecoveryAction.ROLLBACK -> R.string.removal_recovery_restore
                                null -> R.string.removal_check
                            }))
                        }
                    }
                }
                DIAGNOSTICS, AUTHENTICATING, PREPARING, EXTERNAL_OWNER_LOSS, PREVIEW_COMPLETE -> Unit
                else -> {
                    if (stage == AUTH_FAILED) {
                        OutlinedButton(
                            modifier = Modifier.fillMaxWidth().testTag("removal_security_settings"),
                            onClick = {
                                try {
                                    checkNotNull(host).startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                } catch (_: RuntimeException) {
                                    settingsFailed = true
                                }
                            },
                        ) { Text(stringResource(R.string.removal_settings)) }
                        if (settingsFailed) Text(stringResource(R.string.removal_settings_error))
                    }
                    Button(
                        modifier = Modifier.fillMaxWidth().testTag("removal_retry"),
                        onClick = { attempt++ },
                    ) { Text(stringResource(R.string.owner_verification_refresh)) }
                }
            }
            if (stage in setOf(PREVIEW_COMPLETE, BLOCKED, PARTIAL_COMPLETION, RECOVERY_REQUIRED, EXTERNAL_OWNER_LOSS)) {
                RemovalAdbHelp()
            }
            OutlinedButton(onClick = ::exit, modifier = Modifier.fillMaxWidth().testTag("removal_exit")) {
                Text(stringResource(if (stage == PREVIEW_COMPLETE) R.string.removal_done else R.string.removal_exit))
            }
        }
    }
}

@Composable
private fun RemovalInventory(snapshot: OwnerSnapshot) {
    Card(Modifier.fillMaxWidth().testTag("removal_inventory")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (policy in OwnerRemovalPolicyRegistry.policies) {
                val label = when (policy) {
                    OwnerPolicy.BLUETOOTH -> R.string.removal_bluetooth
                    OwnerPolicy.CAMERA -> R.string.removal_camera
                    OwnerPolicy.MICROPHONE -> R.string.removal_microphone
                    OwnerPolicy.LOCATION -> R.string.removal_location
                    OwnerPolicy.WIFI -> R.string.removal_wifi
                    OwnerPolicy.CHROME -> R.string.removal_chrome
                    OwnerPolicy.COVER -> R.string.removal_cover
                    OwnerPolicy.BLUETOOTH_GRANT -> R.string.removal_connect
                }
                val state = when (snapshot.state(policy)) {
                    PolicyState.ACTIVE -> R.string.removal_active
                    PolicyState.INACTIVE -> R.string.removal_inactive
                    PolicyState.TEMPORARY -> R.string.removal_temporary
                    PolicyState.UNKNOWN -> R.string.removal_unknown
                    PolicyState.UNSUPPORTED -> R.string.removal_unsupported
                }
                Text(stringResource(R.string.removal_entry, stringResource(label), stringResource(state)))
            }
            HorizontalDivider()
            Text(stringResource(R.string.removal_permissions), style = MaterialTheme.typography.titleSmall)
            when {
                !snapshot.runtimeGrantsKnown -> Text(stringResource(R.string.removal_unknown))
                snapshot.runtimeGrants.isEmpty() -> Text(stringResource(R.string.removal_none))
                else -> snapshot.runtimeGrants.sorted().forEach { Text(it) }
            }
            if (snapshot.unknownPolicies) Text(stringResource(R.string.removal_unsupported_policy))
        }
    }
}

private fun RemovalStep.message() = when (this) {
    DIAGNOSTICS -> R.string.removal_reading
    BLOCKED -> R.string.removal_blocked
    AWAITING_AUTH -> R.string.removal_review
    AUTHENTICATING -> R.string.removal_waiting
    AUTH_FAILED -> R.string.removal_failed_auth
    AWAITING_CONFIRMATION -> R.string.removal_confirmation
    PREPARING -> R.string.removal_checking
    PREVIEW_COMPLETE -> R.string.removal_complete
    CANCELLED -> R.string.removal_recovery_restored
    CANCELLED_WITHOUT_CHANGES, EXPIRED -> R.string.removal_expired
    EXTERNAL_OWNER_LOSS -> R.string.removal_unassigned
    RECOVERY_REQUIRED -> R.string.removal_recovery_blocked
    PARTIAL_COMPLETION -> R.string.removal_recovery_owner_lost
    JOURNAL_ERROR -> R.string.removal_log_error
    BUSY -> R.string.removal_busy
    else -> R.string.removal_failed
}

@Composable
private fun RemovalAdbHelp() {
    var expanded by remember { mutableStateOf(false) }
    OutlinedButton(
        modifier = Modifier.fillMaxWidth().testTag("removal_adb_help"),
        onClick = { expanded = !expanded },
    ) { Text(stringResource(if (expanded) R.string.removal_adb_hide else R.string.removal_adb_help)) }
    if (!expanded) return
    val reason = when (AdbCompatibility.assess(Build.VERSION.SDK_INT)) {
        AdbCompatibility.Result.LEGACY_NO_PAIRING -> R.string.removal_adb_legacy
        AdbCompatibility.Result.LOCAL_IDENTITY_UNVERIFIED -> R.string.removal_adb_unverified
        else -> R.string.removal_adb_unknown
    }
    Column(Modifier.fillMaxWidth().testTag("removal_adb_details"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(reason), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.removal_adb_offline))
        if (Build.VERSION.SDK_INT >= 30) Text(stringResource(R.string.removal_adb_forget))
        Text(stringResource(R.string.removal_adb_backup))
    }
}
