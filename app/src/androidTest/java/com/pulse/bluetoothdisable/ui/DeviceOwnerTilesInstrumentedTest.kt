package com.pulse.bluetoothdisable.ui

import com.pulse.bluetoothdisable.policy.Restriction
import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.domain.ProtectionError
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** State, ownership, localization, theme and accessibility regressions for the DO-only redesign. */
class DeviceOwnerTilesInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()

    private fun render(
        state: MutableState<ProtectionUiState>,
        language: String = "en",
        dark: Boolean = false,
        fontScale: Float = 1f,
        compact: Boolean = false,
        onEnable: () -> Unit = {},
        onDisable: () -> Unit = {},
        onRefresh: () -> Unit = {},
        camera: MutableState<ProtectionUiState> = mutableStateOf(ProtectionUiState()),
        onCamera: (Boolean?) -> Unit = {},
        microphone: MutableState<ProtectionUiState> = mutableStateOf(ProtectionUiState()),
        onMicrophone: (Boolean?) -> Unit = {},
    ): Context {
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
            this.fontScale = fontScale
        }
        val localized = app.createConfigurationContext(configuration)
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
                LocalDensity provides Density(localized.resources.displayMetrics.density, fontScale),
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    MainScreen(
                        uiState = state.value, appVersion = "1.6.1",
                        launcherIconHidden = false, selectedLauncherStyle = LauncherStyle.DEFAULT,
                        tileAdded = true, canRequestTile = true,
                        selectedLanguage = language,
                        selectedTheme = if (dark) ThemeManager.DARK else ThemeManager.LIGHT,
                        showHideAction = false, onHideToCover = {},
                        onLanguageSelected = {}, onThemeSelected = {},
                        cardStates = mapOf(Restriction.CAMERAS to camera.value, Restriction.MICROPHONE to microphone.value),
                        onCardChange = { kind, block ->
                            when (kind) {
                                Restriction.CAMERAS -> onCamera(block)
                                Restriction.MICROPHONE -> onMicrophone(block)
                                else -> error("Unexpected card $kind")
                            }
                        },
                        onEnableProtection = onEnable, onDisableProtection = onDisable, onRefresh = onRefresh,
                        onLauncherStyleSelected = {}, onRequestAddTile = {},
                        modifier = if (compact) Modifier.width(320.dp).height(420.dp) else Modifier,
                    )
                }
            }
        }
        return localized
    }

    @Test fun switchRoutesCommandsAndCannotRepeatAnInFlightOperation() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.READY, isDeviceOwner = true))
        var enables = 0
        var disables = 0
        render(state,
            onEnable = { enables++; state.value = state.value.copy(state = ProtectionState.ENABLING) },
            onDisable = { disables++; state.value = state.value.copy(state = ProtectionState.DISABLING) })
        val toggle = compose.onNodeWithTag("bluetooth_blocking_switch")
        toggle.assertIsOff().assertIsEnabled().performClick()
        toggle.assertIsOn().assertIsNotEnabled()
        compose.onNodeWithTag("bluetooth_blocking_progress").assertIsDisplayed()
        compose.onNodeWithText("Enabling blocking…").assertIsDisplayed()
        compose.onNodeWithText("Blocking active").assertDoesNotExist()
        toggle.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, enables)
            assertEquals(0, disables)
            state.value = state.value.copy(state = ProtectionState.PROTECTED)
        }
        toggle.assertIsOn().assertIsEnabled()
        compose.onNodeWithText("Blocking active").assertIsDisplayed()
        compose.onNodeWithTag("bluetooth_blocking_progress").assertDoesNotExist()
        toggle.performClick()
        toggle.assertIsOff().assertIsNotEnabled()
        compose.onNodeWithText("Disabling blocking…").assertIsDisplayed()
        toggle.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(1, enables)
            assertEquals(1, disables)
            state.value = state.value.copy(state = ProtectionState.READY)
        }
        toggle.assertIsOff().assertIsEnabled()
        compose.onNodeWithText("Blocking inactive").assertIsDisplayed()
    }

    @Test fun cameraSwitchIsIndependentAndRequiresConfirmation() {
        val bluetooth = mutableStateOf(ProtectionUiState(ProtectionState.READY, isDeviceOwner = true))
        val camera = mutableStateOf(ProtectionUiState(ProtectionState.READY))
        val requests = mutableListOf<Boolean?>()
        render(bluetooth, camera = camera, onCamera = {
            requests.add(it)
            camera.value = ProtectionUiState(if (it == true) ProtectionState.ENABLING else ProtectionState.DISABLING)
        })
        val toggle = compose.onNodeWithTag("camera_blocking_switch")
        toggle.performScrollTo().assertIsOff().performClick()
        toggle.assertIsNotEnabled()
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsOff().assertIsEnabled()
        compose.runOnIdle { camera.value = ProtectionUiState(ProtectionState.PROTECTED) }
        toggle.assertIsOn().performClick()
        toggle.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(listOf(true, false), requests)
            camera.value = ProtectionUiState(ProtectionState.ERROR)
        }
        toggle.assertIsNotEnabled()
        compose.onNodeWithTag("camera_policy_refresh").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf(true, false, null), requests) }
    }

    @Test fun cardDescriptionsStartCollapsedAndExpandFromInfoButton() {
        val bluetooth = mutableStateOf(ProtectionUiState(ProtectionState.READY, isDeviceOwner = true))
        render(bluetooth, language = "ru")
        for (tag in listOf("bluetooth", "camera", "microphone")) {
            compose.onNodeWithTag("device_owner_${tag}_card").performScrollTo().assertIsDisplayed()
            compose.onNodeWithTag("${tag}_info_toggle").assertIsDisplayed()
            compose.onNodeWithTag("${tag}_description").assertDoesNotExist()
            compose.onNodeWithTag("${tag}_info_toggle").performClick()
            compose.onNodeWithTag("${tag}_description").assertIsDisplayed()
                .assertTextEquals(when (tag) {
                    "bluetooth" -> "Блокирует использование Bluetooth. Приложения не смогут подключаться к Bluetooth-устройствам и использовать Bluetooth-соединение."
                    "camera" -> "Ограничивает доступ приложений к камере. Приложения не смогут делать фото и видео или использовать камеру для видеосвязи."
                    else -> "Ограничивает доступ приложений к микрофону. Приложения не смогут записывать звук или использовать микрофон для голосовой связи."
                })
        }
    }

    @Test fun microphoneSwitchIsIndependent() {
        val bluetooth = mutableStateOf(ProtectionUiState(ProtectionState.READY, isDeviceOwner = true))
        val microphone = mutableStateOf(ProtectionUiState(ProtectionState.READY))
        val requests = mutableListOf<Boolean?>()
        render(bluetooth, microphone = microphone, onMicrophone = {
            requests.add(it)
            microphone.value = ProtectionUiState(if (it == true) ProtectionState.ENABLING else ProtectionState.DISABLING)
        })
        val toggle = compose.onNodeWithTag("microphone_blocking_switch")
        toggle.performScrollTo().assertIsOff().performClick()
        toggle.assertIsNotEnabled()
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsOff()
        compose.runOnIdle { microphone.value = ProtectionUiState(ProtectionState.PROTECTED) }
        toggle.assertIsOn().performClick()
        compose.runOnIdle { assertEquals(listOf(true, false), requests) }
    }

    private fun verifyLanguageAndTheme(language: String, dark: Boolean) {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.PROTECTED, isDeviceOwner = true))
        val localized = render(state, language, dark)
        val active = if (language == "ru") "Блокировка активна" else "Blocking active"
        val inactive = if (language == "ru") "Блокировка неактивна" else "Blocking inactive"
        compose.onNodeWithText(if (language == "ru") "Защита устройства" else "Device protection").assertIsDisplayed()
        // The localized alphabetical order may place Bluetooth below the fold.
        compose.onNodeWithTag("bluetooth_app_icon", useUnmergedTree = true).assertExists()
        compose.onNodeWithText(if (language == "ru") "Камеры" else "Cameras").assertExists()
        for (tag in listOf("domain", "wifi", "location")) {
            compose.onNodeWithTag("device_owner_${tag}_card").assertDoesNotExist()
        }
        compose.onNodeWithTag("device_owner_microphone_card").assertExists()
        compose.onNodeWithText(if (language == "ru") "Микрофон" else "Microphone").assertExists()
        val expectedOrder = listOf(
            "bluetooth" to localized.getString(R.string.owner_bluetooth_title),
            "camera" to localized.getString(R.string.owner_cameras),
            "microphone" to localized.getString(R.string.owner_microphone),
        ).sortedWith { a, b -> java.text.Collator.getInstance(Locale.forLanguageTag(language)).compare(a.second, b.second) }
        val bounds = expectedOrder.map { (tag, _) ->
            compose.onNodeWithTag("device_owner_${tag}_card").getUnclippedBoundsInRoot()
        }
        bounds.zipWithNext().forEach { (first, second) ->
            assertTrue("Cards must follow the localized alphabetical order", first.bottom <= second.top)
        }
        val screen = compose.onNodeWithTag("main_screen").getUnclippedBoundsInRoot()
        val menu = compose.onNodeWithTag("open_navigation_drawer").getUnclippedBoundsInRoot()
        val heading = compose.onNodeWithTag("device_owner_protection_title").getUnclippedBoundsInRoot()
        assertTrue(menu.left >= (screen.left + screen.right) / 2)
        assertTrue(menu.top < (screen.top + screen.bottom) / 2)
        assertTrue("Heading must leave room for the original top-right menu", heading.right <= menu.left)

        // Exercise real scrolling rather than weakening visibility assertions.
        expectedOrder.forEach { (tag, title) ->
            compose.onNodeWithTag("device_owner_${tag}_card").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(title).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithTag("device_owner_bluetooth_card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Bluetooth").assertIsDisplayed()
        compose.onNodeWithTag("bluetooth_blocking_status").assertIsDisplayed().assertTextEquals(active)
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsOn()
            .assertContentDescriptionEquals(localized.getString(R.string.owner_bluetooth_switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, active))
        compose.onNodeWithText("Bluetooth Disable").assertDoesNotExist()
        compose.onNodeWithText("Device Owner активен").assertDoesNotExist()
        compose.onNodeWithText("Постоянная защита").assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.message_protected)).assertDoesNotExist()
        compose.onNodeWithTag("domain_blocker_screen").assertDoesNotExist()
        compose.onNodeWithText("Блокировка доменов").assertDoesNotExist()
        compose.onNodeWithText("Domain blocking").assertDoesNotExist()
        val activeColor = tileColor()
        assertTrue("The active tile must retain its blue accent", activeColor.blue > activeColor.red)
        assertTrue(if (dark) activeColor.luminance() < 0.2f else activeColor.luminance() > 0.6f)
        capture("owner-main-$language-${if (dark) "dark" else "light"}-active.png")

        compose.runOnIdle { state.value = state.value.copy(state = ProtectionState.READY) }
        compose.onNodeWithTag("device_owner_bluetooth_card").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bluetooth_blocking_status").assertIsDisplayed().assertTextEquals(inactive)
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsOff()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, inactive))
        assertNotEquals(activeColor.toArgb(), tileColor().toArgb())
        capture("owner-main-$language-${if (dark) "dark" else "light"}-inactive.png")
    }

    @Test fun englishLightActiveAndInactive() = verifyLanguageAndTheme("en", false)
    @Test fun englishDarkActiveAndInactive() = verifyLanguageAndTheme("en", true)
    @Test fun russianLightActiveAndInactive() = verifyLanguageAndTheme("ru", false)
    @Test fun russianDarkActiveAndInactive() = verifyLanguageAndTheme("ru", true)

    @Test fun errorsAndUnsupportedStatesNeverOfferAnUnsafeToggle() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.ERROR,
            error = ProtectionError.READ_POLICY, isDeviceOwner = true))
        var refreshes = 0
        val localized = render(state, onRefresh = { refreshes++ })
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsNotEnabled()
        compose.onNodeWithTag("bluetooth_blocking_status").assertTextEquals("Could not check blocking")
        compose.onNodeWithText(localized.getString(R.string.error_read_policy)).assertIsDisplayed()
        compose.onNodeWithText("Blocking active").assertDoesNotExist()
        compose.onNodeWithText("Blocking inactive").assertDoesNotExist()
        compose.onNodeWithTag("bluetooth_policy_refresh").performClick()
        compose.runOnIdle {
            assertEquals(1, refreshes)
            state.value = state.value.copy(state = ProtectionState.UNSUPPORTED, error = null)
        }
        compose.onNodeWithTag("bluetooth_blocking_switch").assertIsNotEnabled()
        compose.onNodeWithTag("bluetooth_policy_refresh").assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.message_unsupported)).assertIsDisplayed()
    }

    @Test fun losingOwnershipRestoresSetupAndKeepsTheSameMenu() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.READY, isDeviceOwner = true))
        val localized = render(state)
        compose.onNodeWithTag("device_owner_bluetooth_card").assertIsDisplayed()
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("bottom_nav_theme").performClick()
        compose.onNodeWithTag("theme_selection_sheet_option_light").performClick()

        compose.runOnIdle { state.value = ProtectionUiState(ProtectionState.NOT_PROVISIONED, isDeviceOwner = false) }
        compose.onNodeWithTag("device_owner_protection_title").assertIsDisplayed()
        compose.onNodeWithTag("device_owner_bluetooth_card").assertDoesNotExist()
        compose.onNodeWithTag("bluetooth_blocking_switch").assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.owner_not_assigned)).assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.provisioning_help)).assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.action_refresh)).assertDoesNotExist()
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("bottom_nav_device_owner_setup").assertDoesNotExist()
    }

    @Test fun unmanagedStatesRetainLegacyMessagesAndButtons() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.NOT_PROVISIONED, isDeviceOwner = false))
        val localized = render(state)
        val cases = listOf(
            ProtectionState.NOT_PROVISIONED to (R.string.owner_not_assigned to null),
            ProtectionState.READY to (R.string.message_ready to R.string.action_enable),
            ProtectionState.PROTECTED to (R.string.message_protected to R.string.action_disable),
            ProtectionState.ERROR to (R.string.message_error to R.string.action_refresh),
        )
        for ((value, expected) in cases) {
            compose.runOnIdle { state.value = ProtectionUiState(value, isDeviceOwner = false) }
            compose.onNodeWithTag("device_owner_camera_card").assertDoesNotExist()
            compose.onNodeWithTag("device_owner_bluetooth_card").assertDoesNotExist()
            compose.onNodeWithTag("bluetooth_blocking_switch").assertDoesNotExist()
            compose.onNodeWithText(localized.getString(expected.first)).assertExists()
            val action = expected.second
            if (action == null) {
                compose.onNodeWithText(localized.getString(R.string.action_refresh)).assertDoesNotExist()
                compose.onNodeWithTag("open_provisioning_guide").assertIsDisplayed()
            } else {
                compose.onNodeWithText(localized.getString(action)).assertExists()
            }
        }
    }

    @Test fun unprovisionedHelpOpensLocalGuideAndReturnsToMain() {
        val localized = render(mutableStateOf(ProtectionUiState(ProtectionState.NOT_PROVISIONED, isDeviceOwner = false)))
        compose.onNodeWithText(localized.getString(R.string.action_refresh)).assertDoesNotExist()
        compose.onNodeWithTag("open_provisioning_guide").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_verify").assertDoesNotExist()
        compose.onNodeWithTag("guide_adb").performScrollTo().performClick()
        compose.onNodeWithTag("adb_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("adb_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_back").performClick()
        compose.onNodeWithTag("main_screen").assertIsDisplayed()
        compose.onNodeWithTag("open_provisioning_guide").assertIsDisplayed()
    }

    @Test fun ownerCanVerifyFromAboutAndOnlyUnmanagedHomeOffersSetup() = verifyOwnerRoutes(true)

    @Test fun nonOwnerCanVerifyFromAboutAndOnlyUnmanagedHomeOffersSetup() = verifyOwnerRoutes(false)

    private fun verifyOwnerRoutes(assigned: Boolean) {
        val state = if (assigned) ProtectionState.READY else ProtectionState.NOT_PROVISIONED
        val localized = render(mutableStateOf(ProtectionUiState(state, isDeviceOwner = assigned)))
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_device_owner_setup").assertDoesNotExist()
        compose.onNodeWithTag("bottom_nav_about").performClick()
        compose.onNodeWithTag("about_open_troubleshooting").performScrollTo()
            .assertIsDisplayed().assertTextContains(localized.getString(R.string.guide_troubleshooting))
        compose.onNodeWithTag("about_open_owner_verification").performScrollTo()
            .assertTextContains(localized.getString(R.string.guide_verify)).performClick()
        compose.onNodeWithTag("device_owner_verification_screen").assertIsDisplayed()
        compose.onNodeWithTag("provisioning_guide_screen").assertDoesNotExist()
        // Verification reads real platform ownership, independently of the mocked home state.
        compose.onAllNodes(hasTestTag("owner_verification_refresh") or hasTestTag("owner_verification_remove"))
            .assertCountEquals(1)
        compose.onNodeWithTag("owner_verification_back").performClick()
        compose.onNodeWithTag("about_app_screen").assertIsDisplayed()
        compose.onNodeWithTag("about_back").performClick()
        compose.onNodeWithTag("main_screen").assertIsDisplayed()

        compose.onNodeWithTag("main_navigation_drawer").assertDoesNotExist()
        if (assigned) {
            compose.onNodeWithTag("open_provisioning_guide").assertDoesNotExist()
        } else {
            compose.onNodeWithTag("open_provisioning_guide").assertIsDisplayed().performClick()
            compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
            compose.onNodeWithTag("guide_verify").assertDoesNotExist()
            compose.onNodeWithTag("guide_troubleshooting").assertDoesNotExist()
            compose.onNodeWithTag("device_owner_verification_screen").assertDoesNotExist()
            compose.onNodeWithTag("guide_back").performClick()
            compose.onNodeWithTag("main_screen").assertIsDisplayed()
        }
    }

    @Test fun nonOwnerCannotOpenCoverModeChooserOrEnableOwnerRedesign() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.NOT_PROVISIONED, isDeviceOwner = false))
        val localized = render(state)
        compose.onNodeWithTag("device_owner_bluetooth_card").assertDoesNotExist()
        compose.onNodeWithTag("bluetooth_blocking_switch").assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.owner_not_assigned)).assertIsDisplayed()
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
        compose.onNodeWithText(localized.getString(R.string.change_launcher_icon_title)).assertDoesNotExist()
    }

    @Test fun largeTextAndCompactScreenKeepSwitchAndMenuWithinBounds() {
        val state = mutableStateOf(ProtectionUiState(ProtectionState.PROTECTED, isDeviceOwner = true))
        render(state, language = "ru", dark = true, fontScale = 1.6f, compact = true)
        val toggle = compose.onNodeWithTag("bluetooth_blocking_switch").performScrollTo()
        toggle.assertIsDisplayed().assertIsOn()
        val bounds = toggle.getUnclippedBoundsInRoot()
        val screen = compose.onNodeWithTag("main_screen").getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= screen.left && bounds.right <= screen.right)
        compose.onNodeWithTag("open_navigation_drawer").assertIsDisplayed().performClick()
        compose.onNodeWithTag("check_updates").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bottom_nav_device_owner_setup").assertDoesNotExist()
    }

    private fun tileColor(): Color {
        val pixels = compose.onNodeWithTag("device_owner_bluetooth_card").captureToImage().toPixelMap()
        return pixels[pixels.width / 2, 4]
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        for (command in listOf("mkdir -p /data/local/tmp/calendar-previews",
            "screencap -p /data/local/tmp/calendar-previews/$name")) {
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes() }
        }
    }
}
