package com.pulse.bluetoothdisable.removal.handlers

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.domainblocker.DomainRule
import com.pulse.bluetoothdisable.domainblocker.DomainSettings
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class AndroidDetailedCheckpointInstrumentedTest {
    @Test fun encryptedKeystoreCheckpointOnIsolatedStorage() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = Files.createTempDirectory(app.noBackupFilesDir.toPath(), "owner-detail-test-").toFile()
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            val details = OwnerPolicy.entries.associateWith { policy ->
                when (policy) {
                    OwnerPolicy.CHROME -> ChromeDetail(DomainSettings(rules = listOf(DomainRule("private.example"))),
                        ChromeBlocklist(BlocklistFormat.ABSENT, emptyList()), "a".repeat(64))
                    OwnerPolicy.COVER -> CoverDetail(null, null, null, null, LauncherStyle.entries.associateWith { AliasState.DEFAULT })
                    OwnerPolicy.MICROPHONE -> MicrophoneDetail(RestrictionDetail(policy, PolicyState.INACTIVE, OwnedScope.NONE), null, null, null)
                    OwnerPolicy.BLUETOOTH_GRANT -> BluetoothGrantDetail(PolicyState.INACTIVE, false)
                    else -> RestrictionDetail(policy, PolicyState.INACTIVE, OwnedScope.NONE)
                }
            }
            val record = DetailedCheckpoint(UUID.randomUUID().toString(), DetailedPolicyInventory(details))
            val store = AndroidDetailedCheckpointStore(isolated)
            assertFalse(DetailedCheckpointFile.hasArtifacts(directory))
            store.replace(null, record)
            assertTrue(DetailedCheckpointFile.hasArtifacts(directory))
            assertEquals(record, AndroidDetailedCheckpointStore(isolated).read())
            val path = File(directory, DetailedCheckpointFile.FILE_NAME)
            val original = path.readBytes()
            assertFalse(original.toString(Charsets.ISO_8859_1).contains("private.example"))
            path.writeBytes(original.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() })
            assertTrue(runCatching { AndroidDetailedCheckpointStore(isolated).read() }.isFailure)
            assertTrue(DetailedCheckpointFile.hasArtifacts(directory))
            path.writeBytes(original)
            store.replace(record, null)
            assertNull(store.read())
            assertFalse(DetailedCheckpointFile.hasArtifacts(directory))
        } finally {
            directory.deleteRecursively()
        }
    }
}
