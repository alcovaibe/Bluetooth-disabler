package com.pulse.bluetoothdisable.quicksettings

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import com.pulse.bluetoothdisable.policy.CallMicrophonePolicy
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.policy.PolicyTransactions

/** Explicit user control. Never relax the policy while locked or in Cover Mode. */
class MicrophoneTileService : TileService() {
    private fun usable() = CallMicrophonePolicy.available(this) &&
        LauncherIconController(this).isExclusivelyEnabled(LauncherStyle.DEFAULT)

    override fun onTileAdded() {
        super.onTileAdded()
        TileStateStore.setMicrophoneAdded(this, true)
    }

    override fun onTileRemoved() {
        TileStateStore.setMicrophoneAdded(this, false)
        super.onTileRemoved()
    }

    override fun onStartListening() {
        super.onStartListening()
        // Existing tiles do not receive onTileAdded again after an app update.
        TileStateStore.setMicrophoneAdded(this, true)
        render()
    }

    private fun render() {
        val tile = qsTile ?: return
        val context = LanguageManager.wrapContext(this)
        val snapshot = runCatching { if (usable()) CallMicrophonePolicy.isBlocked(this) else null }.getOrNull()
        tile.state = when (snapshot) {
            true -> Tile.STATE_ACTIVE
            false -> Tile.STATE_INACTIVE
            null -> Tile.STATE_UNAVAILABLE
        }
        tile.label = context.getString(R.string.mic_tile_label)
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = context.getString(when {
                snapshot == null -> R.string.mic_tile_unavailable
                !snapshot -> R.string.mic_tile_block
                CallMicrophonePolicy.mode(this) == MicrophoneMode.TIMED -> R.string.mic_tile_timed
                CallMicrophonePolicy.mode(this) == MicrophoneMode.MANUAL -> R.string.mic_tile_manual
                else -> R.string.mic_tile_open
            })
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            var open = false
            val ok = runCatching {
                PolicyTransactions.mutateOrElse(false) {
                    if (!usable() || isLocked) return@mutateOrElse true
                    if (!CallMicrophonePolicy.isBlocked(this)) {
                        CallMicrophonePolicy.setBlocked(this, true)
                        true
                    } else when (CallMicrophonePolicy.mode(this)) {
                        MicrophoneMode.TIMED -> CallMicrophonePolicy.allowTemporarily(this, CallMicrophonePolicy.timedSeconds(this))
                        MicrophoneMode.MANUAL -> {
                            CallMicrophonePolicy.setBlocked(this, false)
                            true
                        }
                        MicrophoneMode.STRICT, MicrophoneMode.CALLS -> {
                            open = true
                            true
                        }
                    }
                }
            }.getOrDefault(false)
            if (ok && open) openProtection()
            if (!ok) Toast.makeText(LanguageManager.wrapContext(this), R.string.mic_call_failed, Toast.LENGTH_LONG).show()
            render()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openProtection() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(packageName, "${packageName}.LauncherAlias"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 7423, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
