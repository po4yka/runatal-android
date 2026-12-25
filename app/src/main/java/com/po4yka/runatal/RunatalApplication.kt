package com.po4yka.runatal

import com.po4yka.runatal.domain.repository.QuotePackRepository
import android.app.Application
import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Constraints
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.po4yka.runatal.data.translation.AssetTranslationDatasetProvider
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.di.DefaultDispatcher
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.notification.NotificationScheduler
import com.po4yka.runatal.ui.widget.WidgetSyncManager
import com.po4yka.runatal.worker.TranslationBackfillWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import com.po4yka.runatal.util.retryStorageFailures
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.launch
import java.io.IOException
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/**
 * Application class for Runic Quotes.
 * Annotated with @HiltAndroidApp to enable Hilt dependency injection.
 * Handles app-level initialization such as database seeding.
 */
@HiltAndroidApp
class RunatalApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var quoteRepository: QuoteRepository

    @Inject
    lateinit var packRepository: QuotePackRepository

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    @DefaultDispatcher
    lateinit var defaultDispatcher: CoroutineDispatcher

    @Inject
    internal lateinit var translationDatasetProvider: AssetTranslationDatasetProvider

    @Inject
    lateinit var userPreferencesManager: UserPreferencesManager

    @Inject
    internal lateinit var notificationScheduler: NotificationScheduler

    private lateinit var applicationScope: CoroutineScope

    lateinit var widgetSyncManager: WidgetSyncManager
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        applicationScope = CoroutineScope(SupervisorJob() + defaultDispatcher)
        widgetSyncManager = WidgetSyncManager(applicationScope)
        widgetSyncManager.observePreferences(applicationContext, userPreferencesManager)
        widgetSyncManager.observeLibrary(applicationContext, quoteRepository.getAllQuotesFlow())
        notificationScheduler.start(applicationScope)

        // Seed database on app startup (infrastructure concern, not ViewModel concern)
        applicationScope.launch {
            quoteRepository.seedAtStartup(packRepository)
            if (BuildConfig.ENABLE_EXPERIMENTAL_TRANSLATE) {
                quoteRepository.observeQuoteChanges()
                    .retryStorageFailures { Log.w(TAG, "Cannot observe quotes for backfill. Retrying.", it) }
                    .collect { scheduleHistoricalTranslationBackfill() }
            }
        }
        if (BuildConfig.ENABLE_EXPERIMENTAL_TRANSLATE) {
            applicationScope.launch {
                try {
                    translationDatasetProvider.warmUp()
                } catch (exception: IOException) {
                    Log.w(TAG, "Translation dataset prewarm failed", exception)
                } catch (exception: IllegalArgumentException) {
                    Log.w(TAG, "Invalid translation dataset", exception)
                }
            }
        }
    }

    private fun scheduleHistoricalTranslationBackfill() {
        try {
            val request = OneTimeWorkRequestBuilder<TranslationBackfillWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                        .build()
                )
                .build()
            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                TranslationBackfillWorker.WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        } catch (exception: IllegalStateException) {
            Log.w(TAG, "WorkManager unavailable; skipping translation backfill scheduling", exception)
        }
    }

    /** Schedule against the new local clock while the broadcast receiver holds its pending result. */
    internal fun rescheduleNotifications() = applicationScope.launch {
        try {
            notificationScheduler.rescheduleReminders()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: IOException) {
            Log.e(TAG, "Cannot read notification settings after clock change", exception)
        } catch (exception: IllegalStateException) {
            Log.e(TAG, "Cannot reschedule reminders after clock change", exception)
        }
    }

    /** Static accessors for components needed outside of DI scope. */
    companion object {
        private const val TAG = "RunatalApp"

        /**
         * Provides access to WidgetSyncManager from components that cannot use DI
         * (e.g., BroadcastReceivers, Glance widgets).
         */
        fun widgetSyncManager(context: Context): WidgetSyncManager {
            return (context.applicationContext as RunatalApplication).widgetSyncManager
        }
    }
}

/** Wait for the canonical transaction to commit before observing quotes for backfill. */
internal suspend fun QuoteRepository.seedAtStartup(packs: QuotePackRepository) {
    flow {
        seedIfNeeded()
        emit(packs.seedIfNeeded())
    }
        .retryStorageFailures { Log.w("RunatalApp", "Cannot seed the library. Retrying.", it) }
        .single()
}
