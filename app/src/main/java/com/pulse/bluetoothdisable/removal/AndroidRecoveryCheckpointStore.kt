package com.pulse.bluetoothdisable.removal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.system.Os
import android.system.OsConstants
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Device-local HMAC; no authorization token, credential, domain or personal content is persisted. */
internal class AndroidRecoveryCheckpointStore(context: Context) : RecoveryCheckpointStore {
    private val app = context.applicationContext

    private val file = RecoveryCheckpointFile(app.noBackupFilesDir, ::sign) { directory ->
        val fd = Os.open(directory.path, OsConstants.O_RDONLY, 0)
        try {
            Os.fsync(fd)
        } finally {
            Os.close(fd)
        }
    }

    override fun read(): RecoveryCheckpoint? = file.read()
    override fun replace(expected: RecoveryCheckpoint?, next: RecoveryCheckpoint?) = file.replace(expected, next)

    private fun sign(payload: ByteArray, create: Boolean): ByteArray {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        val existing = store.getKey(ALIAS, null)
        val key = if (existing != null) {
            check(existing is SecretKey)
            existing
        } else {
            // No new key may make existing records appear valid.
            check(create && !store.containsAlias(ALIAS))
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, PROVIDER).run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setDigests(KeyProperties.DIGEST_SHA256).build())
                generateKey()
            }
        }
        return Mac.getInstance("HmacSHA256").run {
            init(key)
            update("BluetoothDisable/OwnerRemovalCheckpoint/v1".toByteArray(Charsets.US_ASCII))
            doFinal(payload)
        }
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "bluetooth_disabler_owner_recovery_v1"
    }
}
