package com.pulse.bluetoothdisable.privacy

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.theme.ThemeManager
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
            DisposableEffect(view, dark) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
                onDispose { }
            }
            BluetoothDisableTheme(darkTheme = dark) {
                PrivacyPolicyScreen(language, onClose = ::finish)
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
    load: (String, java.io.File) -> List<android.graphics.Bitmap> = { lang, cache ->
        OkHttpPrivacyTransport().use { renderPolicy(PolicyPdf.forLanguage(lang).load(cache, it)) }
    },
) {
    val context = LocalContext.current
    var attempt by remember { mutableStateOf(0) }
    var bitmaps by remember(language, attempt) { mutableStateOf<List<android.graphics.Bitmap>?>(null) }
    var failed by remember(language, attempt) { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }
    LaunchedEffect(language, attempt) {
        try {
            bitmaps = withContext(Dispatchers.IO) { load(language, context.cacheDir) }
            context.getSharedPreferences(PolicyPdf.PREFS, Context.MODE_PRIVATE)
                .edit().putInt(PolicyPdf.VIEWED, PolicyPdf.EDITION).apply()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            failed = true
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.privacy_close))
                }
                Spacer(Modifier.weight(1f))
                if (bitmaps != null) TextButton(onClick = { zoom = !zoom }) { Text(if (zoom) "100%" else "200%") }
            }
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val width = maxWidth
                val pages = bitmaps
                when {
                    failed -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.privacy_load_error))
                        Button(onClick = { attempt++ }) { Text(stringResource(R.string.privacy_retry)) }
                    }
                    pages == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.privacy_loading))
                    }
                    else -> Column(
                        Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pages.forEachIndexed { index, page ->
                            Image(page.asImageBitmap(),
                                stringResource(R.string.privacy_document_page, index + 1, pages.size),
                                modifier = Modifier.width(if (zoom) width * 2 else width)
                                    .aspectRatio(page.width.toFloat() / page.height))
                        }
                    }
                }
            }
        }
    }
}
