package com.pulse.bluetoothdisable

import android.app.Application
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.cover.gallery.GalleryTrashCleanupService
import com.pulse.bluetoothdisable.transfer.DeviceTransferGuard
import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.RecoveryCheckpointFile
import com.pulse.bluetoothdisable.removal.handlers.DetailedCheckpointFile

class BluetoothDisablerApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // A pending or unreadable recovery checkpoint takes precedence over startup repair.
        // Presence alone blocks mutations; it never grants authority or clears a record.
        PolicyTransactions.installRecoveryGuard {
            RecoveryCheckpointFile.hasArtifacts(noBackupFilesDir) || DetailedCheckpointFile.hasArtifacts(noBackupFilesDir)
        }

        // Run before activities/services read local preferences. If an OEM migration
        // tool copied app-private data from another device, reset it to clean-install state.
        // Do not let migration cleanup delete a checkpoint or user data during recovery.
        PolicyTransactions.mutateOrElse(Unit) { DeviceTransferGuard.enforce(this) }

        // Roll back an interrupted cover-mode activation and repair the legacy 1.0.5
        // calculator launcher style, which did not yet have an access code.
        CoverModeManager(this).recoverInterruptedSetup()
        GalleryTrashCleanupService.initialize(this)
        com.pulse.bluetoothdisable.privacy.PolicyUpdateCoordinator.schedule(this)
        com.pulse.bluetoothdisable.policy.CallMicrophonePolicy.recoverOnStartup(this)
    }
}
