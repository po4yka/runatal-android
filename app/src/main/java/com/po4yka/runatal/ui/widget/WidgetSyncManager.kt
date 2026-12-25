package com.po4yka.runatal.ui.widget

import com.po4yka.runatal.util.retryStorageFailures
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.domain.model.Quote
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import com.po4yka.runatal.worker.WidgetUpdateWorker
import dagger.hilt.android.EntryPointAccessors
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Coordinates widget refreshes and WorkManager scheduling.
 * Requires an externally-managed CoroutineScope tied to the application lifecycle.
 */
class WidgetSyncManager internal constructor(
    private val scope: CoroutineScope,
    private val refreshRunner: WidgetRefreshRunner = DefaultWidgetRefreshRunner,
    private val workScheduler: WidgetWorkScheduler = WorkManagerWidgetWorkScheduler,
    private val updateModeReader: WidgetUpdateModeReader = HiltWidgetUpdateModeReader,
    private val clock: Clock? = null
) {

    private val scheduleMutex = Mutex()

    /** Refreshes only after widget-affecting preference writes have been committed. */
    fun observePreferences(context: Context, repository: UserPreferencesRepository): Job = scope.launch {
        val appContext = context.applicationContext
        repository.persistedPreferences.map { it.widgetPreferences() }.distinctUntilChanged()
            .retryWhen { error, _ ->
                if (error !is IOException) return@retryWhen false
                delay(OBSERVATION_RETRY_MS)
                true
            }
            .collect { persisted ->
                refreshRunner.refreshAll(appContext)
                scheduleMutex.withLock {
                    schedule(appContext, WidgetUpdateMode.fromPersistedValue(persisted.widgetUpdateMode))
                }
            }
    }

    /** Keep active selections. The loader checks each rendered snapshot against the current quote. */
    fun observeLibrary(context: Context, quotes: Flow<List<Quote>>): Job = scope.launch {
        var previousIds: Set<Long>? = null
        quotes.retryStorageFailures {
            android.util.Log.w("WidgetSyncManager", "Cannot observe library. Retrying.", it)
        }.map { library ->
            library.associateBy({ it.id }, { if (it.isFavorite) it.copy(isFavorite = false) else it })
        }.distinctUntilChanged().collect { current ->
            // A tap can select a new row before Room delivers its insertion to this observer.
            val previous = previousIds
            fun retain(id: Long, text: String, author: String): Boolean {
                val quote = current[id] ?: return false
                if (previous == null || id in previous) return true
                return quote.textLatin == text && quote.author == author
            }
            WidgetContentLock.mutex.withLock {
                WidgetStateCache.retainQuotes(::retain)
                PersistentWidgetStateCache.retainQuotes(context.applicationContext, ::retain)
            }
            previousIds = current.keys
            refreshRunner.refreshAll(context.applicationContext)
        }
    }

    /** Triggers an asynchronous refresh of all widget instances. */
    fun refreshAllAsync(context: Context) {
        scope.launch {
            refreshRunner.refreshAll(context.applicationContext)
        }
    }

    /** Asynchronously reschedules the periodic widget update work. */
    fun rescheduleAsync(context: Context) {
        launchScheduleUpdate { reschedule(context.applicationContext) }
    }

    /** Refreshes all widgets and reschedules the periodic update work. */
    fun refreshAndRescheduleAsync(context: Context, clockChanged: Boolean = false): Job =
        launchScheduleUpdate {
            val appContext = context.applicationContext
            if (!clockChanged || updateModeReader.read(appContext) != WidgetUpdateMode.MANUAL) {
                refreshRunner.refreshAll(appContext)
            }
            reschedule(appContext)
        }

    // Broadcasts have a deadline. Keep the existing schedule during an outage and let the observer recover.
    private fun launchScheduleUpdate(update: suspend () -> Unit): Job = scope.launch {
        try {
            update()
        } catch (error: IOException) {
            Log.w("WidgetSyncManager", "Cannot update the widget schedule", error)
        }
    }

    /** Cancels the scheduled periodic widget update work. */
    fun cancelSchedule(context: Context) {
        workScheduler.cancel(context.applicationContext)
    }

    /** Recalculate the next local boundary after each run, including daylight saving changes. */
    internal suspend fun reschedule(context: Context) = scheduleMutex.withLock {
        val appContext = context.applicationContext
        schedule(appContext, updateModeReader.read(appContext))
    }

    private suspend fun schedule(context: Context, updateMode: WidgetUpdateMode) {
        val intervalHours = updateMode.intervalHours
        if (intervalHours == null || !workScheduler.hasWidgets(context)) {
            workScheduler.cancel(context)
            return
        }
        val now = ZonedDateTime.now(clock ?: Clock.systemDefaultZone())
        val nextHour = (now.hour / intervalHours + 1) * intervalHours
        val next = now.toLocalDate().atStartOfDay().plusHours(nextHour.toLong()).atZone(now.zone)
        workScheduler.enqueuePeriodicRefresh(context, intervalHours.toLong(), next.toInstant())
        // The host can remove the last instance while the enqueue operation is in flight.
        if (!workScheduler.hasWidgets(context)) workScheduler.cancel(context)
    }
}

