package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.diagnostics.DeviceRequirementsSnapshot
import com.pulse.bluetoothdisable.policy.Restriction
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DeviceRequirementsInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun russianLight() = verify("ru", false)
    @Test fun russianDark() = verify("ru", true)
    @Test fun englishLight() = verify("en", false)
    @Test fun englishDark() = verify("en", true)

    @Test fun android17HasCompatibleIndicatorsAndFutureVersionStillWarns() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = mutableStateOf(
            DeviceRequirementsSnapshot(
                androidRelease = "17",
                sdk = 37,
                manufacturer = "Example",
                appMinimumApi = 26,
                hardware = mapOf(
                    Restriction.BLUETOOTH to true,
                    Restriction.CAMERAS to true,
                    Restriction.MICROPHONE to true,
                ),
            ),
        )
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                DeviceRequirementsScreen(onBack = {}, snapshot = snapshot.value)
            }
        }
        compose.onNodeWithTag("requirements_current_android").performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("17 (37)").assertExists()
        val tags = listOf("camera", "microphone", "bluetooth")
        tags.forEach { tag ->
            compose.onNodeWithTag("requirements_symbol_$tag").performScrollTo()
                .assertIsDisplayed()
                .assertContentDescriptionEquals(app.getString(R.string.requirements_status_compatible))
            compose.onNodeWithTag("requirements_reason_$tag").assertDoesNotExist()
        }
        compose.runOnIdle {
            snapshot.value = snapshot.value.copy(androidRelease = "18", sdk = 38)
        }
        tags.forEach { tag ->
            compose.onNodeWithTag("requirements_symbol_$tag").performScrollTo()
                .assertIsDisplayed()
                .assertContentDescriptionEquals(app.getString(R.string.requirements_status_warning))
            compose.onNodeWithTag("requirements_reason_$tag")
                .assertTextEquals(app.getString(R.string.requirements_android_not_verified))
        }
        compose.onNodeWithTag("requirements_current_android").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("18 (38)").assertExists()
    }

    private fun verify(language: String, dark: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        val snapshot = DeviceRequirementsSnapshot(
            androidRelease = "14",
            sdk = 34,
            manufacturer = "Example",
            appMinimumApi = 26,
            hardware = mapOf(
                Restriction.BLUETOOTH to true,
                Restriction.CAMERAS to true,
                Restriction.MICROPHONE to false,
            ),
        )
        var backs = 0
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    DeviceRequirementsScreen(onBack = { backs++ }, snapshot = snapshot)
                }
            }
        }
        compose.onNodeWithTag("device_requirements_screen").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guide_requirements)).assertIsDisplayed()
        compose.onNodeWithTag("requirements_minimum_app").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("requirements_minimum_camera").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("requirements_recommended_camera").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("8.0 (26)").assertCountEquals(6)
        compose.onNodeWithText("15 (35)").assertExists()
        compose.onNodeWithTag("requirements_current_android").performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("14 (34)").assertExists()
        compose.onNodeWithText("Example").assertExists()

        compose.onNodeWithTag("requirements_symbol_bluetooth").performScrollTo()
            .assertIsDisplayed()
            .assertContentDescriptionEquals(localized.getString(R.string.requirements_status_compatible))
        compose.onNodeWithTag("requirements_reason_bluetooth").assertDoesNotExist()
        listOf(
            "camera" to R.string.requirements_camera_compatibility,
            "microphone" to R.string.requirements_hardware_missing,
        ).forEach { (tag, reason) ->
            compose.onNodeWithTag("requirements_symbol_" + tag).performScrollTo()
                .assertIsDisplayed()
                .assertContentDescriptionEquals(localized.getString(R.string.requirements_status_warning))
            compose.onNodeWithTag("requirements_reason_" + tag).assertTextEquals(localized.getString(reason))
        }
        // Only the symbols are displayed; the accessible status label is not visible text.
        compose.onNodeWithText("Полная").assertDoesNotExist()
        compose.onNodeWithText("Full").assertDoesNotExist()
        compose.onNodeWithText(localized.getString(R.string.requirements_status_compatible)).assertDoesNotExist()
        listOf("wifi", "location", "domain").forEach { tag ->
            compose.onNodeWithTag("requirements_compatibility_" + tag).assertDoesNotExist()
        }
        compose.onNodeWithTag("requirements_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }
}
