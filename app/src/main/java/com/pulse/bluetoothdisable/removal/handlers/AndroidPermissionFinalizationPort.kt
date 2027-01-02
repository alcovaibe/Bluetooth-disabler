package com.pulse.bluetoothdisable.removal.handlers

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver

/** Own-package only. No permission request, admin bypass or process exit. */
internal class AndroidPermissionFinalizationPort(
    context: Context,
    private val operationId: String,
    private val checkpoints: AndroidDetailedCheckpointStore,
    private val authorized: () -> Boolean,
) : PermissionFinalizationPort {
    private val app = context.applicationContext
    private val pm = app.packageManager
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)

    override fun assigned() = dpm.isDeviceOwnerApp(app.packageName)
    @Suppress("DEPRECATION")
    private fun declaredRuntime(): Set<String> =
        pm.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .filterTo(mutableSetOf()) {
                try {
                    pm.getPermissionInfo(it, 0).protectionLevel and PermissionInfo.PROTECTION_MASK_BASE ==
                        PermissionInfo.PROTECTION_DANGEROUS
                } catch (_: PackageManager.NameNotFoundException) {
                    check(app.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED)
                    false
                }
            }

    override fun runtimeGrants() = declaredRuntime().filterTo(mutableSetOf()) {
        app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    override fun fixedPermissions(): Set<String> {
        check(assigned() && dpm.isAdminActive(admin))
        return declaredRuntime().filterTo(mutableSetOf()) {
            dpm.getPermissionGrantState(admin, app.packageName, it) != DevicePolicyManager.PERMISSION_GRANT_STATE_DEFAULT
        }
    }

    override fun supportsSelfRevocation() = Build.VERSION.SDK_INT >= 33

    override fun scheduleSelfRevocation(permissions: Set<String>) {
        val record = checkNotNull(checkpoints.read())
        check(record.operationId == operationId && record.finalization == PermissionFinalization(PermissionPhase.REVOKE_INTENT, permissions))
        check(authorized() && !assigned() && permissions == runtimeGrants())
        if (Build.VERSION.SDK_INT >= 33) app.revokeSelfPermissionsOnKill(permissions)
        else error("Manual permission settings required")
    }
}
