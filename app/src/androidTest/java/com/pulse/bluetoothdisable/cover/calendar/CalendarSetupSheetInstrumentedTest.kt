package com.pulse.bluetoothdisable.cover.calendar

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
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

    @Test fun phraseIsMaskedByDefaultAndAfterBackgrounding() {
        ActivityScenario.launch(CalendarCoverSetupActivity::class.java).use { scenario ->
            val phrase = compose.onNodeWithTag("calendar_access_text")
            val masked = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
            phrase.performScrollTo().performTextReplacement("private phrase")
            phrase.assert(masked)
            compose.onNode(hasText("private phrase", substring = true) and !hasSetTextAction()).assertDoesNotExist()
            compose.onNodeWithTag("calendar_access_visibility").performClick()
            phrase.assert(!masked)
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            phrase.assert(masked)
            compose.onNodeWithTag("calendar_setup_save").assertIsEnabled()
        }
    }
}
