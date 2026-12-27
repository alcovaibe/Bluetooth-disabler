package com.pulse.bluetoothdisable.provisioning

import android.content.Context
import android.graphics.BitmapFactory
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.updates.UpdateUrls
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Authenticator
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import org.json.JSONObject

internal data class PublishedQr(val tag: String, val png: ByteArray)

internal object QrReleaseSource {
    private const val REPO = "alcovaibe/Bluetooth-disabler"
    private const val ASSET = "bluetooth-disable-device-owner-qr.png"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"
    private const val MAX_PNG = 256 * 1024
    private const val MAX_JSON = 256 * 1024
    private val tagPattern = Regex("v" + UpdateUrls.VERSION_NAME_PATTERN)
    private val hexPattern = Regex("[a-f0-9]{64}")

    internal data class Asset(val tag: String, val url: HttpUrl, val digest: String, val size: Int)

    fun bundled(context: Context): PublishedQr =
        PublishedQr("v1.6", context.resources.openRawResource(R.raw.provisioning_qr_v1_6).use { it.readBytes() })

    /** Explicit user request only: public metadata and the exact published PNG, no credentials. */
    suspend fun latest(): PublishedQr = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false)
            .cookieJar(CookieJar.NO_COOKIES).cache(null)
            .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
            .retryOnConnectionFailure(false)
            .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS).build()
        try {
            val asset = client.newCall(Request.Builder().url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Bluetooth-Disable-QR/1").build()).execute().use { response ->
                if (response.code != 200) throw IOException("Release metadata unavailable")
                val body = response.body ?: throw IOException("No release metadata")
                parseAsset(JSONObject(String(readBounded(body, MAX_JSON), Charsets.UTF_8)))
            }
            var url = asset.url
            repeat(4) {
                val response = client.newCall(Request.Builder().url(url)
                    .header("Accept", "application/octet-stream")
                    .header("User-Agent", "Bluetooth-Disable-QR/1").build()).execute()
                response.use {
                    if (it.code in listOf(301, 302, 303, 307, 308)) {
                        val target = url.resolve(it.header("Location") ?: throw IOException("Missing redirect"))
                            ?: throw IOException("Invalid redirect")
                        if (!allowedRedirect(target)) throw IOException("Untrusted redirect")
                        url = target
                    } else {
                        if (it.code != 200) throw IOException("QR unavailable")
                        val png = readBounded(it.body ?: throw IOException("Missing QR"), MAX_PNG)
                        validatePng(asset, png)
                        return@withContext PublishedQr(asset.tag, png)
                    }
                }
            }
            throw IOException("Too many redirects")
        } finally {
            client.dispatcher.cancelAll()
            client.connectionPool.evictAll()
            client.dispatcher.executorService.shutdown()
        }
    }

    internal fun allowedRedirect(url: HttpUrl): Boolean =
        url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
            url.fragment == null && url.host in setOf("release-assets.githubusercontent.com", "objects.githubusercontent.com")

    internal fun parseAsset(root: JSONObject): Asset {
        val tag = root.getString("tag_name")
        require(tagPattern.matches(tag) && !root.getBoolean("draft") && !root.getBoolean("prerelease"))
        val assets = root.getJSONArray("assets")
        val matching = (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.optString("name") == ASSET }
        val qr = matching.single()
        require(qr.getString("state") == "uploaded")
        val expectedUrl = "https://github.com/$REPO/releases/download/$tag/$ASSET"
        require(qr.getString("browser_download_url") == expectedUrl)
        val digest = qr.getString("digest")
        require(digest.startsWith("sha256:") && hexPattern.matches(digest.removePrefix("sha256:")))
        val size = qr.getInt("size")
        require(size in 1..MAX_PNG)
        return Asset(tag, expectedUrl.toHttpUrl(), digest.removePrefix("sha256:"), size)
    }

    internal fun validatePng(asset: Asset, png: ByteArray) {
        require(png.size == asset.size)
        val digest = MessageDigest.getInstance("SHA-256").digest(png).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        require(digest == asset.digest)
        require(png.size >= 24 && png.take(8) == listOf(-119, 80, 78, 71, 13, 10, 26, 10).map { it.toByte() })
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(png, 0, png.size, options)
        require(options.outMimeType == "image/png" && options.outWidth == options.outHeight &&
            options.outWidth in 128..2048)
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size)
            ?: throw IOException("Invalid QR image")
        bitmap.recycle()
    }

    private fun readBounded(body: ResponseBody, limit: Int): ByteArray {
        if (body.contentLength() > limit) throw IOException("Response too large")
        val output = ByteArrayOutputStream()
        body.byteStream().use { input ->
            val buffer = ByteArray(4096)
            while (true) {
                val count = input.read(buffer)
                if (count == -1) break
                if (output.size() + count > limit) throw IOException("Response too large")
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }
}
