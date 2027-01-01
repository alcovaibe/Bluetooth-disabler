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
import com.pulse.bluetoothdisable.quicksettings.MicrophoneTileAction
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
    private val tileAction = mutableStateOf(MicrophoneTileAction.ADD)
    private var requests = 0

    private fun render(canRequestTile: Boolean = true) {
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                MicrophoneOptionsSheet(
                    modeLabel = app.getString(R.string.mic_mode_strict),
                    showCallAction = false, showTimedAction = false,
                    tileAction = tileAction.value, canRequestTile = canRequestTile,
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
        compose.runOnIdle { tileAction.value = MicrophoneTileAction.HIDDEN }
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        addAction().assertDoesNotExist()
        compose.runOnIdle { tileAction.value = MicrophoneTileAction.ADD }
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

    @Test fun upgradeOffersOnlyAnExplicitSystemRequestUntilTheTileIsConfirmed() {
        tileAction.value = MicrophoneTileAction.CHECK_AFTER_UPDATE
        render()
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        addAction().assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, requests) }
        val action = compose.onNodeWithText(app.getString(R.string.mic_tile_add_if_missing))
        action.performScrollTo().performClick()
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, requests)
            tileAction.value = MicrophoneTileAction.HIDDEN
        }
        action.assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.mic_tile_check_after_update)).assertDoesNotExist()
    }

    @Test fun upgradeBeforeAndroid13ShowsManualHelpWithoutARepeatDialog() {
        tileAction.value = MicrophoneTileAction.CHECK_AFTER_UPDATE
        render(canRequestTile = false)
        compose.onNodeWithText(app.getString(R.string.mic_tile_manual_add)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.mic_tile_add_if_missing)).assertDoesNotExist()
        compose.onNodeWithTag("microphone_tile_prompt").assertDoesNotExist()
        addAction().assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, requests) }
    }

    private fun withTileStateRestored(test: () -> Unit) {
        val prefs = TileStateStore.preferences(app)
        val previous = prefs.all
        try {
            test()
        } finally {
            val editor = prefs.edit()
            for (key in listOf(TileStateStore.KEY_TILE_ADDED, TileStateStore.KEY_MICROPHONE_ADDED)) {
                if (key in previous) editor.putBoolean(key, previous[key] as Boolean) else editor.remove(key)
            }
            editor.apply()
        }
    }

    @Test fun firstSystemEventResolvesUnknownStateEvenIfItIsRemoval() = withTileStateRestored {
        val prefs = TileStateStore.preferences(app)
        prefs.edit().remove(TileStateStore.KEY_MICROPHONE_ADDED).apply()
        assertEquals(MicrophoneTileAction.ADD, TileStateStore.microphoneAction(app, updated = false))
        assertEquals(MicrophoneTileAction.CHECK_AFTER_UPDATE, TileStateStore.microphoneAction(app, updated = true))
        TileStateStore.setMicrophoneAdded(app, false)
        assertEquals(MicrophoneTileAction.ADD, TileStateStore.microphoneAction(app, updated = true))
        prefs.edit().remove(TileStateStore.KEY_MICROPHONE_ADDED).apply()
        TileStateStore.setMicrophoneAdded(app, true)
        assertEquals(MicrophoneTileAction.HIDDEN, TileStateStore.microphoneAction(app, updated = true))
    }

    @Test fun microphoneAndBluetoothHaveIndependentPersistentState() = withTileStateRestored {
        TileStateStore.setAdded(app, false)
        TileStateStore.setMicrophoneAdded(app, true)
        assertTrue(TileStateStore.isMicrophoneAdded(app))
        assertFalse(TileStateStore.isAdded(app))
        TileStateStore.setAdded(app, true)
        TileStateStore.setMicrophoneAdded(app, false)
        assertFalse(TileStateStore.isMicrophoneAdded(app))
        assertTrue(TileStateStore.isAdded(app))
    }
}
