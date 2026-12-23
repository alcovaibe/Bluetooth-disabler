package com.pulse.bluetoothdisable.faq

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.pulse.bluetoothdisable.ui.TroubleshootingQuestion
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.UUID
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** No APK-wide credentials. Every request proves possession of a fresh attested key. */
internal class FaqConfigClient {
    suspend fun fetch(language: String): List<TroubleshootingQuestion>? = withContext(Dispatchers.IO) {
        // A failure is never interpreted as an enabled module.
        try {
            fetchBlocking(language)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchBlocking(language: String): List<TroubleshootingQuestion>? {
        val token = post("challenge", JSONObject(), 1024).get("challenge") as? String
            ?: throw IOException("Invalid challenge")
        require(token.matches(Regex("^[A-Za-z0-9_-]{96}$")))
        val challenge = Base64.decode(token, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        require(challenge.size == 72)
        val alias = "faq-attestation-" + UUID.randomUUID()
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        try {
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            generator.initialize(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setAttestationChallenge(challenge)
                    .build(),
            )
            val pair = generator.generateKeyPair()
            val certificates = keyStore.getCertificateChain(alias)
                ?: throw IOException("Attestation unavailable")
            require(certificates.size in 2..8)
            val chain = JSONArray()
            certificates.forEach { certificate ->
                require(certificate.encoded.size <= 8192)
                chain.put(Base64.encodeToString(certificate.encoded, Base64.NO_WRAP))
            }
            val signature = Signature.getInstance("SHA256withECDSA").run {
                initSign(pair.private)
                update(challenge)
                sign()
            }
            val proof = JSONObject()
                .put("challenge", token)
                .put("chain", chain)
                .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
            return parseFaqConfig(post("config", proof, MAX_CONFIG), language)
        } finally {
            // Fresh key only; no long-term app identifier or private key export.
            keyStore.deleteEntry(alias)
        }
    }

    private fun post(path: String, payload: JSONObject, limit: Int): JSONObject {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= 64 * 1024)
        val connection = URL(ENDPOINT + path).openConnection() as HttpsURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Cache-Control", "no-store")
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { it.write(bytes) }
            if (connection.responseCode != 200) throw IOException("FAQ unavailable")
            require(connection.contentType?.substringBefore(';')?.trim()
                ?.equals("application/json", ignoreCase = true) == true)
            require(connection.contentLength <= limit)
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= limit)
                    output.write(buffer, 0, count)
                }
            }
            return JSONObject(output.toString("UTF-8"))
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val ENDPOINT = "https://bluetoothdisable.app/api/troubleshooting/v1/"
        private const val MAX_CONFIG = 128 * 1024
    }
}

/** Strictly validate the same bounded contract on both sides. */
internal fun parseFaqConfig(json: JSONObject, language: String): List<TroubleshootingQuestion>? {
    require(json.get("schemaVersion") == 1)
    val revision = json.get("revision")
    require((revision is Int && revision >= 0) || (revision is Long && revision in 0..9007199254740991L))
    val enabled = json.get("enabled") as? Boolean ?: error("Invalid flag")
    val array = json.getJSONArray("questions")
    require(array.length() <= 100)
    if (!enabled) return null
    val ids = mutableSetOf<String>()
    val locale = if (language == "ru") "ru" else "en"
    return buildList {
        for (index in 0 until array.length()) {
            val q = array.getJSONObject(index)
            val id = q.get("id") as? String ?: error("Invalid id")
            require(id.matches(Regex("^[a-zA-Z0-9_-]{1,64}$")) && ids.add(id))
            val visible = q.get("visible") as? Boolean ?: error("Invalid visibility")
            val translations = listOf("ru", "en").associateWith { lang ->
                val t = q.getJSONObject(lang)
                val question = t.get("question") as? String ?: error("Invalid question")
                val answer = t.get("answer") as? String ?: error("Invalid answer")
                require(question.isNotBlank() && question.length <= 300)
                require(answer.isNotBlank() && answer.length <= 4000)
                TroubleshootingQuestion(id, question, answer)
            }
            if (visible) add(translations.getValue(locale))
        }
    }
}
