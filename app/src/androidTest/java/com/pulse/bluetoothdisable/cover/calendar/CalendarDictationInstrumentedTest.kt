package com.pulse.bluetoothdisable.cover.calendar

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CalendarDictationInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Suppress("DEPRECATION")
    @Test fun packagedAppDoesNotRequestAudioRecording() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(Manifest.permission.RECORD_AUDIO in info.requestedPermissions.orEmpty())
    }

    @Test fun unconfiguredButtonOffersNeitherDownloadNorRecordingAndDoesNotMutateText() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(context.noBackupFilesDir, "calendar-speech")
        val before = directory.listFiles()?.toList()
        var inserted: String? = null
        compose.setContent {
            MaterialTheme { CalendarDictationButton(enabled = true) { inserted = it } }
        }
        compose.onNodeWithTag("calendar_dictate").performClick()
        compose.onNodeWithTag("calendar_dictation_dialog").assertIsDisplayed()
        compose.onNodeWithTag("calendar_dictation_download").assertDoesNotExist()
        compose.onNodeWithTag("calendar_dictation_start").assertDoesNotExist()
        compose.onNodeWithTag("calendar_dictation_close").performClick()
        compose.onNodeWithTag("calendar_dictation_dialog").assertDoesNotExist()
        compose.runOnIdle {
            assertNull(inserted)
            assertEquals(before, directory.listFiles()?.toList())
        }
    }
}
