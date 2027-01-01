package com.pulse.bluetoothdisable.cover.calendar

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CalendarSetupSheetInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun continueStartsSetupOnlyOnceWhileWaitingForNavigation() {
        var launches = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                CalendarCoverConfirmationDialog({ launches++ }, { error("Unexpected dismissal") })
            }
        }
        val advance = compose.onNodeWithTag("calendar_confirm_continue")
        advance.assertIsDisplayed().performClick()
        advance.assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithTag("calendar_confirm_cancel").assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, launches) }
    }
}

class CalendarSetupActivityInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun invalidPasteCannotReuseThePreviousValidPhrase() {
        ActivityScenario.launch(CalendarCoverSetupActivity::class.java).use {
            val phrase = compose.onNodeWithTag("calendar_access_text")
            val save = compose.onNodeWithTag("calendar_setup_save")
            phrase.performScrollTo().performTextReplacement("passphrase")
            save.assertIsEnabled()
            phrase.performTextReplacement("x".repeat(CalendarAccessPolicy.MAX_LENGTH + 1))
            save.assertIsNotEnabled()
            phrase.performTextReplacement("  ab  ")
            save.assertIsNotEnabled()
            phrase.performTextReplacement("  abc  ")
            save.assertIsEnabled()
        }
    }

    private fun assertRenderedPhrase(field: SemanticsNodeInteraction, expected: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        field.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            assertTrue("The passphrase must have a text layout", getLayout(layouts))
        }
        assertEquals(expected, layouts.single().layoutInput.text.text)
    }

    @Test fun phraseIsMaskedByDefaultAndAfterBackgrounding() {
        ActivityScenario.launch(CalendarCoverSetupActivity::class.java).use { scenario ->
            val phrase = compose.onNodeWithTag("calendar_access_text")
            val masked = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
            val secret = "private phrase"
            val bullets = "\u2022".repeat(secret.length)
            val visibility = compose.onNodeWithTag("calendar_access_visibility")
            phrase.performScrollTo().performTextReplacement(secret)
            phrase.assert(masked)
            assertRenderedPhrase(phrase, bullets)
            compose.onNode(hasText(secret, substring = true) and !hasSetTextAction()).assertDoesNotExist()

            // The input remains a password field even while revealed, so the Password
            // semantics key cannot tell us whether the glyphs have actually been masked.
            // Test the actual toggle action, not emulator touch routing while the IME has focus.
            fun toggleVisibility() {
                visibility.performScrollTo().assertIsDisplayed().assertIsEnabled()
                    .performSemanticsAction(SemanticsActions.OnClick)
                compose.waitForIdle()
            }
            toggleVisibility()
            assertRenderedPhrase(phrase, secret)
            toggleVisibility()
            phrase.assert(masked)
            assertRenderedPhrase(phrase, bullets)
            toggleVisibility()
            assertRenderedPhrase(phrase, secret)

            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            phrase.assert(masked)
            assertRenderedPhrase(phrase, bullets)
            compose.onNode(hasText(secret, substring = true) and !hasSetTextAction()).assertDoesNotExist()
            compose.onNodeWithTag("calendar_setup_save").assertIsEnabled()
        }
    }
}
