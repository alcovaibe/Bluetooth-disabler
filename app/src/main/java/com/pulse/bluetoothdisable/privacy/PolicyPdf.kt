package com.pulse.bluetoothdisable.privacy

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlin.math.sqrt

/** Immutable policy edition. Digests come from the APK or a verified manifest. */
internal data class PolicyPdf(val language: String, val size: Int, val sha256: String, val edition: Int = EDITION) {
    companion object {
        const val EDITION = 4
        const val PREFS = "privacy_policy"
        const val AVAILABLE = "available_edition"
        const val VIEWED = "viewed_edition"
        val ru = PolicyPdf("ru", 58826, "4683846373ee720c79e8395df2215bf10a327af7bd56bf331dfcd68a6acd637c")
        val en = PolicyPdf("en", 49270, "a0ead3cc9b034fef1649ec5e115926a804d9328802d8c0caaf55b6916944ece5")
        fun forLanguage(language: String) = if (language == "ru") ru else en
    }

    private fun verified(bytes: ByteArray): Boolean {
        if ((bytes.size != size) || (!bytes.take(5).toByteArray().contentEquals("%PDF-".toByteArray()))) return false
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } == sha256
    }

    fun cached(cache: File): File? = File(cache, "policy-$sha256.pdf").takeIf {
        it.length() == size.toLong() && verified(it.readBytes())
    }

    fun load(cache: File, transport: PrivacyTransport, bundled: (() -> ByteArray)? = null): File {
        cached(cache)?.let { return it }
        val bytes = try {
            download(transport)
        } catch (failure: IOException) {
            // A missing deployment or offline first launch must not hide this edition.
            val local = bundled?.invoke() ?: throw failure
            if (!verified(local)) throw IOException("Bundled policy integrity", failure)
            local
        }
        return store(cache, bytes)
    }

    fun store(cache: File, bytes: ByteArray): File {
        if (!verified(bytes)) throw IOException("Policy integrity")
        val target = File(cache, "policy-$sha256.pdf")
        val tmp = File.createTempFile("policy-", ".part", cache)
        try {
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        return target
    }

    private fun download(transport: PrivacyTransport): ByteArray {
        val uri = URI("${PublicSiteUrls.ORIGIN}/privacy/$language/policy-v$edition-print.pdf")
        return transport[uri].use { reply ->
            if (reply.code() != 200 || reply.header("Content-Type")?.substringBefore(';')?.trim() != "application/pdf")
                throw IOException("Unexpected policy response")
            reply.header("Content-Length")?.let { if (it.toLongOrNull() != size.toLong()) throw IOException("Policy length") }
            reply.body().use { input ->
                val data = ByteArray(size)
                java.io.DataInputStream(input).readFully(data)
                if (input.read() != -1 || !verified(data)) throw IOException("Policy integrity")
                data
            }
        }
    }
}

/** Bound memory across the entire verified edition as well as each rendered page. */
internal fun renderPolicy(file: File): List<Bitmap> {
    val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
    return renderer.use {
        val count = it.pageCount
        require(count in 1..8)
        val pixelBudget = minOf(2_000_000.0, 6_000_000.0 / count)
        List(count) { index ->
            renderer.openPage(index).use { page ->
                val w = page.width
                val h = page.height
                require(w > 0 && h > 0)
                val scale = minOf(1.5, sqrt(pixelBudget / (w.toDouble() * h)), 4096.0 / maxOf(w, h))
                val bitmap = Bitmap.createBitmap(
                    maxOf(1, (w * scale).toInt()),
                    maxOf(1, (h * scale).toInt()),
                    Bitmap.Config.ARGB_8888,
                )
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }
}
