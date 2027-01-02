package com.pulse.bluetoothdisable.removal

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.domainblocker.DomainBlockerController
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.policy.CallMicrophonePolicy
import java.util.concurrent.CancellationException
import com.pulse.bluetoothdisable.policy.PolicyTransactions

/**
 * Worker-thread inventory, never an authorization to write. Do not construct the normal Bluetooth
 * controller here (it can pre-grant CONNECT) or refresh policies that may restore/apply settings.
 */
internal class AndroidOwnerDiagnostics(context: Context) : OwnerDiagnostics {
    private val app = context.applicationContext
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val users = app.getSystemService(UserManager::class.java)
    private val pm = app.packageManager

    override fun inspect(): OwnerSnapshot = PolicyTransactions.serialized {
        if (!assigned()) return@serialized unassigned()
        val owned = readOrNull { ownedRestrictions() }
        val grants = readOrNull { runtimeGrants() }
        val policies = OwnerRemovalPolicyRegistry.policies.associateWith { policy ->
            readOrNull { inspectPolicy(policy, owned, grants) } ?: PolicyState.UNKNOWN
        }
        // An external removal during a slow package/Keystore read invalidates the snapshot.
        if (!assigned()) return@serialized unassigned()
        OwnerSnapshot(
            assigned = true,
            policies = policies,
            runtimeGrants = grants.orEmpty(),
            runtimeGrantsKnown = grants != null,
            unknownPolicies = owned == null || !knownRestrictions().containsAll(owned),
        )
    }

    private fun assigned(): Boolean {
        if (!dpm.isDeviceOwnerApp(app.packageName)) return false
        check(dpm.isAdminActive(admin))
        return true
    }

    private fun unassigned(): OwnerSnapshot {
        // Losing DO is not evidence that the app's runtime permissions were revoked.
        val grants = readOrNull { runtimeGrants() }
        return OwnerSnapshot(
            assigned = false,
            policies = emptyMap(),
            runtimeGrants = grants.orEmpty(),
            runtimeGrantsKnown = grants != null,
        )
    }

    private fun inspectPolicy(policy: OwnerPolicy, owned: Set<String>?, grants: Set<String>?): PolicyState {
        fun restriction(key: String, supported: Boolean = true, pending: Boolean = false) =
            restrictionState(checkNotNull(owned).contains(key), users.hasUserRestriction(key), supported, pending)

        return when (policy) {
            OwnerPolicy.BLUETOOTH -> restriction(UserManager.DISALLOW_BLUETOOTH,
                pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH))
            OwnerPolicy.CAMERA -> {
                // Some Android 14 builds omit the global DO policy from getCameraDisabled(admin).
                val cameraKey = CAMERA in checkNotNull(owned)
                val disabled = dpm.getCameraDisabled(admin)
                if (cameraKey && !disabled && Build.VERSION.SDK_INT != 34) return PolicyState.UNKNOWN
                restrictionState(disabled || cameraKey, dpm.getCameraDisabled(null),
                    pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
            }
            OwnerPolicy.MICROPHONE -> restriction(UserManager.DISALLOW_UNMUTE_MICROPHONE,
                pm.hasSystemFeature(PackageManager.FEATURE_MICROPHONE),
                CallMicrophonePolicy.hasPendingException(app))
            OwnerPolicy.LOCATION -> restriction(UserManager.DISALLOW_SHARE_LOCATION,
                pm.hasSystemFeature(PackageManager.FEATURE_LOCATION))
            OwnerPolicy.WIFI -> if (Build.VERSION.SDK_INT >= 33) {
                restriction(UserManager.DISALLOW_CHANGE_WIFI_STATE, pm.hasSystemFeature(PackageManager.FEATURE_WIFI))
            } else {
                // Older versions only have a radio toggle. Wi-Fi being off proves no ownership.
                PolicyState.UNSUPPORTED
            }
            OwnerPolicy.CHROME -> active(DomainBlockerController(app).hasConfigurationForRemoval())
            OwnerPolicy.COVER -> active(CoverModeStore(app).hasCoverOrTransition() ||
                !LauncherIconController(app).isExclusivelyEnabled(LauncherStyle.DEFAULT))
            OwnerPolicy.BLUETOOTH_GRANT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val connect = Manifest.permission.BLUETOOTH_CONNECT
                bluetoothGrantState(dpm.getPermissionGrantState(admin, app.packageName, connect),
                    grants?.contains(connect))
            } else PolicyState.UNSUPPORTED
        }
    }

    private fun knownRestrictions() = buildSet {
        add(UserManager.DISALLOW_BLUETOOTH)
        add(UserManager.DISALLOW_UNMUTE_MICROPHONE)
        add(UserManager.DISALLOW_SHARE_LOCATION)
        add(CAMERA)
        if (Build.VERSION.SDK_INT >= 33) add(UserManager.DISALLOW_CHANGE_WIFI_STATE)
    }

    private fun ownedRestrictions() = buildSet {
        addAll(enabledOwnerRestrictionKeys(dpm.getUserRestrictions(admin)))
        // For target SDK 34+ local and global policies must be queried separately.
        if (Build.VERSION.SDK_INT >= 34) addAll(enabledOwnerRestrictionKeys(dpm.getUserRestrictionsGlobally()))
    }

    @Suppress("DEPRECATION")
    private fun runtimeGrants(): Set<String> {
        val info = pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        return checkNotNull(info.requestedPermissions).filterTo(mutableSetOf()) { name ->
            app.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED &&
                (pm.getPermissionInfo(name, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE) ==
                PermissionInfo.PROTECTION_DANGEROUS
        }
    }

    private fun active(value: Boolean) = if (value) PolicyState.ACTIVE else PolicyState.INACTIVE

    private companion object {
        const val CAMERA = "no_camera"
    }
}

internal fun restrictionState(
    owned: Boolean,
    effective: Boolean,
    supported: Boolean,
    pending: Boolean = false,
): PolicyState = when {
    // An effective-only block may be another administrator's. Never claim it for this app.
    owned != effective || (pending && owned) -> PolicyState.UNKNOWN
    pending -> PolicyState.TEMPORARY
    owned -> PolicyState.ACTIVE
    !supported -> PolicyState.UNSUPPORTED
    else -> PolicyState.INACTIVE
}

/** A runtime permission held by the app is distinct from a grant fixed by device policy. */
internal fun bluetoothGrantState(fixed: Int, granted: Boolean?): PolicyState = when (fixed) {
    DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT -> PolicyState.INACTIVE
    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED ->
        if (granted == true) PolicyState.ACTIVE else PolicyState.UNKNOWN
    // Bluetooth Disable never fixes CONNECT to denied. Do not claim a foreign/unknown policy.
    else -> PolicyState.UNKNOWN
}

private inline fun <T> readOrNull(read: () -> T): T? = try {
    read()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    // Report unreadable state without logging domain names, private data or platform errors.
    null
}

/** A missing, null or wrongly typed value is unknown, not a confirmed false restriction. */
internal fun enabledOwnerRestrictionKeys(bundle: Bundle): Set<String> =
    bundle.keySet().filterTo(mutableSetOf()) { key ->
        val value = bundle.getBoolean(key, false)
        check(value == bundle.getBoolean(key, true)) { "Unreadable owner restriction" }
        value
    }
