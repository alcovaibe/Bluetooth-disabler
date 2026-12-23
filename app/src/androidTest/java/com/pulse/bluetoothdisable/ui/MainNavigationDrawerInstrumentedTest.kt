package com.pulse.bluetoothdisable.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Regression tests for the hamburger and modal bottom sheet. */
class MainNavigationDrawerInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun hamburgerOpensSixItemsAndClosesAfterSelection() {
        var updateChecks = 0
        compose.setContent {
            BluetoothDisableTheme {
                MainScreen(
                    uiState = ProtectionUiState(ProtectionState.READY, isDeviceOwner = true),
                    appVersion = "1.6",
                    launcherIconHidden = false,
                    selectedLauncherStyle = LauncherStyle.DEFAULT,
                    tileAdded = true,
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
                    onCheckUpdates = { updateChecks++ },
                )
            }
        }
        compose.onNodeWithTag("floating_bottom_navigation").assertDoesNotExist()
        compose.onNodeWithTag("main_navigation_drawer").assertDoesNotExist()
        compose.onNodeWithTag("device_owner_bluetooth_card").assertIsDisplayed()
        compose.onNodeWithTag("open_navigation_drawer").assertIsDisplayed().performClick()
        compose.onNodeWithTag("main_navigation_drawer").assertIsDisplayed()
        compose.onNodeWithTag("main_navigation_drag_handle", useUnmergedTree = true).assertDoesNotExist()
        for (item in listOf("bottom_nav_theme", "bottom_nav_language", "bottom_nav_about",
            "bottom_nav_cover_mode", "check_updates")) {
            compose.onNodeWithTag(item).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithTag("check_updates").performClick()
        compose.onNodeWithTag("main_navigation_drawer").assertDoesNotExist()
        assertEquals(1, updateChecks)
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_domain_blocking").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("bottom_nav_domain_blocking").performClick()
        compose.onNodeWithTag("domain_blocker_screen").assertIsDisplayed()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Back") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_cover_mode").performClick()
        compose.onNodeWithText("Change app icon").assertIsDisplayed()
        compose.onNodeWithText("CANCEL").performClick()
        compose.onNodeWithTag("main_navigation_drawer").assertDoesNotExist()
        compose.onNodeWithTag("open_navigation_drawer").assertIsDisplayed()
    }

    @Test fun themeLanguageAndAboutAreReachedThroughMenu() {
        val theme = mutableStateOf(ThemeManager.LIGHT)
        val language = mutableStateOf(LanguageManager.ENGLISH)
        compose.setContent {
            BluetoothDisableTheme {
                MainScreen(
                    uiState = ProtectionUiState(ProtectionState.READY, isDeviceOwner = true),
                    appVersion = "1.6",
                    launcherIconHidden = false,
                    selectedLauncherStyle = LauncherStyle.DEFAULT,
                    tileAdded = true,
                    canRequestTile = true,
                    selectedLanguage = language.value,
                    selectedTheme = theme.value,
                    showHideAction = false,
                    onHideToCover = {},
                    onLanguageSelected = { language.value = it },
                    onThemeSelected = { theme.value = it },
                    onEnableProtection = {},
                    onDisableProtection = {},
                    onRefresh = {},
                    onLauncherStyleSelected = {},
                    onRequestAddTile = {},
                )
            }
        }
        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_theme").performClick()
        compose.onNodeWithTag("theme_selection_sheet").assertIsDisplayed()
        compose.onNodeWithText("Темы | Themes").assertIsDisplayed()
        compose.onNodeWithTag("theme_selection_sheet_option_light").assertIsDisplayed()
        compose.onNodeWithTag("theme_selection_sheet_option_system").assertDoesNotExist()
        compose.onNodeWithTag("theme_selection_sheet_option_dark").performClick()
        assertEquals(ThemeManager.DARK, theme.value)

        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_language").performClick()
        compose.onNodeWithTag("language_selection_sheet").assertIsDisplayed()
        compose.onNodeWithText("Язык | Language").assertIsDisplayed()
        compose.onNodeWithTag("language_selection_sheet_option_ru").performClick()
        assertEquals(LanguageManager.RUSSIAN, language.value)

        compose.onNodeWithTag("open_navigation_drawer").performClick()
        compose.onNodeWithTag("bottom_nav_about").performClick()
        compose.onNodeWithTag("about_app_screen").assertIsDisplayed()
        compose.onNodeWithTag("about_version").assertIsDisplayed()
        compose.onNodeWithTag("about_back").performClick()
        compose.onNodeWithTag("open_navigation_drawer").assertIsDisplayed()
        compose.onNodeWithTag("main_navigation_drawer").assertDoesNotExist()
    }
}
