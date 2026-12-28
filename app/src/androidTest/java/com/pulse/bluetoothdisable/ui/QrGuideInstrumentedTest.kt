package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.LocaleList
import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.provisioning.PublishedQr
import com.pulse.bluetoothdisable.provisioning.QrReleaseSource
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class QrGuideInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun russianDark() = verify("ru", true)
    @Test fun russianLight() = verify("ru", false)
    @Test fun englishDark() = verify("en", true)
    @Test fun englishLight() = verify("en", false)

    private fun verify(language: String, dark: Boolean) {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(app.resources.configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language)))
        }
        val localized = app.createConfigurationContext(configuration)
        val latest = fixtureQr("v1.6.4.3", Color.BLACK)
        val newer = fixtureQr("v1.6.5", Color.BLUE)
        val initial = CompletableDeferred<PublishedQr>()
        val subsequentRefresh = CompletableDeferred<PublishedQr>()
        val copies = mutableListOf<PublishedQr>()
        val saves = mutableListOf<PublishedQr>()
        val messages = mutableListOf<String>()
        var attempts = 0
        var backs = 0
        val registryOwner = compose.activity
        compose.setContent {
            CompositionLocalProvider(
                // Preserve the host registry while using localized application resources.
                LocalActivityResultRegistryOwner provides registryOwner,
                LocalContext provides localized,
                LocalConfiguration provides configuration,
                LocalResources provides localized.resources,
            ) {
                BluetoothDisableTheme(darkTheme = dark) {
                    QrGuideScreen(onBack = { backs++ },
                        showToast = { _, message -> messages.add(message) },
                        loadLatest = {
                            when (++attempts) {
                                1 -> initial.await()
                                2 -> latest
                                3 -> subsequentRefresh.await()
                                else -> newer
                            }
                        },
                        copyQr = { _, qr -> copies.add(qr) },
                        saveRequest = { saves.add(it) })
                }
            }
        }
        val collapsed = localized.getString(R.string.adb_collapsed)
        val expanded = localized.getString(R.string.adb_expanded)
        compose.onNodeWithTag("qr_step_1").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
        compose.onNodeWithTag("qr_loading").assertExists()
        compose.onNodeWithTag("qr_refresh").assertIsNotEnabled()
        assertQrUnavailable()
        compose.runOnIdle {
            assertEquals(1, attempts)
            initial.completeExceptionally(IOException("offline"))
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("qr_refresh_error").fetchSemanticsNodes().isNotEmpty()
        }
        assertQrUnavailable()
        compose.onNodeWithTag("qr_step_1").performScrollTo().performClick()
        compose.onNodeWithTag("qr_refresh").assertDoesNotExist()
        for (i in 2..5) {
            val step = compose.onNodeWithTag("qr_step_$i")
            step.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, collapsed))
            compose.onNodeWithTag("qr_detail_$i").assertDoesNotExist()
            step.performScrollTo().performClick()
            step.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
            compose.onNodeWithTag("qr_detail_$i").performScrollTo().assertIsDisplayed()
            step.performScrollTo().performClick()
            compose.onNodeWithTag("qr_detail_$i").assertDoesNotExist()
        }
        compose.onNodeWithTag("qr_step_1").performScrollTo().performClick()
        compose.onNodeWithTag("qr_refresh").performScrollTo().performClick()
        awaitQrVersion(localized, latest)
        compose.onNodeWithTag("qr_refresh_error").assertDoesNotExist()
        compose.onNodeWithTag("qr_refresh").performScrollTo().performClick()
        compose.onNodeWithTag("qr_loading").assertExists()
        compose.onNodeWithTag("qr_refresh").assertIsNotEnabled()
        assertQrUnavailable()
        compose.runOnIdle {
            assertEquals(3, attempts)
            subsequentRefresh.completeExceptionally(IOException("offline again"))
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("qr_refresh_error").fetchSemanticsNodes().isNotEmpty()
        }
        assertQrUnavailable()
        compose.onNodeWithTag("qr_refresh").performScrollTo().performClick()
        awaitQrVersion(localized, newer)
        compose.onNodeWithTag("qr_refresh_error").assertDoesNotExist()
        compose.onNodeWithTag("qr_copy").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithTag("qr_save").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle {
            assertEquals(4, attempts)
            assertEquals(1, copies.size)
            assertEquals(newer.tag, copies.single().tag)
            assertArrayEquals(newer.png, copies.single().png)
            assertEquals(newer.tag, saves.single().tag)
            assertArrayEquals(newer.png, saves.single().png)
            assertEquals(listOf(localized.getString(R.string.qr_copied)), messages)
        }
        compose.onNodeWithTag("qr_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    private fun assertQrUnavailable() {
        compose.onNodeWithTag("qr_image").assertDoesNotExist()
        compose.onNodeWithTag("qr_version").assertDoesNotExist()
        compose.onNodeWithTag("qr_copy").assertIsNotEnabled()
        compose.onNodeWithTag("qr_save").assertIsNotEnabled()
    }

    private fun awaitQrVersion(context: Context, qr: PublishedQr) {
        val label = context.getString(R.string.qr_version, qr.tag)
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("qr_version") and hasText(label)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("qr_image").assertExists()
        compose.onNodeWithTag("qr_version").assertTextEquals(label)
    }

    @Test fun loadsOnOpeningAndReopeningOnly() {
        val first = fixtureQr("v1.6.4.3", Color.BLACK)
        val second = fixtureQr("v1.6.5", Color.BLUE)
        var showing by mutableStateOf(false)
        var attempts = 0
        compose.setContent {
            BluetoothDisableTheme {
                if (showing) QrGuideScreen(onBack = { showing = false },
                    loadLatest = { if (++attempts == 1) first else second })
            }
        }
        compose.runOnIdle {
            assertEquals(0, attempts)
            showing = true
        }
        awaitQrVersion(compose.activity, first)
        compose.onNodeWithTag("qr_back").performClick()
        compose.onNodeWithTag("qr_guide_screen").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, attempts)
            showing = true
        }
        awaitQrVersion(compose.activity, second)
        compose.runOnIdle { assertEquals(2, attempts) }
    }

    // Generated PNG is only a test image, not a provisioning QR or an APK resource.
    private fun fixtureQr(tag: String, color: Int): PublishedQr {
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.eraseColor(color)
            val output = ByteArrayOutputStream()
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            PublishedQr(tag, output.toByteArray())
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun downloadedPngIsValidatedAndExportPreservesBytes() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val qr = fixtureQr("v1.6.4.3", Color.BLACK)
        val digest = MessageDigest.getInstance("SHA-256").digest(qr.png).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        val asset = QrReleaseSource.Asset(qr.tag,
            "https://github.com/alcovaibe/Bluetooth-disabler/releases/download/${qr.tag}/bluetooth-disable-device-owner-qr.png".toHttpUrl(),
            digest, qr.png.size)
        QrReleaseSource.validatePng(asset, qr.png)
        assertTrue(runCatching { QrReleaseSource.validatePng(asset, qr.png.copyOf().apply { this[0] = 0 }) }.isFailure)
        val file = File.createTempFile("qr-test", ".png", app.cacheDir)
        try {
            writeProvisioningQr(app, Uri.fromFile(file), qr)
            assertArrayEquals(qr.png, file.readBytes())
        } finally { file.delete() }
    }

    @Test fun acceptsNumericReleaseTagsThroughSixComponents() {
        for (tag in listOf("v1.6", "v1.6.4", "v1.6.4.2", "v1.6.4.2.1", "v1.6.4.2.1.3",
            "v999999.999999.999999.999999.999999.999999",
            "v1", "v1.2.3.4.5.6.7", "v1000000.2", "v1.2-beta", "v1..2", "1.2")) {
            val json = JSONObject().put("tag_name", tag).put("draft", false).put("prerelease", false)
                .put("assets", org.json.JSONArray().put(JSONObject()
                    .put("name", "bluetooth-disable-device-owner-qr.png")
                    .put("state", "uploaded").put("size", 1333)
                    .put("digest", "sha256:" + "a".repeat(64))
                    .put("browser_download_url", "https://github.com/alcovaibe/Bluetooth-disabler/releases/download/$tag/bluetooth-disable-device-owner-qr.png")))
            val actual = runCatching { QrReleaseSource.parseAsset(json) }
            if (tag in listOf("v1.6", "v1.6.4", "v1.6.4.2", "v1.6.4.2.1", "v1.6.4.2.1.3",
                    "v999999.999999.999999.999999.999999.999999")) {
                assertEquals(tag, actual.getOrThrow().tag)
            } else {
                assertTrue(actual.isFailure)
            }
        }
    }

    @Test fun rejectsUntrustedReleaseMetadataAndRedirects() {
        val json = JSONObject("""{"tag_name":"v1.6","draft":false,"prerelease":false,"assets":[{"name":"bluetooth-disable-device-owner-qr.png","state":"uploaded","size":1333,"digest":"sha256:${"a".repeat(64)}","browser_download_url":"https://github.com/alcovaibe/Bluetooth-disabler/releases/download/v1.6/bluetooth-disable-device-owner-qr.png"}]}""")
        assertEquals("v1.6", QrReleaseSource.parseAsset(json).tag)
        for (flag in listOf("draft", "prerelease")) {
            json.put(flag, true)
            assertTrue(runCatching { QrReleaseSource.parseAsset(json) }.isFailure)
            json.put(flag, false)
        }
        val qrAsset = json.getJSONArray("assets").getJSONObject(0)
        val digest = qrAsset.remove("digest")
        assertTrue(runCatching { QrReleaseSource.parseAsset(json) }.isFailure)
        qrAsset.put("digest", digest)
        qrAsset.put("browser_download_url", "https://example.com/qr.png")
        assertTrue(runCatching { QrReleaseSource.parseAsset(json) }.isFailure)
        assertTrue(QrReleaseSource.allowedRedirect("https://release-assets.githubusercontent.com/file".toHttpUrl()))
        assertFalse(QrReleaseSource.allowedRedirect("https://example.com/file".toHttpUrl()))
        assertFalse(QrReleaseSource.allowedRedirect("http://release-assets.githubusercontent.com/file".toHttpUrl()))
    }
}
