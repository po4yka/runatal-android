package com.po4yka.runatal.ui.widget

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.advanceTimeBy
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetSyncManagerTest {

    private val dispatcher = StandardTestDispatcher()
    private val scope = TestScope(dispatcher)
    private val context = mockk<Context>(relaxed = true).also {
        every { it.applicationContext } returns it
    }

    @Test
    fun `committed widget preferences refresh once and unrelated writes do not refresh`() = scope.runTest {
        val preferences = MutableStateFlow(UserPreferences())
        val observedModes = mutableListOf<String>()
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = backgroundScope,
            refreshRunner = object : WidgetRefreshRunner {
                override suspend fun refreshAll(context: Context) {
                    observedModes += preferences.value.widgetUpdateMode
                }

                override suspend fun refresh(context: Context, glanceId: androidx.glance.GlanceId) = Unit
            },
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.DAILY)
        )
        val repository = mockk<UserPreferencesRepository>()
        every { repository.persistedPreferences } returns preferences
        val observer = manager.observePreferences(context, repository)
        runCurrent()

        preferences.value = preferences.value.copy(widgetUpdateMode = "manual", selectedFont = "babelstone")
        runCurrent()
        preferences.value = preferences.value.copy(quoteSearchQuery = "wisdom")
        runCurrent()

        assertThat(observedModes).containsExactly("daily", "manual").inOrder()
        assertThat(scheduler.cancelCalls).isEqualTo(1)
        observer.cancel()
    }

    @Test
    fun `disk failure never schedules daily work before the manual preference recovers`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val runner = RecordingRefreshRunner()
        val repository = mockk<UserPreferencesRepository>()
        var reads = 0
        every { repository.persistedPreferences } returns flow {
            if (++reads == 1) throw IOException("disk")
            emit(UserPreferences(widgetUpdateMode = "manual"))
        }
        val manager = WidgetSyncManager(backgroundScope, runner, scheduler)
        manager.observePreferences(context, repository)
        runCurrent()
        assertThat(scheduler.enqueuedIntervalHours).isNull()
        assertThat(scheduler.cancelCalls).isEqualTo(0)
        assertThat(runner.refreshAllCalls).isEqualTo(0)

        advanceTimeBy(2_000)
        runCurrent()
        assertThat(reads).isEqualTo(2)
        assertThat(scheduler.cancelCalls).isEqualTo(1)
        assertThat(scheduler.enqueuedIntervalHours).isNull()
        assertThat(runner.refreshAllCalls).isEqualTo(1)
    }

    @Test
    fun `clock broadcast keeps the existing schedule when storage is unavailable`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val runner = RecordingRefreshRunner()
        val unavailable = object : WidgetUpdateModeReader {
            override suspend fun read(context: Context): WidgetUpdateMode = throw IOException("disk")
        }
        WidgetSyncManager(this, runner, scheduler, unavailable)
            .refreshAndRescheduleAsync(context, clockChanged = true).join()

        assertThat(scheduler.enqueuedIntervalHours).isNull()
        assertThat(scheduler.cancelCalls).isEqualTo(0)
        assertThat(runner.refreshAllCalls).isEqualTo(0)
    }

    @Test
    fun `refreshAllAsync delegates to refresh runner`() = scope.runTest {
        val refreshRunner = RecordingRefreshRunner()
        val manager = WidgetSyncManager(
            scope = this,
            refreshRunner = refreshRunner,
            workScheduler = RecordingScheduler(),
            updateModeReader = FixedModeReader(WidgetUpdateMode.DAILY),
            clock = fixedClock("2026-03-11T10:15:30Z")
        )

        manager.refreshAllAsync(context)
        advanceUntilIdle()

        assertThat(refreshRunner.refreshAllCalls).isEqualTo(1)
    }

    @Test
    fun `cancelSchedule delegates to scheduler`() {
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = scope,
            refreshRunner = RecordingRefreshRunner(),
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.DAILY),
            clock = fixedClock("2026-03-11T10:15:30Z")
        )

        manager.cancelSchedule(context)

        assertThat(scheduler.cancelCalls).isEqualTo(1)
    }

    @Test
    fun `rescheduleAsync cancels work for manual mode`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = this,
            refreshRunner = RecordingRefreshRunner(),
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.MANUAL),
            clock = fixedClock("2026-03-11T10:15:30Z")
        )

        manager.rescheduleAsync(context)
        advanceUntilIdle()

        assertThat(scheduler.cancelCalls).isEqualTo(1)
        assertThat(scheduler.enqueuedIntervalHours).isNull()
    }

    @Test
    fun `rescheduleAsync schedules daily refresh for next midnight`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = this,
            refreshRunner = RecordingRefreshRunner(),
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.DAILY),
            clock = fixedClock("2026-03-11T10:15:30Z")
        )

        manager.rescheduleAsync(context)
        advanceUntilIdle()

        assertThat(scheduler.enqueuedIntervalHours).isEqualTo(24L)
        assertThat(scheduler.next).isEqualTo(Instant.parse("2026-03-12T00:00:00Z"))
    }

    @Test
    fun `rescheduleAsync aligns six hour updates to next interval boundary`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = this,
            refreshRunner = RecordingRefreshRunner(),
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.EVERY_6_HOURS),
            clock = fixedClock("2026-03-11T10:15:30Z")
        )

        manager.rescheduleAsync(context)
        advanceUntilIdle()

        assertThat(scheduler.enqueuedIntervalHours).isEqualTo(6L)
        assertThat(scheduler.next).isEqualTo(Instant.parse("2026-03-11T12:00:00Z"))
    }

    @Test
    fun `clock changes do not refresh manual widgets`() = scope.runTest {
        val runner = RecordingRefreshRunner()
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(this, runner, scheduler, FixedModeReader(WidgetUpdateMode.MANUAL))

        manager.refreshAndRescheduleAsync(context, clockChanged = true)
        advanceUntilIdle()

        assertThat(runner.refreshAllCalls).isEqualTo(0)
        assertThat(scheduler.cancelCalls).isEqualTo(1)
    }

    @Test
    fun `refreshAndRescheduleAsync performs both operations`() = scope.runTest {
        val refreshRunner = RecordingRefreshRunner()
        val scheduler = RecordingScheduler()
        val manager = WidgetSyncManager(
            scope = this,
            refreshRunner = refreshRunner,
            workScheduler = scheduler,
            updateModeReader = FixedModeReader(WidgetUpdateMode.EVERY_12_HOURS),
            clock = fixedClock("2026-03-11T23:50:00Z")
        )

        manager.refreshAndRescheduleAsync(context)
        advanceUntilIdle()

        assertThat(refreshRunner.refreshAllCalls).isEqualTo(1)
        assertThat(scheduler.enqueuedIntervalHours).isEqualTo(12L)
        assertThat(scheduler.next).isEqualTo(Instant.parse("2026-03-12T00:00:00Z"))
    }

    @Test
    fun `rescheduling at different hours always targets the same absolute midnight`() = scope.runTest {
        val scheduler = RecordingScheduler()
        for (hour in listOf(10, 18)) {
            val manager = WidgetSyncManager(
                this, RecordingRefreshRunner(), scheduler, FixedModeReader(WidgetUpdateMode.DAILY),
                fixedClock("2026-03-11T${hour}:00:00Z")
            )
            manager.reschedule(context)
            assertThat(scheduler.next).isEqualTo(Instant.parse("2026-03-12T00:00:00Z"))
        }
    }

    @Test
    fun `worker realigns the next run across both daylight saving transitions and a new zone`() = scope.runTest {
        val scheduler = RecordingScheduler()
        val cases = listOf(
            Triple("2026-03-08T05:00:00Z", "America/New_York", "2026-03-09T04:00:00Z"),
            Triple("2026-11-01T04:00:00Z", "America/New_York", "2026-11-02T05:00:00Z"),
            Triple("2026-11-01T04:00:00Z", "Asia/Tokyo", "2026-11-01T15:00:00Z")
        )
        cases.forEach { (instant, zone, target) ->
            val manager = WidgetSyncManager(
                this, RecordingRefreshRunner(), scheduler, FixedModeReader(WidgetUpdateMode.DAILY),
                Clock.fixed(Instant.parse(instant), ZoneId.of(zone))
            )
            manager.reschedule(context)
            assertThat(scheduler.next).isEqualTo(Instant.parse(target))
        }
    }

    @Test
    fun `startup and preference changes do not revive periodic work after the last widget is removed`() = scope.runTest {
        val scheduler = RecordingScheduler().apply { installed = false }
        val manager = WidgetSyncManager(
            this, RecordingRefreshRunner(), scheduler, FixedModeReader(WidgetUpdateMode.DAILY)
        )
        val preferences = MutableStateFlow(UserPreferences())
        val repository = mockk<UserPreferencesRepository>()
        every { repository.persistedPreferences } returns preferences
        val observer = manager.observePreferences(context, repository)
        runCurrent()
        preferences.value = preferences.value.copy(selectedFont = "babelstone")
        runCurrent()
        manager.refreshAndRescheduleAsync(context, clockChanged = true)
        runCurrent()
        assertThat(scheduler.cancelCalls).isEqualTo(3)
        assertThat(scheduler.next).isNull()
        scheduler.installed = true
        manager.refreshAndRescheduleAsync(context)
        runCurrent()
        assertThat(scheduler.next).isNotNull()
        observer.cancel()
    }

    @Test
    fun `removal during enqueue cancels the pending work`() = scope.runTest {
        val scheduler = RecordingScheduler().apply { removeDuringEnqueue = true }
        val manager = WidgetSyncManager(
            this, RecordingRefreshRunner(), scheduler, FixedModeReader(WidgetUpdateMode.DAILY)
        )
        manager.reschedule(context)
        assertThat(scheduler.enqueuedIntervalHours).isEqualTo(24L)
        assertThat(scheduler.cancelCalls).isEqualTo(1)
    }

    private fun fixedClock(instant: String): Clock {
        return Clock.fixed(Instant.parse(instant), ZoneId.of("UTC"))
    }

    private class RecordingRefreshRunner : WidgetRefreshRunner {
        var refreshAllCalls = 0

        override suspend fun refreshAll(context: Context) {
            refreshAllCalls += 1
        }

        override suspend fun refresh(context: Context, glanceId: androidx.glance.GlanceId) = Unit
    }

    private class RecordingScheduler : WidgetWorkScheduler {
        var enqueuedIntervalHours: Long? = null
        var next: Instant? = null
        var cancelCalls = 0
        var installed = true
        var removeDuringEnqueue = false

        override fun hasWidgets(context: Context) = installed

        override suspend fun enqueuePeriodicRefresh(context: Context, intervalHours: Long, next: Instant) {
            enqueuedIntervalHours = intervalHours
            this.next = next
            if (removeDuringEnqueue) installed = false
        }

        override fun cancel(context: Context) {
            cancelCalls += 1
        }
    }

    private class FixedModeReader(
        private val mode: WidgetUpdateMode
    ) : WidgetUpdateModeReader {
        override suspend fun read(context: Context): WidgetUpdateMode = mode
    }
}
