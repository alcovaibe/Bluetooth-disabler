package com.pulse.bluetoothdisable.ui.startup

import android.graphics.BitmapFactory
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
import androidx.test.platform.app.InstrumentationRegistry
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun everyLogoHasTheSameNormalizedSquircleSilhouette() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        for (mode in CoverMode.entries) {
            val bitmap = checkNotNull(
                BitmapFactory.decodeResource(
                    resources,
                    launchLogo(mode),
                    BitmapFactory.Options().apply { inScaled = false },
                ),
            ) { "Failed to decode ${mode.name} splash" }
            try {
                val n = bitmap.width
                assertEquals(mode.name, n, bitmap.height)
                val radius = n * 0.92 / 2
                val pixels = IntArray(n * n)
                bitmap.getPixels(pixels, 0, n, 0, 0, n, n)
                var maximumDifference = 0
                for (y in 0 until n) {
                    val dy = (y + 0.5 - n / 2.0) / radius
                    for (x in 0 until n) {
                        val dx = (x + 0.5 - n / 2.0) / radius
                        val distance = (abs(dx).pow(4) + abs(dy).pow(4)).pow(0.25)
                        val expected = ((1 - distance) * radius + 0.5)
                            .coerceIn(0.0, 1.0).times(255).roundToInt()
                        val actual = pixels[y * n + x] ushr 24
                        maximumDifference = maxOf(maximumDifference, abs(expected - actual))
                    }
                }
                assertTrue("${mode.name}: alpha difference $maximumDifference", maximumDifference <= 1)
            } finally {
                bitmap.recycle()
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
