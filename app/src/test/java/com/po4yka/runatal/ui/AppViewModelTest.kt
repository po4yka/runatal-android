package com.po4yka.runatal.ui

import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val repository = mockk<UserPreferencesRepository>()
    private val preferences = MutableStateFlow(UserPreferences(appIconVariant = "dark"))

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        every { repository.persistedPreferences } returns preferences
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `read failure never emits a default icon or a first run decision`() = runTest {
        every { repository.persistedPreferences } returns flow { throw IOException("disk") }
        val model = AppViewModel(repository)
        assertThat(model.uiState.value.preferences).isNull()
        advanceUntilIdle()
        assertThat(model.uiState.value).isEqualTo(AppUiState(readFailed = true))

        preferences.value = preferences.value.copy(hasCompletedOnboarding = true)
        every { repository.persistedPreferences } returns preferences
        model.loadPreferences()
        advanceUntilIdle()
        assertThat(model.uiState.value).isEqualTo(AppUiState(preferences.value))
    }

    @Test
    fun `onboarding completes only after the committed snapshot arrives`() = runTest {
        coEvery { repository.updateHasCompletedOnboarding(true) } throws IOException("full") andThen Unit
        val model = AppViewModel(repository)
        model.completeOnboarding()
        advanceUntilIdle()
        assertThat(model.uiState.value.writeFailed).isTrue()
        model.retryWrite()
        advanceUntilIdle()
        assertThat(model.uiState.value.writeFailed).isFalse()
        assertThat(model.uiState.value.preferences!!.hasCompletedOnboarding).isFalse()
        preferences.value = preferences.value.copy(hasCompletedOnboarding = true)
        advanceUntilIdle()
        assertThat(model.uiState.value.preferences!!.hasCompletedOnboarding).isTrue()
        coVerify(exactly = 2) { repository.updateHasCompletedOnboarding(true) }
    }

    @Test
    fun `failed style selection cannot be skipped by a queued finish`() = runTest {
        coEvery { repository.updateOnboardingStyle(RunicScript.CIRTH, "stone") } throws IOException("disk")
        val model = AppViewModel(repository)
        model.chooseStyle(RunicScript.CIRTH, "stone")
        model.completeOnboarding()
        advanceUntilIdle()
        assertThat(model.uiState.value.writeFailed).isTrue()
        coVerify(exactly = 0) { repository.updateHasCompletedOnboarding(true) }
    }

    @Test
    fun `retry saves the latest style before a pending finish when the first write fails`() = runTest {
        val releaseFirstWrite = CompletableDeferred<Unit>()
        coEvery { repository.updateOnboardingStyle(RunicScript.CIRTH, "stone") } coAnswers {
            releaseFirstWrite.await()
            throw IOException("disk")
        }
        coEvery { repository.updateOnboardingStyle(RunicScript.YOUNGER_FUTHARK, "fjord") } returns Unit
        coEvery { repository.updateHasCompletedOnboarding(true) } returns Unit
        val model = AppViewModel(repository)
        model.chooseStyle(RunicScript.CIRTH, "stone")
        runCurrent()
        model.chooseStyle(RunicScript.YOUNGER_FUTHARK, "fjord")
        model.completeOnboarding()
        releaseFirstWrite.complete(Unit)
        advanceUntilIdle()
        assertThat(model.uiState.value.writeFailed).isTrue()
        coVerify(exactly = 0) { repository.updateHasCompletedOnboarding(true) }

        model.retryWrite()
        advanceUntilIdle()
        assertThat(model.uiState.value.writeFailed).isFalse()
        coVerify(exactly = 1) { repository.updateOnboardingStyle(RunicScript.CIRTH, "stone") }
        coVerifyOrder {
            repository.updateOnboardingStyle(RunicScript.YOUNGER_FUTHARK, "fjord")
            repository.updateHasCompletedOnboarding(true)
        }
    }
}
