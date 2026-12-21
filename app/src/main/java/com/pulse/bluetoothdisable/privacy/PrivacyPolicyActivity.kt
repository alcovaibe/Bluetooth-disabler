package com.pulse.bluetoothdisable.privacy

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

class PrivacyPolicyActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Only an enumerated language identifier is accepted, never a caller-supplied URL.
        val language = when (intent.getStringExtra(EXTRA_LANGUAGE)) {
            LanguageManager.RUSSIAN -> LanguageManager.RUSSIAN
            LanguageManager.ENGLISH -> LanguageManager.ENGLISH
            else -> LanguageManager.getSelectedLanguage(this)
        }
        setContent {
            val dark = when (ThemeManager.getSelectedTheme(this)) {
                ThemeManager.LIGHT -> false
                ThemeManager.DARK -> true
                else -> isSystemInDarkTheme()
            }
            val view = LocalView.current
            DisposableEffect(view) {
                WindowCompat.getInsetsController(window, view).apply {
                    // The PDF canvas is light regardless of the app theme.
                    isAppearanceLightStatusBars = true
                    isAppearanceLightNavigationBars = true
                }
                onDispose { }
            }
            BluetoothDisableTheme(darkTheme = dark) {
                PrivacyPolicyScreen(language, onClose = ::finish) { lang, cache ->
                    PolicyUpdates.open(applicationContext, lang, cache)
                }
            }
        }
    }

    companion object {
        private const val EXTRA_LANGUAGE = "privacy_language"
        fun intent(context: Context, language: String): Intent =
            Intent(context, PrivacyPolicyActivity::class.java).putExtra(
                EXTRA_LANGUAGE,
                if (language == LanguageManager.RUSSIAN) LanguageManager.RUSSIAN else LanguageManager.ENGLISH,
            )
    }
}

@Composable
internal fun PrivacyPolicyScreen(
    language: String,
    onClose: () -> Unit,
    load: (String, java.io.File) -> RenderedPolicy,
) {
    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    var bitmaps by remember(language, attempt) { mutableStateOf<List<android.graphics.Bitmap>?>(null) }
    var failed by remember(language, attempt) { mutableStateOf(false) }
    var renderedEdition by remember(language, attempt) { androidx.compose.runtime.mutableIntStateOf(0) }
    var acceptedEdition by remember { androidx.compose.runtime.mutableIntStateOf(PolicyManager.accepted(context)) }
    var acceptanceFailed by remember(language, attempt) { mutableStateOf(false) }
    var availableEdition by remember { androidx.compose.runtime.mutableIntStateOf(PolicyManager.available(context)) }
    DisposableEffect(context) {
        val prefs = PolicyManager.prefs(context)
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            availableEdition = PolicyManager.available(context)
            acceptedEdition = PolicyManager.accepted(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val listState = rememberLazyListState()
    var scale by remember(language, attempt) { mutableFloatStateOf(1f) }
    var offset by remember(language, attempt) { mutableStateOf(Offset.Zero) }
    var isZoomControlVisible by remember(language, attempt) { mutableStateOf(false) }
    var isBackButtonVisible by remember(language, attempt) { mutableStateOf(true) }
    LaunchedEffect(language, attempt) {
        try {
            val rendered = withContext(Dispatchers.IO) { load(language, context.cacheDir) }
            bitmaps = rendered.pages
            renderedEdition = rendered.edition
            val prefs = context.getSharedPreferences(PolicyPdf.PREFS, Context.MODE_PRIVATE)
            if (rendered.edition > prefs.getInt(PolicyPdf.VIEWED, 0)) {
                prefs.edit().putInt(PolicyPdf.VIEWED, rendered.edition).apply()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }

    // Match CRYONUM's scroll-direction-driven floating back button.
    LaunchedEffect(listState) {
        var previousIndex = listState.firstVisibleItemIndex
        var previousOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, scrollOffset) ->
                val isScrollingDown = (index > previousIndex) ||
                    ((index == previousIndex) && (scrollOffset > previousOffset))
                val hasScrolled = index > 0 || scrollOffset > 50
                isBackButtonVisible = !(isScrollingDown && hasScrolled)
                previousIndex = index
                previousOffset = scrollOffset
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFD3D3D3))
            .statusBarsPadding()
            .navigationBarsPadding()
            .clipToBounds(),
    ) {
        val pages = bitmaps
        when {
            failed -> Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.privacy_load_error), color = Color.Black)
                Button(onClick = { attempt++ }) { Text(stringResource(R.string.privacy_retry)) }
            }
            pages == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            else -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(language, attempt) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 3f)
                            if (scale > 1f) {
                                offset += pan
                            } else {
                                offset = Offset.Zero
                            }
                        }
                    }
                    .pointerInput(language, attempt) {
                        detectTapGestures {
                            isZoomControlVisible = !isZoomControlVisible
                        }
                    },
            ) {
                // The verified, bounded bitmap renderer stays unchanged; only the
                // viewport and its interaction model are ported from CRYONUM.
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("privacy_pdf_pages")
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y,
                        )
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    items(pages.size, key = { it }) { index ->
                        val page = pages[index]
                        Image(
                            bitmap = page.asImageBitmap(),
                            contentDescription = stringResource(
                                R.string.privacy_document_page, index + 1, pages.size,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .aspectRatio(page.width.toFloat() / page.height),
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                    if (renderedEdition < availableEdition) {
                        item(key = "policy_stale") {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.pc_stale_edition, renderedEdition, availableEdition), color = Color.Black)
                                Button(onClick = { attempt++ }) { Text(stringResource(R.string.privacy_retry)) }
                            }
                        }
                    } else if (PolicyManager.publicBuild() && renderedEdition > acceptedEdition) {
                        item(key = "policy_accept") {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Button(onClick = {
                                    if (PolicyManager.acceptVerified(context, renderedEdition)) {
                                        acceptedEdition = renderedEdition
                                        onClose()
                                    } else acceptanceFailed = true
                                }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF4CAF50),
                                        contentColor = Color.White,
                                    ),
                                ) {
                                    Text(stringResource(R.string.pc_accept))
                                }
                                if (acceptanceFailed) {
                                    Text(stringResource(R.string.pc_accept_error), color = Color.Black)
                                    Button(onClick = { acceptanceFailed = false; attempt++ }) { Text(stringResource(R.string.privacy_retry)) }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isBackButtonVisible,
            enter = fadeIn() + slideInHorizontally { -it },
            exit = fadeOut() + slideOutHorizontally { -it },
            modifier = Modifier.padding(12.dp).zIndex(1f),
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp),
            ) {
                Box(
                    modifier = Modifier.size(44.dp)
                        .shadow(4.dp, CircleShape)
                        .background(Color.White, CircleShape)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.about_back),
                        tint = Color.Black,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        // CRYONUM uses the default light Material 3 palette for its PDF controls.
        AnimatedVisibility(
            visible = pages != null && isZoomControlVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
        ) {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 8.dp,
                    modifier = Modifier.padding(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Slider(
                            value = scale,
                            onValueChange = {
                                scale = it
                                if (scale <= 1f) offset = Offset.Zero
                            },
                            valueRange = 1f..3f,
                            modifier = Modifier.width(200.dp).testTag("privacy_pdf_zoom"),
                        )
                    }
                }
            }
        }

        LaunchedEffect(isZoomControlVisible) {
            if (isZoomControlVisible) {
                delay(4_000.milliseconds)
                isZoomControlVisible = false
            }
        }
    }
}
