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
import com.pulse.bluetoothdisable.domain.DeviceOwnerStatus
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        val visible = mutableStateOf(true)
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
                    if (visible.value) {
                        DeviceOwnerVerificationScreen(
                            onBack = { backs++; visible.value = false },
                            deviceOwnerStatus = status,
                        )
                    }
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
            val action = if (assigned) "owner_verification_remove" else "owner_verification_refresh"
            val absent = if (assigned) "owner_verification_refresh" else "owner_verification_remove"
            val label = if (assigned) R.string.owner_verification_remove else R.string.owner_verification_refresh
            compose.onNodeWithTag(absent).assertDoesNotExist()
            val row = compose.onNodeWithTag(action).performScrollTo().assertIsDisplayed()
                .assertTextContains(localized.getString(label)).assertHasClickAction()
            val card = compose.onNodeWithTag("owner_verification_card").getUnclippedBoundsInRoot()
            assertTrue(row.getUnclippedBoundsInRoot().top >= card.bottom)
        }

        compose.onNodeWithTag("device_owner_verification_screen").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guide_verify)).assertIsDisplayed()
        assertStatus(initial)
        compose.runOnIdle { assertEquals(1, checks) }
        if (!initial) {
            // An unchanged unassigned state can be checked again.
            compose.onNodeWithTag("owner_verification_refresh").performClick()
            assertStatus(false)
            compose.runOnIdle { assertEquals(2, checks); current = true }
            compose.onNodeWithTag("owner_verification_refresh").performClick()
            assertStatus(true)
            compose.runOnIdle { assertEquals(3, checks) }
        }

        val readsBeforeWizard = if (initial) 1 else 3
        compose.onNodeWithTag("owner_verification_remove").performClick()
        compose.onNodeWithTag("removal_wizard").assertIsDisplayed()
        compose.onNodeWithTag("device_owner_verification_screen").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(readsBeforeWizard + 1, checks)
            assertTrue(current)
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        assertStatus(true)
        compose.runOnIdle { assertEquals(readsBeforeWizard + 2, checks); current = false }
        // A stale row cannot open the wizard after external removal.
        compose.onNodeWithTag("owner_verification_remove").performScrollTo().performClick()
        compose.onNodeWithTag("removal_wizard").assertDoesNotExist()
        assertStatus(false)
        compose.onNodeWithTag("owner_verification_back").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            current = false
            visible.value = true
        }
        assertStatus(false)
        compose.runOnIdle { assertEquals(readsBeforeWizard + 4, checks) }
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(2, backs) }
    }
}
