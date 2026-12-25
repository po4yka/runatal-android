package com.po4yka.runatal.notification

import android.Manifest
import android.app.Application
import android.content.Context
import android.app.NotificationManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.ReadingStats
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.util.TimeProvider
import com.po4yka.runatal.worker.DailyQuoteNotificationWorker
import com.po4yka.runatal.worker.PackUpdateNotificationWorker
import com.po4yka.runatal.worker.StreakNotificationWorker
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Real WorkManager test driver executes the concrete worker and Android notification API. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class NotificationWorkManagerTest {
    private lateinit var context: Context
    private lateinit var preferences: UserPreferencesManager
    private lateinit var publisher: NotificationPublisher
    private lateinit var delivery: NotificationDelivery
    private lateinit var scheduler: NotificationScheduler
    private lateinit var factory: WorkerFactory
    private lateinit var quotes: QuoteRepository
    private lateinit var directory: File
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        directory = kotlin.io.path.createTempDirectory("notification-work-test").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        preferences = UserPreferencesManager(PreferenceDataStoreFactory.create(scope = scope) {
            File(directory, "notifications.preferences_pb")
        })
        publisher = NotificationPublisher(context).apply { createChannels() }
        quotes = mockk()
        coEvery { quotes.quoteOfTheDay() } returns Quote(1L, "A daily library quote", "Author", null, null, null)
        coEvery { quotes.getQuoteById(1L) } returns Quote(1L, "A daily library quote", "Author", null, null, null)
        val readings = mockk<ReadingHistoryRepository>()
        every { readings.stats() } returns flowOf(ReadingStats(0, 0, null))
        val time = mockk<TimeProvider>()
        every { time.getCurrentDate() } returns LocalDate.of(2026, 10, 9)
        val catalogue = BundledPackCatalogue()
        delivery = NotificationDelivery(preferences, publisher, quotes, readings, catalogue, time)
        factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String,
                workerParameters: WorkerParameters): ListenableWorker? = when (workerClassName) {
                DailyQuoteNotificationWorker::class.java.name ->
                    DailyQuoteNotificationWorker(appContext, workerParameters, delivery, scheduler)
                StreakNotificationWorker::class.java.name ->
                    StreakNotificationWorker(appContext, workerParameters, delivery, scheduler)
                PackUpdateNotificationWorker::class.java.name ->
                    PackUpdateNotificationWorker(appContext, workerParameters, delivery)
                else -> null
            }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder()
            .setExecutor(SynchronousExecutor()).setWorkerFactory(factory).build())
        scheduler = NotificationScheduler(context, preferences, publisher, delivery, catalogue)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        scope.cancel()
        directory.deleteRecursively()
    }

    @Test
    fun `local reminders follow both daylight saving transitions without accumulating delays`() {
        val spring = ZonedDateTime.parse("2026-03-07T09:25:00-05:00[America/New_York]")
        val autumn = ZonedDateTime.parse("2026-10-31T20:00:00-04:00[America/New_York]")
        assertThat(NotificationScheduler.delayUntilHour(9, spring)).isEqualTo(Duration.ofHours(23).minusMinutes(25))
        assertThat(NotificationScheduler.delayUntilHour(20, autumn)).isEqualTo(Duration.ofHours(25))
    }

    @Test
    fun `changing the local zone updates both pending reminders without recreating them`() = runTest {
        scheduler.synchronize(preferences.notificationPreferencesFlow.first(), publisher.snapshot())
        val manager = WorkManager.getInstance(context)
        fun scheduled(name: String) = manager.getWorkInfosForUniqueWork(name).get().single()
        val daily = scheduled(NotificationScheduler.DAILY_WORK)
        val streak = scheduled(NotificationScheduler.STREAK_WORK)
        val local = ZonedDateTime.now(ZoneId.of("Asia/Tokyo")).plusDays(2).withHour(13)
        scheduler.rescheduleReminders(now = local)

        val newDaily = scheduled(NotificationScheduler.DAILY_WORK)
        val newStreak = scheduled(NotificationScheduler.STREAK_WORK)
        assertThat(newDaily.id).isEqualTo(daily.id)
        assertThat(newStreak.id).isEqualTo(streak.id)
        assertThat(newDaily.nextScheduleTimeMillis).isEqualTo(
            local.toLocalDate().plusDays(1).atTime(9, 0).atZone(local.zone).toInstant().toEpochMilli()
        )
        assertThat(newStreak.nextScheduleTimeMillis).isEqualTo(
            local.toLocalDate().atTime(20, 0).atZone(local.zone).toInstant().toEpochMilli()
        )
    }

    @Test
    fun `scheduled daily work executes a real notification and disabling cancels work and posted output`() = runTest {
        scheduler.synchronize(preferences.notificationPreferencesFlow.first(), publisher.snapshot())
        val manager = WorkManager.getInstance(context)
        val daily = manager.getWorkInfosForUniqueWork(NotificationScheduler.DAILY_WORK).get().single()
        checkNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setInitialDelayMet(daily.id)
        val notifications = context.getSystemService(NotificationManager::class.java)
        withContext(Dispatchers.IO) {
            withTimeout(5_000L) {
                while (notifications.activeNotifications.isEmpty()) delay(10L)
                // The worker posts before WorkManager stores its result; tearDown must not close the database earlier.
                while (manager.getWorkInfoById(daily.id).get()?.state == WorkInfo.State.RUNNING) delay(10L)
            }
        }
        assertThat(notifications.activeNotifications).hasLength(1)
        val next = checkNotNull(manager.getWorkInfoById(daily.id).get())
        assertThat(next.generation).isGreaterThan(daily.generation)
        preferences.updateDailyQuoteNotifications(false)
        scheduler.synchronize(preferences.notificationPreferencesFlow.first(), publisher.snapshot())
        assertThat(manager.getWorkInfosForUniqueWork(NotificationScheduler.DAILY_WORK).get().single().state.isFinished)
            .isTrue()
        assertThat(notifications.activeNotifications).isEmpty()
    }

    private fun observerPreferences(): UserPreferencesManager {
        val settings = mockk<UserPreferencesManager>()
        coEvery { settings.notificationPackCatalogue() } returns emptyMap()
        coEvery { settings.markNotificationPackCatalogue(any()) } returns Unit
        return settings
    }

    private fun activeDailyWork(): Int = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(NotificationScheduler.DAILY_WORK).get().count { !it.state.isFinished }

    @Test
    fun `foreground check restores work after a worker observed access loss between identical snapshots`() = runTest {
        val settings = observerPreferences()
        val prefs = preferences.notificationPreferencesFlow.first().copy(packUpdates = false)
        every { settings.notificationPreferencesFlow } returns flowOf(prefs)
        val observer = NotificationScheduler(context, settings, publisher, delivery, BundledPackCatalogue())
        observer.start(backgroundScope)
        runCurrent()
        assertThat(activeDailyWork()).isEqualTo(1)

        val app = shadowOf(context as Application)
        app.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        observer.rescheduleReminders(NotificationKind.DAILY)
        assertThat(activeDailyWork()).isEqualTo(0)
        app.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertThat(publisher.access.value).isEqualTo(publisher.snapshot())
        publisher.refreshAccess()
        runCurrent()
        assertThat(activeDailyWork()).isEqualTo(1)
        publisher.refreshAccess()
        runCurrent()
        assertThat(activeDailyWork()).isEqualTo(1)
    }

    @Test
    fun `settings failure cancels delivery until a successful subscription restores it`() = runTest {
        val settings = observerPreferences()
        val prefs = preferences.notificationPreferencesFlow.first().copy(packUpdates = false)
        var subscriptions = 0
        every { settings.notificationPreferencesFlow } returns flow {
            if (++subscriptions == 1) throw IOException("storage unavailable")
            emit(prefs)
        }
        val observer = NotificationScheduler(context, settings, publisher, delivery, BundledPackCatalogue())
        observer.synchronize(prefs, publisher.snapshot())
        assertThat(activeDailyWork()).isEqualTo(1)
        observer.start(backgroundScope)
        runCurrent()
        assertThat(activeDailyWork()).isEqualTo(0)
        assertThat(subscriptions).isEqualTo(1)
        advanceTimeBy(60_000L)
        runCurrent()
        assertThat(subscriptions).isEqualTo(2)
        assertThat(activeDailyWork()).isEqualTo(1)
    }

    @Test
    fun `worker retries preparation IO failure without posting or consuming its date`() = runTest {
        coEvery { quotes.quoteOfTheDay() } throws IOException("storage unavailable")
        val worker = TestListenableWorkerBuilder<DailyQuoteNotificationWorker>(context)
            .setWorkerFactory(factory).build()
        assertThat(worker.doWork()).isInstanceOf(ListenableWorker.Result.Retry::class.java)
        assertThat(context.getSystemService(NotificationManager::class.java).activeNotifications).isEmpty()
        assertThat(preferences.lastNotificationDay("DAILY")).isNull()
    }

    @Test
    fun `worker cancellation propagates and cannot post a notification`() = runTest {
        coEvery { quotes.quoteOfTheDay() } throws CancellationException("worker stopped")
        val worker = TestListenableWorkerBuilder<DailyQuoteNotificationWorker>(context)
            .setWorkerFactory(factory).build()
        try {
            worker.doWork()
            error("Expected cancellation")
        } catch (expected: CancellationException) {
            assertThat(expected.message).isEqualTo("worker stopped")
        }
        assertThat(context.getSystemService(NotificationManager::class.java).activeNotifications).isEmpty()
        assertThat(preferences.lastNotificationDay("DAILY")).isNull()
    }
}
