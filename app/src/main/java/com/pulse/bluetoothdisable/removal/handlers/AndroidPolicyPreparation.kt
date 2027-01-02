package com.pulse.bluetoothdisable.removal.handlers

import android.Manifest
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.domainblocker.ChromePolicyController
import com.pulse.bluetoothdisable.domainblocker.DomainSettingsStore
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.policy.MicrophoneCallReceiver
import com.pulse.bluetoothdisable.policy.MicrophoneMode
import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.AndroidOwnerDiagnostics
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.OwnerRemovalPolicyRegistry
import com.pulse.bluetoothdisable.removal.OwnerSnapshot
import com.pulse.bluetoothdisable.removal.PolicyState
import com.pulse.bluetoothdisable.removal.enabledOwnerRestrictionKeys
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

/** Read-only preparation. No normal policy controller setters, permission grants or repair paths. */
internal class AndroidPolicyPreparation(context: Context) {
    private val app = context.applicationContext
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val pm = app.packageManager
    private val diagnostics = AndroidOwnerDiagnostics(app)

    fun prepare(expected: OwnerSnapshot): PreparedPolicyPlan = PolicyTransactions.serialized {
        check(OwnerRemovalPolicyRegistry.accepts(expected) && diagnostics.inspect() == expected)
        val details = OwnerPolicy.entries.associateWith { read(it, expected) }
        check(diagnostics.inspect() == expected)
        PreparedPolicyHandlers.prepare(DetailedPolicyInventory(details))
    }

    /** Intermediate Chrome ownership journal states intentionally need not pass the coarse planner. */
    fun read(policy: OwnerPolicy, snapshot: OwnerSnapshot = diagnostics.inspect()): PolicyDetail = PolicyTransactions.serialized {
        check(snapshot.assigned && !snapshot.unknownPolicies && snapshot.runtimeGrantsKnown && dpm.isDeviceOwnerApp(app.packageName) && dpm.isAdminActive(admin))
        if (policy == OwnerPolicy.CHROME) return@serialized chrome()
        if (policy == OwnerPolicy.COVER) return@serialized cover()
        val local = enabledOwnerRestrictionKeys(dpm.getUserRestrictions(admin))
        val global = if (Build.VERSION.SDK_INT >= 34) enabledOwnerRestrictionKeys(dpm.getUserRestrictionsGlobally()) else emptySet()
        fun restriction(key: String, radio: RadioState = RadioState.NOT_APPLICABLE): RestrictionDetail {
            val state = snapshot.state(policy)
            val scope = when {
                key in local && key in global -> OwnedScope.BOTH
                key in global -> OwnedScope.GLOBAL
                key in local -> if (Build.VERSION.SDK_INT >= 34) OwnedScope.LOCAL else OwnedScope.LEGACY_ADMIN
                policy == OwnerPolicy.CAMERA && dpm.getCameraDisabled(admin) -> OwnedScope.CAMERA_ADMIN
                else -> OwnedScope.NONE
            }
            return RestrictionDetail(policy, state, scope, radio)
        }
        when (policy) {
            OwnerPolicy.BLUETOOTH -> restriction(UserManager.DISALLOW_BLUETOOTH, bluetooth())
            OwnerPolicy.CAMERA -> restriction("no_camera")
            OwnerPolicy.MICROPHONE -> microphone(restriction(UserManager.DISALLOW_UNMUTE_MICROPHONE))
            OwnerPolicy.LOCATION -> restriction(UserManager.DISALLOW_SHARE_LOCATION, location())
            OwnerPolicy.WIFI -> restriction(if (Build.VERSION.SDK_INT >= 33) UserManager.DISALLOW_CHANGE_WIFI_STATE else "", wifi())
            OwnerPolicy.BLUETOOTH_GRANT -> BluetoothGrantDetail(snapshot.state(policy), Manifest.permission.BLUETOOTH_CONNECT in snapshot.runtimeGrants)
            else -> error("Unregistered policy")
        }
    }

    private fun bluetooth(): RadioState = runCatching {
        if (!pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) return RadioState.NOT_PRESENT
        when (app.getSystemService(BluetoothManager::class.java).adapter.state) {
            BluetoothAdapter.STATE_ON -> RadioState.ON
            BluetoothAdapter.STATE_OFF -> RadioState.OFF
            else -> RadioState.UNKNOWN
        }
    }.getOrDefault(RadioState.UNKNOWN)

    private fun wifi(): RadioState = runCatching {
        if (!pm.hasSystemFeature(PackageManager.FEATURE_WIFI)) return RadioState.NOT_PRESENT
        when (app.getSystemService(WifiManager::class.java).wifiState) {
            WifiManager.WIFI_STATE_ENABLED -> RadioState.ON
            WifiManager.WIFI_STATE_DISABLED -> RadioState.OFF
            else -> RadioState.UNKNOWN
        }
    }.getOrDefault(RadioState.UNKNOWN)

