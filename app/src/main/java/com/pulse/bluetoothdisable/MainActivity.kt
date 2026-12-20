package com.pulse.bluetoothdisable

import android.app.StatusBarManager
import android.Manifest
import android.content.pm.PackageManager
import com.pulse.bluetoothdisable.policy.CallMicrophonePolicy
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.quicksettings.MicrophoneTileService
import com.pulse.bluetoothdisable.policy.Restriction
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.pulse.bluetoothdisable.privacy.PolicyManager
import com.pulse.bluetoothdisable.privacy.PolicyDialog
import com.pulse.bluetoothdisable.privacy.PolicyUpdateCoordinator
import com.pulse.bluetoothdisable.privacy.PrivacyPolicyActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
import com.pulse.bluetoothdisable.cover.calculator.CalculatorCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.calculator.CalculatorCoverSetupDialog
import com.pulse.bluetoothdisable.cover.calendar.CalendarCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.calendar.CalendarCoverSetupActivity
import com.pulse.bluetoothdisable.cover.gallery.GalleryCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.gallery.GalleryCoverSetupActivity
import com.pulse.bluetoothdisable.cover.notes.NotesCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.notes.NotesCoverSetupActivity
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.quicksettings.BluetoothDisableTileService
import com.pulse.bluetoothdisable.quicksettings.TileStateStore
import com.pulse.bluetoothdisable.testaccess.LauncherTestAccessControls
import com.pulse.bluetoothdisable.testaccess.LauncherTestAccessViewModel
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.MainScreen
import com.pulse.bluetoothdisable.ui.MainViewModel
import com.pulse.bluetoothdisable.ui.ProtectionUiState
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import com.pulse.bluetoothdisable.ui.tour.MainTourKind
import com.pulse.bluetoothdisable.ui.tour.MainTourViewModel
import com.pulse.bluetoothdisable.updates.UpdatePanel
import com.pulse.bluetoothdisable.updates.UpdateViewModel

class MainActivity : ComponentActivity() {
    private lateinit var mainTour: MainTourViewModel
    private lateinit var viewModel: MainViewModel
    private lateinit var updates: UpdateViewModel
    private lateinit var testAccess: LauncherTestAccessViewModel
    private lateinit var launcherIconController: LauncherIconController
    private var launcherIconHidden by mutableStateOf(false)
    private var selectedLauncherStyle by mutableStateOf(LauncherStyle.DEFAULT)
    private var quickSettingsTileAdded by mutableStateOf(false)
    private var selectedLanguage by mutableStateOf(LanguageManager.ENGLISH)
    private var selectedTheme by mutableStateOf<String?>(null)
    private var openedFromCoverMode by mutableStateOf<CoverMode?>(null)
    private var showCalculatorCoverConfirmation by mutableStateOf(false)
    private var showCalendarCoverConfirmation by mutableStateOf(false)
    private var showNotesCoverConfirmation by mutableStateOf(false)
    private var showGalleryCoverConfirmation by mutableStateOf(false)
    private var showCalculatorCoverSetup by mutableStateOf(false)
    private var showMicrophoneOptions by mutableStateOf(false)

