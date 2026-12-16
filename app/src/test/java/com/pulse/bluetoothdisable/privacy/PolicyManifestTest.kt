package com.pulse.bluetoothdisable.privacy

import org.junit.Assert.*
import org.junit.Test

class PolicyManifestTest {
    // Produced by the website signer with a disposable P-256 key.
    private val pin = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEb3O6ZncDURvg4/sKrrPpu8Xqx++BszATdpfrmzJFkKuHVNvglbKF2GKpSJa536UIb+D76bgZ5SHgO9rraVDMLA=="
    private val v4 = """{"payload":"Ymx1ZXRvb3RoZGlzYWJsZS1wb2xpY3ktdjF8NHw1ODgyNnw0NjgzODQ2MzczZWU3MjBjNzllODM5NWRmMjIxNWJmMTBhMzI3YWY3YmQ1NmJmMzMxZGZjZDY4YTZhY2Q2MzdjfDQ5MjcwfGEwZWFkM2NjOWIwMzRmZWYxNjQ5ZWM1ZTExNTkyNmE4MDRkOTMyODgwMmQ4YzBjYWFmNTViNjkxNjk0NGVjZTU","signature":"MEUCIFsD_dIHWMX19hv67dc-0LAgol317eIJBwodn377m379AiEAis8A6u_87A1j-LLjryZS9tusm6Bwz2C8utR_vEuVydA"}"""
    private val v5 = """{"payload":"Ymx1ZXRvb3RoZGlzYWJsZS1wb2xpY3ktdjF8NXw1ODgyNnw0NjgzODQ2MzczZWU3MjBjNzllODM5NWRmMjIxNWJmMTBhMzI3YWY3YmQ1NmJmMzMxZGZjZDY4YTZhY2Q2MzdjfDQ5MjcwfGEwZWFkM2NjOWIwMzRmZWYxNjQ5ZWM1ZTExNTkyNmE4MDRkOTMyODgwMmQ4YzBjYWFmNTViNjkxNjk0NGVjZTU","signature":"MEQCIF1t_e58SqfXOl4-3OcCjNXU4-UAvirPVGSqNM4mZ7GJAiBZbb6LktTUyP_9e0dKS4JprjjON-AgHG2YTVYfjVaBvQ"}"""
    private val altered = """{"payload":"Ymx1ZXRvb3RoZGlzYWJsZS1wb2xpY3ktdjF8NHw1ODgyNXw0NjgzODQ2MzczZWU3MjBjNzllODM5NWRmMjIxNWJmMTBhMzI3YWY3YmQ1NmJmMzMxZGZjZDY4YTZhY2Q2MzdjfDQ5MjcwfGEwZWFkM2NjOWIwMzRmZWYxNjQ5ZWM1ZTExNTkyNmE4MDRkOTMyODgwMmQ4YzBjYWFmNTViNjkxNjk0NGVjZTU","signature":"MEQCIAvnV3w0FAACcE57rX3vUeLu280S_u7asDzOUqEy_1-oAiB3xOJSmBZG4H2Ekrl9PU9NQif4RQw8QUZ3H5H7aZUdPw"}"""

    @Test fun signedEditionsAreImmutableAndMonotonic() {
        val original = PolicyManifest.verify(v4, pin)
        val newer = PolicyManifest.verify(v5, pin)
        assertEquals(PolicyPdf.ru.sha256, original.ruHash)
        assertEquals(PolicyPdf.en.sha256, original.enHash)
        assertTrue(original.canReplace(original))
        assertTrue(newer.canReplace(original))
        assertFalse(original.canReplace(newer))
        assertFalse(PolicyManifest.verify(altered, pin).canReplace(original))
        assertThrows(Exception::class.java) { PolicyManifest.verify(v4.dropLast(1), pin) }
        assertThrows(Exception::class.java) { PolicyManifest.verify(v4.replaceRange(15, 17, "zz"), pin) }
        assertThrows(Exception::class.java) { PolicyManifest.verify(v4, "") }
    }

    @Test fun v2FlagsAndRevisionAreSigned() {
        val pair = java.security.KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
        val key = java.util.Base64.getEncoder().encodeToString(pair.public.encoded)
        fun signed(revision: Int, notify: Int, accept: Int): PolicyManifest {
            val payload = "bluetoothdisable-policy-v2|4|$revision|4.0|$notify|$accept|${PolicyPdf.ru.size}|${PolicyPdf.ru.sha256}|${PolicyPdf.en.size}|${PolicyPdf.en.sha256}".toByteArray()
            val sig = java.security.Signature.getInstance("SHA256withECDSA").run {
                initSign(pair.private); update(payload); sign()
            }
            val enc = java.util.Base64.getUrlEncoder().withoutPadding()
            return PolicyManifest.verify("""{"payload":"${enc.encodeToString(payload)}","signature":"${enc.encodeToString(sig)}"}""", key)
        }
        val original = signed(4, 1, 1)
        val changed = signed(5, 0, 0)
        assertFalse(changed.notificationEnabled)
        assertFalse(changed.requiresReaccept)
        assertTrue(changed.canReplace(original))
        assertFalse(original.canReplace(changed))
        assertFalse(signed(4, 0, 0).canReplace(original))
    }

    @Test fun boundedJsonOnly() {
        val url = "https://bluetoothdisable.app/privacy/manifest.json"
        val client = FakePrivacyTransport()
        client.add(url, 200, "application/json; charset=utf-8", v4)
        assertEquals(v4, PolicyUpdates.fetch(client))
        for ((status, type, body) in listOf(
            Triple(302, "application/json", v4),
            Triple(200, "text/html", v4),
            Triple(200, "application/json", "x".repeat(2049)),
        )) {
            client.add(url, status, type, body)
            assertThrows(IllegalArgumentException::class.java) { PolicyUpdates.fetch(client) }
        }
    }
}
