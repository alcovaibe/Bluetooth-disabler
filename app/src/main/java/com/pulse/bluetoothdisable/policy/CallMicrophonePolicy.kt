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
import android.os.Build
import android.provider.Settings
import com.pulse.bluetoothdisable.removal.handlers.MicrophoneExceptionDetail
import com.pulse.bluetoothdisable.removal.handlers.ExceptionKind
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
internal enum class MicrophoneMode { STRICT, CALLS, TIMED, MANUAL }

internal object CallMicrophonePolicy {
    private const val KEY = UserManager.DISALLOW_UNMUTE_MICROPHONE
    private const val PREFS = "microphone_call_exception"
    private const val DEADLINE = "elapsed_deadline"
    private const val EXCEPTION_KIND = "exception_kind"
    private const val BOOT = "creation_boot_count"
    private const val MODE = "mode"
    private const val TIMED_SECONDS = "timed_seconds"
    private const val CALL = "call"
    private const val TIMED = "timed"
    val durations = listOf(30, 60, 300, 600, 900)
    private const val RESTORE = "com.pulse.bluetoothdisable.RESTORE_MICROPHONE"
    private const val CHANNEL = "microphone_call_prompt"
    private const val NOTICE = 7421
    private const val CALL_CHECK = 15 * 60 * 1000L
    private const val CALL_LIMIT = 2 * 60 * 60 * 1000L
    private val _paused = MutableStateFlow(false)
    val paused = _paused.asStateFlow()

    private fun policy(c: Context) = c.getSystemService(DevicePolicyManager::class.java)
    private fun admin(c: Context) = ComponentName(c, AppDeviceAdminReceiver::class.java)
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun owner(c: Context) = policy(c).isDeviceOwnerApp(c.packageName)
    private fun ownRestriction(c: Context) = policy(c).getUserRestrictions(admin(c)).getBoolean(KEY) ||
        (Build.VERSION.SDK_INT >= 34 && policy(c).getUserRestrictionsGlobally().getBoolean(KEY))
    internal fun bootCount(c: Context): Int? =
        Settings.Global.getInt(c.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
    private fun deadline(c: Context) = prefs(c).getLong(DEADLINE, 0)
    private fun exceptionKind(c: Context) = prefs(c).getString(EXCEPTION_KIND, CALL)
    fun mode(c: Context): MicrophoneMode = runCatching {
        MicrophoneMode.valueOf(prefs(c).getString(MODE, MicrophoneMode.CALLS.name)!!)
    }.getOrDefault(MicrophoneMode.STRICT)
    fun timedSeconds(c: Context): Int = prefs(c).getInt(TIMED_SECONDS, 60).takeIf { it in durations } ?: 60
    fun available(c: Context): Boolean = runCatching {
        owner(c) && c.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)
    }.getOrDefault(false)
    fun setMode(c: Context, value: MicrophoneMode): Boolean = PolicyTransactions.mutateOrElse(false) {
        try {
            check(available(c))
            if (deadline(c) != 0L) {
                restore(c)
                check(deadline(c) == 0L && ownRestriction(c))
            }
            check(prefs(c).edit().putString(MODE, value.name).commit())
            if (value != MicrophoneMode.CALLS) cancelPrompt(c)
            true
        } catch (_: RuntimeException) { false }
    }

