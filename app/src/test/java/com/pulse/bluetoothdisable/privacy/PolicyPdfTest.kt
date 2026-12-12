package com.pulse.bluetoothdisable.privacy

import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PolicyPdfTest {
    @get:Rule val folder = TemporaryFolder()
    private val source = "%PDF-fixture"
    private val doc = PolicyPdf("ru", source.length, MessageDigest.getInstance("SHA-256")
        .digest(source.toByteArray()).joinToString("") { "%02x".format(it) })
    private val url = "https://bluetoothdisable.app/privacy/ru/policy-v4-print.pdf"

    @Test fun firstOfflineOpenVerifiesBundledBytesAndReusesCache() {
        val transport = FakePrivacyTransport().apply { failure = IOException("offline") }
        assertThrows(IOException::class.java) {
            doc.load(folder.root, transport) { "%PDF-altered".toByteArray() }
        }
        val file = doc.load(folder.root, transport) { source.toByteArray() }
        assertEquals(source, file.readText())
        assertEquals(file, doc.load(folder.root, transport) { error("cache should win") })
        assertEquals(listOf(url, url), transport.requests)
    }

    @Test fun validatesCacheAndRejectsChangedResponses() {
        val transport = FakePrivacyTransport()
        transport.add(url, 200, "application/pdf", source)
        val file = doc.load(folder.root, transport)
        assertEquals(source, file.readText())
        assertEquals(file, doc.load(folder.root, transport))
        assertEquals(listOf(url), transport.requests)
        file.writeText("%PDF-corrupt")
        for (invalid in listOf("%PDF-changed", source + "x", "short")) {
            transport.add(url, 200, "application/pdf", invalid)
            assertThrows(IOException::class.java) { doc.load(folder.root, transport) }
        }
        transport.add(url, 302, "application/pdf", source)
        assertThrows(IOException::class.java) { doc.load(folder.root, transport) }
        transport.add(url, 200, "text/html", source)
        assertThrows(IOException::class.java) { doc.load(folder.root, transport) }
    }
}
