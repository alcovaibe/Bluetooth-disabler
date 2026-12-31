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
        strict.performScrollTo().performClick()
        warning.assertIsDisplayed()
        timed.performScrollTo().performClick()
        warning.assertDoesNotExist()
        confirm.assertIsNotEnabled()
        strict.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(0, changes.size)
            exception.value = false
        }
        warning.assertDoesNotExist()
        confirm.assertIsEnabled().performClick()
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
        compose.onNodeWithTag("mic_mode_STRICT").assertIsSelected()
        compose.onNodeWithTag("mic_mode_confirm").assertIsNotEnabled()
        manual.performScrollTo().performClick()
        compose.onNodeWithTag("mic_mode_cancel").performClick()
        compose.runOnIdle { assertEquals(1, dismissals) }
    }
}
