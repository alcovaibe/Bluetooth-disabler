package com.pulse.bluetoothdisable.ui

import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.removal.*
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class OwnerRemovalWizardInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun awaitTag(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun click(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test fun englishLightPreview() = preview("en", false)
    @Test fun russianDarkLargeText() = preview("ru", true)

    private fun preview(language: String, dark: Boolean) {
        val configuration = Configuration(compose.activity.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val resources = compose.activity.createConfigurationContext(configuration).resources
        val visible = mutableStateOf(true)
        var verified = false
        var auths = 0
        var blocked = true
        val initial = OwnerSnapshot(true, OwnerPolicy.entries.associateWith {
            if (it == OwnerPolicy.MICROPHONE) PolicyState.TEMPORARY else PolicyState.INACTIVE
        }, setOf("android.permission.BLUETOOTH_CONNECT"))
        compose.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides configuration,
                LocalResources provides resources,
                LocalDensity provides Density(LocalDensity.current.density, if (dark) 1.5f else 1f),
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    if (visible.value) {
                        RemovalWizardSession(
                            create = {
                                val snapshot = initial.copy(unknownPolicies = blocked)
                                OwnerRemovalCoordinator(OwnerDiagnostics { snapshot }, RemovalJournal {}, { 100L })
                            },
                            auth = RemovalAuthentication { _, result ->
                                auths++
                                result(verified)
                                true
                            },
                            cancelPrompt = {},
                            onClose = { visible.value = false },
                        )
                    }
                }
            }
        }
        awaitTag("removal_retry")
        compose.onNodeWithTag("removal_authenticate").assertDoesNotExist()
        compose.onNodeWithText("android.permission.BLUETOOTH_CONNECT").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { blocked = false }
        click("removal_retry")
        awaitTag("removal_authenticate")
        compose.onNodeWithText(resources.getString(R.string.removal_entry,
            resources.getString(R.string.removal_microphone), resources.getString(R.string.removal_temporary)))
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("removal_confirm").assertDoesNotExist()
        click("removal_authenticate")
        compose.onNodeWithTag("removal_security_settings").assertExists()
        compose.onNodeWithTag("removal_confirm").assertDoesNotExist()
        compose.runOnIdle { verified = true }
        click("removal_retry")
        awaitTag("removal_authenticate")
        click("removal_authenticate")
        compose.onNodeWithTag("removal_status").assertTextEquals(resources.getString(R.string.removal_confirmation))
        click("removal_confirm")
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(resources.getString(R.string.removal_complete)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("removal_confirm").assertDoesNotExist()
        click("removal_exit")
        compose.onNodeWithTag("removal_wizard").assertDoesNotExist()
        compose.runOnIdle { assertEquals(2, auths) }
    }
}