    @Suppress("DEPRECATION")
    private fun location(): RadioState = runCatching {
        if (!pm.hasSystemFeature(PackageManager.FEATURE_LOCATION)) return RadioState.NOT_PRESENT
        val enabled = if (Build.VERSION.SDK_INT >= 28) app.getSystemService(LocationManager::class.java).isLocationEnabled
        else Settings.Secure.getInt(app.contentResolver, Settings.Secure.LOCATION_MODE) != Settings.Secure.LOCATION_MODE_OFF
        if (enabled) RadioState.ON else RadioState.OFF
    }.getOrDefault(RadioState.UNKNOWN)

    private fun microphone(restriction: RestrictionDetail): MicrophoneDetail {
        val prefs = app.getSharedPreferences("microphone_call_exception", Context.MODE_PRIVATE)
        val mode = prefs.getString("mode", null)?.let { MicrophoneMode.valueOf(it) }
        val seconds = if (prefs.contains("timed_seconds")) prefs.getInt("timed_seconds", -1) else null
        val exception = if (restriction.state == PolicyState.TEMPORARY) {
            val kind = when (prefs.getString("exception_kind", "call")) {
                "call" -> ExceptionKind.CALL
                "timed" -> ExceptionKind.TIMED
                else -> error("Unknown exception kind")
            }
            val token = PendingIntent.getBroadcast(app, 7422,
                Intent(app, MicrophoneCallReceiver::class.java).setAction("com.pulse.bluetoothdisable.RESTORE_MICROPHONE"),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            // Legacy journals do not prove which boot created the deadline. Never rearm from them.
            MicrophoneExceptionDetail(kind, prefs.getLong("elapsed_deadline", 0), null, token != null)
        } else null
        return MicrophoneDetail(restriction, mode, seconds, exception)
    }

    fun chrome(bundle: Bundle = ChromePolicyController(app).read()): ChromeDetail {
        val settings = DomainSettingsStore(app).inspect()
        val value = ChromePolicyController.readBlocklist(bundle)
        val blocklist = when {
            !value.present -> ChromeBlocklist(BlocklistFormat.ABSENT, emptyList())
            value.rawJson != null -> ChromeBlocklist(BlocklistFormat.JSON_STRING, value.entries, value.rawJson)
            else -> ChromeBlocklist(BlocklistFormat.STRING_ARRAY, value.entries)
        }
        return ChromeDetail(settings, blocklist, foreignDigest(bundle))
    }

    private fun cover(): CoverDetail {
        val metadata = app.getSharedPreferences(CoverModeStore.PREFERENCES_NAME, Context.MODE_PRIVATE)
        val launcher = app.getSharedPreferences(LauncherIconController.PREFERENCES_NAME, Context.MODE_PRIVATE)
        val aliases = LauncherStyle.entries.associateWith { style ->
            when (pm.getComponentEnabledSetting(ComponentName(app, app.packageName + style.aliasSuffix))) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> AliasState.DEFAULT
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> AliasState.ENABLED
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> AliasState.DISABLED
                else -> error("Unknown launcher component state")
            }
        }
        return CoverDetail(
            metadata.getString("active_cover_mode", null)?.let { CoverMode.valueOf(it) },
            metadata.getString("pending_cover_mode", null)?.let { CoverMode.valueOf(it) },
            metadata.getString("transition_rollback", null),
            launcher.getString("selected_launcher_style", null)?.let { stored ->
                LauncherStyle.entries.single { it.preferenceValue == stored }
            },
            aliases,
        )
    }
}


/** Type tags and length-prefixed UTF-16 code units avoid ambiguous encodings. */
internal fun foreignDigest(bundle: Bundle): String {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { out ->
        fun string(value: String) {
            out.writeInt(value.length)
            value.forEach { out.writeChar(it.code) }
        }
        val keys = bundle.keySet().filterNot { it == ChromePolicyController.BLOCKLIST }.sorted()
        out.writeInt(keys.size)
        for (key in keys) {
            string(key)
            val text = bundle.getString(key)
            if (text != null) {
                out.writeByte(1)
                string(text)
            } else {
                val array: Array<out String?>? = bundle.getStringArray(key)
                if (array != null) {
                    out.writeByte(2)
                    out.writeInt(array.size)
                    array.forEach { string(requireNotNull(it)) }
                } else {
                    // Two opposing defaults distinguish a genuine primitive from a missing,
                    // null or differently typed value without accepting a fabricated default.
                    val bool = bundle.getBoolean(key, false)
                    if (bool == bundle.getBoolean(key, true)) {
                        out.writeByte(3)
                        out.writeBoolean(bool)
                    } else {
                        val number = bundle.getInt(key, Int.MIN_VALUE)
                        check(number == bundle.getInt(key, Int.MAX_VALUE)) { "Unknown managed configuration type" }
                        out.writeByte(4)
                        out.writeInt(number)
                    }
                }
            }
            check(bytes.size() <= 512 * 1024)
        }
    }
    return MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
}
