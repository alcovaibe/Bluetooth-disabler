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

/** Immutable policy edition. The expected bytes travel with the signed APK. */
internal data class PolicyPdf(val language: String, val size: Int, val sha256: String) {
    companion object {
        const val EDITION = 2
        const val PREFS = "privacy_policy"
        const val VIEWED = "viewed_edition"
        val ru = PolicyPdf("ru", 53699, "e4b6474b3d3014e0d39fcc98e02e28e61cc4f348f6916aaeeeb18b3700cc68a3")
        val en = PolicyPdf("en", 46321, "7f23281b88eb2b1fd02ff80b0ce76d74517d49e7d77f67abb39d1e973ef029df")
        fun forLanguage(language: String) = if (language == "ru") ru else en
    }

    private fun verified(bytes: ByteArray): Boolean {
        if (bytes.size != size || !bytes.take(5).toByteArray().contentEquals("%PDF-".toByteArray())) return false
        return MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } == sha256
    }

    fun load(cache: File, transport: PrivacyTransport): File {
        val target = File(cache, "policy-$sha256.pdf")
        if (target.length() == size.toLong() && verified(target.readBytes())) return target
        val uri = URI("${PublicSiteUrls.ORIGIN}/privacy/$language/policy-v${EDITION}.pdf")
        val bytes = transport.get(uri).use { reply ->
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
        val tmp = File.createTempFile("policy-", ".part", cache)
        try {
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        return target
    }
}

/** CRYONUM PdfRenderBudget and native renderer, scoped to the pinned one-page policy. */
internal fun renderPolicy(file: File): Bitmap {
    val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    val renderer = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
    return renderer.use {
        require(it.pageCount == 1)
        it.openPage(0).use { page ->
            val w = page.width
            val h = page.height
            require(w > 0 && h > 0)
            val scale = minOf(1.5, sqrt(2_000_000.0 / (w.toDouble() * h)), 4096.0 / maxOf(w, h))
            Bitmap.createBitmap(maxOf(1, (w * scale).toInt()), maxOf(1, (h * scale).toInt()), Bitmap.Config.ARGB_8888).also { bitmap ->
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            }
        }
    }
}
