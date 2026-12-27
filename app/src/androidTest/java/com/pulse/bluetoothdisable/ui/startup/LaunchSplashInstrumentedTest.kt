package com.pulse.bluetoothdisable.ui.startup

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.platform.testTag
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Rule
import org.junit.Test

class LaunchSplashInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun everyLogoIsRenderedWithoutOtherBranding() {
        var mode by mutableStateOf(CoverMode.DEFAULT)
        compose.setContent {
            BluetoothDisableTheme { LaunchSplashLogo(mode, 1f) }
        }
        for (next in CoverMode.entries) {
            compose.runOnIdle { mode = next }
            for (candidate in CoverMode.entries) {
                val node = compose.onNodeWithTag("launch_logo_${candidate.name.lowercase()}")
                if (candidate == next) node.assertIsDisplayed() else node.assertDoesNotExist()
            }
        }
    }

    @Test fun animationCompletesAndOnlyThenPresentsDestination() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            BluetoothDisableTheme {
                var showing by remember { mutableStateOf(true) }
                if (showing) LaunchSplash(CoverMode.GALLERY) { showing = false }
                else Text("Destination", Modifier.testTag("destination"))
            }
        }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("launch_logo_gallery").assertExists()
        compose.onNodeWithTag("destination").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("launch_splash").assertDoesNotExist()
        compose.onNodeWithTag("destination").assertIsDisplayed()
    }
}
