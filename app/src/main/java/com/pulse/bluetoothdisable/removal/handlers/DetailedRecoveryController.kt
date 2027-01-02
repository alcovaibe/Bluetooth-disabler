package com.pulse.bluetoothdisable.removal.handlers

import android.content.Context
import android.os.SystemClock
import com.pulse.bluetoothdisable.policy.CallMicrophonePolicy
import com.pulse.bluetoothdisable.removal.RecoveryAction
import com.pulse.bluetoothdisable.removal.RecoveryCheckpointFile
import com.pulse.bluetoothdisable.removal.RemovalStep

/** Only an existing authenticated detailed checkpoint can enter this recovery route.
 * The public wizard cannot initiate a new release or perform the irreversible owner call.
 */
internal interface DetailedRecoveryController {
    fun permissionOutcome(): PermissionOutcome? = null
    fun inspect(): DetailedRecoveryView?
    fun recover(expected: DetailedRecoveryView, action: RecoveryAction, authorized: () -> Boolean): RemovalStep
}

internal data class DetailedRecoveryView(
    val checkpoint: DetailedCheckpoint,
    val status: DetailedRecoveryStatus,
) {
    val recoverable: Boolean get() = status in setOf(DetailedRecoveryStatus.MATCHED,
        DetailedRecoveryStatus.BEFORE_INTENT, DetailedRecoveryStatus.AFTER_INTENT)
}

internal class AndroidDetailedRecoveryController(context: Context) : DetailedRecoveryController {
    private val app = context.applicationContext
    private val store = AndroidDetailedCheckpointStore(app)

    private fun executor(id: String, authorized: () -> Boolean) = DetailedRecoveryExecutor(
        store, AndroidPreparedPolicyPort(app, id, store, authorized),
        { CallMicrophonePolicy.bootCount(app) }, SystemClock::elapsedRealtime,
    )

    override fun permissionOutcome(): PermissionOutcome? {
        check(!RecoveryCheckpointFile.hasArtifacts(app.noBackupFilesDir))
        val saved = store.read() ?: return null
        if (saved.finalization == null) return null
        return PermissionFinalizer(store, AndroidPermissionFinalizationPort(app, saved.operationId, store) { false }).inspect(saved.operationId)
    }

    override fun inspect(): DetailedRecoveryView? {
        check(!RecoveryCheckpointFile.hasArtifacts(app.noBackupFilesDir))
        val saved = store.read() ?: return null
        return DetailedRecoveryView(saved, executor(saved.operationId) { false }.inspect(saved))
    }

    override fun recover(expected: DetailedRecoveryView, action: RecoveryAction, authorized: () -> Boolean): RemovalStep {
        return try {
            check(expected.recoverable && authorized() && inspect() == expected)
            val direction = if (action == RecoveryAction.ROLLBACK) DetailedDirection.RESTORE else DetailedDirection.RELEASE
            val id = expected.checkpoint.operationId
            val backend = executor(id, authorized)
            var saved = expected.checkpoint
            // A finite prefix, with one extra iteration to reconcile a pending step.
            repeat(saved.plan.changes.size + 1) {
                check(authorized())
                saved = backend.advance(id, direction, authorized)
                if (saved.intent == null && (direction == DetailedDirection.RESTORE && saved.completed == 0 ||
                        direction == DetailedDirection.RELEASE && saved.completed == saved.plan.changes.size)) {
                    return if (direction == DetailedDirection.RESTORE && backend.finishRestored(id, authorized)) {
                        RemovalStep.CANCELLED
                    } else RemovalStep.RECOVERY_REQUIRED // Owner call deliberately absent.
                }
            }
            RemovalStep.RECOVERY_REQUIRED
        } catch (_: Exception) {
            // Keep the checkpoint even when a write may have taken effect.
            if (runCatching { inspect()?.status == DetailedRecoveryStatus.OWNER_LOST }.getOrDefault(false))
                RemovalStep.PARTIAL_COMPLETION else RemovalStep.RECOVERY_REQUIRED
        }
    }
}
