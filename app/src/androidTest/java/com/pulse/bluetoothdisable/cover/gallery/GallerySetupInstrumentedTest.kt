package com.pulse.bluetoothdisable.cover.gallery

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GallerySetupInstrumentedTest {
    @get:Rule val compose = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val state = mutableStateOf(GalleryUiState(loading = false))
    private var activations = 0
    private var cancels = 0
    private var retries = 0
    private lateinit var complete: (Boolean) -> Unit

    private fun render(dark: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.6f)) {
                BluetoothDisableTheme(darkTheme = dark) {
                    Box(Modifier.size(320.dp, 420.dp)) {
                        GallerySetupScreen(
                            state = state.value,
                            thumbnail = { error("An empty gallery cannot request a thumbnail") },
                            onPickPhotos = {},
                            onDismissPhotoError = {},
                            onRetry = { retries++ },
                            onCancel = { cancels++ },
                            onComplete = { done -> activations++; complete = done },
                        )
                    }
                }
            }
        }
    }

    @Test fun emptyGalleryCanActivateOnCompactScreenAndRetryAfterFailure() {
        render(dark = true)
        compose.onNodeWithText(app.getString(R.string.gallery_setup_step)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("gallery_setup_empty").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(app.getString(R.string.gallery_setup_return_title)).performScrollTo().assertIsDisplayed()
        val save = compose.onNodeWithTag("gallery_setup_save")
        save.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        save.assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_pick").assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_save_cancel").assertIsNotEnabled()
        compose.onNodeWithContentDescription(app.getString(R.string.about_back)).assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, activations)
            complete(false)
        }
        compose.onNodeWithText(app.getString(R.string.gallery_setup_failed)).performScrollTo().assertIsDisplayed()
        save.performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("gallery_setup_save_cancel").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, cancels) }
    }

    @Test fun unreadableStorageIsNeverPresentedAsAnEmptyGallery() {
        state.value = GalleryUiState(loading = false, storageError = true)
        render(dark = false)
        compose.onNodeWithTag("gallery_setup_empty").assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.gallery_storage_error)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("gallery_setup_save").assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_pick").assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_retry").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(0, activations)
            state.value = GalleryUiState(loading = false)
        }
        compose.onNodeWithTag("gallery_setup_save").performScrollTo().assertIsEnabled()
    }

    @Test fun importingBlocksAnotherPickerLaunchAndActivationUntilCompletion() {
        state.value = GalleryUiState(loading = false, busy = true)
        render(dark = true)
        compose.onNodeWithTag("gallery_setup_importing").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("gallery_setup_save").assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_pick").assertIsNotEnabled()
        compose.onNodeWithTag("gallery_setup_save_cancel").assertIsNotEnabled()
        compose.runOnIdle { state.value = GalleryUiState(loading = false) }
        compose.onNodeWithTag("gallery_setup_importing").assertDoesNotExist()
        compose.onNodeWithTag("gallery_setup_pick").assertIsEnabled()
        compose.onNodeWithTag("gallery_setup_save").assertIsEnabled()
    }
}
