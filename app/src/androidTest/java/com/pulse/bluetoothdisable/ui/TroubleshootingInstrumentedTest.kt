package com.pulse.bluetoothdisable.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TroubleshootingInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun arbitraryQuestionDataAndSingleExpansion() {
        val first = TroubleshootingQuestion("first", "First test title", "First test answer")
        val second = TroubleshootingQuestion("second", "Second test title", "Second test answer")
        val third = TroubleshootingQuestion("third", "Third test title", "Third test answer")
        val questions = mutableStateOf(listOf(first, second, third))
        var backs = 0

        compose.setContent {
            BluetoothDisableTheme(darkTheme = true) {
                TroubleshootingScreen(questions = questions.value, onBack = { backs++ })
            }
        }

        compose.onNodeWithTag("troubleshooting_question_first").assertTextContains(first.question)
        compose.onNodeWithTag("troubleshooting_question_second").assertTextContains(second.question)
        compose.onNodeWithTag("troubleshooting_answer_first").assertDoesNotExist()
        compose.onNodeWithTag("troubleshooting_answer_second").assertDoesNotExist()
        compose.onNodeWithTag("troubleshooting_question_first").performClick()
        compose.onNodeWithTag("troubleshooting_answer_first").performScrollTo()
            .assertIsDisplayed().assertTextEquals(first.answer)
        compose.onNodeWithTag("troubleshooting_question_second").performScrollTo().performClick()
        compose.onNodeWithTag("troubleshooting_answer_first").assertDoesNotExist()
        compose.onNodeWithTag("troubleshooting_answer_second").performScrollTo()
            .assertIsDisplayed().assertTextEquals(second.answer)

        // The open answer follows its stable ID, not its former list index.
        compose.runOnIdle { questions.value = listOf(third, first, second) }
        compose.onNodeWithTag("troubleshooting_answer_second").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("troubleshooting_answer_first").assertDoesNotExist()

        // Removed entries are cleared; re-adding them does not reopen a stale answer.
        compose.runOnIdle { questions.value = listOf(first) }
        compose.onNodeWithTag("troubleshooting_question_second").assertDoesNotExist()
        compose.runOnIdle { questions.value = listOf(first, second) }
        compose.onNodeWithTag("troubleshooting_answer_second").assertDoesNotExist()
        compose.runOnIdle { questions.value = emptyList() }
        compose.onNodeWithTag("troubleshooting_questions").assertDoesNotExist()
        compose.onNodeWithTag("troubleshooting_empty").assertIsDisplayed()

        // Android system Back uses the same callback as the toolbar icon.
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.runOnIdle { assertEquals(1, backs) }
    }
}
