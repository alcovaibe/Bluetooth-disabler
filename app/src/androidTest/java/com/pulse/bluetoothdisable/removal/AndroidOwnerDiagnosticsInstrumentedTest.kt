package com.pulse.bluetoothdisable.removal

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.domainblocker.DomainSettingsStore
import com.pulse.bluetoothdisable.policy.CallMicrophonePolicy
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidOwnerDiagnosticsInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    @Test fun typedRestrictionReadAcceptsOnlyBooleanEntries() {
        val restrictions = Bundle().apply {
            putBoolean("active", true)
            putBoolean("inactive", false)
        }
        assertEquals(setOf("active"), enabledOwnerRestrictionKeys(restrictions))
        assertEquals(emptySet<String>(), enabledOwnerRestrictionKeys(Bundle()))
        for (invalid in listOf(
            Bundle().apply { putString("invalid", "false") },
            Bundle().apply { putInt("invalid", 0) },
            Bundle().apply { putString("invalid", null) },
        )) {
            assertTrue(runCatching { enabledOwnerRestrictionKeys(invalid) }.isFailure)
        }
    }

    @Test fun inspectionReadsCurrentGrantsWithoutProvisioningOrGranting() {
        val dpm = app.getSystemService(DevicePolicyManager::class.java)
        val owner = dpm.isDeviceOwnerApp(app.packageName)
        val permissions = buildSet {
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val before = permissions.associateWith { app.checkSelfPermission(it) }

        val snapshot = AndroidOwnerDiagnostics(app).inspect()

        assertEquals(owner, snapshot.assigned)
        assertEquals(owner, dpm.isDeviceOwnerApp(app.packageName))
        assertTrue(snapshot.runtimeGrantsKnown)
        assertFalse(Manifest.permission.INTERNET in snapshot.runtimeGrants)
        for ((key, state) in before) {
            assertEquals(state, app.checkSelfPermission(key))
            assertEquals(state == PackageManager.PERMISSION_GRANTED, key in snapshot.runtimeGrants)
        }
        if (owner) assertEquals(OwnerPolicy.entries.toSet(), snapshot.policies.keys)
        else assertTrue(snapshot.policies.isEmpty())
    }

    @Test fun expiredMicrophoneAndPendingCoverAreReadWithoutRepair() {
        val name = "diagnostic-test-" + UUID.randomUUID()
        val prefs = app.getSharedPreferences(name, Context.MODE_PRIVATE)
        val isolated = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
        try {
            check(prefs.edit().putLong("elapsed_deadline", 1L).putString("exception_kind", "timed")
                .putString("pending_cover_mode", "DEFAULT").commit())
            val before = prefs.all
            assertTrue(CallMicrophonePolicy.hasPendingException(isolated))
            assertTrue(CoverModeStore(isolated).hasCoverOrTransition())
            assertEquals(before, prefs.all)
            check(prefs.edit().putString("active_cover_mode", "unrecognized").commit())
            assertTrue(runCatching { CoverModeStore(isolated).hasCoverOrTransition() }.isFailure)
        } finally {
            app.deleteSharedPreferences(name)
        }
    }

    @Test fun interruptedDomainWriteIsNotRecoveredByInspection() {
        val directory = Files.createTempDirectory(app.noBackupFilesDir.toPath(), "domain-test-").toFile()
        val isolated = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            val store = DomainSettingsStore(isolated)
            val file = File(directory, "domain_blocker_v1.json")
            val backup = File(directory, "domain_blocker_v1.json.bak")
            backup.writeText("interrupted")
            assertTrue(runCatching { store.inspect() }.isFailure)
            assertFalse(file.exists())
            assertEquals("interrupted", backup.readText())
        } finally {
            directory.deleteRecursively()
        }
    }
}
