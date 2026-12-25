package com.po4yka.runatal.ui.screens.quotelist

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.NoOpTranslationRepository
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteLifecycleChange
import com.po4yka.runatal.domain.model.QuoteLifecycleState
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuoteListViewModelTest {

    private lateinit var quoteRepository: QuoteRepository
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var transliterationFactory: TransliterationFactory
    private lateinit var viewModel: QuoteListViewModel

    private val testDispatcher = StandardTestDispatcher()

    private val testQuotes = listOf(
        Quote(
            id = 1L,
            textLatin = "Great work begins with one step.",
            author = "Steve Jobs",
            runicElder = "",
            runicYounger = "",
            runicCirth = "",
            isUserCreated = false,
            isFavorite = false
        ),
        Quote(
            id = 2L,
            textLatin = "Not all those who wander are lost.",
            author = "J.R.R. Tolkien",
            runicElder = "",
            runicYounger = "",
            runicCirth = "",
            isUserCreated = true,
            isFavorite = true
        ),
        Quote(
            id = 3L,
            textLatin = "In the middle of difficulty lies opportunity.",
            author = "Lao Tzu",
            runicElder = "",
            runicYounger = "",
            runicCirth = "",
            isUserCreated = false,
            isFavorite = true
        )
    )

    private val userQuotes = testQuotes.filter { it.isUserCreated }
    private val favoriteQuotes = testQuotes.filter { it.isFavorite }

    private val defaultPreferences = UserPreferences(
        selectedScript = RunicScript.ELDER_FUTHARK,
        selectedFont = "noto",
        showTransliteration = true
    )

    private lateinit var preferencesFlow: MutableStateFlow<UserPreferences>
    private lateinit var allQuotesFlow: MutableStateFlow<List<Quote>>
    private lateinit var userQuotesFlow: MutableStateFlow<List<Quote>>
    private lateinit var favoritesFlow: MutableStateFlow<List<Quote>>

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        quoteRepository = mockk()
        userPreferencesManager = mockk()
        transliterationFactory = mockk(relaxed = true)

        preferencesFlow = MutableStateFlow(defaultPreferences)
        allQuotesFlow = MutableStateFlow(testQuotes)
        userQuotesFlow = MutableStateFlow(userQuotes)
        favoritesFlow = MutableStateFlow(favoriteQuotes)

        every { userPreferencesManager.userPreferencesFlow } returns preferencesFlow
        every { quoteRepository.getAllQuotesFlow() } returns allQuotesFlow
        every { quoteRepository.getUserQuotesFlow() } returns userQuotesFlow
        every { quoteRepository.getFavoritesFlow() } returns favoritesFlow
        coEvery { userPreferencesManager.updateQuoteListFilter(any()) } returns Unit
        var searchGeneration = 0L
        every { userPreferencesManager.reserveQuoteSearchWrite() } answers { ++searchGeneration }
        coEvery { userPreferencesManager.updateQuoteSearchQuery(any(), any()) } returns Unit
        coEvery { quoteRepository.toggleFavorite(any(), any()) } returns Unit
        coEvery { quoteRepository.deleteUserQuote(any()) } answers {
            QuoteLifecycleChange(firstArg(), QuoteLifecycleState.ACTIVE, QuoteLifecycleState.TRASH, 0L, "delete")
        }
        coEvery { quoteRepository.archiveQuote(any()) } answers {
            QuoteLifecycleChange(firstArg(), QuoteLifecycleState.ACTIVE, QuoteLifecycleState.ARCHIVED, 0L, "archive")
        }
        coEvery { quoteRepository.hideQuote(any()) } answers {
            QuoteLifecycleChange(firstArg(), QuoteLifecycleState.ACTIVE, QuoteLifecycleState.HIDDEN, 0L, "hide")
        }
        coEvery { quoteRepository.saveUserQuote(any()) } returns 99L
        coEvery { quoteRepository.undoLifecycleChange(any()) } returns Unit
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `library load errors have a retry path distinct from an empty search`() = runTest {
        every { quoteRepository.getAllQuotesFlow() } returns kotlinx.coroutines.flow.flow<List<Quote>> {
            throw java.io.IOException("Read failed")
        }
        viewModel = createViewModel()
        runCurrent()
        assertThat(viewModel.uiState.value.loadError).isTrue()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
        every { quoteRepository.getAllQuotesFlow() } returns allQuotesFlow
        viewModel.retry()
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.loadError).isFalse()
        assertThat(viewModel.uiState.value.quotes).hasSize(testQuotes.size)
    }

    @Test
    fun `viewModel initializes with loading then emits loaded state`() = runTest {
        viewModel = createViewModel()

        viewModel.uiState.test {
            assertThat(awaitItem().isLoading).isTrue()
            advanceUntilIdle()
            val loadedState = awaitItem()
            assertThat(loadedState.isLoading).isFalse()
            assertThat(loadedState.quotes).hasSize(testQuotes.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `setFilter to USER_CREATED shows only user quotes`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.setFilter(QuoteFilter.USER_CREATED)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.currentFilter).isEqualTo(QuoteFilter.USER_CREATED)
        assertThat(viewModel.uiState.value.quotes).containsExactlyElementsIn(userQuotes)
        coVerify { userPreferencesManager.updateQuoteListFilter(QuoteFilter.USER_CREATED.persistedValue) }
    }

    @Test
    fun `setFilter to FAVORITES shows only favorite quotes`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.setFilter(QuoteFilter.FAVORITES)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.currentFilter).isEqualTo(QuoteFilter.FAVORITES)
        assertThat(viewModel.uiState.value.quotes).containsExactlyElementsIn(favoriteQuotes)
    }

    @Test
    fun `updateSearchQuery filters quotes and persists search`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.updateSearchQuery("wander")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.searchQuery).isEqualTo("wander")
        assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
        coVerify { userPreferencesManager.updateQuoteSearchQuery("wander", any()) }
    }

    @Test
    fun `toggleFavorite calls repository with inverted favorite state`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.toggleFavorite(testQuotes.first())
        advanceUntilIdle()

        coVerify { quoteRepository.toggleFavorite(testQuotes.first().id, true) }
    }

    @Test
    fun `toggleFavorite surfaces io errors`() = runTest {
        coEvery { quoteRepository.toggleFavorite(any(), any()) } throws IOException("disk")
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.toggleFavorite(testQuotes.first())
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(
                QuoteListEvent.ShowMessage("Could not update the bookmark. Try again.")
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleteQuote deletes then emits undo event`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.deleteQuote(testQuotes[1])
            advanceUntilIdle()

            coVerify { quoteRepository.deleteUserQuote(2L) }
            assertThat(awaitItem()).isEqualTo(QuoteListEvent.QuoteMoved(
                QuoteLifecycleChange(2L, QuoteLifecycleState.ACTIVE, QuoteLifecycleState.TRASH, 0L, "delete")
            ))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `undo move submits exact receipt and does not reinsert a stale quote snapshot`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()
        val change = QuoteLifecycleChange(1L, QuoteLifecycleState.ACTIVE, QuoteLifecycleState.TRASH, 0L, "delete")
        viewModel.undoQuoteMove(change)
        advanceUntilIdle()
        coVerify(exactly = 1) { quoteRepository.undoLifecycleChange(change) }
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
    }

    @Test
    fun `archive and hide are positive quote actions with separate undo receipts`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.events.test {
            viewModel.archiveQuote(testQuotes.first())
            advanceUntilIdle()
            val first = awaitItem() as QuoteListEvent.QuoteMoved
            assertThat(first.change.state).isEqualTo(QuoteLifecycleState.ARCHIVED)
            viewModel.hideQuote(testQuotes[1])
            advanceUntilIdle()
            expectNoEvents()
            assertThat(viewModel.snackbarHandled(first)).isTrue()
            val second = awaitItem() as QuoteListEvent.QuoteMoved
            assertThat(second.change.state).isEqualTo(QuoteLifecycleState.HIDDEN)
            assertThat(viewModel.snackbarHandled(first)).isFalse()
            assertThat(viewModel.snackbarHandled(second)).isTrue()
            coVerify { quoteRepository.archiveQuote(1L) }
            coVerify { quoteRepository.hideQuote(2L) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `failed rendering keeps search and library edits live before the retry delay`() = runTest {
        val resolver = mockk<ResolveQuoteRenderingUseCase>()
        val rendered = com.po4yka.runatal.domain.model.ResolvedQuoteRendering(
            "ᚠ", emptyList(), com.po4yka.runatal.domain.translation.TranslationMode.TRANSLITERATE, "Resolved"
        )
        coEvery { resolver.preview(any(), any()) } throws IOException("Cache write failed") andThen rendered
        viewModel = QuoteListViewModel(quoteRepository, userPreferencesManager, resolver, testDispatcher)
        runCurrent()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
        viewModel.updateSearchQuery("wander")
        runCurrent()
        assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
        viewModel.setFilter(QuoteFilter.USER_CREATED)
        runCurrent()
        allQuotesFlow.value = testQuotes.dropLast(2)
        runCurrent()
        assertThat(viewModel.uiState.value.quotes).isEmpty()
        allQuotesFlow.value = testQuotes
        runCurrent()
        assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
        assertThat(testScheduler.currentTime).isEqualTo(0L)
    }

    @Test
    fun `a failed preparation recovers without another user action`() = runTest {
        val resolver = mockk<ResolveQuoteRenderingUseCase>()
        val rendered = com.po4yka.runatal.domain.model.ResolvedQuoteRendering(
            "ᚠ", emptyList(), com.po4yka.runatal.domain.translation.TranslationMode.TRANSLITERATE, "Resolved"
        )
        coEvery { resolver.preview(any(), any()) } throws IOException("Cache write failed") andThen rendered
        viewModel = QuoteListViewModel(quoteRepository, userPreferencesManager, resolver, testDispatcher)
        runCurrent()
        assertThat(viewModel.uiState.value.quotes).isEmpty()
        advanceTimeBy(5_000L)
        runCurrent()
        assertThat(viewModel.uiState.value.quotes).containsExactlyElementsIn(testQuotes).inOrder()
    }

    @Test
    fun `upstream read recovery applies filters selected during the failure`() = runTest {
        var subscriptions = 0
        every { quoteRepository.getAllQuotesFlow() } returns kotlinx.coroutines.flow.flow {
            if (++subscriptions == 1) throw IOException("Read failed")
            emit(testQuotes)
        }
        viewModel = createViewModel()
        runCurrent()
        viewModel.setFilter(QuoteFilter.FAVORITES)
        viewModel.updateSearchQuery("Tolkien")
        advanceUntilIdle()
        assertThat(subscriptions).isEqualTo(2)
        assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
        assertThat(viewModel.uiState.value.currentFilter).isEqualTo(QuoteFilter.FAVORITES)
    }

    @Test
    fun `library preparation runs on its injected background dispatcher`() = runTest {
        val background = StandardTestDispatcher(testDispatcher.scheduler, name = "library-background")
        val resolver = mockk<ResolveQuoteRenderingUseCase>()
        coEvery { resolver.preview(any(), any()) } coAnswers {
            assertThat(kotlinx.coroutines.currentCoroutineContext()[kotlin.coroutines.ContinuationInterceptor])
                .isSameInstanceAs(background)
            com.po4yka.runatal.domain.model.ResolvedQuoteRendering(
                "ᚠ", emptyList(), com.po4yka.runatal.domain.translation.TranslationMode.TRANSLITERATE, "Resolved"
            )
        }
        viewModel = QuoteListViewModel(quoteRepository, userPreferencesManager, resolver, background)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.quoteItems).hasSize(testQuotes.size)
        coVerify(exactly = testQuotes.size) { resolver.preview(any(), any()) }
    }

    @Test
    fun `a new search cancels a slow previous rendering without reverting the typed query`() = runTest {
        val resolver = mockk<ResolveQuoteRenderingUseCase>()
        coEvery { resolver.preview(any(), any()) } coAnswers { kotlinx.coroutines.awaitCancellation() }
        viewModel = QuoteListViewModel(quoteRepository, userPreferencesManager, resolver, testDispatcher)
        runCurrent()
        viewModel.updateSearchQuery("No matching source")
        assertThat(viewModel.uiState.value.searchQuery).isEqualTo("No matching source")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.searchQuery).isEqualTo("No matching source")
        assertThat(viewModel.uiState.value.quotes).isEmpty()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
    }

    @Test
    fun `rapid input keeps immediate results while only the newest pending query is persisted`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()
        repeat(100) { viewModel.updateSearchQuery("query $it") }
        assertThat(viewModel.uiState.value.searchQuery).isEqualTo("query 99")
        advanceUntilIdle()
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery("query 99", any()) }
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery(any(), any()) }
    }

    @Test
    fun `leaving during a write commits the in flight edit and flushes only the final query`() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        coEvery { userPreferencesManager.updateQuoteSearchQuery("a", any()) } coAnswers {
            started.complete(Unit)
            release.await()
        }
        viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.updateSearchQuery("a")
        advanceTimeBy(300)
        runCurrent()
        assertThat(started.isCompleted).isTrue()
        viewModel.updateSearchQuery("ab")
        viewModel.updateSearchQuery("abc")
        viewModel.viewModelScope.cancel()
        release.complete(Unit)
        advanceUntilIdle()
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery("a", any()) }
        coVerify(exactly = 0) { userPreferencesManager.updateQuoteSearchQuery("ab", any()) }
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery("abc", any()) }
    }

    @Test
    fun `a persistence failure leaves search usable and reports the failure`() = runTest {
        coEvery { userPreferencesManager.updateQuoteSearchQuery(any(), any()) } throws IOException("storage")
        viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.events.test {
            viewModel.updateSearchQuery("wander")
            advanceUntilIdle()
            assertThat((awaitItem() as QuoteListEvent.ShowMessage).message).contains("Couldn't save the search")
            assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an old view model final flush cannot replace the new view model search in real DataStore`() = runTest {
        val directory = kotlin.io.path.createTempDirectory("library-search-owners").toFile()
        val storeJob = kotlinx.coroutines.SupervisorJob()
        val store = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(storeJob + testDispatcher)
        ) { java.io.File(directory, "search.preferences_pb") }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var block = true
        val delayed = object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> by store {
            override suspend fun updateData(
                transform: suspend (androidx.datastore.preferences.core.Preferences) ->
                    androidx.datastore.preferences.core.Preferences
            ): androidx.datastore.preferences.core.Preferences {
                val value = store.updateData(transform)
                if (block && value[androidx.datastore.preferences.core.stringPreferencesKey("quote_search_query")] == "a") {
                    block = false
                    started.complete(Unit)
                    release.await()
                }
                return value
            }
        }
        val shared = UserPreferencesManager(delayed)
        val resolver = ResolveQuoteRenderingUseCase(transliterationFactory, NoOpTranslationRepository)
        val old = QuoteListViewModel(quoteRepository, shared, resolver, testDispatcher)
        var newer: QuoteListViewModel? = null
        try {
            runCurrent()
            old.updateSearchQuery("a")
            started.await()
            old.updateSearchQuery("abc")
            old.viewModelScope.cancel()
            val current = QuoteListViewModel(quoteRepository, shared, resolver, testDispatcher)
            newer = current
            runCurrent()
            current.updateSearchQuery("xyz")
            shared.userPreferencesFlow.first { it.quoteSearchQuery == "xyz" }
            release.complete(Unit)
            checkNotNull(old.viewModelScope.coroutineContext[kotlinx.coroutines.Job]).join()
            assertThat(shared.userPreferencesFlow.first().quoteSearchQuery).isEqualTo("xyz")
            assertThat(current.uiState.value.searchQuery).isEqualTo("xyz")
        } finally {
            release.complete(Unit)
            old.viewModelScope.cancel()
            newer?.viewModelScope?.cancel()
            storeJob.cancel()
            directory.deleteRecursively()
        }
    }

    @Test
    fun `normally spaced keystrokes debounce disk edits while filtering immediately`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()
        listOf("w", "wa", "wan", "wand", "wander").forEach { input ->
            viewModel.updateSearchQuery(input)
            runCurrent()
            assertThat(viewModel.uiState.value.searchQuery).isEqualTo(input)
            advanceTimeBy(100)
        }
        coVerify(exactly = 0) { userPreferencesManager.updateQuoteSearchQuery(any(), any()) }
        advanceTimeBy(300)
        runCurrent()
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery("wander", any()) }
        assertThat(viewModel.uiState.value.quotes).containsExactly(testQuotes[1])
    }

    @Test
    fun `navigation before debounce expires flushes the latest query immediately`() = runTest {
        viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.updateSearchQuery("last search")
        runCurrent()
        advanceTimeBy(100)
        coVerify(exactly = 0) { userPreferencesManager.updateQuoteSearchQuery(any(), any()) }
        viewModel.viewModelScope.cancel()
        runCurrent()
        coVerify(exactly = 1) { userPreferencesManager.updateQuoteSearchQuery("last search", any()) }
    }

    @Test
    fun `failed preference write keeps the local filter and reports the failure`() = runTest {
        coEvery { userPreferencesManager.updateQuoteListFilter(any()) } throws java.io.IOException("disk")
        viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.events.test {
            viewModel.setFilter(QuoteFilter.USER_CREATED)
            assertThat(awaitItem()).isEqualTo(QuoteListEvent.ShowMessage("Could not save the library filter"))
        }
        assertThat(viewModel.uiState.value.currentFilter).isEqualTo(QuoteFilter.USER_CREATED)
    }

    private fun createViewModel(): QuoteListViewModel {
        return QuoteListViewModel(
            quoteRepository = quoteRepository,
            userPreferencesManager = userPreferencesManager,
            resolveQuoteRenderingUseCase = ResolveQuoteRenderingUseCase(transliterationFactory, NoOpTranslationRepository),
            preparationDispatcher = testDispatcher
        )
    }
}
