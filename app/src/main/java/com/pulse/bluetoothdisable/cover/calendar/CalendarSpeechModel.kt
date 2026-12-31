package com.pulse.bluetoothdisable.cover.calendar

import android.content.Context
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Supplied by a future, trusted adapter. There is deliberately no built-in URL or model. */
internal data class CalendarSpeechModel(val url: HttpUrl, val bytes: Long, val sha256: String) {
    init {
        require(url.isHttps && url.username.isEmpty() && url.password.isEmpty() && url.fragment == null)
        require(bytes > 0 && sha256.matches(Regex("[a-f0-9]{64}")))
    }
}

/** Only an explicit install may contact the server. Cache lookups are always local. */
internal class CalendarSpeechModelStore(
    private val directory: File,
    private val client: OkHttpClient = defaultClient,
) {
    constructor(context: Context) : this(File(context.noBackupFilesDir, "calendar-speech"))

    suspend fun cached(model: CalendarSpeechModel): File? = withContext(Dispatchers.IO) {
        val file = File(directory, model.sha256)
        if (!file.isFile || file.length() != model.bytes) return@withContext null
        val context = currentCoroutineContext()
        file.takeIf {
            file.inputStream().use { input -> verify(model, input, checkActive = { context.ensureActive() }) }
        }
    }

    suspend fun install(model: CalendarSpeechModel, progress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        installLock.withLock {
            cached(model)?.let { return@withLock it }
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Model storage unavailable")
            // Only our private staging directory is scanned, including after process death.
            directory.listFiles { _, name -> name.startsWith("model-") && name.endsWith(".part") }
                ?.forEach { it.delete() }
            if (directory.usableSpace < model.bytes) throw IOException("Not enough free space")
            val target = File(directory, model.sha256)
            val staging = File.createTempFile("model-", ".part", directory)
            try {
                staging.outputStream().use { output ->
                    download(model, output, progress)
                    output.fd.sync()
                }
                currentCoroutineContext().ensureActive()
                Files.move(staging.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                target
            } finally {
                staging.delete()
            }
        }
    }

    private suspend fun download(model: CalendarSpeechModel, output: OutputStream, progress: (Int) -> Unit) =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(model.url).header("Accept-Encoding", "identity").build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            if (it.code != 200) throw IOException("Model unavailable")
                            val length = it.body.contentLength()
                            if (length >= 0 && length != model.bytes) throw IOException("Incorrect model size")
                            val valid = verify(model, it.body.byteStream(), output, progress) {
                                if (!continuation.isActive) throw IOException("Download cancelled")
                            }
                            if (!valid) throw IOException("Model integrity check failed")
                        }
                        if (continuation.isActive) continuation.resume(Unit)
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            })
        }

    private fun verify(
        model: CalendarSpeechModel,
        input: InputStream,
        output: OutputStream? = null,
        progress: ((Int) -> Unit)? = null,
        checkActive: () -> Unit,
    ): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var received = 0L
        var lastPercent = -1
        while (true) {
            checkActive()
            val count = input.read(buffer)
            if (count < 0) break
            if (count > model.bytes - received) return false
            received += count
            digest.update(buffer, 0, count)
            output?.write(buffer, 0, count)
            if (progress != null) {
                val percent = (100.0 * received / model.bytes).toInt()
                if (percent > lastPercent) progress(percent)
                lastPercent = percent
            }
        }
        return received == model.bytes && digest.digest().joinToString("") { "%02x".format(it) } == model.sha256
    }

    private companion object {
        val installLock = Mutex()
        val defaultClient by lazy {
            OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS).callTimeout(30, TimeUnit.MINUTES).build()
        }
    }
}
