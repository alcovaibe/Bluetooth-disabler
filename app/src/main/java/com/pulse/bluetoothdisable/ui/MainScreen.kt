package com.pulse.bluetoothdisable.ui

import com.pulse.bluetoothdisable.policy.Restriction
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.domain.ProtectionError
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.privacy.PolicyPdf
import com.pulse.bluetoothdisable.privacy.PrivacyPolicyActivity
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.theme.AppColors
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import com.pulse.bluetoothdisable.ui.tour.MainTourKind
import com.pulse.bluetoothdisable.ui.tour.MainTourOverlay
import com.pulse.bluetoothdisable.ui.tour.MainTourTarget

private enum class SettingsSheet { THEME, LANGUAGE }

@Composable
fun MainScreen(
    uiState: ProtectionUiState,
    appVersion: String,
    launcherIconHidden: Boolean,
    selectedLauncherStyle: LauncherStyle,
    tileAdded: Boolean,
    canRequestTile: Boolean,
    selectedLanguage: String,
    selectedTheme: String,
    showHideAction: Boolean,
    onHideToCover: () -> Unit,
    onLanguageSelected: (String) -> Unit,
    onThemeSelected: (String) -> Unit,
    onEnableProtection: () -> Unit,
    onDisableProtection: () -> Unit,
    onRefresh: () -> Unit,
    onLauncherStyleSelected: (LauncherStyle) -> Unit,
    onRequestAddTile: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    allowLauncherWithoutDeviceOwner: Boolean = false,
    testAccessControls: @Composable () -> Unit = {},
    updateControls: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    tourKind: MainTourKind = MainTourKind.NONE,
    onTourDismiss: () -> Unit = {},
    cardStates: Map<Restriction, ProtectionUiState> = emptyMap(),
    onCardChange: (Restriction, Boolean?) -> Unit = { _, _ -> },
    microphoneCallPaused: Boolean = false,
    onMicrophoneCallAction: (() -> Unit)? = null,
) {
    var showIconDialog by remember { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    var provisioningGuideOpen by rememberSaveable { mutableStateOf(false) }
    var settingsSheet by rememberSaveable { mutableStateOf<SettingsSheet?>(null) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val canChangeLauncher = uiState.isDeviceOwner || allowLauncherWithoutDeviceOwner
    LaunchedEffect(canChangeLauncher) {
        if (!canChangeLauncher) showIconDialog = false
    }
    val context = LocalContext.current
    var domainOpen by rememberSaveable { mutableStateOf(false) }
    if (domainOpen) {
        com.pulse.bluetoothdisable.domainblocker.DomainBlockerScreen(uiState.isDeviceOwner) { domainOpen = false }
        return
    }

    var tourStep by rememberSaveable(tourKind) { mutableIntStateOf(0) }
    // The new guided tour teaches the five navigation destinations, rather
    // than legacy controls that may not be laid out or available on a device.
    val tourTargets = if (tourKind != MainTourKind.NONE) listOf(
        MainTourTarget.THEME,
        MainTourTarget.LANGUAGE,
        MainTourTarget.ABOUT,
        MainTourTarget.COVER_MODE,
        MainTourTarget.UPDATES,
    ) else emptyList()
    val tourTarget = tourTargets.getOrNull(tourStep)
    val tourActive = tourTarget != null
    val anchors = remember { mutableStateMapOf<MainTourTarget, Rect>() }
    val requesters = remember { MainTourTarget.entries.associateWith { BringIntoViewRequester() } }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }
    fun navTargetModifier(target: MainTourTarget) = Modifier
        .bringIntoViewRequester(requesters.getValue(target))
        .onGloballyPositioned { anchors[target] = it.boundsInRoot() }
    fun targetModifier(target: MainTourTarget) = navTargetModifier(target)
        .testTag("main_target_${target.name}")
    LaunchedEffect(tourTarget) {
        if (tourTarget != null) {
            withFrameNanos { }
            requesters.getValue(tourTarget).bringIntoView()
        }
    }

    var domainsOpen by rememberSaveable { mutableStateOf(false) }
    if (domainsOpen && uiState.isDeviceOwner && Restriction.DOMAINS.visible) {
        com.pulse.bluetoothdisable.domainblocker.DomainBlockerScreen(true) { domainsOpen = false }
        return
    }

    if (provisioningGuideOpen) {
        ProvisioningGuideScreen(onBack = { provisioningGuideOpen = false })
        return
    }

    if (aboutOpen) {
        AboutAppScreen(
            appVersion = appVersion,
            selectedLanguage = selectedLanguage,
            onBack = { aboutOpen = false },
            onProvisioningGuide = { provisioningGuideOpen = true },
        )
        return
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().testTag("main_screen").onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
            Box(Modifier.fillMaxSize().then(if (tourActive) Modifier.clearAndSetSemantics { } else Modifier)) {
                Text(
                    text = stringResource(R.string.owner_protection_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.align(Alignment.TopStart).statusBarsPadding()
                        .padding(start = 24.dp, top = 16.dp, end = 72.dp)
                        .testTag("device_owner_protection_title"),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .statusBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 24.dp, top = 72.dp,
                            end = 24.dp, bottom = 44.dp),
                    verticalArrangement = if (uiState.isDeviceOwner) Arrangement.Top else Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (uiState.isDeviceOwner) {
                        Spacer(modifier = Modifier.height(24.dp))
                        val labels = mapOf(
                            Restriction.BLUETOOTH to stringResource(R.string.owner_bluetooth_title),
                            Restriction.CAMERAS to stringResource(R.string.owner_cameras),
                            Restriction.MICROPHONE to stringResource(R.string.owner_microphone),
                            Restriction.LOCATION to stringResource(R.string.owner_location),
                            Restriction.WIFI to stringResource(R.string.owner_wifi),
                            Restriction.DOMAINS to stringResource(R.string.domain_title),
                        )
                        val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                        val collator = remember(locale) { java.text.Collator.getInstance(locale) }
                        val visible = labels.keys.filter { it.visible }.sortedWith { a, b ->
                            collator.compare(labels.getValue(a), labels.getValue(b))
                        }
                        visible.forEach { kind ->
                            val label = labels.getValue(kind)
                            when (kind) {
                                Restriction.BLUETOOTH -> Box(targetModifier(MainTourTarget.PROTECTION)) {
                                    DeviceOwnerProtectionCard(kind, label, uiState,
                                        onEnableProtection, onDisableProtection, onRefresh)
                                }
                                Restriction.DOMAINS -> androidx.compose.material3.Card(
                                    onClick = { domainsOpen = true },
                                    modifier = Modifier.fillMaxWidth().testTag("device_owner_domain_card"),
                                ) {
                                    Text(label, Modifier.padding(20.dp), style = MaterialTheme.typography.headlineSmall)
                                }
                                else -> DeviceOwnerProtectionCard(
                                    kind, label, cardStates[kind] ?: ProtectionUiState(),
                                    onEnableProtection = { onCardChange(kind, true) },
                                    onDisableProtection = { onCardChange(kind, false) },
                                    onRefresh = { onCardChange(kind, null) },
                                    microphoneCallPaused = kind == Restriction.MICROPHONE && microphoneCallPaused,
                                    onMicrophoneCallAction = if (kind == Restriction.MICROPHONE) onMicrophoneCallAction else null,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    val policyPrefs = remember(context) {
                        context.getSharedPreferences(PolicyPdf.PREFS, Context.MODE_PRIVATE)
                    }
                    var availableEdition by remember(policyPrefs) {
                        mutableIntStateOf(policyPrefs.getInt(PolicyPdf.AVAILABLE, PolicyPdf.EDITION))
                    }
                    var acceptedEdition by remember(policyPrefs) {
                        mutableIntStateOf(policyPrefs.getInt(com.pulse.bluetoothdisable.privacy.PolicyManager.ACCEPTED, 0))
                    }
                    DisposableEffect(policyPrefs) {
                        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
                            availableEdition = prefs.getInt(PolicyPdf.AVAILABLE, PolicyPdf.EDITION)
                            acceptedEdition = prefs.getInt(com.pulse.bluetoothdisable.privacy.PolicyManager.ACCEPTED, 0)
                        }
                        policyPrefs.registerOnSharedPreferenceChangeListener(listener)
                        onDispose { policyPrefs.unregisterOnSharedPreferenceChangeListener(listener) }
                    }
                    if (!tourActive && com.pulse.bluetoothdisable.privacy.PolicyManager.publicBuild() && acceptedEdition < availableEdition) {
                        TextButton(onClick = {
                            context.startActivity(PrivacyPolicyActivity.intent(context, selectedLanguage))
                        }) {
                            Text(stringResource(R.string.privacy_new_edition, availableEdition))
                        }
                    }

                    // Keep legacy unmanaged states; setup now opens the local guide.
                    if (!uiState.isDeviceOwner) {
                        val statusText = when (uiState.state) {
                            ProtectionState.NOT_PROVISIONED -> null
                            ProtectionState.READY -> R.string.status_ready
                            ProtectionState.ENABLING -> R.string.status_enabling
                            ProtectionState.PROTECTED -> R.string.status_protected
                            ProtectionState.DISABLING -> R.string.status_disabling
                            ProtectionState.ERROR -> R.string.status_error
                            ProtectionState.UNSUPPORTED -> R.string.status_unsupported
                        }
                        if (statusText != null) {
                            Text(
                                text = stringResource(statusText),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        val messageText = when (uiState.state) {
                            ProtectionState.NOT_PROVISIONED -> stringResource(R.string.owner_not_assigned)
                            ProtectionState.READY -> stringResource(R.string.message_ready)
                            ProtectionState.ENABLING -> stringResource(R.string.message_enabling)
                            ProtectionState.PROTECTED -> stringResource(R.string.message_protected)
                            ProtectionState.DISABLING -> stringResource(R.string.message_disabling)
                            ProtectionState.ERROR -> stringResource(errorMessageResource(uiState.error))
                            ProtectionState.UNSUPPORTED -> stringResource(R.string.message_unsupported)
                        }
                        Text(
                            text = messageText,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().then(
                                if (uiState.state in setOf(ProtectionState.ENABLING, ProtectionState.DISABLING, ProtectionState.UNSUPPORTED))
                                    targetModifier(MainTourTarget.PROTECTION) else Modifier),
                        )

                        if (uiState.state == ProtectionState.NOT_PROVISIONED) {
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = { provisioningGuideOpen = true },
                                modifier = Modifier.testTag("open_provisioning_guide"),
                            ) {
                                Text(stringResource(R.string.provisioning_help), color = AppColors.ProvisioningLink)
                            }
                        }

                        if (uiState.state == ProtectionState.ENABLING ||
                            uiState.state == ProtectionState.DISABLING
                        ) {
                            Spacer(modifier = Modifier.height(24.dp))
                            CircularProgressIndicator()
                        }

                        Spacer(modifier = Modifier.height(32.dp))

                        when (uiState.state) {
                            ProtectionState.READY -> ActionButton(
                                text = stringResource(R.string.action_enable),
                                onClick = onEnableProtection,
                                modifier = targetModifier(MainTourTarget.PROTECTION),
                            )

                            ProtectionState.PROTECTED -> ActionButton(
                                text = stringResource(R.string.action_disable),
                                onClick = onDisableProtection,
                                modifier = targetModifier(MainTourTarget.PROTECTION),
                            )

                            ProtectionState.ERROR -> ActionButton(
                                text = stringResource(R.string.action_refresh),
                                onClick = onRefresh,
                                modifier = targetModifier(MainTourTarget.PROTECTION),
                            )

                            ProtectionState.NOT_PROVISIONED,
                            ProtectionState.ENABLING,
                            ProtectionState.DISABLING,
                            ProtectionState.UNSUPPORTED -> Unit
                        }
                    }

                    if (showHideAction) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onHideToCover,
                            modifier = Modifier.fillMaxWidth().then(targetModifier(MainTourTarget.COVER)),
                        ) {
                            Text(
                                text = stringResource(R.string.action_hide_to_cover),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(40.dp))

                    if (launcherIconHidden) {
                        Text(
                            text = stringResource(R.string.launcher_hidden),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    if (!tileAdded) {
                        if (canRequestTile) {
                            OutlinedButton(
                                onClick = onRequestAddTile,
                                modifier = Modifier.fillMaxWidth().then(targetModifier(MainTourTarget.TILE)),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_add_tile),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.tile_manual_hint),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().then(targetModifier(MainTourTarget.TILE)),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    testAccessControls()
                }
            }
            IconButton(
                onClick = { menuOpen = true },
                enabled = !tourActive && settingsSheet == null && !showIconDialog,
                modifier = Modifier.align(Alignment.TopEnd)
                    .statusBarsPadding().padding(8.dp).testTag("open_navigation_drawer"),
            ) {
                Icon(Icons.Default.Menu, stringResource(R.string.navigation_menu_open))
            }
            // Keep the guided tour in the same Compose root as its spotlight anchors.
            if (tourActive) {
                TourNavigationSheet(
                    targetModifier = ::navTargetModifier,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            val bounds = tourTarget?.let { anchors[it] }?.translate(-rootOrigin)
                if (tourTarget != null && bounds != null && bounds.width > 0 && bounds.height > 0) {
                    MainTourOverlay(
                        target = tourTarget, bounds = bounds,
                        step = tourStep + 1, total = tourTargets.size,
                        freshInstall = false,
                        onAdvance = { if (tourStep + 1 >= tourTargets.size) onTourDismiss() else tourStep++ },
                        onDismiss = onTourDismiss,
                    )
                }
        }
    }
    updateControls()

    if (menuOpen && !tourActive && !aboutOpen) {
        MainNavigationSheet(
            onDismiss = { menuOpen = false },
            onSelect = { destination ->
                menuOpen = false
                when (destination) {
                    BottomDestination.THEME -> settingsSheet = SettingsSheet.THEME
                    BottomDestination.LANGUAGE -> settingsSheet = SettingsSheet.LANGUAGE
                    BottomDestination.ABOUT -> aboutOpen = true
                    BottomDestination.COVER_MODE -> {
                        if (canChangeLauncher) showIconDialog = true
                        else android.widget.Toast.makeText(context, R.string.cover_mode_unavailable, android.widget.Toast.LENGTH_SHORT).show()
                    }
                    BottomDestination.UPDATES -> onCheckUpdates()
                    BottomDestination.DOMAIN_BLOCKING -> domainOpen = true
                }
            },
        )
    }

    if (showIconDialog && canChangeLauncher) {
        LauncherIconSelectionDialog(
            selectedStyle = selectedLauncherStyle,
            onStyleSelected = { style ->
                showIconDialog = false
                onLauncherStyleSelected(style)
            },
            onDismiss = { showIconDialog = false },
        )
    }

    when (settingsSheet) {
        SettingsSheet.THEME -> SettingsSelectionBottomSheet(
            title = stringResource(R.string.theme_selection_title),
            options = listOf(
                ThemeManager.LIGHT to stringResource(R.string.theme_light_option),
                ThemeManager.DARK to stringResource(R.string.theme_dark_option),
            ),
            selectedValue = selectedTheme,
            testTag = "theme_selection_sheet",
            onSelected = { theme ->
                settingsSheet = null
                if (theme != selectedTheme) onThemeSelected(theme)
            },
            onDismiss = { settingsSheet = null },
        )

        SettingsSheet.LANGUAGE -> SettingsSelectionBottomSheet(
            title = stringResource(R.string.language_selection_title),
            options = listOf(
                LanguageManager.RUSSIAN to stringResource(R.string.language_russian),
                LanguageManager.ENGLISH to stringResource(R.string.language_english),
            ),
            selectedValue = selectedLanguage,
            testTag = "language_selection_sheet",
            onSelected = { language ->
                settingsSheet = null
                if (language != selectedLanguage) onLanguageSelected(language)
            },
            onDismiss = { settingsSheet = null },
        )

        null -> Unit
    }
}

@Composable
private fun SettingsSelectionBottomSheet(
    title: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    testTag: String,
    onSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    CoverModeBottomSheet(onDismiss = onDismiss, testTag = testTag) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Start,
            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp),
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(12.dp))
        options.forEach { (value, label) ->
            val isSelected = value == selectedValue
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .testTag("${testTag}_option_$value")
                    .clickable(role = Role.Button) { onSelected(value) }
                    .semantics { selected = isSelected }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(R.string.option_selected),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    Spacer(Modifier.size(24.dp))
                }
            }
        }
    }
}

internal fun errorMessageResource(error: ProtectionError?): Int = when (error) {
    ProtectionError.READ_POLICY -> R.string.error_read_policy
    ProtectionError.ENABLE_NOT_CONFIRMED -> R.string.error_enable_not_confirmed
    ProtectionError.ENABLE_FAILED -> R.string.error_enable_failed
    ProtectionError.DISABLE_NOT_CONFIRMED -> R.string.error_disable_not_confirmed
    ProtectionError.DISABLE_FAILED -> R.string.error_disable_failed
    null -> R.string.message_error
}

@Composable
private fun ActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    BluetoothDisableTheme {
        MainScreen(
            uiState = ProtectionUiState(state = ProtectionState.READY, isDeviceOwner = true),
            appVersion = "1.0.6",
            launcherIconHidden = false,
            selectedLauncherStyle = LauncherStyle.DEFAULT,
            tileAdded = false,
            canRequestTile = true,
            selectedLanguage = LanguageManager.ENGLISH,
            selectedTheme = ThemeManager.LIGHT,
            showHideAction = true,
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
