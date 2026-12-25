package com.po4yka.runatal.worker

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.po4yka.runatal.RunatalApplication
import com.po4yka.runatal.ui.widget.DefaultWidgetRefreshRunner
import com.po4yka.runatal.ui.widget.WidgetRefreshRunner
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import kotlinx.coroutines.CancellationException

/**
 * WorkManager worker that updates the widget daily.
 * Uses Hilt for dependency injection.
 */
@HiltWorker
class WidgetUpdateWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    private var refreshRunner: WidgetRefreshRunner = DefaultWidgetRefreshRunner

    private var reschedule: suspend (Context) -> Unit = { context ->
        RunatalApplication.widgetSyncManager(context).reschedule(context)
    }

    internal constructor(
        appContext: Context,
        workerParams: WorkerParameters,
        refreshRunner: WidgetRefreshRunner,
        reschedule: suspend (Context) -> Unit
    ) : this(appContext, workerParams) {
        this.refreshRunner = refreshRunner
        this.reschedule = reschedule
    }

    override suspend fun doWork(): Result {
        return try {
            refreshRunner.refreshAll(applicationContext)
            reschedule(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.e(TAG, "IO error updating widget, attempt $runAttemptCount", e)
            // Retry on failure
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                Result.retry()
            } else {
                Log.e(TAG, "Max retry attempts reached, failing widget update", e)
                Result.failure()
            }
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Invalid state while updating widget", e)
            Result.failure()
        }
    }

    /** Work name and retry configuration constants. */
    companion object {
        private const val TAG = "WidgetUpdateWorker"
        const val WORK_NAME = "widget_update_worker"
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
