package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AdbGuideInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun russianDark() = verify("ru", true)
    @Test fun russianLight() = verify("ru", false)
    @Test fun englishDark() = verify("en", true)
    @Test fun englishLight() = verify("en", false)

    private fun verify(language: String, dark: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        val copies = mutableListOf<String>()
        val messages = mutableListOf<String>()
        var backs = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    AdbGuideScreen(
                        onBack = { backs++ },
                        showToast = { _, message -> messages.add(message) },
                        copyText = { _, command -> copies.add(command) },
                    )
                }
            }
        }
        val collapsed = localized.getString(R.string.adb_collapsed)
        val expanded = localized.getString(R.string.adb_expanded)
        for (i in 1..5) {
            compose.onNodeWithTag("adb_detail_" + i, useUnmergedTree = true).assertDoesNotExist()
            compose.onNodeWithTag("adb_step_" + i)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
        }
        for (i in 1..5) {
            val step = compose.onNodeWithTag("adb_step_" + i)
            step.performScrollTo().performClick()
            step.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
            compose.onNodeWithTag("adb_detail_" + i, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            step.performScrollTo().performClick()
            step.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
            compose.onNodeWithTag("adb_detail_" + i, useUnmergedTree = true).assertDoesNotExist()
        }
        val expected = "adb shell dpm set-device-owner " + app.packageName +
            "/com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver"
        compose.onNodeWithTag("adb_command").performScrollTo().assertTextEquals(expected)
        compose.onNodeWithTag("adb_copy").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(expected), copies)
            assertEquals(listOf(localized.getString(R.string.adb_copied)), messages)
        }
        compose.onNodeWithText(localized.getString(R.string.adb_warning)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("adb_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun commandUsesInstalledApplicationIdAndFullyQualifiedReceiver() {
        assertEquals("adb shell dpm set-device-owner com.pulse.bluetoothdisable.internal/com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver",
            deviceOwnerAdbCommand("com.pulse.bluetoothdisable.internal"))
    }
}
