package com.pulse.bluetoothdisable.privacy

import android.content.Context
import androidx.work.*
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

internal object PolicyUpdateCoordinator {
    private const val PERIODIC = "bd-policy-weekly"
    private const val IMMEDIATE = "bd-policy-immediate"
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun schedule(context: Context) {
        if (!PolicyManager.publicBuild()) return
        val request = PeriodicWorkRequestBuilder<PolicyUpdateWorker>(7, TimeUnit.DAYS, 6, TimeUnit.HOURS)
            .setConstraints(network).setInitialDelay(delayUntilSunday(), TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }
    fun checkNow(context: Context) {
        if (!PolicyManager.publicBuild() || !PolicyManager.normalLauncher(context)) return
        val request = OneTimeWorkRequestBuilder<PolicyUpdateWorker>().setConstraints(network)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(IMMEDIATE, ExistingWorkPolicy.KEEP, request)
    }
    internal fun delayUntilSunday(now: ZonedDateTime = ZonedDateTime.now()): Long {
        var next = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).withHour(9).withMinute(0).withSecond(0).withNano(0)
        if (!next.isAfter(now)) next = next.plusWeeks(1)
        return Duration.between(now, next).toMillis()
    }
}

class PolicyUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (!PolicyManager.publicBuild() || !PolicyManager.normalLauncher(applicationContext)) return@withContext Result.success()
        val ok = PolicyUpdates.check(applicationContext, retry = runAttemptCount > 0)
        PolicyManager.notifyIfNeeded(applicationContext)
        if (ok) Result.success() else if (runAttemptCount >= 2) Result.failure() else Result.retry()
    }
}
