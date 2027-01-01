package com.pulse.bluetoothdisable.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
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
        val selections = mutableListOf<LauncherStyle>()
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize()) {
                    LauncherIconSelectionDialog(LauncherStyle.NOTES, { selections.add(it) }, {})
                }
            }
        }
        compose.onNodeWithTag("cover_mode_picker").assertIsDisplayed()
        val title = compose.onNodeWithTag("cover_mode_picker_title").assertIsDisplayed()
        val first = compose.onNodeWithTag("cover_option_default").assertIsDisplayed()
        // The restored title is aligned with the left edge of the option cards.
        assertEquals(first.getUnclippedBoundsInRoot().left.value,
            title.getUnclippedBoundsInRoot().left.value, 1f)
        for (style in LauncherStyle.entries) {
            val card = compose.onNodeWithTag("cover_option_${style.preferenceValue}").performScrollTo()
            card.assertIsDisplayed()
            if (style == LauncherStyle.NOTES) card.assertIsSelected() else card.assertIsNotSelected()
        }
        compose.runOnIdle { assertTrue(selections.isEmpty()) }
        compose.onNodeWithTag("cover_option_gallery").performScrollTo().assertIsNotSelected()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(listOf(LauncherStyle.GALLERY), selections) }
    }

    @Test fun chooserCancelLeavesCurrentModeUnchangedInLightTheme() {
        val visible = mutableStateOf(true)
        var dismissals = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    if (visible.value) {
                        LauncherIconSelectionDialog(
                            LauncherStyle.CALENDAR,
                            onStyleSelected = { fail("Unexpected selection: $it") },
                            onDismiss = { dismissals++; visible.value = false },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("cover_option_calendar").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("cover_mode_picker_cancel").performScrollTo().assertIsDisplayed()
            .assertIsEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals(1, dismissals) }
        compose.onNodeWithTag("cover_mode_picker").assertDoesNotExist()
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
