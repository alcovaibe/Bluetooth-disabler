package com.pulse.bluetoothdisable.removal.handlers

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import android.system.OsConstants
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Dedicated device-local authenticated encryption. Never store authorization material. */
internal class AndroidDetailedCheckpointStore(context: Context) : DetailedCheckpointStore {
    private val app = context.applicationContext
    private val file = DetailedCheckpointFile(app.noBackupFilesDir, ::seal, ::open) { directory ->
        val fd = Os.open(directory.path, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }

    override fun read() = file.read()
    override fun replace(expected: DetailedCheckpoint?, next: DetailedCheckpoint?) = file.replace(expected, next)

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        val existing = store.getKey(ALIAS, null)
        if (existing != null) {
            check(existing is SecretKey)
            return existing
        }
        check(create && !store.containsAlias(ALIAS))
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256).build())
            generateKey()
        }
    }

    private fun seal(payload: ByteArray, create: Boolean): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, key(create))
        updateAAD(AAD)
        check(iv.size == 12)
        byteArrayOf(1) + iv + doFinal(payload)
    }

    private fun open(encrypted: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        check(encrypted.size > 29 && encrypted[0] == 1.toByte())
        init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, encrypted.copyOfRange(1, 13)))
        updateAAD(AAD)
        doFinal(encrypted, 13, encrypted.size - 13)
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "bluetooth_disabler_owner_detail_v1"
        val AAD = "BluetoothDisable/OwnerRemovalDetail/v1".toByteArray(Charsets.US_ASCII)
    }
}
