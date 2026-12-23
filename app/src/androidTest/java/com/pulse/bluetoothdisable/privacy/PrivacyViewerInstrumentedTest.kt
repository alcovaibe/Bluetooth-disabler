package com.pulse.bluetoothdisable.privacy

import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyViewerInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bothBundledEditionsMatchTheSignedAppAndRender() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        for (document in listOf(PolicyPdf.ru, PolicyPdf.en)) {
            val file = File.createTempFile("policy-test-", ".pdf", context.cacheDir)
            try {
                val bytes = context.assets.open("privacy/${document.language}.pdf").use { it.readBytes() }
                assertEquals(document.size, bytes.size)
                val hash = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
                assertEquals(document.sha256, hash.joinToString("") { "%02x".format(it) })
                file.writeBytes(bytes)
                val pages = renderPolicy(file)
                assertEquals(3, pages.size)
                pages.forEach { it.recycle() }
            } finally {
                file.delete()
            }
        }
    }

    @Test fun failedLoadCanRetryRenderZoomAndClose() {
        val first = AtomicBoolean(true)
        val closed = AtomicBoolean()
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val retry = context.getString(com.pulse.bluetoothdisable.R.string.privacy_retry)
        val policy = context.getString(com.pulse.bluetoothdisable.R.string.privacy_document_page, 1, 2)
        val lastPage = context.getString(com.pulse.bluetoothdisable.R.string.privacy_document_page, 2, 2)
        val close = context.getString(com.pulse.bluetoothdisable.R.string.privacy_close)
        val title = context.getString(com.pulse.bluetoothdisable.R.string.privacy_policy)
        val back = context.getString(com.pulse.bluetoothdisable.R.string.about_back)
        compose.setContent {
            BluetoothDisableTheme {
                PrivacyPolicyScreen("en", { closed.set(true) }) { _, cache ->
                    if (first.getAndSet(false)) throw IOException("Offline fixture")
                    val file = File.createTempFile("fixture-", ".pdf", cache)
                    try {
                        val doc = PdfDocument()
                        try {
                            doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(360, 480, 1).create()))
                            doc.finishPage(doc.startPage(PdfDocument.PageInfo.Builder(360, 480, 2).create()))
                            file.outputStream().use(doc::writeTo)
                        } finally {
                            doc.close()
                        }
                        RenderedPolicy(PolicyPdf.EDITION, renderPolicy(file))
                    } finally {
                        file.delete()
                    }
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(retry)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(retry).performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(policy)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(policy).assertIsDisplayed()
        compose.onNodeWithContentDescription(back).assertIsDisplayed()
        compose.onNodeWithTag("privacy_pdf_zoom").assertDoesNotExist()
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithText(close).assertDoesNotExist()
        compose.onNodeWithText("100%").assertDoesNotExist()
        compose.onNodeWithText("200%").assertDoesNotExist()

        compose.onNodeWithContentDescription(policy).performTouchInput { click(center) }
        val slider = compose.onNodeWithTag("privacy_pdf_zoom")
        slider.assertIsDisplayed()
        val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(1f, range.current, 0.01f)
        assertEquals(1f..3f, range.range)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        assertEquals(2f, slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, 0.01f)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }

        compose.onNodeWithTag("privacy_pdf_pages").performScrollToIndex(1)
        compose.onNodeWithContentDescription(lastPage).assertIsDisplayed()
        compose.onNodeWithTag("privacy_pdf_pages").performScrollToIndex(0)
        compose.onNodeWithContentDescription(back).assertIsDisplayed().performClick()
        assertTrue(closed.get())
    }
}
