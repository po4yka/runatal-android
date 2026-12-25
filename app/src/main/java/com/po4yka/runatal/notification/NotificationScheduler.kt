package com.po4yka.runatal.notification

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.await
import androidx.work.WorkManager
import com.po4yka.runatal.data.preferences.NotificationPreferencesSnapshot
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.worker.DailyQuoteNotificationWorker
import com.po4yka.runatal.worker.PackUpdateNotificationWorker
import com.po4yka.runatal.worker.StreakNotificationWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Application-scope scheduling follows requested settings and current system access. */
@Singleton
internal class NotificationScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferences: UserPreferencesManager,
    private val publisher: NotificationPublisher,
    private val delivery: NotificationDelivery,
    private val catalogue: BundledPackCatalogue
) {
    private val scheduleMutex = Mutex()

    // Resolved after Application member injection, when HiltWorkerFactory is available.
    private val workManager: WorkManager get() = WorkManager.getInstance(context)

    fun start(scope: CoroutineScope) {
        publisher.createChannels()
        scope.launch {
            while (isActive) {
                try {
                    observeSettings()
                    break
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: IOException) {
                    Log.e(TAG, "Cannot read notification settings, retrying after cancellation of work", exception)
                } catch (exception: IllegalStateException) {
                    Log.e(TAG, "Cannot schedule notifications, retrying after cancellation of work", exception)
                }
                // Do not deliver from defaults while the persisted settings are unavailable.
                cancelAll()
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private suspend fun observeSettings() {
        if (preferences.notificationPackCatalogue() == null) {
            preferences.markNotificationPackCatalogue(catalogue.fingerprints())
        }
        combine(preferences.notificationPreferencesFlow.distinctUntilChanged(), publisher.accessChecks) {
            prefs, _ -> prefs
        }.collect { prefs -> synchronize(prefs, publisher.snapshot()) }
    }

    suspend fun synchronize(prefs: NotificationPreferencesSnapshot, access: NotificationAccess) {
        scheduleMutex.withLock {
            scheduleReminder(NotificationKind.DAILY, prefs.dailyQuote && access.allows(NotificationKind.DAILY))
            scheduleReminder(NotificationKind.STREAK, prefs.streak && access.allows(NotificationKind.STREAK))
        }
        if (prefs.packUpdates && access.allows(NotificationKind.PACKS)) {
            workManager.enqueueUniqueWork(PACK_WORK, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<PackUpdateNotificationWorker>().build())
        } else {
            cancel(NotificationKind.PACKS)
            if (!prefs.packUpdates) preferences.markNotificationPackCatalogue(catalogue.fingerprints())
        }
    }

    /** Recalculate one completed reminder or both reminders after a system clock change. */
    suspend fun rescheduleReminders(
        kind: NotificationKind? = null,
        now: ZonedDateTime = ZonedDateTime.now()
    ) = scheduleMutex.withLock {
        val prefs = preferences.notificationPreferencesFlow.first()
        val access = publisher.snapshot()
        if (kind == null || kind == NotificationKind.DAILY) {
            scheduleReminder(NotificationKind.DAILY, prefs.dailyQuote && access.allows(NotificationKind.DAILY), now)
        }
        if (kind == null || kind == NotificationKind.STREAK) {
            scheduleReminder(NotificationKind.STREAK, prefs.streak && access.allows(NotificationKind.STREAK), now)
        }
    }

    private suspend fun scheduleReminder(
        kind: NotificationKind,
        enabled: Boolean,
        overrideFrom: ZonedDateTime? = null
    ) {
        if (!enabled) {
            cancel(kind)
            return
        }
        val builder = when (kind) {
            NotificationKind.DAILY -> PeriodicWorkRequestBuilder<DailyQuoteNotificationWorker>(1, TimeUnit.DAYS)
            NotificationKind.STREAK -> PeriodicWorkRequestBuilder<StreakNotificationWorker>(1, TimeUnit.DAYS)
            NotificationKind.PACKS -> error("Pack notifications are not periodic")
        }
        val hour = if (kind == NotificationKind.DAILY) MORNING_HOUR else EVENING_HOUR
        val policy = if (overrideFrom == null) {
            // Starting the app must not postpone a reminder that is already due.
            builder.setInitialDelay(delayUntilHour(hour).toMillis(), TimeUnit.MILLISECONDS)
            ExistingPeriodicWorkPolicy.KEEP
        } else {
            val next = overrideFrom.plus(delayUntilHour(hour, overrideFrom))
            builder.setNextScheduleTimeOverride(next.toInstant().toEpochMilli())
            ExistingPeriodicWorkPolicy.UPDATE
        }
        workManager.enqueueUniquePeriodicWork(workName(kind), policy, builder.build()).await()
    }

    private suspend fun cancel(kind: NotificationKind) {
        delivery.cancel(kind)
        try {
            workManager.cancelUniqueWork(workName(kind))
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "WorkManager unavailable while cancelling ${kind.name}", exception)
        }
    }

    private suspend fun cancelAll() { NotificationKind.entries.forEach { cancel(it) } }

    companion object {
        const val DAILY_WORK = "daily_quote_notification"
        const val STREAK_WORK = "reading_streak_notification"
        const val PACK_WORK = "bundled_pack_update_notification"
        private const val RETRY_DELAY_MS = 60_000L
        private const val MORNING_HOUR = 9
        private const val EVENING_HOUR = 20
        private const val TAG = "NotificationScheduler"

        fun workName(kind: NotificationKind): String = when (kind) {
            NotificationKind.DAILY -> DAILY_WORK
            NotificationKind.STREAK -> STREAK_WORK
            NotificationKind.PACKS -> PACK_WORK
        }

        fun delayUntilHour(hour: Int, now: ZonedDateTime = ZonedDateTime.now()): Duration {
            var next = now.withHour(hour).withMinute(0).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return Duration.between(now, next)
        }
    }
}
