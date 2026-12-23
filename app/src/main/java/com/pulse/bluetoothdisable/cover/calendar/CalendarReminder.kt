package com.pulse.bluetoothdisable.cover.calendar

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.cover.CoverMode
import com.pulse.bluetoothdisable.cover.CoverModeStore
import com.pulse.bluetoothdisable.localization.LanguageManager
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** WorkManager provides best-effort delivery, not exact alarms. No note text enters WorkManager data. */
internal object CalendarReminder {
    const val ALL_TAG = "calendar-reminders"
    private const val CHANNEL = "calendar_reminders"
    private const val RESCHEDULE = "calendar-reminders-reschedule"
    private const val NOTE_ID = "note_id"
    private const val REVISION = "revision"
    private const val OCCURRENCE = "occurrence"
    const val EXTRA_DATE = "calendar_reminder_date"
    val options = listOf("none", "at_start", "15_min", "60_min")

    data class Plan(val date: LocalDate, val due: Instant)

    fun plan(note: CalendarNote, now: Instant, zone: ZoneId): Plan? {
        val minutes = when (note.reminder) { "at_start" -> 0L; "15_min" -> 15L; "60_min" -> 60L; else -> return null }
        val time = if (note.isAllDay) LocalTime.of(9, 0) else runCatching { LocalTime.parse(note.startTime) }.getOrNull() ?: return null
        val today = now.atZone(zone).toLocalDate()
        var date = if (note.date >= today) note.date else {
            if (CalendarRecurrence.occursOn(note, today)) today else CalendarRecurrence.nextAfter(note, today) ?: return null
        }
        // If today's reminder is already past, schedule the next actual occurrence.
        repeat(2) {
            val due = date.atTime(time).atZone(zone).minusMinutes(minutes).toInstant()
            if (due.isAfter(now)) return Plan(date, due)
            date = CalendarRecurrence.nextAfter(note, date) ?: return null
        }
        return null
    }

    fun update(context: Context, note: CalendarNote) {
        val manager = WorkManager.getInstance(context)
        manager.cancelAllWorkByTag(tag(note.id)).result.get()
        NotificationManagerCompat.from(context).cancel(ALL_TAG, note.id.hashCode())
        schedule(context, note, Instant.now())
    }

    fun cancel(context: Context, id: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag(tag(id)).result.get()
        NotificationManagerCompat.from(context).cancel(ALL_TAG, id.hashCode())
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelAllWorkByTag(ALL_TAG)
        WorkManager.getInstance(context).cancelUniqueWork(RESCHEDULE)
        context.getSystemService(NotificationManager::class.java)?.let { manager ->
            manager.activeNotifications.filter { it.tag == ALL_TAG }.forEach { manager.cancel(it.tag, it.id) }
        }
    }

    fun schedule(context: Context, note: CalendarNote, now: Instant) {
        val plan = plan(note, now, ZoneId.systemDefault()) ?: return
        val request = OneTimeWorkRequestBuilder<CalendarReminderWorker>()
            .setInputData(workDataOf(NOTE_ID to note.id, REVISION to note.updatedAt, OCCURRENCE to plan.date.toString()))
            .setInitialDelay(Duration.between(now, plan.due).toMillis().coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .addTag(ALL_TAG).addTag(tag(note.id)).build()
        WorkManager.getInstance(context).enqueueUniqueWork("${tag(note.id)}-${note.updatedAt}-${plan.date}", ExistingWorkPolicy.KEEP, request).result.get()
    }

    fun enqueueReschedule(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            RESCHEDULE, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<CalendarRescheduleWorker>().build(),
        )
    }

    private fun tag(id: String) = "calendar-reminder-$id"

    fun deliver(context: Context, note: CalendarNote, date: LocalDate) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val compat = NotificationManagerCompat.from(context)
        if (!compat.areNotificationsEnabled()) return
        val localized = LanguageManager.wrapContext(context)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, localized.getString(R.string.calendar_reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val intent = Intent(context, CalendarCoverActivity::class.java)
            .setData(Uri.parse("calendar-reminder://${note.id}/$date"))
            .putExtra(EXTRA_DATE, date.toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(context, note.id.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val title = note.title.ifBlank { localized.getString(R.string.calendar_note) }
        try {
            compat.notify(ALL_TAG, note.id.hashCode(), NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_today)
                .setContentTitle(title)
                .setContentText(localized.getString(R.string.calendar_reminder_notification))
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pending).setAutoCancel(true).build())
        } catch (_: SecurityException) { }
    }

    fun noteId(params: WorkerParameters) = params.inputData.getString(NOTE_ID)
    fun revision(params: WorkerParameters) = params.inputData.getLong(REVISION, -1)
    fun occurrence(params: WorkerParameters) = params.inputData.getString(OCCURRENCE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}

class CalendarReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val workerParams = params
    override suspend fun doWork(): Result {
        val id = CalendarReminder.noteId(workerParams) ?: return Result.failure()
        val date = CalendarReminder.occurrence(workerParams) ?: return Result.failure()
        val note = try { LocalCalendarNotesRepository(applicationContext).notes().firstOrNull { it.id == id } }
            catch (_: Exception) { return Result.retry() } ?: return Result.success()
        if (isStopped || note.updatedAt != CalendarReminder.revision(workerParams) || !CalendarRecurrence.occursOn(note, date)) return Result.success()
        if (CoverModeStore(applicationContext).activeMode() == CoverMode.CALENDAR) CalendarReminder.deliver(applicationContext, note, date)
        return try {
            if (isStopped) return Result.success()
            val current = LocalCalendarNotesRepository(applicationContext).notes().firstOrNull { it.id == id } ?: return Result.success()
            if (current.updatedAt != note.updatedAt || isStopped) return Result.success()
            CalendarReminder.schedule(applicationContext, current, Instant.now())
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}

/** Recompute wall-clock reminders after reboot, timezone or clock changes. */
class CalendarReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in setOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)) {
            CalendarReminder.enqueueReschedule(context.applicationContext)
        }
    }
}

class CalendarRescheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            LocalCalendarNotesRepository(applicationContext).notes().filter { it.reminder != "none" }.forEach { note ->
                if (isStopped) return Result.retry()
                CalendarReminder.update(applicationContext, note)
            }
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }
}
