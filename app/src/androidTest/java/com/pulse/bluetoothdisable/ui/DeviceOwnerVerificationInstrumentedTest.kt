package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.domain.DeviceOwnerStatus
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DeviceOwnerVerificationInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun russianLight() = verify("ru", false, false)
    @Test fun russianDark() = verify("ru", true, true)
    @Test fun englishLight() = verify("en", false, true)
    @Test fun englishDark() = verify("en", true, false)

    private fun verify(language: String, dark: Boolean, initial: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        var current = initial
        var checks = 0
        var backs = 0
        val status = object : DeviceOwnerStatus {
            override fun isDeviceOwner(): Boolean {
                checks++
                return current
            }
        }

        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    DeviceOwnerVerificationScreen(onBack = { backs++ }, deviceOwnerStatus = status)
                }
            }
        }

        fun assertStatus(assigned: Boolean) {
            val title = if (assigned) R.string.owner_verification_assigned
                else R.string.owner_verification_not_assigned
            val message = if (assigned) R.string.owner_verification_assigned_message
                else R.string.owner_verification_not_assigned_message
            compose.onNodeWithTag("owner_verification_status").performScrollTo()
                .assertIsDisplayed().assertTextEquals(localized.getString(title))
            compose.onNodeWithTag("owner_verification_message").performScrollTo()
                .assertIsDisplayed().assertTextEquals(localized.getString(message))
            if (!assigned) {
                compose.onNodeWithText("(Device Owner)", substring = true, useUnmergedTree = true)
                    .assertDoesNotExist()
            }
            compose.onNodeWithTag("owner_verification_refresh").assertIsDisplayed()
                .assertTextContains(localized.getString(R.string.owner_verification_refresh))
        }

        compose.onNodeWithTag("device_owner_verification_screen").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guide_verify)).assertIsDisplayed()
        assertStatus(initial)
        compose.runOnIdle { assertEquals(1, checks); current = !initial }
        compose.onNodeWithTag("owner_verification_refresh").performClick()
        assertStatus(!initial)
        compose.runOnIdle { assertEquals(2, checks); current = initial }
        compose.onNodeWithTag("owner_verification_refresh").performClick()
        assertStatus(initial)
        compose.runOnIdle { assertEquals(3, checks) }
        compose.onNodeWithTag("owner_verification_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }
}
