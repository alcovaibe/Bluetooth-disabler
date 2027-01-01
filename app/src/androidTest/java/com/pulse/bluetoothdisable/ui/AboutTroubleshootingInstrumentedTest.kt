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
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AboutTroubleshootingInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun russianDark() = verify("ru", true)
    @Test fun russianLight() = verify("ru", false)
    @Test fun englishDark() = verify("en", true)
    @Test fun englishLight() = verify("en", false)

    private fun render(
        language: String,
        dark: Boolean,
        messages: MutableList<String>,
        onBack: () -> Unit = {},
        fetch: suspend (String) -> List<TroubleshootingQuestion>?,
    ): Context {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    AboutAppScreen(
                        appVersion = "1.7.1",
                        selectedLanguage = language,
                        onBack = onBack,
                        showToast = { _, message -> messages.add(message) },
                        fetchTroubleshooting = fetch,
                    )
                }
            }
        }
        return localized
    }

    private fun verify(language: String, dark: Boolean) {
        val messages = mutableListOf<String>()
        val calls = mutableListOf<String>()
        val questions = (1..5).map { number ->
            TroubleshootingQuestion("fixture_$number", "Question $number", "Answer $number")
        }
        var result: List<TroubleshootingQuestion>? = null
        var fail = false
        var backs = 0
        val localized = render(language, dark, messages, onBack = { backs++ }) { requestLanguage ->
            calls.add(requestLanguage)
            if (fail) error("Test network failure")
            result
        }
        val entry = compose.onNodeWithTag("about_open_troubleshooting")
        entry.performScrollTo().assertIsDisplayed()
            .assertTextContains(localized.getString(R.string.guide_troubleshooting)).performClick()
        compose.runOnIdle {
            assertEquals(listOf(localized.getString(R.string.troubleshooting_coming_soon)), messages)
            assertEquals(listOf(language), calls)
            messages.clear()
            fail = true
        }
        compose.onNodeWithTag("about_app_screen").assertIsDisplayed()
        entry.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(listOf(localized.getString(R.string.troubleshooting_coming_soon)), messages)
            messages.clear()
            fail = false
            result = questions
        }
        entry.performScrollTo().performClick()
        compose.onNodeWithTag("troubleshooting_screen").assertIsDisplayed()
        compose.onNodeWithText(localized.getString(R.string.guide_troubleshooting)).assertIsDisplayed()
        compose.onNodeWithTag("troubleshooting_questions").assertIsDisplayed()
        val second = compose.onNodeWithTag("troubleshooting_question_fixture_2")
        second.performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithTag("troubleshooting_answer_fixture_2").performScrollTo()
            .assertIsDisplayed().assertTextEquals("Answer 2")
        compose.onNodeWithTag("troubleshooting_back").performClick()
        compose.onNodeWithTag("about_app_screen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(emptyList<String>(), messages)
            assertEquals(listOf(language, language, language), calls)
            assertEquals(0, backs)
        }
        // Reopening never uses the previously authorized list.
        entry.performScrollTo().performClick()
        compose.onNodeWithTag("troubleshooting_screen").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("about_app_screen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(4, calls.size) }
        compose.onNodeWithTag("about_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun navigatingAwayCancelsPendingRequestAndReopeningFetchesAgain() {
        val messages = mutableListOf<String>()
        val pending = CompletableDeferred<List<TroubleshootingQuestion>?>()
        val calls = AtomicInteger()
        val questions = listOf(TroubleshootingQuestion("fixture", "Question", "Answer"))
        render("en", false, messages) {
            if (calls.incrementAndGet() == 1) pending.await() else questions
        }
        val entry = compose.onNodeWithTag("about_open_troubleshooting")
        entry.performScrollTo().performClick()
        compose.waitUntil(5_000) { calls.get() == 1 }
        entry.assertIsNotEnabled()
        compose.onNodeWithTag("about_open_licenses").performScrollTo().performClick()
        compose.onNodeWithTag("about_license_app").assertIsDisplayed()
        pending.complete(questions)
        compose.waitForIdle()
        compose.onNodeWithTag("troubleshooting_screen").assertDoesNotExist()
        compose.onNodeWithTag("about_back").performClick()
        entry.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("troubleshooting_screen").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(2, calls.get())
            assertEquals(emptyList<String>(), messages)
        }
    }
}
