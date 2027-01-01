package com.pulse.bluetoothdisable

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MicrophoneModeSheetInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private fun awaitSelection(mode: MicrophoneMode, expectsWarning: Boolean) {
        val selected = hasTestTag("mic_mode_${mode.name}") and isSelected()
        val warning = hasTestTag("mic_mode_warning")
        val confirm = hasTestTag("mic_mode_confirm")
        // The modal window can briefly lose its registered Compose root as its
        // height changes. Wait for the new selection and warning to coexist.
        compose.waitUntil(30_000) {
            val nodes = compose.onAllNodes(selected or confirm or warning)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
            nodes.count { selected.matches(it) } == 1 &&
                nodes.count { confirm.matches(it) } == 1 &&
                nodes.count { warning.matches(it) } == (if (expectsWarning) 1 else 0)
        }
        compose.onNodeWithTag("mic_mode_${mode.name}").assertIsSelected()
        if (expectsWarning) compose.onNodeWithTag("mic_mode_warning").assertIsDisplayed()
        else compose.onNodeWithTag("mic_mode_warning").assertDoesNotExist()
    }

    @Test fun changingModeRequiresConfirmationAndWarnsBeforeEndingTemporaryAccess() {
        val changes = mutableListOf<MicrophoneMode>()
        val exception = mutableStateOf(true)
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                MicrophoneModeSheet(MicrophoneMode.TIMED, exception.value, {}, { changes.add(it) })
            }
        }
        val confirm = compose.onNodeWithTag("mic_mode_confirm")
        val warning = compose.onNodeWithTag("mic_mode_warning")
        val timed = compose.onNodeWithTag("mic_mode_TIMED")
        val strict = compose.onNodeWithTag("mic_mode_STRICT")
        timed.assertIsSelected()
        confirm.assertIsNotEnabled()
        warning.assertDoesNotExist()
        strict.performScrollTo().assertIsDisplayed().performClick()
        awaitSelection(MicrophoneMode.STRICT, expectsWarning = true)
        confirm.assertIsEnabled()
        timed.performScrollTo().assertIsDisplayed().performClick()
        awaitSelection(MicrophoneMode.TIMED, expectsWarning = false)
        confirm.assertIsNotEnabled()
        strict.performScrollTo().assertIsDisplayed().performClick()
        awaitSelection(MicrophoneMode.STRICT, expectsWarning = true)
        compose.runOnIdle {
            assertEquals(0, changes.size)
            exception.value = false
        }
        awaitSelection(MicrophoneMode.STRICT, expectsWarning = false)
        confirm.assertIsDisplayed().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(listOf(MicrophoneMode.STRICT), changes) }
    }

    @Test fun externalModeChangeResetsSelectionAndCancelDoesNotApply() {
        val current = mutableStateOf(MicrophoneMode.CALLS)
        var dismissals = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = false) {
                MicrophoneModeSheet(current.value, false, { dismissals++ }, { error("Unexpected change") })
            }
        }
        val manual = compose.onNodeWithTag("mic_mode_MANUAL")
        manual.performScrollTo().performClick()
        compose.onNodeWithTag("mic_mode_confirm").assertIsEnabled()
        compose.runOnIdle { current.value = MicrophoneMode.STRICT }
        awaitSelection(MicrophoneMode.STRICT, expectsWarning = false)
        compose.onNodeWithTag("mic_mode_confirm").assertIsNotEnabled()
        manual.performScrollTo().performClick()
        compose.onNodeWithTag("mic_mode_cancel").performClick()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }
}
