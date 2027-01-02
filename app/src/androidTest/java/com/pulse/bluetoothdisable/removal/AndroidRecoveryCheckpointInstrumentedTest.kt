package com.pulse.bluetoothdisable.removal

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class AndroidRecoveryCheckpointInstrumentedTest {
    @Test fun deviceLocalMacAtomicReadbackAndRecoveryBarrierOnIsolatedStorage() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = Files.createTempDirectory(app.noBackupFilesDir.toPath(), "owner-checkpoint-test-").toFile()
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            val initial = OwnerSnapshot(true, OwnerPolicy.entries.associateWith {
                if (it == OwnerPolicy.CAMERA) PolicyState.ACTIVE else PolicyState.INACTIVE
            })
            val checkpoint = RecoveryCheckpoint(UUID.randomUUID().toString(), initial)
            val store = AndroidRecoveryCheckpointStore(isolated)
            assertFalse(RecoveryCheckpointFile.hasArtifacts(directory))
            assertNull(store.read())
            store.replace(null, checkpoint)
            assertTrue(RecoveryCheckpointFile.hasArtifacts(directory))
            val intent = checkpoint.copy(intent = RecoveryIntent(RecoveryMutation.RELEASE, OwnerPolicy.CAMERA))
            AndroidRecoveryCheckpointStore(isolated).replace(checkpoint, intent)
            assertEquals(intent, AndroidRecoveryCheckpointStore(isolated).read())
            val path = File(directory, RecoveryCheckpointFile.FILE_NAME)
            val original = path.readBytes()
            path.writeBytes(original.copyOf().apply { this[0] = (this[0].toInt() xor 1).toByte() })
            assertTrue(runCatching { AndroidRecoveryCheckpointStore(isolated).read() }.isFailure)
            assertTrue(RecoveryCheckpointFile.hasArtifacts(directory))
            path.writeBytes(original)
            AndroidRecoveryCheckpointStore(isolated).replace(intent, null)
            assertNull(store.read())
            assertFalse(RecoveryCheckpointFile.hasArtifacts(directory))
        } finally {
            directory.deleteRecursively()
        }
    }
}
