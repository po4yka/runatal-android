package com.po4yka.runatal.ui.screens.profile

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.ReadingStats
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a temporary failure never publishes zero counts as a loaded profile`() = runTest {
        val quotes = mockk<QuoteRepository>()
        val history = mockk<ReadingHistoryRepository>()
        every { quotes.getAllQuotesFlow() } returns flowOf(emptyList())
        var attempt = 0
        every { history.stats() } returns flow {
            if (++attempt == 1) throw IOException("storage unavailable")
            emit(ReadingStats(3, 7, null))
        }
        ProfileViewModel(quotes, history).uiState.test {
            assertThat(awaitItem().isLoading).isTrue()
            assertThat(awaitItem().unavailable).isTrue()
            advanceUntilIdle()
            val ready = awaitItem()
            assertThat(ready.isLoading).isFalse()
            assertThat(ready.unavailable).isFalse()
            assertThat(ready.streakDays).isEqualTo(3)
        }
    }
}
