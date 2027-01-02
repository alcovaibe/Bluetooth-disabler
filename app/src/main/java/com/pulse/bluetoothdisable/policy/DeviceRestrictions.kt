package com.pulse.bluetoothdisable.policy

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.domain.ProtectionError
import com.pulse.bluetoothdisable.domain.ProtectionState
import com.pulse.bluetoothdisable.ui.ProtectionUiState
import kotlinx.coroutines.delay

enum class Restriction(val tag: String, val visible: Boolean = false) {
    BLUETOOTH("bluetooth", true), CAMERAS("camera", true), DOMAINS("domain"),
    LOCATION("location"), MICROPHONE("microphone", true), WIFI("wifi");

    companion object {
        val additional = entries.filter { it.visible && it != BLUETOOTH && it != DOMAINS }
    }
}

/** Only access a policy after its card is released. Never clear another admin's policy. */
internal class DeviceRestrictions(private val app: Context) {
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)
    private val audio by lazy { app.getSystemService(android.media.AudioManager::class.java) }
    private val wifi by lazy { app.getSystemService(WifiManager::class.java) }

    suspend fun applyOrRead(kind: Restriction, block: Boolean?): ProtectionUiState {
        val failed = when (block) {
            true -> ProtectionError.ENABLE_FAILED
            false -> ProtectionError.DISABLE_FAILED
            null -> ProtectionError.READ_POLICY
        }
        return try {
            check(dpm.isDeviceOwnerApp(app.packageName))
            if (kind == Restriction.CAMERAS &&
                !app.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                return ProtectionUiState(ProtectionState.UNSUPPORTED)
            }
            if (kind == Restriction.MICROPHONE &&
                !app.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
                return ProtectionUiState(ProtectionState.UNSUPPORTED)
            }
            if (block != null) PolicyTransactions.serialized {
                // Recheck ownership at the actual write boundary, not just before waiting.
                check(dpm.isDeviceOwnerApp(app.packageName))
                write(kind, block)
            }
            if (kind == Restriction.WIFI && block != null && (block || Build.VERSION.SDK_INT < 33)) {
                for (attempt in 1..30) {
                    if (wifi.wifiState == if (block) WifiManager.WIFI_STATE_DISABLED else WifiManager.WIFI_STATE_ENABLED) break
                    delay(100)
                }
            }
            var active = read(kind)
            if (kind == Restriction.CAMERAS && block != null) {
                for (attempt in 1..10) {
                    if (active == block) break
                    delay(100)
                    active = read(kind)
                }
            }
            if (kind == Restriction.MICROPHONE && active) {
                for (attempt in 1..10) {
                    if (audio.isMicrophoneMute) break
                    delay(100)
                }
                check(audio.isMicrophoneMute) { "Microphone mute not confirmed" }
            }
            when {
                block != null && active != block -> ProtectionUiState(ProtectionState.ERROR,
                    if (block) ProtectionError.ENABLE_NOT_CONFIRMED else ProtectionError.DISABLE_NOT_CONFIRMED)
                active -> ProtectionUiState(ProtectionState.PROTECTED)
                else -> ProtectionUiState(ProtectionState.READY)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            ProtectionUiState(ProtectionState.ERROR, failed)
        }
    }

    private fun restricted(key: String) = dpm.getUserRestrictions(admin).getBoolean(key)

    private fun restrict(key: String, block: Boolean) {
        if (block) dpm.addUserRestriction(admin, key) else dpm.clearUserRestriction(admin, key)
    }

    private fun read(kind: Restriction): Boolean = when (kind) {
        // Early Android 14 builds only query the local policy for a non-null
        // admin, even though a Device Owner writes a global restriction. Its
        // own restriction bundle includes both scopes. Never claim another
        // administrator's block by relying on getCameraDisabled(null) alone.
        Restriction.CAMERAS -> dpm.getCameraDisabled(admin) ||
            (Build.VERSION.SDK_INT == 34 && restricted("no_camera") && dpm.getCameraDisabled(null))
        Restriction.MICROPHONE -> CallMicrophonePolicy.isBlocked(app)
        Restriction.LOCATION -> restricted(UserManager.DISALLOW_SHARE_LOCATION)
        Restriction.WIFI -> if (Build.VERSION.SDK_INT >= 33) {
            restricted(UserManager.DISALLOW_CHANGE_WIFI_STATE).also {
                if (it) check(wifi.wifiState == WifiManager.WIFI_STATE_DISABLED)
            }
        } else wifi.wifiState == WifiManager.WIFI_STATE_DISABLED
        else -> error("Dedicated controller required")
    }

    @Suppress("DEPRECATION")
    private fun write(kind: Restriction, block: Boolean) {
        when (kind) {
            Restriction.CAMERAS -> dpm.setCameraDisabled(admin, block)
            Restriction.MICROPHONE -> CallMicrophonePolicy.setBlocked(app, block)
            Restriction.LOCATION -> {
                if (block && !restricted(UserManager.DISALLOW_SHARE_LOCATION)) {
                    if (Build.VERSION.SDK_INT >= 30) dpm.setLocationEnabled(admin, false)
                    else dpm.setSecureSetting(admin, Settings.Secure.LOCATION_MODE, Settings.Secure.LOCATION_MODE_OFF.toString())
                }
                restrict(UserManager.DISALLOW_SHARE_LOCATION, block)
            }
            Restriction.WIFI -> {
                if (Build.VERSION.SDK_INT >= 33) {
                    if (block && wifi.isWifiEnabled) check(wifi.setWifiEnabled(false))
                    restrict(UserManager.DISALLOW_CHANGE_WIFI_STATE, block)
                } else {
                    // Android 8–12 offers a radio toggle only. No polling service.
                    check(wifi.setWifiEnabled(!block))
                }
            }
            else -> error("Dedicated controller required")
        }
    }
}
