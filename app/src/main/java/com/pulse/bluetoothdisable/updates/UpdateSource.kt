package com.pulse.bluetoothdisable.updates

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal data class UpdateSnapshot(val manifest: UpdateManifest, val etag: String?)

internal fun interface UpdateSource {
    suspend fun load(cached: UpdateSnapshot?): UpdateSnapshot
}

internal class InvalidUpdateResponse : IOException("Invalid update response")

/** Independent cookie-free client, not the privacy viewer or any authenticated app client. */
internal class SiteUpdateSource(internal val client: OkHttpClient = newClient()) : UpdateSource, AutoCloseable {
    private val closed = AtomicBoolean()

    override suspend fun load(cached: UpdateSnapshot?): UpdateSnapshot = coroutineScope {
        // A successful HTTP response can still be stale. Both independent hosts
        // must be checked, even if the primary responds with 200 or 304.
        val site = async { attempt(UpdateUrls.MANIFEST, cached) }
        val mirror = async {
            // The primary's ETag must never be sent to a different origin.
            attempt(UpdateUrls.MIRROR, cached?.copy(etag = null)).map { it.copy(etag = null) }
        }
        val primary = site.await()
        val secondary = mirror.await()
        val a = primary.getOrNull()
        val b = secondary.getOrNull()
        when {
            a != null && b != null -> {
                requireConsistentRelease(a.manifest, b.manifest)
                if (versionCode(a.manifest) >= versionCode(b.manifest)) a else b
            }
            a != null -> a
            b != null -> b
            // Preserve a validation failure rather than reporting it as a network error.
            else -> throw (listOfNotNull(primary.exceptionOrNull(), secondary.exceptionOrNull())
                .firstOrNull { it is InvalidUpdateResponse } ?: secondary.exceptionOrNull()
                ?: IOException("Update sources unavailable"))
        }
    }

    private suspend fun attempt(url: String, cached: UpdateSnapshot?): Result<UpdateSnapshot> =
        try {
            Result.success(fetch(url, cached))
        } catch (error: IOException) {
            // CancellationException is deliberately not caught: both HTTP calls
            // remain children of the controller's cancellable request.
            Result.failure(error)
        }

    private suspend fun fetch(url: String, cached: UpdateSnapshot?): UpdateSnapshot = suspendCancellableCoroutine { continuation ->
        if (closed.get()) {
            continuation.resumeWithException(IOException("Update client closed"))
            return@suspendCancellableCoroutine
        }
        val request = Request.Builder().url(url)
            .get().header("Accept", "application/json")
            .header("User-Agent", "Bluetooth-Disable-Updates/1")
            .header("Cache-Control", "no-cache")
            .apply { cached?.etag?.let { header("If-None-Match", it) } }.build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        if (closed.get()) call.cancel()
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
            override fun onResponse(call: Call, response: Response) {
                try {
                    val snapshot = response.use { parseResponse(it, cached) }
                    if (continuation.isActive) continuation.resume(snapshot)
                } catch (error: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(error)
                } catch (error: IllegalArgumentException) {
                    if (continuation.isActive) continuation.resumeWithException(InvalidUpdateResponse())
                }
            }
        })
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        client.dispatcher.cancelAll()
        // TLS close_notify can perform I/O even for an idle pooled connection.
        // ViewModel.onCleared runs on Main; use the client's own executor for cleanup.
        val executor = client.dispatcher.executorService
        executor.execute {
            try { client.connectionPool.evictAll() } finally { executor.shutdown() }
        }
    }

    internal companion object {
        fun newClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
            .cookieJar(CookieJar.NO_COOKIES).cache(null)
            .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
            .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS).build()

        private fun versionCode(manifest: UpdateManifest): Int = manifest.release?.versionCode ?: 0

        private fun requireConsistentRelease(a: UpdateManifest, b: UpdateManifest) {
            val left = a.release ?: return
            val right = b.release ?: return
            // Notes can legitimately change after a release edit. APK identity cannot.
            if (left.versionCode == right.versionCode &&
                (left.versionName != right.versionName || left.minSdk != right.minSdk)
            ) throw InvalidUpdateResponse()
        }

        fun parseResponse(response: Response, cached: UpdateSnapshot?): UpdateSnapshot {
            if (response.code == 304) return cached?.takeIf { it.etag != null } ?: throw InvalidUpdateResponse()
            if (response.code in 300..399) throw InvalidUpdateResponse()
            if (response.code != 200) throw IOException("Update server unavailable")
            val body = response.body ?: throw InvalidUpdateResponse()
            val type = body.contentType()
            val rawMirror = response.request.url.toString() == UpdateUrls.MIRROR && type?.type == "text" && type.subtype == "plain"
            if (type == null || (!rawMirror && (type.type != "application" || type.subtype != "json")) ||
                type.charset(Charsets.UTF_8) != Charsets.UTF_8 || body.contentLength() > UpdateManifest.MAX_BYTES
            ) throw InvalidUpdateResponse()
            val bytes = ByteArrayOutputStream()
            body.byteStream().use { input ->
                val buffer = ByteArray(2048)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (bytes.size() + count > UpdateManifest.MAX_BYTES) throw InvalidUpdateResponse()
                    bytes.write(buffer, 0, count)
                }
            }
            val manifest = try { UpdateManifest.parse(bytes.toByteArray()) } catch (_: IllegalArgumentException) {
                throw InvalidUpdateResponse()
            }
            if (cached != null) {
                if (versionCode(manifest) < versionCode(cached.manifest)) throw InvalidUpdateResponse()
                requireConsistentRelease(manifest, cached.manifest)
            }
            val etag = response.header("ETag")?.takeIf { value ->
                value.length in 2..160 && Regex("(?:W/)?\"[\\x21\\x23-\\x7e]*\"").matches(value)
            }
            return UpdateSnapshot(manifest, etag)
        }
    }
}
