package com.pulse.bluetoothdisable.privacy

import android.content.Context
import android.graphics.Bitmap
import java.io.DataInputStream
import java.io.File
import java.net.URI
import java.util.concurrent.atomic.AtomicBoolean

internal data class RenderedPolicy(val edition: Int, val pages: List<Bitmap>)

internal object PolicyUpdates {
    // Base64 X.509 SPKI. A build without a pin is strictly local.
    private const val PIN = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAExd8w02U2o3hxWQYpUpBjYmmqn37JLJbttyJpPABEnDV4L29SdpLZvMnWx9CDauEfvHe9ooBrw8/+nfbxgNeY/g=="
    private const val SIGNED = "signed_manifest"
    private const val NEXT = "next_policy_check"
    const val REVISION = "last_verified_manifest_revision"
    const val REACCEPT = "policy_requires_reaccept"
    const val NOTIFY = "policy_notification_enabled"
    const val NAME = "policy_version_name"
    private const val HOUR = 3600000L
    private const val WEEK = 168 * HOUR
    private val checking = AtomicBoolean()
    private val cacheLock = Any()
    private fun <T> withPolicyLock(action: () -> T): T = synchronized(cacheLock, action)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PolicyPdf.PREFS, Context.MODE_PRIVATE)

    private fun directory(context: Context) =
        File(context.noBackupFilesDir, "policies").apply { mkdirs() }

    private fun PolicyManifest.documents() = listOf(
        PolicyPdf("ru", ruSize, ruHash, edition),
        PolicyPdf("en", enSize, enHash, edition),
    )

    private fun active(context: Context, pin: String): PolicyManifest? {
        val signed = prefs(context).getString(SIGNED, null) ?: return null
        val manifest = PolicyManifest.verify(signed, pin)
        if (manifest.edition < PolicyPdf.EDITION) return null // Newer bundled APK supersedes older cache.
        require(manifest.edition == prefs(context).getInt(PolicyPdf.AVAILABLE, 0))
        return manifest
    }

    internal fun fetch(transport: PrivacyTransport): String =
        transport.get(URI("${PublicSiteUrls.ORIGIN}/privacy/manifest.json")).use { reply ->
            require(reply.code() == 200 && reply.header("Content-Type")?.substringBefore(';')?.trim() == "application/json")
            val input = DataInputStream(reply.body())
            val bytes = ByteArray(PolicyManifest.LIMIT + 1)
            var count = 0
            while (count < bytes.size) {
                val n = input.read(bytes, count, bytes.size - count)
                if (n < 0) break
                count += n
            }
            require(count in 1..PolicyManifest.LIMIT)
            String(bytes, 0, count, Charsets.US_ASCII)
        }

    // Only the normal public launcher may access the remote policy service.
    fun check(context: Context, retry: Boolean = false): Boolean {
        if (!PolicyManager.publicBuild() || !PolicyManager.normalLauncher(context)) return true
        if (PIN.isEmpty() || !checking.compareAndSet(false, true)) return true
        try {
            val state = prefs(context)
            val now = System.currentTimeMillis()
            if (!retry && state.getLong(NEXT, 0) - now in 1L..WEEK) return true
            state.edit().putLong(NEXT, now + HOUR).apply()
            OkHttpPrivacyTransport().use { transport ->
                return activate(context, fetch(transport), PIN, transport, now) {
                    PolicyManager.normalLauncher(context)
                }
            }
        } catch (_: Exception) {
            return false
        } finally {
            checking.set(false)
        }
    }

    /** The production caller supplies the pinned key; tests use an isolated disposable signer. */
    internal fun activate(
        context: Context, json: String, pin: String, transport: PrivacyTransport,
        now: Long = System.currentTimeMillis(), canProceed: () -> Boolean = { true },
    ): Boolean {
        val state = prefs(context)
        val current = withPolicyLock { runCatching { active(context, pin) }.getOrNull() }
        val candidate = PolicyManifest.verify(json, pin)
        require(candidate.edition >= maxOf(PolicyPdf.EDITION, state.getInt(PolicyPdf.AVAILABLE, 0)))
        require(candidate.revision >= state.getInt(REVISION, 0))
        if (current != null) require(candidate.canReplace(current))
        if (!canProceed()) return false
        val edit = state.edit().putLong(NEXT, now + WEEK)
            .putString(SIGNED, json).putInt(PolicyPdf.AVAILABLE, candidate.edition)
            .putInt(REVISION, candidate.revision).putBoolean(REACCEPT, candidate.requiresReaccept)
            .putBoolean(NOTIFY, candidate.notificationEnabled).putString(NAME, candidate.versionName)
        if (candidate.edition == PolicyPdf.EDITION) {
            require(candidate.documents() == listOf(PolicyPdf.ru, PolicyPdf.en))
            return withPolicyLock { canProceed() && edit.commit() }
        }
        val dir = directory(context)
        val files = candidate.documents().map { document ->
            if (!canProceed()) return false
            document.load(dir, transport).also { file ->
                renderPolicy(file).forEach { it.recycle() }
            }
        }
        return withPolicyLock {
            if (!canProceed() || !edit.commit()) return@withPolicyLock false
            dir.listFiles()?.filter { it !in files }?.forEach { it.delete() }
            true
        }
    }

    private fun openRemote(context: Context, language: String, pin: String): RenderedPolicy? = withPolicyLock {
        val remote = active(context, pin)?.takeIf { it.edition > PolicyPdf.EDITION }
            ?.documents()?.first { it.language == language }
        if (remote == null) {
            require(PolicyManager.available(context) == PolicyPdf.EDITION)
            return@withPolicyLock null
        }
        val file = requireNotNull(remote.cached(directory(context)))
        RenderedPolicy(remote.edition, renderPolicy(file))
    }

    fun open(context: Context, language: String, cache: File): RenderedPolicy =
        openVerified(context, language, cache, PIN, repair = true)

    internal fun openVerified(context: Context, language: String, cache: File, pin: String, repair: Boolean = false): RenderedPolicy {
        val bundled = PolicyPdf.forLanguage(language)
        try {
            openRemote(context, bundled.language, pin)?.let { return it }
        } catch (_: Exception) {
            prefs(context).edit().remove(NEXT).apply()
            // Never fetch for a hidden/cover launcher. The bundled copy stays readable.
            if (repair && PolicyManager.publicBuild() && PolicyManager.normalLauncher(context)) {
                check(context)
                runCatching { openRemote(context, bundled.language, pin) }.getOrNull()?.let { return it }
            }
        }
        val file = bundled.store(cache, context.assets.open("privacy/${bundled.language}.pdf").use { it.readBytes() })
        return RenderedPolicy(bundled.edition, renderPolicy(file))
    }
}
