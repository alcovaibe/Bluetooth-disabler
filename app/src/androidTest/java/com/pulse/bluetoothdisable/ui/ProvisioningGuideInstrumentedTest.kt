package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ProvisioningGuideInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun russianDarkMenuAndToastActions() = verify("ru", true)
    @Test fun russianLightMenuAndToastActions() = verify("ru", false)
    @Test fun englishDarkMenuAndToastActions() = verify("en", true)
    @Test fun englishLightMenuAndToastActions() = verify("en", false)

    private fun verify(language: String, dark: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        val messages = mutableListOf<String>()
        var backs = 0
        var faqEnabled = false
        val faq = (1..5).map { number ->
            TroubleshootingQuestion(
                "placeholder_$number",
                localized.getString(R.string.troubleshooting_placeholder_question, number),
                localized.getString(R.string.troubleshooting_placeholder_answer),
            )
        }
        val registryOwner = compose.activity
        compose.setContent {
            CompositionLocalProvider(
                // Preserve the host registry while using localized application resources.
                LocalActivityResultRegistryOwner provides registryOwner,
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    ProvisioningGuideScreen(
                        onBack = { backs++ },
                        showToast = { _, message -> messages.add(message) },
                        fetchTroubleshooting = { if (faqEnabled) faq else null },
                    )
                }
            }
        }
        compose.onNodeWithText(localized.getString(R.string.guide_title)).assertIsDisplayed()
        compose.onNodeWithTag("guide_setup_card").assertExists()
        compose.onNodeWithTag("guide_information_card").assertExists()
        val removedTexts = if (language == "ru") {
            listOf("Для системной блокировки функций", "С помощью компьютера", "При первоначальной настройке")
        } else {
            listOf("To block system functions", "Using a computer", "During initial setup")
        }
        removedTexts.forEach { text ->
            compose.onNodeWithText(text, substring = true, useUnmergedTree = true).assertDoesNotExist()
        }
        compose.onNodeWithTag("guide_adb").performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_adb)).performClick()
        compose.onNodeWithTag("adb_guide_screen").assertIsDisplayed()
        compose.onNodeWithText(
            if (language == "ru") "Назначение с помощью компьютера и ADB."
            else "Set up using a computer and ADB.",
            useUnmergedTree = true,
        ).assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<String>(), messages) }
        compose.onNodeWithTag("adb_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_qr").performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_qr)).performClick()
        compose.onNodeWithTag("qr_guide_screen").assertIsDisplayed()
        compose.onNodeWithText(
            if (language == "ru") "Настройка через системный сканер Android."
            else "Set up using the Android system scanner.",
            useUnmergedTree = true,
        ).assertDoesNotExist()
        compose.runOnIdle { assertEquals(emptyList<String>(), messages) }
        compose.onNodeWithTag("qr_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_requirements").performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_requirements)).performClick()
        compose.onNodeWithTag("device_requirements_screen").assertIsDisplayed()
        compose.onNodeWithTag("requirements_minimum_card").assertExists()
        compose.onNodeWithTag("requirements_recommended_card").assertExists()
        compose.onNodeWithTag("requirements_compatibility_card").assertExists()
        compose.runOnIdle { assertEquals(emptyList<String>(), messages) }
        compose.onNodeWithTag("requirements_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_troubleshooting").performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_troubleshooting)).performClick()
        compose.waitUntil(5_000) { messages.isNotEmpty() }
        compose.runOnIdle {
            assertEquals(listOf(localized.getString(R.string.troubleshooting_coming_soon)), messages)
            messages.clear()
            faqEnabled = true
        }
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_troubleshooting").performScrollTo().performClick()
        compose.onNodeWithTag("troubleshooting_screen").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guide_troubleshooting)).assertIsDisplayed()
        compose.onNodeWithTag("troubleshooting_questions").assertIsDisplayed()
        val second = compose.onNodeWithTag("troubleshooting_question_placeholder_2")
        second.performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.troubleshooting_placeholder_question, 2))
        compose.onNodeWithTag("troubleshooting_answer_placeholder_2").assertDoesNotExist()
        second.performClick()
        compose.onNodeWithTag("troubleshooting_answer_placeholder_2").performScrollTo()
            .assertIsDisplayed().assertTextEquals(localized.getString(R.string.troubleshooting_placeholder_answer))
        second.performClick()
        compose.onNodeWithTag("troubleshooting_answer_placeholder_2").assertDoesNotExist()
        compose.onNodeWithTag("troubleshooting_question_placeholder_5").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("troubleshooting_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(emptyList<String>(), messages)
            assertEquals(0, backs)
        }
        compose.onNodeWithTag("guide_verify").performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_verify)).performClick()
        compose.onNodeWithTag("device_owner_verification_screen").assertIsDisplayed()
        compose.onNodeWithTag("owner_verification_refresh").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(emptyList<String>(), messages)
            assertEquals(0, backs)
        }
        compose.onNodeWithTag("owner_verification_back").performClick()
        compose.onNodeWithTag("provisioning_guide_screen").assertIsDisplayed()
        compose.onNodeWithTag("guide_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }
}
