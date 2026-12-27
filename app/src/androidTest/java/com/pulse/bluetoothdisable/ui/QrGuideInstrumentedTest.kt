package com.pulse.bluetoothdisable.ui

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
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
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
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
        val snapshot = QrReleaseSource.bundled(app)
        val latest = PublishedQr("v1.6.1", snapshot.png)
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
                        loadLatest = { attempts++; if (attempts == 1) throw IOException("offline"); latest },
                        copyQr = { _, qr -> copies.add(qr) },
                        saveRequest = { saves.add(it) })
                }
            }
        }
        val collapsed = localized.getString(R.string.adb_collapsed)
        val expanded = localized.getString(R.string.adb_expanded)
        compose.onNodeWithTag("qr_step_1").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expanded))
        compose.onNodeWithTag("qr_image").assertExists()
        compose.onNodeWithTag("qr_version").assertTextEquals(localized.getString(R.string.qr_version, snapshot.tag))
        compose.runOnIdle { assertEquals(0, attempts) }
        compose.onNodeWithTag("qr_step_1").performScrollTo().performClick()
        compose.onNodeWithTag("qr_image").assertDoesNotExist()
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
        compose.onNodeWithTag("qr_refresh_error").assertExists()
        compose.onNodeWithTag("qr_version").assertTextEquals(localized.getString(R.string.qr_version, snapshot.tag))
        compose.onNodeWithTag("qr_refresh").performScrollTo().performClick()
        compose.onNodeWithTag("qr_version").assertTextEquals(localized.getString(R.string.qr_version, latest.tag))
        compose.onNodeWithTag("qr_refresh_error").assertDoesNotExist()
        compose.onNodeWithTag("qr_copy").performScrollTo().performClick()
        compose.onNodeWithTag("qr_save").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(2, attempts)
            assertEquals(1, copies.size)
            assertEquals(latest.tag, copies.single().tag)
            assertArrayEquals(latest.png, copies.single().png)
            assertEquals(latest.tag, saves.single().tag)
            assertArrayEquals(latest.png, saves.single().png)
            assertEquals(listOf(localized.getString(R.string.qr_copied)), messages)
        }
        compose.onNodeWithTag("qr_back").performClick()
        compose.runOnIdle { assertEquals(1, backs) }
    }

    @Test fun bundledPngIsValidAndExportPreservesBytes() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val qr = QrReleaseSource.bundled(app)
        val digest = MessageDigest.getInstance("SHA-256").digest(qr.png).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        val asset = QrReleaseSource.Asset(qr.tag,
            "https://github.com/alcovaibe/Bluetooth-disabler/releases/download/v1.6/bluetooth-disable-device-owner-qr.png".toHttpUrl(),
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
        json.getJSONArray("assets").getJSONObject(0).put("browser_download_url", "https://example.com/qr.png")
        assertTrue(runCatching { QrReleaseSource.parseAsset(json) }.isFailure)
        assertTrue(QrReleaseSource.allowedRedirect("https://release-assets.githubusercontent.com/file".toHttpUrl()))
        assertFalse(QrReleaseSource.allowedRedirect("https://example.com/file".toHttpUrl()))
        assertFalse(QrReleaseSource.allowedRedirect("http://release-assets.githubusercontent.com/file".toHttpUrl()))
    }
}
