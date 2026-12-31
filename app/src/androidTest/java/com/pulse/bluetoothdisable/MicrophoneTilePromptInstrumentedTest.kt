package com.pulse.bluetoothdisable

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.quicksettings.TileStateStore
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MicrophoneTilePromptInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val added = mutableStateOf(false)
    private var requests = 0

    private fun render(canRequestTile: Boolean = true) {
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                MicrophoneOptionsSheet(
                    modeLabel = app.getString(R.string.mic_mode_strict),
                    showCallAction = false, showTimedAction = false,
                    showAddTile = !added.value, canRequestTile = canRequestTile,
                    onDismiss = {}, onChooseMode = {}, onCall = {}, onTimed = {},
                    onAddTile = { requests++ },
                )
            }
        }
    }

    private fun addAction() = compose.onNodeWithText(app.getString(R.string.mic_add_tile))

    @Test fun onlyAnExplicitConfirmationStartsTheSystemRequest() {
        render()
        addAction().performScrollTo().performClick()
        compose.onNodeWithTag("microphone_tile_prompt").assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.cancel)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, requests) }
        addAction().performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.continue_action)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun externalAdditionClosesPromptAndRemovalRestoresOnlyTheAction() {
        render()
        addAction().performScrollTo().performClick()
        compose.onNodeWithTag("microphone_tile_prompt").assertIsDisplayed()
        compose.runOnIdle { added.value = true }
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        addAction().assertDoesNotExist()
        compose.runOnIdle { added.value = false }
        addAction().performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, requests) }
    }

    @Test fun manualSetupShowsInstructionsWithoutCallingSystemRequest() {
        render(canRequestTile = false)
        addAction().performScrollTo().performClick()
        compose.onNodeWithText(app.getString(R.string.mic_tile_manual_add), useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.continue_action)).assertDoesNotExist()
        compose.onNodeWithText(app.getString(android.R.string.ok)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(0, requests) }
    }

    @Test fun microphoneAndBluetoothHaveIndependentPersistentState() {
        val bluetooth = TileStateStore.isAdded(app)
        val microphone = TileStateStore.isMicrophoneAdded(app)
        try {
            TileStateStore.setAdded(app, false)
            TileStateStore.setMicrophoneAdded(app, true)
            assertTrue(TileStateStore.isMicrophoneAdded(app))
            assertFalse(TileStateStore.isAdded(app))
            TileStateStore.setAdded(app, true)
            TileStateStore.setMicrophoneAdded(app, false)
            assertFalse(TileStateStore.isMicrophoneAdded(app))
            assertTrue(TileStateStore.isAdded(app))
        } finally {
            TileStateStore.setAdded(app, bluetooth)
            TileStateStore.setMicrophoneAdded(app, microphone)
        }
    }
}
