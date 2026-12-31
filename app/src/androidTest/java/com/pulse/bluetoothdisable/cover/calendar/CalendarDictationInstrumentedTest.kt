package com.pulse.bluetoothdisable.cover.calendar

import android.Manifest
import android.content.Context
import android.speech.RecognizerIntent
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarDictationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun requestContainsOnlyLanguageAndLocalRecognitionOptions() {
        val intent = calendarSpeechIntent("ru-RU")
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals("ru-RU", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
        assertFalse(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        assertEquals(1, intent.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0))
        assertEquals(setOf(
            RecognizerIntent.EXTRA_LANGUAGE, RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.EXTRA_PREFER_OFFLINE, RecognizerIntent.EXTRA_PARTIAL_RESULTS,
            RecognizerIntent.EXTRA_MAX_RESULTS,
        ), intent.extras?.keySet())
    }

    @Test fun openingAndClosingCheckNeverStartsDictationOrChangesTheNote() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val permission = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
        var inserted: String? = null
        compose.setContent {
            MaterialTheme { CalendarDictationButton(enabled = true) { inserted = it } }
        }
        compose.onNodeWithTag("calendar_dictate").performClick()
        compose.onNodeWithTag("calendar_dictation_dialog").assertIsDisplayed()
        compose.onNodeWithTag("calendar_dictation_close").performClick()
        compose.onNodeWithTag("calendar_dictation_dialog").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(null, inserted)
            assertEquals(permission, context.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        }
    }
}
