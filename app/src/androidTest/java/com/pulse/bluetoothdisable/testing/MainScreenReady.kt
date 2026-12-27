package com.pulse.bluetoothdisable.testing

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag

/**
 * ActivityScenario reaches RESUMED before the launcher splash's fade/hold
 * completes. Wait for the real screen, not just Activity or ViewModel readiness.
 * In particular, negative assertions must not pass against the splash alone.
 */
internal fun ComposeTestRule.awaitMainScreen() {
    waitUntil(10_000) {
        onAllNodesWithTag("main_screen").fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithTag("main_screen").assertIsDisplayed()
    onNodeWithTag("launch_splash").assertDoesNotExist()
}
