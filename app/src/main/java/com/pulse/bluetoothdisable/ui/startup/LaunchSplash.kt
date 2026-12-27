package com.pulse.bluetoothdisable.ui.startup

import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import kotlinx.coroutines.delay

internal const val LAUNCH_SPLASH_FADE_MS = 400
internal const val LAUNCH_SPLASH_HOLD_MS = 200L

/** Only a fresh launcher entry animates; internal navigation and recreation never do. */
internal fun shouldShowLaunchSplash(
    action: String?,
    categories: Set<String>?,
    restored: Boolean,
): Boolean = !restored && action == Intent.ACTION_MAIN &&
    categories?.contains(Intent.CATEGORY_LAUNCHER) == true

@DrawableRes
internal fun launchLogo(mode: CoverMode): Int = when (mode) {
    CoverMode.DEFAULT -> R.drawable.launch_logo_default
    CoverMode.CALCULATOR -> R.drawable.launch_logo_calculator
    CoverMode.CALENDAR -> R.drawable.launch_logo_calendar
    CoverMode.NOTES -> R.drawable.launch_logo_notes
    CoverMode.GALLERY -> R.drawable.launch_logo_gallery
}

/**
 * Real application content, not the Android system splash icon. Bitmap images
 * have their own original non-round shape and are drawn in full without a
 * platform icon mask, crop, adaptive drawable, or external white background.
 */
@Composable
internal fun LaunchSplash(mode: CoverMode, onFinished: () -> Unit) {
    val alpha = remember(mode) { Animatable(0f) }
    val finish = rememberUpdatedState(onFinished)

    LaunchedEffect(mode) {
        alpha.animateTo(1f, animationSpec = tween(LAUNCH_SPLASH_FADE_MS))
        delay(LAUNCH_SPLASH_HOLD_MS)
        finish.value()
    }

    LaunchSplashLogo(mode, alpha.value)
}

@Composable
internal fun LaunchSplashLogo(mode: CoverMode, alpha: Float) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("launch_splash"),
        contentAlignment = Alignment.Center,
    ) {
        // The cover bitmaps have a 4% transparent margin on each side.
        // Match their visible 160dp logo to the full-bleed default bitmap,
        // with a smaller bound on unusually narrow or short windows.
        val logoSize = minOf(160.dp, maxWidth * 0.55f, maxHeight * 0.45f)
        val imageSize = if (mode == CoverMode.DEFAULT) logoSize else logoSize / 0.92f
        Image(
            painter = painterResource(launchLogo(mode)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(imageSize)
                .alpha(alpha)
                .testTag("launch_logo_${mode.name.lowercase()}"),
        )
    }
}
