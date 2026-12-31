package com.pulse.bluetoothdisable.ui

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.calculator.CalculatorCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.calendar.CalendarCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.gallery.GalleryCoverConfirmationDialog
import com.pulse.bluetoothdisable.cover.notes.NotesCoverConfirmationDialog
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CoverSetupConfirmationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun calculatorExplainsTheEqualsAction() =
        verify("calculator", R.string.setup_calculator_equals, dark = true)

    @Test fun notesExplainsTheSelectedPassage() =
        verify("notes", R.string.setup_notes_tap, dark = false)

    @Test fun galleryExplainsRecoveryInsteadOfPhotoSelection() =
        verify("gallery", R.string.setup_gallery_reset, dark = true)

    @Test fun calendarExplainsTheSavedNote() =
        verify("calendar", R.string.calendar_step_tap, dark = false)

    private fun verify(prefix: String, lastStep: Int, dark: Boolean) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var starts = 0
        var dismissals = 0
        val onContinue: () -> Unit = { starts++ }
        val onDismiss: () -> Unit = { dismissals++ }
        compose.setContent {
            val density = Density(LocalDensity.current.density, fontScale = 1.4f)
            CompositionLocalProvider(LocalDensity provides density) {
                BluetoothDisableTheme(darkTheme = dark) {
                    when (prefix) {
                        "calculator" -> CalculatorCoverConfirmationDialog(onContinue, onDismiss)
                        "notes" -> NotesCoverConfirmationDialog(onContinue, onDismiss)
                        "gallery" -> GalleryCoverConfirmationDialog(onContinue, onDismiss)
                        "calendar" -> CalendarCoverConfirmationDialog(onContinue, onDismiss)
                        else -> error("Unknown setup: $prefix")
                    }
                }
            }
        }
        compose.onNodeWithTag("cover_mode_bottom_sheet").assertIsDisplayed()
        compose.onNodeWithTag("${prefix}_confirm_steps").assertExists()
        compose.onNodeWithText(context.getString(lastStep)).performScrollTo().assertIsDisplayed()
        val cancel = compose.onNodeWithTag("${prefix}_confirm_cancel")
        val proceed = compose.onNodeWithTag("${prefix}_confirm_continue")
        // Keep the host mounted to simulate a slow navigation callback.
        cancel.assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(1, dismissals)
            assertEquals(0, starts)
        }
        proceed.assertIsDisplayed().performClick()
        proceed.assertIsNotEnabled().performTouchInput { click() }
        cancel.assertIsNotEnabled()
        compose.runOnIdle { assertEquals(1, starts) }
    }
}
