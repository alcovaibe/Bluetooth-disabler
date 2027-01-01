package com.pulse.bluetoothdisable

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MicrophoneModeSheetInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    private fun awaitSelection(mode: MicrophoneMode, current: MicrophoneMode, expectsWarning: Boolean) {
        val selected = hasTestTag("mic_mode_${mode.name}") and isSelected()
        val warning = hasTestTag("mic_mode_warning")
        val confirm = hasTestTag("mic_mode_confirm")
        val enabled = if (mode == current) !isEnabled() else isEnabled()
        // Check the whole state in one poll, rather than doing separate immediate
        // assertions while Android temporarily re-registers the modal window.
        compose.waitUntil(30_000) {
            val nodes = compose.onAllNodes(selected or confirm or warning)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
            nodes.count { selected.matches(it) } == 1 &&
                nodes.count { confirm.matches(it) } == 1 &&
                nodes.count { confirm.matches(it) && enabled.matches(it) } == 1 &&
                nodes.count { warning.matches(it) } == (if (expectsWarning) 1 else 0) &&
                (!expectsWarning || runCatching {
                    compose.onNodeWithTag("mic_mode_warning").assertIsDisplayed()
                }.isSuccess)
        }
    }

    private fun activate(tag: String, scroll: Boolean = false) {
        val node = compose.onNodeWithTag(tag)
        // Scroll and wait for an enabled, visible action after the window settles.
        // Retrying visibility/scroll is safe; invoke the actual action exactly once.
        compose.waitUntil(30_000) {
            runCatching {
                if (scroll && !node.isDisplayed()) node.performScrollTo()
                node.assertIsDisplayed().assertIsEnabled().assertHasClickAction()
            }.isSuccess
        }
        // Verify the real modal's action without relying on pointer injection during
        // emulator window/IME focus changes. This test exercises selection and policy callbacks.
        node.performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun changingModeRequiresConfirmationAndWarnsBeforeEndingTemporaryAccess() {
        val changes = mutableListOf<MicrophoneMode>()
        val exception = mutableStateOf(true)
        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                // Retain a composed host underneath the real modal across relayout.
                Box(Modifier.fillMaxSize().testTag("mic_mode_test_host")) {
                    MicrophoneModeSheet(MicrophoneMode.TIMED, exception.value, {}, { changes.add(it) })
                }
            }
        }
        awaitSelection(MicrophoneMode.TIMED, MicrophoneMode.TIMED, expectsWarning = false)
        activate("mic_mode_STRICT", scroll = true)
        awaitSelection(MicrophoneMode.STRICT, MicrophoneMode.TIMED, expectsWarning = true)
        activate("mic_mode_TIMED", scroll = true)
        awaitSelection(MicrophoneMode.TIMED, MicrophoneMode.TIMED, expectsWarning = false)
        activate("mic_mode_STRICT", scroll = true)
        awaitSelection(MicrophoneMode.STRICT, MicrophoneMode.TIMED, expectsWarning = true)
        compose.runOnIdle {
            assertEquals(0, changes.size)
            exception.value = false
        }
        awaitSelection(MicrophoneMode.STRICT, MicrophoneMode.TIMED, expectsWarning = false)
        activate("mic_mode_confirm")
        compose.runOnIdle { assertEquals(listOf(MicrophoneMode.STRICT), changes) }
    }

    @Test fun externalModeChangeResetsSelectionAndCancelDoesNotApply() {
        val current = mutableStateOf(MicrophoneMode.CALLS)
        var dismissals = 0
        compose.setContent {
            BluetoothDisableTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize().testTag("mic_mode_test_host")) {
                    MicrophoneModeSheet(current.value, false, { dismissals++ }, { error("Unexpected change") })
                }
            }
        }
        awaitSelection(MicrophoneMode.CALLS, MicrophoneMode.CALLS, expectsWarning = false)
        activate("mic_mode_MANUAL", scroll = true)
        awaitSelection(MicrophoneMode.MANUAL, MicrophoneMode.CALLS, expectsWarning = false)
        compose.runOnIdle { current.value = MicrophoneMode.STRICT }
        awaitSelection(MicrophoneMode.STRICT, MicrophoneMode.STRICT, expectsWarning = false)
        activate("mic_mode_MANUAL", scroll = true)
        awaitSelection(MicrophoneMode.MANUAL, MicrophoneMode.STRICT, expectsWarning = false)
        activate("mic_mode_cancel")
        compose.runOnIdle { assertEquals(1, dismissals) }
    }
}
