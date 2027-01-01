package com.pulse.bluetoothdisable.removal

import android.content.Context
import android.content.ContextWrapper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.UUID

class AndroidRemovalJournalInstrumentedTest {
    @Test
    fun storageSupportsAtomicReplacementSyncAndReopen() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val directory = Files.createTempDirectory(app.noBackupFilesDir.toPath(), "journal-test-").toFile()
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            val first = RemovalEvent(UUID.randomUUID().toString(), RemovalStep.DIAGNOSTICS)
            val second = first.copy(step = RemovalStep.FAILED_BEFORE_REMOVAL, policy = OwnerPolicy.BLUETOOTH)
            AndroidRemovalJournal(isolated).append(first)
            AndroidRemovalJournal(isolated).append(second)
            assertEquals(listOf(first, second), RemovalEventFile(directory) {}.read())
        } finally {
            directory.deleteRecursively()
        }
    }
}
