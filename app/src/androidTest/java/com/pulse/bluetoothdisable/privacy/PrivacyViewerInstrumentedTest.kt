package com.pulse.bluetoothdisable.privacy

import android.graphics.pdf.PdfDocument
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrivacyViewerInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun failedLoadCanRetryRenderZoomAndClose() {
        val first = AtomicBoolean(true)
        val closed = AtomicBoolean()
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val retry = context.getString(com.pulse.bluetoothdisable.R.string.privacy_retry)
        val policy = context.getString(com.pulse.bluetoothdisable.R.string.privacy_document_page, 1, 2)
        val lastPage = context.getString(com.pulse.bluetoothdisable.R.string.privacy_document_page, 2, 2)
        val close = context.getString(com.pulse.bluetoothdisable.R.string.privacy_close)
        val title = context.getString(com.pulse.bluetoothdisable.R.string.privacy_policy)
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
                        renderPolicy(file)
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
        compose.onNodeWithContentDescription(lastPage).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("200%").performClick()
        compose.onNodeWithText("100%").assertIsDisplayed()
        compose.onNodeWithText(title).assertDoesNotExist()
        compose.onNodeWithText(close).assertDoesNotExist()
        compose.onNodeWithContentDescription(close).assertIsDisplayed().performClick()
        assertTrue(closed.get())
    }
}
