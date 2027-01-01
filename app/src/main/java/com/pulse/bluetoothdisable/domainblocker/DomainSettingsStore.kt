package com.pulse.bluetoothdisable.domainblocker

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import java.io.File
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONArray
import org.json.JSONObject

/** Device-local, authenticated encryption; excluded from backup and migration. */
internal class DomainSettingsStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "domain_blocker_v1.json"))
    private val alias = "bluetooth_disabler_domain_blocker_v1"

    private fun keyStore() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun existingKey() = keyStore().getKey(alias, null) as? SecretKey
    private fun keyForWrite(): SecretKey = existingKey() ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build())
        generateKey()
    }

    fun read(): DomainSettings {
        val bytes = try {
            file.readFully()
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists()) throw error
            return DomainSettings()
        }
        return decode(bytes)
    }

    /** AtomicFile.openRead can repair interrupted writes. Diagnostics must leave them untouched. */
    fun inspect(): DomainSettings {
        val base = file.baseFile.toPath()
        check(Files.notExists(base.resolveSibling("${base.fileName}.bak"), NOFOLLOW_LINKS))
        check(Files.notExists(base.resolveSibling("${base.fileName}.new"), NOFOLLOW_LINKS))
        if (Files.notExists(base, NOFOLLOW_LINKS)) return DomainSettings()
        check(Files.isRegularFile(base, NOFOLLOW_LINKS))
        return decode(Files.readAllBytes(base))
    }

    private fun decode(bytes: ByteArray): DomainSettings {
        val envelope = JSONObject(String(bytes, Charsets.UTF_8))
        require(envelope.getInt("version") == 1)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, checkNotNull(existingKey()),
            GCMParameterSpec(128, Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)))
        val json = JSONObject(String(cipher.doFinal(Base64.decode(envelope.getString("data"), Base64.NO_WRAP)), Charsets.UTF_8))
        val rules = json.getJSONArray("rules")
        val owned = json.getJSONArray("owned")
        return DomainSettings(
            enabled = json.getBoolean("enabled"),
            rules = List(rules.length()) { index ->
                rules.getJSONObject(index).let { DomainRule(it.getString("domain"), it.getBoolean("enabled")) }
            },
            owned = List(owned.length()) { owned.getString(it) }.toSet(),
            createdKey = json.getBoolean("createdKey"),
        )
    }

    fun write(settings: DomainSettings) {
        val json = JSONObject().apply {
            put("enabled", settings.enabled)
            put("rules", JSONArray().apply {
                settings.rules.forEach { rule -> put(JSONObject().put("domain", rule.domain).put("enabled", rule.enabled)) }
            })
            put("owned", JSONArray(settings.owned.toList()))
            put("createdKey", settings.createdKey)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keyForWrite())
        val envelope = JSONObject().put("version", 1)
            .put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .put("data", Base64.encodeToString(cipher.doFinal(json.toString().toByteArray(Charsets.UTF_8)), Base64.NO_WRAP))
        val stream = file.startWrite()
        try {
            stream.write(envelope.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        // AtomicFile can log certain I/O failures instead of throwing; never change DPM without a verified journal.
        check(read() == settings)
    }
}