    fun setTimedSeconds(c: Context, seconds: Int): Boolean = PolicyTransactions.mutateOrElse(false) {
        try {
            check(available(c) && seconds in durations)
            prefs(c).edit().putInt(TIMED_SECONDS, seconds).commit()
        } catch (_: RuntimeException) { false }
    }
    private fun alarm(c: Context) = c.getSystemService(AlarmManager::class.java)
    private fun pending(c: Context) = PendingIntent.getBroadcast(c, 7422,
        Intent(c, MicrophoneCallReceiver::class.java).setAction(RESTORE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun existingPending(c: Context) = PendingIntent.getBroadcast(c, 7422,
        Intent(c, MicrophoneCallReceiver::class.java).setAction(RESTORE),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)

    /** Read boot provenance from the original journal, not the current boot. */
    internal fun removalException(c: Context): MicrophoneExceptionDetail? = PolicyTransactions.serialized {
        if (!hasPendingException(c)) return@serialized null
        val kind = when (exceptionKind(c)) {
            CALL -> ExceptionKind.CALL
            TIMED -> ExceptionKind.TIMED
            else -> error("Unknown exception kind")
        }
        MicrophoneExceptionDetail(kind, deadline(c),
            prefs(c).getInt(BOOT, -1).takeIf { it >= 0 }, existingPending(c) != null)
    }

    /** Called only by the checkpoint-verified adapter; never rearm a call or stale timer. */
    internal fun applyRemovalException(c: Context, before: MicrophoneExceptionDetail?,
        after: MicrophoneExceptionDetail?, authorized: () -> Boolean) = PolicyTransactions.serialized {
        check(owner(c) && authorized() && removalException(c) == before)
        check((before == null) != (after == null))
        if (after == null) {
            check(before != null && before.kind == ExceptionKind.TIMED && before.bootCount == bootCount(c))
            check(authorized())
            finish(c)
            cancelPrompt(c)
        } else {
            check(after.kind == ExceptionKind.TIMED && after.alarmTokenPresent &&
                after.bootCount != null && after.bootCount == bootCount(c) &&
                SystemClock.elapsedRealtime() in 0L until after.elapsedDeadline)
            check(authorized())
            check(prefs(c).edit().putLong(DEADLINE, after.elapsedDeadline)
                .putString(EXCEPTION_KIND, TIMED).putInt(BOOT, after.bootCount).commit())
            scheduleRecovery(c)
            _paused.value = true
        }
        check(removalException(c) == after)
    }

    fun inCall(c: Context): Boolean = try {
        c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            c.getSystemService(TelecomManager::class.java)?.isInCall == true
    } catch (_: RuntimeException) { false }

    fun isBlocked(c: Context): Boolean = PolicyTransactions.serialized {
        if (deadline(c) != 0L && (SystemClock.elapsedRealtime() >= deadline(c) ||
                (exceptionKind(c) == CALL && !inCall(c)))) PolicyTransactions.mutate { restore(c) }
        ownRestriction(c)
    }

    /** A pending restore is still relevant after expiry. This read must never trigger it. */
    fun hasPendingException(c: Context): Boolean = PolicyTransactions.serialized {
        val until = deadline(c)
        if (until == 0L) {
            check(!prefs(c).contains(DEADLINE) && !prefs(c).contains(EXCEPTION_KIND) && !prefs(c).contains(BOOT))
            return@serialized false
        }
        check(until > 0L && exceptionKind(c) in setOf(CALL, TIMED))
        true
    }

    fun setBlocked(c: Context, blocked: Boolean): Unit = PolicyTransactions.mutate {
        check(owner(c))
        if (blocked) policy(c).addUserRestriction(admin(c), KEY)
        else policy(c).clearUserRestriction(admin(c), KEY)
        check(ownRestriction(c) == blocked)
        finish(c)
        if (!blocked) cancelPrompt(c)
    }

    fun allowForCall(c: Context): Boolean = PolicyTransactions.mutateOrElse(false) {
        if (mode(c) != MicrophoneMode.CALLS || !inCall(c)) false
        else beginException(c, CALL, CALL_LIMIT)
    }

    fun allowTemporarily(c: Context, seconds: Int): Boolean = PolicyTransactions.mutateOrElse(false) {
        if (mode(c) != MicrophoneMode.TIMED || seconds !in durations) false
        else beginException(c, TIMED, seconds * 1000L)
    }

    private fun scheduleRecovery(c: Context) {
        val until = deadline(c)
        val next = if (exceptionKind(c) == CALL)
            minOf(until, SystemClock.elapsedRealtime() + CALL_CHECK) else until
        alarm(c).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, next, pending(c))
    }

    private fun beginException(c: Context, kind: String, duration: Long): Boolean {
        return try {
            if (!available(c) || !ownRestriction(c) || deadline(c) != 0L) return false
            val until = SystemClock.elapsedRealtime() + duration
            val boot = bootCount(c) ?: return false
            check(prefs(c).edit().putLong(DEADLINE, until).putString(EXCEPTION_KIND, kind).putInt(BOOT, boot).commit())
            // Persist recovery and arm its alarm before relaxing this DPC's restriction.
            scheduleRecovery(c)
            if (kind == CALL && !inCall(c)) { restore(c); return false }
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
        existingPending(c)?.let {
            alarm(c).cancel(it)
            it.cancel()
        }
        check(prefs(c).edit().remove(DEADLINE).remove(EXCEPTION_KIND).remove(BOOT).commit())
        _paused.value = false
    }

    fun recoverOnStartup(c: Context): Unit = PolicyTransactions.mutateOrElse(Unit) {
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

    fun receive(c: Context, intent: Intent): Unit = PolicyTransactions.mutateOrElse(Unit) {
        if (intent.action == RESTORE) {
            if (deadline(c) != 0L) {
                if (exceptionKind(c) == CALL && inCall(c) && SystemClock.elapsedRealtime() < deadline(c)) {
                    // A long call remains usable; check again, with a two-hour upper bound.
                    try { scheduleRecovery(c) } catch (_: RuntimeException) { restore(c) }
                } else restore(c)
            }
            cancelPrompt(c)
            return@mutateOrElse
        }
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (deadline(c) != 0L) restore(c)
            cancelPrompt(c)
            return@mutateOrElse
        }
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return@mutateOrElse
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE)
        if (!inCall(c)) {
            // An unrelated phone-state broadcast must not end a recording exception.
            if (deadline(c) != 0L && exceptionKind(c) == CALL) restore(c)
            cancelPrompt(c)
        } else if (state == TelephonyManager.EXTRA_STATE_RINGING || state == TelephonyManager.EXTRA_STATE_OFFHOOK) {
            if (mode(c) == MicrophoneMode.CALLS && owner(c) && ownRestriction(c) && deadline(c) == 0L) showPrompt(c)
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
