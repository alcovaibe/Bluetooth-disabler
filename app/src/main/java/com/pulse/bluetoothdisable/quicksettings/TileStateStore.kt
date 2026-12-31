package com.pulse.bluetoothdisable.quicksettings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

internal enum class MicrophoneTileAction { HIDDEN, ADD, CHECK_AFTER_UPDATE }

/**
 * Persists the last system-confirmed Quick Settings tile state.
 *
 * Android does not expose a universal "is this tile currently added" query on all
 * supported versions, so the state is maintained from TileService lifecycle callbacks
 * and, on Android 13+, from requestAddTileService() results.
 */
object TileStateStore {
    const val KEY_TILE_ADDED = "quick_settings_tile_added"
    const val KEY_MICROPHONE_ADDED = "microphone_tile_added"

    private const val PREFERENCES_NAME = "quick_settings_tile_state"

    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(
            PREFERENCES_NAME,
            Context.MODE_PRIVATE,
        )

    fun isAdded(context: Context): Boolean =
        preferences(context).getBoolean(KEY_TILE_ADDED, false)

    fun isMicrophoneAdded(context: Context): Boolean =
        preferences(context).getBoolean(KEY_MICROPHONE_ADDED, false)

    // Older versions never recorded this tile. Before System UI first binds to an existing
    // tile, a missing preference cannot distinguish it from a tile that was never added.
    internal fun microphoneAction(context: Context, updated: Boolean): MicrophoneTileAction = when {
        isMicrophoneAdded(context) -> MicrophoneTileAction.HIDDEN
        updated && !preferences(context).contains(KEY_MICROPHONE_ADDED) -> MicrophoneTileAction.CHECK_AFTER_UPDATE
        else -> MicrophoneTileAction.ADD
    }

    fun setAdded(context: Context, added: Boolean) = setAdded(context, KEY_TILE_ADDED, added)

    fun setMicrophoneAdded(context: Context, added: Boolean) = setAdded(context, KEY_MICROPHONE_ADDED, added)

    private fun setAdded(context: Context, key: String, added: Boolean) {
        val preferences = preferences(context)
        // A removal can be the first callback after an update. Persist false in that case.
        if (preferences.contains(key) && preferences.getBoolean(key, false) == added) return

        preferences.edit {
            putBoolean(key, added)
        }
    }
}