    private val tileStateListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == TileStateStore.KEY_TILE_ADDED) {
            quickSettingsTileAdded = TileStateStore.isAdded(this)
        }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureNavigationBarSurface()

        mainTour = ViewModelProvider(this)[MainTourViewModel::class.java]
        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        updates = ViewModelProvider(this)[UpdateViewModel::class.java]
        testAccess = ViewModelProvider(this)[LauncherTestAccessViewModel::class.java]
        launcherIconController = LauncherIconController(this)
        launcherIconHidden = launcherIconController.isHidden()
        selectedLauncherStyle = launcherIconController.selectedStyle()
        quickSettingsTileAdded = TileStateStore.isAdded(this)
        selectedLanguage = LanguageManager.getSelectedLanguage(this)
        selectedTheme = ThemeManager.getSelectedTheme(this)
        openedFromCoverMode = CoverModeNavigator.coverOrigin(this, intent)

        setContent {
            LaunchedEffect(mainTour.kind) {
                if (mainTour.kind == MainTourKind.NONE && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                    updates.enterMain()
                    PolicyUpdateCoordinator.checkNow(this@MainActivity)
                }
            }
            val uiState by viewModel.uiState.collectAsState()
            val microphoneCallPaused by CallMicrophonePolicy.paused.collectAsState()
            LaunchedEffect(microphoneCallPaused) { viewModel.changeCard(Restriction.MICROPHONE, null) }
            val testAccessState by testAccess.state.collectAsState()
            val systemDarkTheme = isSystemInDarkTheme()
            val darkTheme = when (selectedTheme) {
                ThemeManager.LIGHT -> false
                ThemeManager.DARK -> true
                else -> systemDarkTheme
            }
            val effectiveTheme = selectedTheme ?: if (systemDarkTheme) {
                ThemeManager.DARK
            } else {
                ThemeManager.LIGHT
            }
            val view = LocalView.current

            SideEffect {
                configureNavigationBarSurface()
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }

            BluetoothDisableTheme(darkTheme = darkTheme) {
                MainScreen(
                    uiState = uiState,
                    cardStates = viewModel.cards.collectAsState().value,
                    onCardChange = viewModel::changeCard,
                    microphoneCallPaused = microphoneCallPaused,
                    onMicrophoneCallAction = { showMicrophoneOptions = true },
                    appVersion = BuildConfig.APP_VERSION,
                    launcherIconHidden = launcherIconHidden,
                    selectedLauncherStyle = selectedLauncherStyle,
                    tileAdded = quickSettingsTileAdded,
                    canRequestTile = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                    selectedLanguage = selectedLanguage,
                    selectedTheme = effectiveTheme,
                    showHideAction = openedFromCoverMode != null,
                    onHideToCover = ::hideToCover,
                    onLanguageSelected = ::changeLanguage,
                    onThemeSelected = ::changeTheme,
                    onEnableProtection = viewModel::enableProtection,
                    onDisableProtection = viewModel::disableProtection,
                    onRefresh = ::refreshStatus,
                    onLauncherStyleSelected = ::handleLauncherStyleSelection,
                    onRequestAddTile = ::requestQuickSettingsTile,
                    onCheckUpdates = { updates.controller.check() },
                    allowLauncherWithoutDeviceOwner = testAccessState.allowed,
                    testAccessControls = {
                        LauncherTestAccessControls(
                            state = testAccessState,
                            onSaveToken = testAccess::saveToken,
                            onRefresh = testAccess::refresh,
                            onClearToken = testAccess::clearToken,
                        )
                    },
                    updateControls = { UpdatePanel(updates.controller, selectedLanguage, showTrigger = false) },
                    tourKind = mainTour.kind,
                    onTourDismiss = mainTour::dismiss,
                )

                if (showMicrophoneOptions) {
                    MicrophoneOptionsSheet(
                        modeLabel = getString(microphoneModeLabel(CallMicrophonePolicy.mode(this@MainActivity))),
                        showCallAction = CallMicrophonePolicy.mode(this@MainActivity) == MicrophoneMode.CALLS,
                        showTimedAction = CallMicrophonePolicy.mode(this@MainActivity) == MicrophoneMode.TIMED,
                        onDismiss = { showMicrophoneOptions = false },
                        onChooseMode = { showMicrophoneOptions = false; chooseMicrophoneMode() },
                        onCall = { showMicrophoneOptions = false; handleManagedCall() },
                        onTimed = { showMicrophoneOptions = false; chooseMicrophoneDuration() },
                        onAddTile = { showMicrophoneOptions = false; requestMicrophoneTile() },
                    )
                }

                val policyPrefs = remember { PolicyManager.prefs(this@MainActivity) }
                var acceptedPolicy by remember { mutableStateOf(PolicyManager.accepted(this@MainActivity)) }
                var availablePolicy by remember { mutableStateOf(PolicyManager.available(this@MainActivity)) }
                var requiresReaccept by remember { mutableStateOf(PolicyManager.requiresReaccept(this@MainActivity)) }
                var deferredPolicy by rememberSaveable { mutableStateOf(0) }
                var viewerOpen by rememberSaveable { mutableStateOf(false) }
                DisposableEffect(policyPrefs) {
                    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                        acceptedPolicy = PolicyManager.accepted(this@MainActivity)
                        availablePolicy = PolicyManager.available(this@MainActivity)
                        requiresReaccept = PolicyManager.requiresReaccept(this@MainActivity)
                    }
                    policyPrefs.registerOnSharedPreferenceChangeListener(listener)
                    onDispose { policyPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
                }
                val policyViewer = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
                    viewerOpen = false
                    acceptedPolicy = PolicyManager.accepted(this@MainActivity)
                    availablePolicy = PolicyManager.available(this@MainActivity)
                    requiresReaccept = PolicyManager.requiresReaccept(this@MainActivity)
                }
                val notificationPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted) PolicyUpdateCoordinator.checkNow(this@MainActivity)
                }
                LaunchedEffect(acceptedPolicy, availablePolicy, viewerOpen, mainTour.kind) {
                    if (!viewerOpen && mainTour.kind == MainTourKind.NONE && acceptedPolicy >= availablePolicy &&
                        PolicyManager.shouldRequestNotificationPermission(this@MainActivity)) {
                        PolicyManager.markNotificationPermissionRequested(this@MainActivity)
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                if (mainTour.kind == MainTourKind.NONE && PolicyManager.publicBuild() &&
                    !viewerOpen && deferredPolicy != availablePolicy && PolicyManager.needsAcceptance(acceptedPolicy, availablePolicy, requiresReaccept) &&
                    !showCalculatorCoverConfirmation && !showCalendarCoverConfirmation && !showNotesCoverConfirmation && !showGalleryCoverConfirmation && !showCalculatorCoverSetup) {
                    PolicyDialog(first = acceptedPolicy == 0, onRead = {
                        viewerOpen = true
                        policyViewer.launch(PrivacyPolicyActivity.intent(this@MainActivity, selectedLanguage))
                    }, onDecline = { deferredPolicy = availablePolicy })
                }

                if (showCalculatorCoverConfirmation) {
                    CalculatorCoverConfirmationDialog(
                        onContinue = {
                            showCalculatorCoverConfirmation = false
                            showCalculatorCoverSetup = true
                        },
                        onDismiss = { showCalculatorCoverConfirmation = false },
                    )
                }

                if (showCalendarCoverConfirmation) {
                    CalendarCoverConfirmationDialog(
                        onContinue = {
                            showCalendarCoverConfirmation = false
                            startActivity(Intent(this, CalendarCoverSetupActivity::class.java))
                        },
                        onDismiss = { showCalendarCoverConfirmation = false },
                    )
                }

                if (showNotesCoverConfirmation) {
                    NotesCoverConfirmationDialog(
                        onContinue = {
                            showNotesCoverConfirmation = false
                            startActivity(Intent(this, NotesCoverSetupActivity::class.java))
                        },
                        onDismiss = { showNotesCoverConfirmation = false },
                    )
                }

                if (showGalleryCoverConfirmation) {
                    GalleryCoverConfirmationDialog(
                        onContinue = {
                            showGalleryCoverConfirmation = false
                            startActivity(Intent(this, GalleryCoverSetupActivity::class.java))
                        },
                        onDismiss = { showGalleryCoverConfirmation = false },
                    )
                }

                if (showCalculatorCoverSetup) {
                    CalculatorCoverSetupDialog(
                        onComplete = ::completeCalculatorCoverSetup,
                        onDismiss = { showCalculatorCoverSetup = false },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openedFromCoverMode = CoverModeNavigator.coverOrigin(this, intent)
    }

    override fun onStart() {
        super.onStart()
        TileStateStore.preferences(this).registerOnSharedPreferenceChangeListener(tileStateListener)
        quickSettingsTileAdded = TileStateStore.isAdded(this)
    }

    override fun onResume() {
        super.onResume()
        if (::updates.isInitialized && mainTour.kind == MainTourKind.NONE) {
            updates.enterMain()
            PolicyUpdateCoordinator.checkNow(this)
        }
        if (::viewModel.isInitialized) {
            refreshStatus()
        }
        if (::launcherIconController.isInitialized) {
            launcherIconHidden = launcherIconController.isHidden()
            selectedLauncherStyle = launcherIconController.selectedStyle()
        }
        quickSettingsTileAdded = TileStateStore.isAdded(this)
    }

    override fun onPause() {
        if (::updates.isInitialized) updates.controller.leaveMain()
        super.onPause()
    }

    override fun onStop() {
        TileStateStore.preferences(this).unregisterOnSharedPreferenceChangeListener(tileStateListener)
        super.onStop()
    }

    private fun microphoneModeLabel(mode: MicrophoneMode): Int = when (mode) {
        MicrophoneMode.STRICT -> R.string.mic_mode_strict
        MicrophoneMode.CALLS -> R.string.mic_mode_calls
        MicrophoneMode.TIMED -> R.string.mic_mode_timed
        MicrophoneMode.MANUAL -> R.string.mic_mode_manual
    }

    private fun chooseMicrophoneMode() {
        val modes = MicrophoneMode.entries
        var selected = modes.indexOf(CallMicrophonePolicy.mode(this))
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.mic_mode_title)
            .setSingleChoiceItems(modes.map { getString(microphoneModeLabel(it)) }.toTypedArray(), selected) { _, i ->
                selected = i
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val ok = CallMicrophonePolicy.setMode(this, modes[selected])
                viewModel.changeCard(Restriction.MICROPHONE, null)
                if (!ok) Toast.makeText(this, R.string.mic_call_failed, Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun chooseMicrophoneDuration() {
        val durations = CallMicrophonePolicy.durations
        var selected = durations.indexOf(CallMicrophonePolicy.timedSeconds(this))
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.mic_timed_action)
            .setSingleChoiceItems(durations.map { seconds ->
                if (seconds < 60) getString(R.string.mic_seconds, seconds)
                else getString(R.string.mic_minutes, seconds / 60)
            }.toTypedArray(), selected) { _, i -> selected = i }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val seconds = durations[selected]
                android.app.AlertDialog.Builder(this)
                    .setMessage(R.string.mic_timed_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val ok = CallMicrophonePolicy.setTimedSeconds(this, seconds) &&
                            CallMicrophonePolicy.allowTemporarily(this, seconds)
                        viewModel.changeCard(Restriction.MICROPHONE, null)
                        Toast.makeText(this, if (ok) R.string.mic_call_paused else R.string.mic_call_failed,
                            Toast.LENGTH_LONG).show()
                    }.show()
            }.show()
    }

    private fun requestMicrophoneTile() {
        if (!launcherIconController.isExclusivelyEnabled(LauncherStyle.DEFAULT)) {
            Toast.makeText(this, R.string.mic_tile_cover, Toast.LENGTH_LONG).show()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setMessage(R.string.mic_tile_explanation)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    getSystemService(StatusBarManager::class.java).requestAddTileService(
                        ComponentName(this, MicrophoneTileService::class.java),
                        getString(R.string.mic_tile_label),
                        Icon.createWithResource(this, R.drawable.ic_qs_microphone),
                        mainExecutor,
                    ) { _ -> }
                } else Toast.makeText(this, R.string.mic_tile_manual_add, Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun handleManagedCall() {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            val permissions = mutableListOf(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 33) permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            requestPermissions(permissions.toTypedArray(), 742)
            return
        }
        if (!CallMicrophonePolicy.inCall(this)) {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 743)
            }
            Toast.makeText(this, R.string.mic_call_no_call, Toast.LENGTH_LONG).show()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.mic_call_action)
            .setMessage(R.string.mic_call_confirm)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val allowed = CallMicrophonePolicy.allowForCall(this)
                viewModel.changeCard(Restriction.MICROPHONE, null)
                Toast.makeText(this, if (allowed) R.string.mic_call_paused else R.string.mic_call_failed,
                    Toast.LENGTH_LONG).show()
            }.show()
    }

    @Suppress("DEPRECATION")
    private fun configureNavigationBarSurface() {
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.navigationBarDividerColor = Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }

    private fun changeLanguage(language: String) {
        if (selectedLanguage == language) return
        LanguageManager.setSelectedLanguage(this, language)
        selectedLanguage = language
        recreate()
    }

    private fun changeTheme(theme: String) {
        if (selectedTheme == theme) return
        ThemeManager.setSelectedTheme(this, theme)
        selectedTheme = theme
    }

    private fun handleLauncherStyleSelection(style: LauncherStyle) {
        // Recheck the lease when selecting, including an already-open chooser.
        if (!viewModel.uiState.value.isDeviceOwner && !testAccess.allowsLauncherChange()) return
        if (style == LauncherStyle.CALCULATOR) {
            showCalculatorCoverSetup = false
            showCalculatorCoverConfirmation = true
            return
        }
        if (style == LauncherStyle.CALENDAR) {
            showCalendarCoverConfirmation = true
            return
        }
        if (style == LauncherStyle.NOTES) {
            showNotesCoverConfirmation = true
            return
        }
        if (style == LauncherStyle.GALLERY) {
            showGalleryCoverConfirmation = true
            return
        }
        changeLauncherStyle(style)
    }

    private fun refreshStatus() {
        viewModel.refresh()
        testAccess.refresh()
    }

    private fun completeCalculatorCoverSetup(code: String): Boolean = try {
        CoverModeManager(this).activateCalculator(code)
        showCalculatorCoverSetup = false
        Toast.makeText(this, R.string.calculator_setup_completed, Toast.LENGTH_SHORT).show()
        CoverModeNavigator.hideToCoverMode(this, CoverMode.CALCULATOR)
        true
    } catch (_: Exception) {
        false
    }

    private fun changeLauncherStyle(style: LauncherStyle) {
        val coverModeManager = CoverModeManager(this)
        if (!launcherIconHidden &&
            selectedLauncherStyle == style &&
            coverModeManager.activeMode() == CoverMode.DEFAULT
        ) {
            return
        }

        coverModeManager.deactivateToLauncher(style)
        selectedLauncherStyle = style
        launcherIconHidden = false
        openedFromCoverMode = null
        relaunchAfterLauncherChange()
    }

    private fun hideToCover() {
        val mode = openedFromCoverMode ?: return
        CoverModeNavigator.hideToCoverMode(this, mode)
    }

    private fun relaunchAfterLauncherChange() {
        val restartIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(restartIntent)
    }

    private fun requestQuickSettingsTile() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val statusBarManager = getSystemService(StatusBarManager::class.java)
        statusBarManager.requestAddTileService(
            ComponentName(this, BluetoothDisableTileService::class.java),
            getString(R.string.qs_tile_label),
            Icon.createWithResource(this, R.drawable.ic_qs_bluetooth_disable),
            mainExecutor,
        ) { result ->
            when (result) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                    TileStateStore.setAdded(this, true)

                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED ->
                    TileStateStore.setAdded(this, false)
            }
        }
    }
}


