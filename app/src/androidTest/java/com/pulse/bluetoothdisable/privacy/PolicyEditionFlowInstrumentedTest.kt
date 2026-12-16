package com.pulse.bluetoothdisable.privacy

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class PolicyEditionFlowInstrumentedTest {
    @Test fun signedEditionFourToFiveAndRollbackWithExplicitAcceptance() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val root = File(app.cacheDir, "policy-flow-" + java.util.UUID.randomUUID()).apply { mkdirs() }
        val prefName = "policy-flow-" + root.name
        val state = app.getSharedPreferences(prefName, Context.MODE_PRIVATE)
        val context = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = state
            override fun getNoBackupFilesDir(): File = root
        }
        val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val pin = Base64.getEncoder().encodeToString(keys.public.encoded)
        val encoder = Base64.getUrlEncoder().withoutPadding()
        fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        fun pdf(lang: String, edition: Int) = app.assets.open("privacy/$lang.pdf").use { it.readBytes() } +
            ("\n% test edition $edition\n").toByteArray()
        fun manifest(edition: Int, ru: ByteArray, en: ByteArray): String {
            val payload = "bluetoothdisable-policy-v2|$edition|$edition|$edition.0|1|1|${ru.size}|${digest(ru)}|${en.size}|${digest(en)}".toByteArray()
            val signature = Signature.getInstance("SHA256withECDSA").run {
                initSign(keys.private); update(payload); sign()
            }
            return """{"payload":"${encoder.encodeToString(payload)}","signature":"${encoder.encodeToString(signature)}"}"""
        }
        fun transport(edition: Int, ru: ByteArray, en: ByteArray) = object : PrivacyTransport {
            override fun get(uri: URI): PrivacyTransport.Reply {
                val bytes = when (uri.toString()) {
                    "${PublicSiteUrls.ORIGIN}/privacy/ru/policy-v$edition-print.pdf" -> ru
                    "${PublicSiteUrls.ORIGIN}/privacy/en/policy-v$edition-print.pdf" -> en
                    else -> throw IOException("Unexpected URL: $uri")
                }
                return object : PrivacyTransport.Reply {
                    override fun code() = 200
                    override fun header(name: String?) = when (name) {
                        "Content-Type" -> "application/pdf"
                        "Content-Length" -> bytes.size.toString()
                        else -> null
                    }
                    override fun body() = ByteArrayInputStream(bytes)
                    override fun close() {}
                }
            }
            override fun close() {}
        }
        fun read(edition: Int, lang: String) {
            val rendered = PolicyUpdates.openVerified(context, lang, root, pin)
            try {
                assertEquals(edition, rendered.edition)
                assertFalse(rendered.pages.isEmpty())
            } finally { rendered.pages.forEach { it.recycle() } }
        }
        try {
            // Merely opening the bundled policy does not accept it.
            read(4, "ru")
            assertEquals(0, PolicyManager.accepted(context))
            assertTrue(PolicyManager.recordAcceptance(context, 4))
            val ru = pdf("ru", 5)
            val en = pdf("en", 5)
            val signed = manifest(5, ru, en)
            assertTrue(PolicyUpdates.activate(context, signed, pin, transport(5, ru, en)))
            assertEquals(5, PolicyManager.available(context))
            assertEquals(4, PolicyManager.accepted(context))
            assertTrue(PolicyManager.needsAcceptance(4, 5))
            read(5, "ru"); read(5, "en")
            assertFalse(PolicyManager.recordAcceptance(context, 4))
            assertTrue(PolicyManager.recordAcceptance(context, 5))
            assertFalse(PolicyManager.needsAcceptance(5, 5))

            // A corrupted second translation cannot activate a new edition.
            val ru6 = pdf("ru", 6); val en6 = pdf("en", 6)
            assertThrows(IOException::class.java) {
                PolicyUpdates.activate(context, manifest(6, ru6, en6), pin, transport(6, ru6, en6.clone().apply { this[lastIndex] = 0 }))
            }
            assertEquals(5, PolicyManager.available(context))
            read(5, "en")
            assertThrows(IllegalArgumentException::class.java) {
                val ru4 = app.assets.open("privacy/ru.pdf").use { it.readBytes() }
                val en4 = app.assets.open("privacy/en.pdf").use { it.readBytes() }
                PolicyUpdates.activate(context, manifest(4, ru4, en4), pin, transport(4, ru4, en4))
            }
            assertEquals(5, PolicyManager.accepted(context))
            // Loss of the remote cache must never masquerade as an accepted new version.
            File(root, "policies").deleteRecursively()
            read(4, "en")
            assertEquals(5, PolicyManager.available(context))
            assertFalse(PolicyManager.recordAcceptance(context, 4))
        } finally {
            state.edit().clear().commit()
            app.deleteSharedPreferences(prefName)
            root.deleteRecursively()
        }
    }
}
