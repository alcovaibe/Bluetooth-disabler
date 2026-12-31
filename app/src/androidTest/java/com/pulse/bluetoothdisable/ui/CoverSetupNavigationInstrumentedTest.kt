package com.pulse.bluetoothdisable.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.calculator.CalculatorCoverSetupDialog
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CoverSetupNavigationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun chooserReflectsCurrentModeAndOnlyForwardsExplicitSelection() {
        var selected: LauncherStyle? = null
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                LauncherIconSelectionDialog(LauncherStyle.NOTES, { selected = it }, {})
            }
        }
        compose.onNodeWithTag("cover_option_notes").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("cover_option_gallery").performScrollTo().assertIsNotSelected().performClick()
        compose.runOnIdle { assertEquals(LauncherStyle.GALLERY, selected) }
    }

    @Test fun calculatorRejectsTruncationAndMismatchAndRecoversFromSaveFailure() {
        val attempts = mutableListOf<String>()
        compose.setContent {
            BluetoothDisableTheme(darkTheme = false) {
                CalculatorCoverSetupDialog(onComplete = { attempts.add(it); attempts.size > 1 }, onDismiss = {})
            }
        }
        val first = compose.onNodeWithTag("calculator_access_code")
        val second = compose.onNodeWithTag("calculator_repeat_code")
        val save = compose.onNodeWithTag("calculator_setup_save")
        val masked = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
        first.performScrollTo().performTextReplacement("01234")
        first.assert(masked)
        for (invalid in listOf("012345", "0123", "0123a4", "12345")) {
            second.performScrollTo().performTextReplacement(invalid)
            save.performScrollTo().assertIsNotEnabled()
        }
        second.performScrollTo().performTextReplacement("01234")
        second.assert(masked)
        save.performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("calculator_setup_failed").performScrollTo().assertIsDisplayed()
        save.performScrollTo().assertIsEnabled().performClick()
        save.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(listOf("01234", "01234"), attempts) }
    }

    @Test fun cancellingRecoveryNeverCallsReset() {
        var cancelled = false
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                CoverModeRecoveryDialog(R.string.calculator_recovery_description,
                    onReset = { fail("Unexpected reset") }, onDismiss = { cancelled = true })
            }
        }
        compose.onNodeWithTag("cover_recovery_reset").assertIsDisplayed()
        compose.onNodeWithTag("cover_recovery_cancel").performClick()
        compose.runOnIdle { assertTrue(cancelled) }
    }
}