@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MicrophoneOptionsSheet(
    modeLabel: String,
    showCallAction: Boolean,
    showTimedAction: Boolean,
    onDismiss: () -> Unit,
    onChooseMode: () -> Unit,
    onCall: () -> Unit,
    onTimed: () -> Unit,
    onAddTile: () -> Unit,
) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = null,
    ) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(stringResource(R.string.mic_options), style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onChooseMode, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mic_choose_mode, modeLabel))
            }
            if (showCallAction) TextButton(onClick = onCall, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mic_call_action))
            }
            if (showTimedAction) TextButton(onClick = onTimed, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mic_timed_action))
            }
            TextButton(onClick = onAddTile, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.mic_add_tile))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Preview(showBackground = true, name = "Light Mode")
@Preview(
    showBackground = true,
    name = "Dark Mode",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun MainScreenPreview() {
    BluetoothDisableTheme {
        MainScreen(
            uiState = ProtectionUiState(
                state = ProtectionState.PROTECTED,
                isDeviceOwner = true,
            ),
            appVersion = "1.0.11",
            launcherIconHidden = false,
            selectedLauncherStyle = LauncherStyle.DEFAULT,
            tileAdded = false,
            canRequestTile = true,
            selectedLanguage = LanguageManager.ENGLISH,
            selectedTheme = ThemeManager.LIGHT,
            showHideAction = false,
            onHideToCover = {},
            onLanguageSelected = {},
            onThemeSelected = {},
            onEnableProtection = {},
            onDisableProtection = {},
            onRefresh = {},
            onLauncherStyleSelected = {},
            onRequestAddTile = {},
        )
    }
}
