package com.pulse.bluetoothdisable.removal.handlers

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.domainblocker.ChromePolicyController
import com.pulse.bluetoothdisable.domainblocker.DomainSettingsStore
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.policy.PolicyTransactions
import com.pulse.bluetoothdisable.removal.OwnerPolicy
import com.pulse.bluetoothdisable.removal.PolicyState

/**
 * Narrow device adapter for future isolated qualification. It is not constructed by
 * the public wizard. Requires a matching authenticated durable intent and fresh authorization.
 * No owner removal, grants, radio switches, arbitrary keys or app-data deletion.
 */
internal class AndroidPreparedPolicyPort(
    context: Context,
    private val operationId: String,
    private val checkpoints: AndroidDetailedCheckpointStore,
    private val authorized: () -> Boolean,
) : PreparedPolicyPort {
    private val app = context.applicationContext
    private val admin = ComponentName(app, AppDeviceAdminReceiver::class.java)
    private val dpm = app.getSystemService(DevicePolicyManager::class.java)
    private val reader = AndroidPolicyPreparation(app)

    override fun assigned() = dpm.isDeviceOwnerApp(app.packageName) && dpm.isAdminActive(admin)
    override fun read(policy: OwnerPolicy) = reader.read(policy)

    // API 34+ local/global restore semantics and legacy temporary alarms require separate
    // device qualification. Refuse them before the first transaction write.
    override fun supports(change: PolicyChange): Boolean = when (change.kind) {
        PolicyChangeKind.OWNER_RESTRICTION, PolicyChangeKind.CAMERA_DISABLED, PolicyChangeKind.MICROPHONE_RESTRICTION ->
            Build.VERSION.SDK_INT < 34
        PolicyChangeKind.MICROPHONE_EXCEPTION -> false
        else -> true
    }

    override fun apply(change: PolicyChange) = PolicyTransactions.serialized {
        check(assigned() && authorized() && supports(change))
        val saved = checkNotNull(checkpoints.read())
        check(saved.operationId == operationId && saved.intent != null)
        val forward = saved.plan.changes[if (saved.intent == DetailedDirection.RELEASE) saved.completed else saved.completed - 1]
        check(change == if (saved.intent == DetailedDirection.RELEASE) forward else forward.inverse())
        check(read(change.policy) == change.before && authorized())
        when (change.kind) {
            PolicyChangeKind.OWNER_RESTRICTION -> restriction(change.after as RestrictionDetail)
            PolicyChangeKind.CAMERA_DISABLED -> dpm.setCameraDisabled(admin, (change.after as RestrictionDetail).state == PolicyState.ACTIVE)
            PolicyChangeKind.MICROPHONE_RESTRICTION -> restriction((change.after as MicrophoneDetail).restriction)
            PolicyChangeKind.CHROME_BLOCKLIST -> chrome(change.before as ChromeDetail, change.after as ChromeDetail)
            PolicyChangeKind.CHROME_JOURNAL -> DomainSettingsStore(app).write((change.after as ChromeDetail).settings)
            PolicyChangeKind.LAUNCHER_ALIAS -> alias(change.before as CoverDetail, change.after as CoverDetail)
            PolicyChangeKind.LAUNCHER_PREFERENCE -> check(app.getSharedPreferences(LauncherIconController.PREFERENCES_NAME,
                Context.MODE_PRIVATE).edit().value("selected_launcher_style", (change.after as CoverDetail).preferred?.preferenceValue).commit())
            PolicyChangeKind.COVER_METADATA -> (change.after as CoverDetail).let { after ->
                check(app.getSharedPreferences(CoverModeStore.PREFERENCES_NAME, Context.MODE_PRIVATE).edit()
                    .value("active_cover_mode", after.active?.name)
                    .value("pending_cover_mode", after.pending?.name)
                    .value("transition_rollback", after.opaqueRollback).commit())
            }
            PolicyChangeKind.MICROPHONE_EXCEPTION -> error("Temporary alarm not qualified")
        }
        Unit
    }

    private fun restriction(target: RestrictionDetail) {
        val key = when (target.policy) {
            OwnerPolicy.BLUETOOTH -> UserManager.DISALLOW_BLUETOOTH
            OwnerPolicy.LOCATION -> UserManager.DISALLOW_SHARE_LOCATION
            OwnerPolicy.MICROPHONE -> UserManager.DISALLOW_UNMUTE_MICROPHONE
            OwnerPolicy.WIFI -> {
                check(Build.VERSION.SDK_INT >= 33)
                UserManager.DISALLOW_CHANGE_WIFI_STATE
            }
            else -> error("Unsupported restriction")
        }
        if (target.state == PolicyState.ACTIVE) dpm.addUserRestriction(admin, key)
        else {
            check(target.state == PolicyState.INACTIVE)
            dpm.clearUserRestriction(admin, key)
        }
    }

    private fun chrome(before: ChromeDetail, after: ChromeDetail) {
        val original = dpm.getApplicationRestrictions(admin, ChromePolicyController.PACKAGE)
        check(reader.chrome(original) == before && read(OwnerPolicy.CHROME) == before && authorized())
        // Copy all unrelated settings, including their exact values and types.
        val next = Bundle(original).apply {
            when (after.blocklist.format) {
                BlocklistFormat.ABSENT -> remove(ChromePolicyController.BLOCKLIST)
                BlocklistFormat.JSON_STRING -> putString(ChromePolicyController.BLOCKLIST, checkNotNull(after.blocklist.rawJson))
                BlocklistFormat.STRING_ARRAY -> putStringArray(ChromePolicyController.BLOCKLIST, after.blocklist.entries.toTypedArray())
            }
        }
        dpm.setApplicationRestrictions(admin, ChromePolicyController.PACKAGE, next)
    }

    private fun alias(before: CoverDetail, after: CoverDetail) {
        val style = before.aliases.keys.single { before.aliases.getValue(it) != after.aliases.getValue(it) }
        val state = when (after.aliases.getValue(style)) {
            AliasState.DEFAULT -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            AliasState.ENABLED -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            AliasState.DISABLED -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        app.packageManager.setComponentEnabledSetting(ComponentName(app, app.packageName + style.aliasSuffix),
            state, PackageManager.DONT_KILL_APP)
    }

    private fun SharedPreferences.Editor.value(key: String, value: String?): SharedPreferences.Editor =
        if (value == null) remove(key) else putString(key, value)
}
