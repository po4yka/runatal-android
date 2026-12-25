package com.po4yka.runatal.ui.screens.share

import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.repository.NoOpTranslationRepository
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.TranslationRepository
import com.po4yka.runatal.domain.translation.HistoricalStage
import com.po4yka.runatal.domain.translation.TranslationDerivationKind
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.TranslationResolutionStatus
import com.po4yka.runatal.domain.translation.TranslationResult
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import com.po4yka.runatal.domain.usecase.quote.BuildQuotePresentationUseCase
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import com.po4yka.runatal.util.ShareAppearance
import com.po4yka.runatal.util.ShareTemplate
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShareViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var quoteRepository: QuoteRepository

    private val testQuote = Quote(
        id = 7L,
        textLatin = "Wisdom begins in wonder.",
        author = "Socrates",
        runicElder = "\u16B9\u16A0\u16DE",
        runicYounger = "\u16B9\u16A0\u16DE",
        runicCirth = "\uE0B8\uE080\uE089"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        quoteRepository = mockk()
        every { quoteRepository.observeQuoteChanges() } returns kotlinx.coroutines.flow.emptyFlow()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val history = mockk<ReadingHistoryRepository>(relaxed = true)

    @Test
    fun `preview does not count as a reading and reader records actual script`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val reader = createViewModel(7L, routeScript = RunicScript.CIRTH, showOriginal = false)
        advanceUntilIdle()
        assertThat((reader.uiState.value as ShareUiState.Success).showOriginal).isFalse()
        coVerify(exactly = 0) { history.recordRead(any(), any()) }
        reader.recordReading()
        advanceUntilIdle()
        coVerify(exactly = 1) { history.recordRead(7L, RunicScript.CIRTH) }
    }

    private fun createViewModel(
        quoteId: Long = 0L,
        translationRepository: TranslationRepository = NoOpTranslationRepository,
        routeScript: RunicScript? = null,
        script: RunicScript = RunicScript.DEFAULT,
        showOriginal: Boolean = true
    ): ShareViewModel {
        val preferences = mockk<UserPreferencesManager>()
        every { preferences.userPreferencesFlow } returns flowOf(
            UserPreferences(selectedScript = script, showTransliteration = showOriginal)
        )
        return ShareViewModel(
            history = history,
            quoteRepository = quoteRepository,
            quoteId = quoteId,
            script = routeScript,
            buildQuotePresentationUseCase = BuildQuotePresentationUseCase(ResolveQuoteRenderingUseCase(
                TransliterationFactory(ElderFutharkTransliterator(), YoungerFutharkTransliterator(), CirthTransliterator()),
                translationRepository
            )),
            userPreferencesManager = preferences
        )
    }

    @Test
    fun `bookmark write failure reports the error and keeps the reading in place`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val viewModel = createViewModel(quoteId = 7L)
        coEvery { quoteRepository.toggleFavorite(any(), any()) } throws IOException("disk")
        advanceUntilIdle()
        val original = viewModel.uiState.value
        assertThat(original).isInstanceOf(ShareUiState.Success::class.java)
        viewModel.bookmarkMessages.test {
            viewModel.toggleSaved()
            assertThat(awaitItem()).isEqualTo("Could not update the bookmark. Try again.")
            assertThat(viewModel.uiState.value).isEqualTo(original)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a history script overrides preferences until the reader switches scripts`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val reader = createViewModel(quoteId = 7L, routeScript = RunicScript.CIRTH)
        advanceUntilIdle()
        assertThat((reader.uiState.value as ShareUiState.Success).content.script).isEqualTo(RunicScript.CIRTH)
        reader.selectScript(RunicScript.YOUNGER_FUTHARK)
        advanceUntilIdle()
        assertThat((reader.uiState.value as ShareUiState.Success).content.script)
            .isEqualTo(RunicScript.YOUNGER_FUTHARK)
    }

    @Test
    fun `upstream library failure clears prepared content and retries`() = runTest {
        val fail = kotlinx.coroutines.CompletableDeferred<Unit>()
        var subscriptions = 0
        every { quoteRepository.observeQuoteChanges() } returns kotlinx.coroutines.flow.flow {
            if (++subscriptions == 1) {
                fail.await()
                throw IOException("Read failed")
            }
            emit(Unit)
        }
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val viewModel = createViewModel(7L)
        runCurrent()
        assertThat(viewModel.uiState.value).isInstanceOf(ShareUiState.Success::class.java)
        fail.complete(Unit)
        runCurrent()
        assertThat(viewModel.uiState.value).isInstanceOf(ShareUiState.Error::class.java)
        coEvery { quoteRepository.getQuoteById(7L) } returns null
        advanceUntilIdle()
        assertThat(subscriptions).isEqualTo(2)
        assertThat(viewModel.uiState.value).isEqualTo(ShareUiState.Error("Quote not found"))
    }

    @Test
    fun `route quote id loads quote on initialization`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val viewModel = createViewModel(quoteId = 7L)
        advanceUntilIdle()

        val content = (viewModel.uiState.value as ShareUiState.Success).content
        assertThat(content.quote).isEqualTo(testQuote)
        assertThat(content.runicText).isEqualTo(testQuote.runicElder)
        assertThat(content.scriptLabel).contains("Custom stored glyphs")
    }

    @Test
    fun `share prepares the selected script even when other cached fields exist`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val viewModel = createViewModel(quoteId = 7L, script = RunicScript.CIRTH)

        advanceUntilIdle()

        val content = (viewModel.uiState.value as ShareUiState.Success).content
        assertThat(content.script).isEqualTo(RunicScript.CIRTH)
        assertThat(content.scriptLabel).contains("Cirth")
        assertThat(content.runicText).isEqualTo(testQuote.runicCirth)
        assertThat(content.font).isEqualTo("noto")
    }

    @Test
    fun `zero route quote id exposes an error and avoids repository work`() = runTest {
        val viewModel = createViewModel()

        advanceUntilIdle()

        assertThat(viewModel.uiState.value).isEqualTo(ShareUiState.Error("Quote not found"))
        coVerify(exactly = 0) { quoteRepository.getQuoteById(any()) }
    }

    @Test
    fun `route quote id is loaded exactly once on initialization`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        createViewModel(quoteId = 7L)
        advanceUntilIdle()

        coVerify(exactly = 1) { quoteRepository.getQuoteById(7L) }
    }

    @Test
    fun `loadQuote surfaces repository errors`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } throws IOException("disk")
        val viewModel = createViewModel(quoteId = 7L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value).isEqualTo(ShareUiState.Error("Cannot read this quote right now. Try opening it again."))
    }

    @Test
    fun `selectTemplate and selectAppearance update state flows`() = runTest {
        val viewModel = createViewModel()

        viewModel.selectTemplate(ShareTemplate.LANDSCAPE)
        viewModel.selectAppearance(ShareAppearance.LIGHT)

        assertThat(viewModel.selectedTemplate.value).isEqualTo(ShareTemplate.LANDSCAPE)
        assertThat(viewModel.selectedAppearance.value).isEqualTo(ShareAppearance.LIGHT)
    }

    @Test
    fun `persisted historical selection chooses its exact result on the share surface`() = runTest {
        val translationRepository = mockk<TranslationRepository>()
        val elderTranslation = TranslationResult(
            sourceText = testQuote.textLatin,
            script = RunicScript.ELDER_FUTHARK,
            fidelity = TranslationFidelity.STRICT,
            derivationKind = TranslationDerivationKind.PHRASE_TEMPLATE,
            historicalStage = HistoricalStage.PROTO_NORSE,
            normalizedForm = "wulfaz",
            diplomaticForm = "wulfaz",
            glyphOutput = "cached elder",
            resolutionStatus = TranslationResolutionStatus.ATTESTED,
            confidence = 0.98f,
            engineVersion = "engine",
            datasetVersion = "dataset"
        )
        val cirthTranslation = TranslationResult(
            sourceText = testQuote.textLatin,
            script = RunicScript.CIRTH,
            fidelity = TranslationFidelity.READABLE,
            derivationKind = TranslationDerivationKind.SEQUENCE_TRANSCRIPTION,
            historicalStage = HistoricalStage.EREBOR_ENGLISH,
            normalizedForm = "wisdom begins in wonder",
            diplomaticForm = "w·i·s·d·o·m",
            glyphOutput = "cached cirth",
            resolutionStatus = TranslationResolutionStatus.APPROXIMATED,
            confidence = 0.7f,
            engineVersion = "engine",
            datasetVersion = "dataset"
        )
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote.copy(renderingMode = TranslationMode.TRANSLATE)
        coEvery {
            translationRepository.getCachedTranslation(7L, RunicScript.ELDER_FUTHARK, testQuote.textLatin, TranslationFidelity.STRICT, any())
        } returns
            elderTranslation
        coEvery {
            translationRepository.getCachedTranslation(7L, RunicScript.YOUNGER_FUTHARK, testQuote.textLatin, TranslationFidelity.STRICT, any())
        } returns null
        coEvery {
            translationRepository.getCachedTranslation(7L, RunicScript.CIRTH, testQuote.textLatin, TranslationFidelity.STRICT, any())
        } returns cirthTranslation

        val viewModel = createViewModel(
            quoteId = 7L,
            translationRepository = translationRepository
        )
        advanceUntilIdle()

        val content = (viewModel.uiState.value as ShareUiState.Success).content
        assertThat(content.runicText).isEqualTo("cached elder")
        assertThat(content.rendering.mode).isEqualTo(TranslationMode.TRANSLATE)
        assertThat(content.rendering.resolutionStatus).isEqualTo(TranslationResolutionStatus.ATTESTED)
    }

    @Test
    fun `retry reloads quote after an error`() = runTest {
        coEvery { quoteRepository.getQuoteById(7L) } throws IOException("disk") andThen testQuote
        val viewModel = createViewModel(quoteId = 7L)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value).isEqualTo(ShareUiState.Error("Cannot read this quote right now. Try opening it again."))

        viewModel.retry()
        advanceUntilIdle()

        val content = (viewModel.uiState.value as ShareUiState.Success).content
        assertThat(content.quote).isEqualTo(testQuote)
        assertThat(content.runicText).isEqualTo(testQuote.runicElder)
        assertThat(content.scriptLabel).contains("Custom stored glyphs")
    }
    @Test
    fun `committed updates refresh the share snapshot and inactive quotes remove prepared content`() = runTest {
        val changes = kotlinx.coroutines.flow.MutableSharedFlow<Unit>()
        every { quoteRepository.observeQuoteChanges() } returns changes
        coEvery { quoteRepository.getQuoteById(7L) } returns testQuote
        val viewModel = createViewModel(7L)
        advanceUntilIdle()
        val edited = testQuote.copy(textLatin = "Edited quote", runicElder = null)
        coEvery { quoteRepository.getQuoteById(7L) } returns edited
        changes.emit(Unit)
        advanceUntilIdle()
        assertThat((viewModel.uiState.value as ShareUiState.Success).content.quote).isEqualTo(edited)
        coEvery { quoteRepository.getQuoteById(7L) } returns null
        changes.emit(Unit)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value).isEqualTo(ShareUiState.Error("Quote not found"))
    }

}
