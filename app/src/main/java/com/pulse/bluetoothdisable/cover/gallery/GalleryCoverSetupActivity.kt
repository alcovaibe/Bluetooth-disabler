package com.pulse.bluetoothdisable.cover.gallery

import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.CoverModeNavigator
import com.pulse.bluetoothdisable.cover.CoverTheme
import com.pulse.bluetoothdisable.cover.enableCoverEdgeToEdge
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.ui.CoverModeConfirmationDialog
import com.pulse.bluetoothdisable.ui.CoverSetupActions
import com.pulse.bluetoothdisable.ui.CoverSetupInstructions
import com.pulse.bluetoothdisable.ui.CoverSetupScaffold
import com.pulse.bluetoothdisable.ui.CoverSetupStep
import com.pulse.bluetoothdisable.ui.coverSetupFieldShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class GalleryCoverSetupActivity : ComponentActivity() {
    private lateinit var gallery: GalleryViewModel

    private val picker = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        gallery.importUris(uris)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableCoverEdgeToEdge()
        // The same import and bounded preview pipeline as the gallery survives configuration changes.
        gallery = ViewModelProvider(this)[GalleryViewModel::class.java]
        setContent {
            CoverTheme(this) {
                GallerySetupScreen(
                    state = gallery.uiState,
                    thumbnail = { gallery.preview(it, thumbnail = true, reportFailure = false) },
                    onPickPhotos = ::pickMedia,
                    onDismissPhotoError = gallery::dismissPhotoError,
                    onRetry = gallery::refresh,
                    onCancel = ::finish,
                    onComplete = ::activateGallery,
                )
            }
        }
    }

    private fun pickMedia() {
        gallery.dismissPhotoError()
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        } catch (_: ActivityNotFoundException) {
            gallery.pickerUnavailable()
        } catch (_: SecurityException) {
            gallery.pickerUnavailable()
        } catch (_: IllegalArgumentException) {
            gallery.pickerUnavailable()
        }
    }

    private fun activateGallery(onResult: (Boolean) -> Unit) {
        lifecycleScope.launch {
            val activation = withContext(Dispatchers.IO) {
                runCatching { CoverModeManager(this@GalleryCoverSetupActivity).activateGallery() }
            }
            if (activation.isSuccess) {
                Toast.makeText(this@GalleryCoverSetupActivity, R.string.gallery_setup_completed, Toast.LENGTH_SHORT).show()
                CoverModeNavigator.openCover(this@GalleryCoverSetupActivity, CoverMode.GALLERY)
            } else {
                Log.e("GalleryCoverSetup", "Unable to activate Gallery Cover Mode", activation.exceptionOrNull())
                onResult(false)
            }
        }
    }
}

@Composable
fun GalleryCoverConfirmationDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    CoverModeConfirmationDialog(
        titleRes = R.string.gallery_cover_confirm_title,
        messageRes = R.string.gallery_cover_confirm_message,
        onContinue = onContinue,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun GallerySetupScreen(
    state: GalleryUiState,
    thumbnail: suspend (String) -> ImageBitmap?,
    onPickPhotos: () -> Unit,
    onDismissPhotoError: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onComplete: ((Boolean) -> Unit) -> Unit,
) {
    var saving by remember { mutableStateOf(false) }
    var setupFailed by remember { mutableStateOf(false) }
    val busy = state.busy || saving
    // Empty galleries are valid. A failed read must never masquerade as an empty gallery.
    val ready = !busy && !state.loading && !state.storageError && state.photoError == null

    CoverSetupScaffold(title = stringResource(R.string.gallery_setup_title), busy = busy, onBack = onCancel) { modifier ->
        Column(
            modifier = modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CoverSetupStep(stringResource(R.string.gallery_setup_step))
            Text(stringResource(R.string.gallery_setup_files), style = MaterialTheme.typography.titleMedium)
            OutlinedButton(
                onClick = onPickPhotos,
                enabled = !busy && !state.loading && !state.storageError,
                shape = coverSetupFieldShape(),
                modifier = Modifier.fillMaxWidth().testTag("gallery_setup_pick"),
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.gallery_add_photos))
            }
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.gallery_setup_importing), modifier = Modifier
                    .testTag("gallery_setup_importing").semantics { liveRegion = LiveRegionMode.Polite })
            } else {
                Text(stringResource(R.string.gallery_setup_import_hint), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                state.storageError -> {
                    SetupError(stringResource(R.string.gallery_storage_error))
                    TextButton(onClick = onRetry, enabled = !busy, modifier = Modifier.testTag("gallery_setup_retry")) {
                        Text(stringResource(R.string.gallery_setup_retry))
                    }
                }
                state.images.isEmpty() -> Text(stringResource(R.string.gallery_empty),
                    modifier = Modifier.testTag("gallery_setup_empty"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> GallerySetupGrid(state.images, thumbnail)
            }
            state.photoError?.let { error ->
                SetupError(stringResource(if (error == GalleryPhotoError.PICKER_UNAVAILABLE)
                    R.string.gallery_picker_unavailable else R.string.gallery_import_error))
                TextButton(onClick = onDismissPhotoError, enabled = !busy,
                    modifier = Modifier.testTag("gallery_setup_dismiss_error")) {
                    Text(stringResource(R.string.gallery_close))
                }
            }
            CoverSetupInstructions(
                title = stringResource(R.string.gallery_setup_return_title),
                text = stringResource(R.string.gallery_setup_return_steps),
            )
            if (setupFailed) SetupError(stringResource(R.string.gallery_setup_failed))
            CoverSetupActions(
                primary = stringResource(R.string.gallery_finish_setup),
                enabled = ready,
                busy = busy,
                onConfirm = {
                    if (ready && !saving) {
                        saving = true
                        setupFailed = false
                        onComplete { success ->
                            saving = false
                            setupFailed = !success
                        }
                    }
                },
                onCancel = onCancel,
                confirmTag = "gallery_setup_save",
            )
        }
    }
}

@Composable
private fun SetupError(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun GallerySetupGrid(images: List<GalleryImage>, thumbnail: suspend (String) -> ImageBitmap?) {
    // Limit only the viewport, so large imports do not push activation past hundreds of rows.
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().heightIn(max = 200.dp).testTag("gallery_setup_grid"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(images, key = { _, image -> image.id }) { index, image ->
            Surface(
                modifier = Modifier.fillMaxWidth().height(96.dp).testTag("gallery_setup_image_${image.id}"),
                shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                key(image.thumbnailFileName) {
                    var loading by remember { mutableStateOf(true) }
                    val bitmap by produceState<ImageBitmap?>(null) {
                        value = thumbnail(image.id)
                        loading = false
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val preview = bitmap
                        when {
                            preview != null -> Image(
                                bitmap = preview,
                                contentDescription = stringResource(
                                    if (image.isVideo) R.string.gallery_setup_video else R.string.gallery_setup_photo,
                                    index + 1,
                                ),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            loading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                            else -> Icon(Icons.Rounded.BrokenImage,
                                contentDescription = stringResource(R.string.gallery_setup_preview_error))
                        }
                    }
                }
            }
        }
    }
}