private fun UserPreferences.widgetPreferences() = UserPreferences(
    selectedScript = selectedScript,
    selectedFont = selectedFont,
    widgetUpdateMode = widgetUpdateMode,
    widgetDisplayMode = widgetDisplayMode,
    themeMode = themeMode,
    themePack = themePack,
    dynamicColorEnabled = dynamicColorEnabled,
    highContrastEnabled = highContrastEnabled,
    largeRunesEnabled = largeRunesEnabled,
    fontSize = fontSize
)

internal interface WidgetWorkScheduler {
    fun hasWidgets(context: Context): Boolean

    suspend fun enqueuePeriodicRefresh(context: Context, intervalHours: Long, next: Instant)

    fun cancel(context: Context)
}

internal object WorkManagerWidgetWorkScheduler : WidgetWorkScheduler {
    override fun hasWidgets(context: Context): Boolean {
        val manager = context.getSystemService(AppWidgetManager::class.java) ?: return false
        val provider = ComponentName(context, RunatalWidgetReceiver::class.java)
        return manager.getAppWidgetIds(provider).isNotEmpty()
    }

    override suspend fun enqueuePeriodicRefresh(context: Context, intervalHours: Long, next: Instant) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()

        val workRequest = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            repeatInterval = intervalHours,
            repeatIntervalTimeUnit = TimeUnit.HOURS
        )
            .setNextScheduleTimeOverride(next.toEpochMilli())
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WidgetUpdateWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            workRequest
        ).await()
    }

    override fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(WidgetUpdateWorker.WORK_NAME)
    }
}

internal interface WidgetUpdateModeReader {
    suspend fun read(context: Context): WidgetUpdateMode
}

internal object HiltWidgetUpdateModeReader : WidgetUpdateModeReader {
    override suspend fun read(context: Context): WidgetUpdateMode {
        val entryPoint = EntryPointAccessors.fromApplication(
            context,
            WidgetEntryPoint::class.java
        )
        val preferences = entryPoint.userPreferencesManager().readWidgetPreferences()
        return WidgetUpdateMode.fromPersistedValue(preferences.widgetUpdateMode)
    }
}

// A temporary read failure must never turn a manual selection into a daily selection.
internal suspend fun UserPreferencesRepository.readWidgetPreferences(): UserPreferences =
    persistedPreferences.retryWhen { error, attempt ->
        if (error !is IOException || attempt > 0L) return@retryWhen false
        delay(SNAPSHOT_RETRY_MS)
        true
    }.first()

private const val SNAPSHOT_RETRY_MS = 250L
private const val OBSERVATION_RETRY_MS = 2_000L
