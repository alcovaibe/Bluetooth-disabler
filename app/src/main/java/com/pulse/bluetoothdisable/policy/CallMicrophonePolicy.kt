package com.pulse.bluetoothdisable.policy

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.os.UserManager
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.admin.AppDeviceAdminReceiver
import com.pulse.bluetoothdisable.launcher.LauncherIconController
import com.pulse.bluetoothdisable.launcher.LauncherStyle
import com.pulse.bluetoothdisable.localization.LanguageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns only this DPC's microphone restriction. A call exception is global, explicit,
 * short-lived, and journaled before clearing the restriction. Never acquires audio,
 * reads numbers, uses call logs, or grants RECORD_AUDIO to any app.
 */
internal object CallMicrophonePolicy {
    private const val KEY = UserManager.DISALLOW_UNMUTE_MICROPHONE
    private const val PREFS = "microphone_call_exception"
    private const val DEADLINE = "elapsed_deadline"
    private const val RESTORE = "com.pulse.bluetoothdisable.RESTORE_MICROPHONE"
    private const val CHANNEL = "microphone_call_prompt"
    private const val NOTICE = 7421
    private const val LIMIT = 15 * 60 * 1000L
    private val _paused = MutableStateFlow(false)
    val paused = _paused.asStateFlow()

    private fun policy(c: Context) = c.getSystemService(DevicePolicyManager::class.java)
    private fun admin(c: Context) = ComponentName(c, AppDeviceAdminReceiver::class.java)
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun owner(c: Context) = policy(c).isDeviceOwnerApp(c.packageName)
    private fun ownRestriction(c: Context) = policy(c).getUserRestrictions(admin(c)).getBoolean(KEY)
    private fun deadline(c: Context) = prefs(c).getLong(DEADLINE, 0)
    private fun alarm(c: Context) = c.getSystemService(AlarmManager::class.java)
    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 7422,
        Intent(c, MicrophoneCallReceiver::class.java).setAction(RESTORE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun inCall(c: Context): Boolean = try {
        c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            c.getSystemService(TelecomManager::class.java)?.isInCall == true
    } catch (_: RuntimeException) { false }

    @Synchronized fun isBlocked(c: Context): Boolean {
        if (deadline(c) != 0L && (!inCall(c) || SystemClock.elapsedRealtime() >= deadline(c))) restore(c)
        return ownRestriction(c)
    }

    @Synchronized fun setBlocked(c: Context, blocked: Boolean) {
        check(owner(c))
        if (blocked) policy(c).addUserRestriction(admin(c), KEY)
        else policy(c).clearUserRestriction(admin(c), KEY)
        check(ownRestriction(c) == blocked)
        finish(c)
        if (!blocked) cancelPrompt(c)
    }

    @Synchronized fun allowForCall(c: Context): Boolean {
        return try {
            if (!owner(c) || !inCall(c) || !ownRestriction(c) || deadline(c) != 0L) return false
            val until = SystemClock.elapsedRealtime() + LIMIT
            check(prefs(c).edit().putLong(DEADLINE, until).commit())
            // Register recovery before relaxing the policy. Android may defer an inexact
            // alarm; the call-end broadcast, startup and policy reads are independent backups.
            alarm(c).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, until, pending(c))
            if (!inCall(c)) { restore(c); return false }
            policy(c).clearUserRestriction(admin(c), KEY)
            check(!ownRestriction(c))
            _paused.value = true
            cancelPrompt(c)
            true
        } catch (_: RuntimeException) {
            if (deadline(c) != 0L) restore(c)
            false
        }
    }

    private fun finish(c: Context) {
        check(prefs(c).edit().remove(DEADLINE).commit())
        alarm(c).cancel(pending(c))
        _paused.value = false
    }

    @Synchronized fun recoverOnStartup(c: Context) {
        if (deadline(c) != 0L) restore(c)
    }

    private fun restore(c: Context) {
        try {
            if (owner(c)) {
                policy(c).addUserRestriction(admin(c), KEY)
                check(ownRestriction(c))
            }
            finish(c)
            cancelPrompt(c)
        } catch (_: RuntimeException) {
            // Preserve the journal and retry rather than claiming success.
            _paused.value = true
            runCatching { alarm(c).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 60_000L, pending(c)) }
        }
    }

    @Synchronized fun receive(c: Context, intent: Intent) {
        if (intent.action == RESTORE || intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (deadline(c) != 0L) restore(c)
            cancelPrompt(c)
            return
        }
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (state == TelephonyManager.EXTRA_STATE_IDLE || !inCall(c)) {
            if (deadline(c) != 0L) restore(c)
            cancelPrompt(c)
        } else if (state == TelephonyManager.EXTRA_STATE_RINGING || state == TelephonyManager.EXTRA_STATE_OFFHOOK) {
            if (owner(c) && ownRestriction(c) && deadline(c) == 0L) showPrompt(c)
        }
    }

    fun cancelPrompt(c: Context) {
        c.getSystemService(NotificationManager::class.java).cancel(NOTICE)
    }

    private fun showPrompt(c: Context) {
        // Never launch the protected interface through a cover-mode alias.
        if (!LauncherIconController(c).isExclusivelyEnabled(LauncherStyle.DEFAULT)) return
        val manager = c.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val localized = LanguageManager.wrapContext(c)
        manager.createNotificationChannel(NotificationChannel(CHANNEL,
            localized.getString(R.string.mic_call_notification_title), NotificationManager.IMPORTANCE_DEFAULT))
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(c.packageName, "${c.packageName}.LauncherAlias"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val open = PendingIntent.getActivity(c, NOTICE, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTICE, Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_qs_bluetooth_disable)
            .setContentTitle(localized.getString(R.string.mic_call_notification_title))
            .setContentText(localized.getString(R.string.mic_call_notification_text))
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setContentIntent(open).setAutoCancel(true).build())
    }
}

class MicrophonePhoneStateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TelephonyManager.ACTION_PHONE_STATE_CHANGED) {
            runCatching { CallMicrophonePolicy.receive(context, intent) }
        }
    }
}

class MicrophoneCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // The timeout targets this non-exported component with an immutable PendingIntent.
        runCatching { CallMicrophonePolicy.receive(context, intent) }
    }
}
