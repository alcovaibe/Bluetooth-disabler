package com.pulse.bluetoothdisable.privacy

import android.content.Context
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No Internet dependency: exercises the real renderer with a controlled native transport. */
@RunWith(AndroidJUnit4::class)
class GitHubHelpViewerInstrumentedTest {
    // Queue effects on the test scheduler instead of resuming them on the IO loader thread.
    // The legacy unconfined rule can race Android's main-thread drawing after a load fails.
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var previousLanguage = LanguageManager.ENGLISH

    @Before fun before() {
        previousLanguage = LanguageManager.getSelectedLanguage(context)
        LanguageManager.setSelectedLanguage(context, LanguageManager.ENGLISH)
    }
    @After fun after() { LanguageManager.setSelectedLanguage(context, previousLanguage) }

    @Test fun rendererReadsBothLanguagesAndThemesWithNetworkingAndActiveFeaturesDisabled() {
        // Switching the page inputs recreates a sealed snapshot without needing a network server.
        val case = androidx.compose.runtime.mutableStateOf(0)
        val cases = listOf("en" to false, "en" to true, "ru" to false, "ru" to true)
        val requests = AtomicInteger()
        compose.setContent {
            val (language, dark) = cases[case.value]
            BluetoothDisableTheme(darkTheme = dark) {
                GitHubHelpScreen(language, dark, {}, loaderFactory = {
                    GitHubHelpPageLoader(TestTransport(requests))
                })
            }
        }
        var previousWebView: WebView? = null
        cases.indices.forEach { index ->
            compose.runOnIdle { case.value = index }
            compose.waitUntil(15_000) {
                requests.get() >= index + 1 &&
                    compose.onAllNodes(androidx.compose.ui.test.hasText("Loading installation instructions…"))
                        .fetchSemanticsNodes().isEmpty()
            }
            compose.onNodeWithText("Retry").assertDoesNotExist()
            withDisplayedWebView { web ->
                assertNotSame(previousWebView, web)
                previousWebView = web
                assertTrue(web.settings.blockNetworkLoads)
                assertFalse(web.settings.javaScriptEnabled)
                assertFalse(web.settings.domStorageEnabled)
                assertFalse(web.settings.allowFileAccess)
                assertFalse(web.settings.allowContentAccess)
            }
        }
        assertEquals(4, requests.get())
    }

    @Test fun failureCanBeRetriedAndCloseRemainsAvailable() {
        val attempts = AtomicInteger()
        val closed = AtomicBoolean()
        compose.setContent {
            BluetoothDisableTheme() {
                GitHubHelpScreen("en", false, { closed.set(true) }, loaderFactory = {
                    val fail = attempts.incrementAndGet() == 1
                    GitHubHelpPageLoader(TestTransport(AtomicInteger(), fail))
                })
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Retry")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        compose.waitUntil(15_000) {
            attempts.get() == 2 &&
                compose.onAllNodes(androidx.compose.ui.test.hasText("Loading installation instructions…"))
                    .fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Retry").assertDoesNotExist()
        withDisplayedWebView { web ->
            assertTrue(web.settings.blockNetworkLoads)
            assertFalse(web.settings.javaScriptEnabled)
        }
        compose.onNodeWithText("Close").performClick()
        assertTrue(closed.get())
    }

    // This is a read-only native-view assertion, not an input operation. Inspect the
    // specific Activity on its UI thread rather than Espresso's global focused-root
    // picker, which can time out on API 35 when a system window takes focus.
    private fun withDisplayedWebView(assertions: (WebView) -> Unit) {
        compose.waitForIdle()
        compose.activityRule.scenario.onActivity { activity ->
            val web = findWebView(activity.window.decorView)
            assertNotNull("The actual WebView must be attached to the test Activity", web)
            requireNotNull(web)
            assertTrue("WebView must be attached", web.isAttachedToWindow)
            assertTrue("WebView must be shown", web.isShown)
            val visible = Rect()
            assertTrue("WebView must have visible bounds", web.getGlobalVisibleRect(visible) && !visible.isEmpty)
            assertions(web)
        }
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private class TestTransport(private val requests: AtomicInteger, private val fail: Boolean = false) : PrivacyTransport {
        override fun get(uri: URI): PrivacyTransport.Reply {
            requests.incrementAndGet()
            if (fail) throw IOException("Offline fixture")
            val body = "<article class=markdown-body><h1>Installation instructions</h1>" +
                "<p>Readable policy text</p></article>"
            return object : PrivacyTransport.Reply {
                override fun code() = 200
                override fun header(name: String) = if (name == "Content-Type") "text/html; charset=utf-8" else null
                override fun body() = ByteArrayInputStream(body.toByteArray(Charsets.UTF_8))
                override fun close() = Unit
            }
        }
        override fun close() = Unit
    }
}
