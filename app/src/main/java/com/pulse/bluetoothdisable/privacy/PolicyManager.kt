package com.pulse.bluetoothdisable.privacy

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pulse.bluetoothdisable.BuildConfig
import com.pulse.bluetoothdisable.MainActivity
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeManager
import com.pulse.bluetoothdisable.launcher.LauncherIconController

internal object PolicyManager {
    const val ACCEPTED = "accepted_policy_version"
    const val NOTIFIED = "last_notified_policy_version"
    private const val CHANNEL = "policy_update_channel"
    private const val NOTIFICATION = 2025
    fun prefs(context: Context) = context.getSharedPreferences(PolicyPdf.PREFS, Context.MODE_PRIVATE)
    fun accepted(context: Context) = prefs(context).getInt(ACCEPTED, 0)
    fun available(context: Context) = maxOf(PolicyPdf.EDITION, prefs(context).getInt(PolicyPdf.AVAILABLE, 0))
    fun requiresReaccept(context: Context): Boolean {
        val state = prefs(context)
        return state.getInt(PolicyPdf.AVAILABLE, 0) < PolicyPdf.EDITION || state.getBoolean(PolicyUpdates.REACCEPT, true)
    }
    fun needsAcceptance(accepted: Int, available: Int, requiresReaccept: Boolean = true) =
        accepted < available && (accepted == 0 || requiresReaccept)
    private const val PERMISSION_REQUESTED = "policy_notification_permission_requested"
    fun shouldRequestNotificationPermission(context: Context): Boolean = publicBuild() && normalLauncher(context) &&
        Build.VERSION.SDK_INT >= 33 && accepted(context) > 0 && !prefs(context).getBoolean(PERMISSION_REQUESTED, false) &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    fun markNotificationPermissionRequested(context: Context) {
        prefs(context).edit().putBoolean(PERMISSION_REQUESTED, true).apply()
    }
    fun cancelNotification(context: Context) { NotificationManagerCompat.from(context).cancel(NOTIFICATION) }
    fun publicBuild() = BuildConfig.PUBLIC_UPDATE_CHECKS && BuildConfig.APPLICATION_ID == "com.pulse.bluetoothdisable"
    fun normalLauncher(context: Context) = CoverModeManager(context).activeMode() == CoverMode.DEFAULT &&
        !LauncherIconController(context).isHidden()
    @Synchronized
    internal fun recordAcceptance(context: Context, renderedEdition: Int): Boolean {
        if (renderedEdition != available(context) || renderedEdition <= 0) return false
        return prefs(context).edit().putInt(ACCEPTED, maxOf(accepted(context), renderedEdition)).commit()
    }

    fun acceptVerified(context: Context, renderedEdition: Int): Boolean {
        if (!recordAcceptance(context, renderedEdition)) return false
        NotificationManagerCompat.from(context).cancel(NOTIFICATION)
        PolicyUpdateCoordinator.checkNow(context)
        return true
    }

    fun notifyIfNeeded(context: Context) {
        if (!publicBuild() || !normalLauncher(context)) return
        val version = available(context)
        val state = prefs(context)
        val localized = com.pulse.bluetoothdisable.localization.LanguageManager.wrapContext(context)
        if (!state.getBoolean(PolicyUpdates.NOTIFY, true)) { cancelNotification(context); return }
        if (accepted(context) == 0 || version <= accepted(context) || version <= state.getInt(NOTIFIED, 0)) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val compat = NotificationManagerCompat.from(context)
        if (!compat.areNotificationsEnabled()) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, localized.getString(R.string.pc_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = localized.getString(R.string.pc_channel_description)
        })
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(context, NOTIFICATION, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        try {
            compat.notify(NOTIFICATION, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(localized.getString(R.string.pc_update_title))
                .setContentText(localized.getString(R.string.pc_notification, state.getString(PolicyUpdates.NAME, "$version.0") ?: "$version.0"))
                .setVisibility(NotificationCompat.VISIBILITY_SECRET)
                .setContentIntent(pending).setAutoCancel(true).build())
            state.edit().putInt(NOTIFIED, version).apply()
        } catch (_: SecurityException) { }
    }
}
