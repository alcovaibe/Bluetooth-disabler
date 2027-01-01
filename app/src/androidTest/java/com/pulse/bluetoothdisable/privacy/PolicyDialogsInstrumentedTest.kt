package com.pulse.bluetoothdisable.privacy

import android.content.Context
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import com.pulse.bluetoothdisable.ui.theme.DarkColorScheme
import com.pulse.bluetoothdisable.ui.theme.LightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PolicyDialogsInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private fun text(id: Int) = app.getString(id)

    @Test fun darkDialogStandsOutAndPreservesBodyContrastAndLightTheme() {
        val background = DarkColorScheme.policyDialogBackground
        assertEquals(DarkColorScheme.surfaceContainerHigh, background)
        assertTrue(background.luminance() > DarkColorScheme.surface.luminance())
        val contrast = (DarkColorScheme.onSurfaceVariant.luminance() + 0.05f) / (background.luminance() + 0.05f)
        assertTrue(contrast >= 4.5f)
        assertEquals(LightColorScheme.surface, LightColorScheme.policyDialogBackground)
    }

    @Test fun firstLaunchOpensViewerWithoutImplicitAcceptance() {
        var reads = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = false) { PolicyDialog(true, { reads++ }, {}) }
        }
        compose.onNodeWithText(text(R.string.pc_first_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.pc_read)).performClick()
        compose.runOnIdle { assertEquals(1, reads) }
    }

    @Test fun updateAcceptOpensViewerAndDeclineRequiresConfirmation() {
        var reads = 0
        var declines = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) { PolicyDialog(false, { reads++ }, { declines++ }) }
        }
        compose.onNodeWithText(text(R.string.pc_update_message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.pc_accept)).performClick()
        compose.runOnIdle { assertEquals(1, reads) }
        compose.onNodeWithText(text(R.string.pc_decline)).performClick()
        compose.onNodeWithText(text(R.string.pc_decline_title)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, declines) }
        compose.onNodeWithText(text(R.string.pc_decline)).performClick()
        compose.runOnIdle { assertEquals(1, declines) }
    }
}
