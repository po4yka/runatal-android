package com.po4yka.runatal.ui.screens.addeditquote

import app.cash.turbine.test
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.data.translation.bundledTranslationTestData
import com.po4yka.runatal.domain.translation.ElderFutharkTranslationEngine
import com.po4yka.runatal.domain.translation.EreborCirthTranslationEngine
import com.po4yka.runatal.domain.translation.HistoricalTranslationService
import com.po4yka.runatal.domain.translation.TranslationEngineFactory
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.YoungerFutharkTranslationEngine
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.usecase.addeditquote.AddEditQuoteEditorInteractors
import com.po4yka.runatal.domain.usecase.addeditquote.BuildQuotePreviewsUseCase
import com.po4yka.runatal.domain.usecase.addeditquote.EvaluateQuoteDraftUseCase
import com.po4yka.runatal.domain.usecase.addeditquote.LoadEditableQuoteUseCase
import com.po4yka.runatal.domain.usecase.addeditquote.SaveEditableQuoteUseCase
import com.po4yka.runatal.domain.usecase.translation.BuildHistoricalTranslationBundleUseCase
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteLifecycleChange
import com.po4yka.runatal.domain.model.QuoteLifecycleState
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * Comprehensive unit tests for AddEditQuoteViewModel.
 * Tests quote creation, editing, validation, and live runic preview generation.
 *
 * Coverage goals: >85%
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddEditQuoteViewModelTest {

    private lateinit var quoteRepository: QuoteRepository
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var transliterationFactory: TransliterationFactory
    private var quoteId: Long = 0L
    private lateinit var viewModel: AddEditQuoteViewModel

    private val testDispatcher = StandardTestDispatcher()

    private val defaultPreferences = UserPreferences(
        selectedScript = RunicScript.ELDER_FUTHARK,
        selectedFont = "noto",
        showTransliteration = true
    )

    private val testQuote = Quote(
        id = 1,
        textLatin = "Test quote",
        author = "Test Author",
        runicElder = "\u16CF\u16D6\u16CA\u16CF \u16B2\u16A2\u16DF\u16CF\u16D6",
        runicYounger = "\u16CF\u16D6\u16CA\u16CF \u16B2\u16A2\u16DF\u16CF\u16D6",
        runicCirth = "\uE088\uE0C9\uE09C\uE088",
        isUserCreated = true,
        isFavorite = false,
        createdAt = 1_708_387_200_000L
    )

    private lateinit var preferencesFlow: MutableStateFlow<UserPreferences>

    private fun createEditor(
        id: Long,
        handle: SavedStateHandle = SavedStateHandle(),
        historical: BuildHistoricalTranslationBundleUseCase = mockk()
    ): AddEditQuoteViewModel {
        val direct = BuildQuotePreviewsUseCase(transliterationFactory)
        return AddEditQuoteViewModel(
            quoteRepository, userPreferencesManager, id,
            AddEditQuoteEditorInteractors(
                LoadEditableQuoteUseCase(quoteRepository), direct, EvaluateQuoteDraftUseCase(),
                SaveEditableQuoteUseCase(quoteRepository, direct), historical
            ),
            testDispatcher, handle
        )
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        // Create mocks
        quoteRepository = mockk()
        userPreferencesManager = mockk()

        // Create real TransliterationFactory with real transliterators
        transliterationFactory = TransliterationFactory(
            ElderFutharkTransliterator(),
            YoungerFutharkTransliterator(),
            CirthTransliterator()
        )

        // Set up preferences flow
        preferencesFlow = MutableStateFlow(defaultPreferences)
        every { userPreferencesManager.userPreferencesFlow } returns preferencesFlow
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ==================== Initialization Tests - New Quote ====================

    @Test
    fun `editor stays read only while loading and reports a missing quote`() = runTest {
        val loading = CompletableDeferred<Quote?>()
        coEvery { quoteRepository.getQuoteById(1L) } coAnswers { loading.await() }
        viewModel = createEditor(1L)

        viewModel.updateTextLatin("Would be overwritten")
        viewModel.updateAuthor("Would be overwritten")
        viewModel.saveQuote()
        viewModel.deleteQuote()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.isLoading).isTrue()
        assertThat(viewModel.uiState.value.isEditable).isFalse()
        assertThat(viewModel.uiState.value.textLatin).isEmpty()
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        coVerify(exactly = 0) { quoteRepository.deleteUserQuote(any()) }
        loading.complete(null)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.loadError).isNotNull()
        assertThat(viewModel.uiState.value.isLoading).isFalse()
        assertThat(viewModel.uiState.value.canSave).isFalse()

        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        viewModel.retryLoading()
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.loadError).isNull()
        assertThat(viewModel.uiState.value.textLatin).isEqualTo(testQuote.textLatin)
        assertThat(viewModel.uiState.value.isEditable).isTrue()
    }

    @Test
    fun `restored draft keeps its original comparison source when database content changes`() = runTest {
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        val handle = SavedStateHandle()
        viewModel = createEditor(1L, handle)
        advanceUntilIdle()
        viewModel.updateTextLatin("Unsaved replacement")
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote.copy(
            textLatin = "Changed elsewhere", author = "Different author"
        )
        coEvery { quoteRepository.updateUserQuoteContent(any(), any(), any()) } throws
            IllegalStateException("Quote changed since editing began")
        val recreated = createEditor(1L, restored)
        advanceUntilIdle()

        recreated.events.test {
            recreated.saveQuote()
            advanceUntilIdle()
            assertThat(awaitItem()).isEqualTo(
                AddEditQuoteEvent.ShowMessage("Could not save. Copy your draft and reopen the quote.")
            )
        }

        coVerify {
            quoteRepository.updateUserQuoteContent(any(), testQuote.textLatin, testQuote.author)
        }
        assertThat(recreated.uiState.value.textLatin).isEqualTo("Unsaved replacement")
        assertThat(recreated.uiState.value.isSaving).isFalse()
        assertThat(recreated.uiState.value.canSave).isTrue()
    }

    @Test
    fun `restored editor draft survives loading the original quote`() = runTest {
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        val handle = SavedStateHandle()
        viewModel = createEditor(1L, handle)
        advanceUntilIdle()
        viewModel.updateTextLatin("Unsaved replacement")
        viewModel.updateAuthor("Unsaved author")
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

        val recreated = createEditor(1L, restored)
        advanceUntilIdle()

        assertThat(recreated.uiState.value.textLatin).isEqualTo("Unsaved replacement")
        assertThat(recreated.uiState.value.author).isEqualTo("Unsaved author")
        assertThat(recreated.uiState.value.runicElderPreview)
            .isEqualTo(transliterationFactory.transliterate("Unsaved replacement", RunicScript.ELDER_FUTHARK))
        assertThat(recreated.uiState.value.hasUnsavedChanges).isTrue()
    }

    @Test
    fun `restored completed creation keeps its identity and confirmation`() = runTest {
        coEvery { quoteRepository.saveUserQuote(any()) } returns 1L
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        val handle = SavedStateHandle()
        viewModel = createEditor(0L, handle)
        viewModel.updateTextLatin(testQuote.textLatin)
        viewModel.updateAuthor(testQuote.author)
        viewModel.saveQuote()
        advanceUntilIdle()
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

        val recreated = createEditor(0L, restored)
        advanceUntilIdle()
        recreated.saveQuote()
        advanceUntilIdle()

        assertThat(recreated.uiState.value.showConfirmation).isTrue()
        coVerify(exactly = 1) { quoteRepository.saveUserQuote(any()) }
        coVerify(exactly = 1) { quoteRepository.getQuoteById(1L) }
    }

    @Test
    fun `save is claimed synchronously and excludes duplicate save and delete`() = runTest {
        val complete = CompletableDeferred<Unit>()
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        coEvery { quoteRepository.updateUserQuoteContent(any(), any(), any()) } coAnswers {
            complete.await()
            firstArg<Quote>()
        }
        viewModel = createEditor(1L)
        advanceUntilIdle()
        viewModel.updateTextLatin("Changed quote")

        viewModel.saveQuote()
        viewModel.saveQuote()
        viewModel.deleteQuote()
        assertThat(viewModel.uiState.value.isSaving).isTrue()
        assertThat(viewModel.uiState.value.canSave).isFalse()
        viewModel.updateTextLatin("A different draft")
        advanceUntilIdle()

        coVerify(exactly = 1) { quoteRepository.updateUserQuoteContent(any(), any(), any()) }
        coVerify(exactly = 0) { quoteRepository.deleteUserQuote(any()) }
        assertThat(viewModel.uiState.value.textLatin).isEqualTo("Changed quote")
        complete.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `delete excludes save and duplicate delete`() = runTest {
        val complete = CompletableDeferred<Unit>()
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        coEvery { quoteRepository.deleteUserQuote(1L) } coAnswers {
            complete.await()
            QuoteLifecycleChange(1L, QuoteLifecycleState.ACTIVE, QuoteLifecycleState.TRASH, 0L, "delete")
        }
        viewModel = createEditor(1L)
        advanceUntilIdle()
        viewModel.updateAuthor("Changed Author")

        viewModel.deleteQuote()
        viewModel.saveQuote()
        viewModel.deleteQuote()
        advanceUntilIdle()

        coVerify(exactly = 1) { quoteRepository.deleteUserQuote(1L) }
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        assertThat(viewModel.uiState.value.isDeleting).isTrue()
        assertThat(viewModel.uiState.value.canSave).isFalse()
        complete.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun `viewModel initializes with empty state for new quote`() = runTest {
        // Given: Zero route quoteId (new quote)
        quoteId = 0L

        // When: ViewModel is created
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // Then: State is empty
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo("")
            assertThat(state.author).isEqualTo("")
            assertThat(state.runicElderPreview).isEqualTo("")
            assertThat(state.runicYoungerPreview).isEqualTo("")
            assertThat(state.runicCirthPreview).isEqualTo("")
            assertThat(state.isEditing).isFalse()
            assertThat(state.isSaving).isFalse()
            assertThat(state.quoteTextError).isNull()
            assertThat(state.authorError).isNull()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `viewModel loads preferences on initialization`() = runTest {
        // Given: Zero route quoteId
        quoteId = 0L

        // When: ViewModel is created
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // Then: Preferences are loaded
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.selectedScript).isEqualTo(RunicScript.ELDER_FUTHARK)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Initialization Tests - Edit Quote ====================

    @Test
    fun `viewModel loads existing quote for editing`() = runTest {
        // Given: Route quoteId
        quoteId = 1L
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote

        // When: ViewModel is created
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // Then: Quote is loaded and previews generated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo(testQuote.textLatin)
            assertThat(state.author).isEqualTo(testQuote.author)
            assertThat(state.isEditing).isTrue()
            assertThat(state.runicElderPreview).isEqualTo(testQuote.runicElder)
            assertThat(state.runicYoungerPreview).isEqualTo(testQuote.runicYounger)
            assertThat(state.runicCirthPreview).isEqualTo(testQuote.runicCirth)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `viewModel does not load system quote for editing`() = runTest {
        // Given: Route quoteId for system quote
        val systemQuote = testQuote.copy(isUserCreated = false)
        quoteId = 1L
        coEvery { quoteRepository.getQuoteById(1L) } returns systemQuote

        // When: ViewModel is created
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // Then: Quote is not loaded (system quotes can't be edited)
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo("")
            assertThat(state.author).isEqualTo("")
            assertThat(state.isEditing).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `viewModel handles null quote gracefully`() = runTest {
        // Given: Route quoteId that doesn't exist
        quoteId = 999L
        coEvery { quoteRepository.getQuoteById(999L) } returns null

        // When: ViewModel is created
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // Then: Empty state
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo("")
            assertThat(state.author).isEqualTo("")
            assertThat(state.isEditing).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Text Update Tests ====================

    @Test
    fun `updateTextLatin updates text and generates previews`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Updating text
        val newText = "Hello World"
        viewModel.updateTextLatin(newText)
        advanceUntilIdle()

        // Then: Text and previews are updated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo(newText)
            assertThat(state.runicElderPreview).isNotEmpty()
            assertThat(state.runicYoungerPreview).isNotEmpty()
            assertThat(state.runicCirthPreview).isNotEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updateTextLatin with empty string clears previews`() = runTest {
        // Given: ViewModel with text
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test")
        advanceUntilIdle()

        // When: Clearing text
        viewModel.updateTextLatin("")
        advanceUntilIdle()

        // Then: Previews are empty
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo("")
            assertThat(state.runicElderPreview).isEqualTo("")
            assertThat(state.runicYoungerPreview).isEqualTo("")
            assertThat(state.runicCirthPreview).isEqualTo("")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updateTextLatin handles special characters`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Updating with special characters
        val textWithSpecialChars = "Hello, World! It's great."
        viewModel.updateTextLatin(textWithSpecialChars)
        advanceUntilIdle()

        // Then: Previews are generated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo(textWithSpecialChars)
            assertThat(state.runicElderPreview).isNotEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Author Update Tests ====================

    @Test
    fun `updateAuthor updates author field`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Updating author
        val newAuthor = "John Doe"
        viewModel.updateAuthor(newAuthor)
        advanceUntilIdle()

        // Then: Author is updated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.author).isEqualTo(newAuthor)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updateAuthor does not affect runic previews`() = runTest {
        // Given: ViewModel with text
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote")
        advanceUntilIdle()

        viewModel.uiState.test {
            val stateBeforeAuthorUpdate = awaitItem()
            val previewBefore = stateBeforeAuthorUpdate.runicElderPreview

            // When: Updating author
            viewModel.updateAuthor("New Author")
            advanceUntilIdle()

            // Then: Runic preview unchanged
            val stateAfter = awaitItem()
            assertThat(stateAfter.runicElderPreview).isEqualTo(previewBefore)
            assertThat(stateAfter.author).isEqualTo("New Author")

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Script Selection Tests ====================

    @Test
    fun `updateSelectedScript changes selected script`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Updating script
        viewModel.updateSelectedScript(RunicScript.YOUNGER_FUTHARK)
        advanceUntilIdle()

        // Then: Script is updated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `updateSelectedScript to all scripts works correctly`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.uiState.test {
            // Initial
            val initial = awaitItem()
            assertThat(initial.selectedScript).isEqualTo(RunicScript.ELDER_FUTHARK)

            // Younger Futhark
            viewModel.updateSelectedScript(RunicScript.YOUNGER_FUTHARK)
            val younger = awaitItem()
            assertThat(younger.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)

            // Cirth
            viewModel.updateSelectedScript(RunicScript.CIRTH)
            val cirth = awaitItem()
            assertThat(cirth.selectedScript).isEqualTo(RunicScript.CIRTH)

            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun historicalService(): HistoricalTranslationService {
        val dataset = bundledTranslationTestData()
        return HistoricalTranslationService(
            TranslationEngineFactory(
                { ElderFutharkTranslationEngine(dataset, dataset, ElderFutharkTransliterator()) },
                { YoungerFutharkTranslationEngine(dataset, dataset) },
                { EreborCirthTranslationEngine(dataset, dataset, CirthTransliterator()) }
            )
        )
    }

    @Test
    fun `local preview selection survives preference changes and restored historical drafts`() = runTest {
        val handle = SavedStateHandle()
        val historical = BuildHistoricalTranslationBundleUseCase(historicalService())
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote.copy(
            textLatin = "Hlewagastiz", renderingMode = TranslationMode.TRANSLATE,
            renderingFidelity = TranslationFidelity.STRICT
        )
        viewModel = createEditor(1L, handle, historical)
        advanceUntilIdle()
        viewModel.updateSelectedScript(RunicScript.YOUNGER_FUTHARK)
        viewModel.updateTextLatin("I hunt")
        advanceUntilIdle()
        val expected = viewModel.uiState.value.selectedPreview
        assertThat(expected).isNotEmpty()

        preferencesFlow.value = defaultPreferences.copy(selectedFont = "babelstone")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.selectedFont).isEqualTo("babelstone")
        assertThat(viewModel.uiState.value.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)
        assertThat(viewModel.uiState.value.canSave).isTrue()

        val restored = createEditor(1L, handle, historical)
        advanceUntilIdle()
        assertThat(restored.uiState.value.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)
        assertThat(restored.uiState.value.selectedPreview).isEqualTo(expected)
        assertThat(restored.uiState.value.canSave).isTrue()
    }

    @Test
    fun `historical preview follows the saved selection and stores only direct fallback glyphs`() = runTest {
        val service = historicalService()
        val script = RunicScript.YOUNGER_FUTHARK
        val variant = YoungerFutharkVariant.SHORT_TWIG
        val loaded = testQuote.copy(
            textLatin = "Hlewagastiz", renderingMode = TranslationMode.TRANSLATE,
            renderingFidelity = TranslationFidelity.STRICT, renderingYoungerVariant = variant
        )
        coEvery { quoteRepository.getQuoteById(1L) } returns loaded
        coEvery {
            quoteRepository.updateUserQuoteContent(any(), loaded.textLatin, loaded.author)
        } answers { firstArg<Quote>() }
        viewModel = createEditor(1L, historical = BuildHistoricalTranslationBundleUseCase(service))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.selectedPreview).isEqualTo(
            service.translate(
                loaded.textLatin, RunicScript.ELDER_FUTHARK, loaded.renderingFidelity, variant
            ).glyphOutput
        )
        viewModel.updateSelectedScript(script)
        viewModel.updateAuthor("New author")
        assertThat(viewModel.uiState.value.canSave).isTrue()
        viewModel.updateTextLatin("zzzzzunsupported")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.selectedPreview).isEmpty()
        assertThat(viewModel.uiState.value.canSave).isFalse()
        viewModel.updateTextLatin("obsolete draft")
        viewModel.updateTextLatin("  I hunt  ")
        assertThat(viewModel.uiState.value.isPreviewLoading).isTrue()
        assertThat(viewModel.uiState.value.canSave).isFalse()
        advanceUntilIdle()

        val expected = service.translate("I hunt", script, loaded.renderingFidelity, variant).glyphOutput
        val direct = transliterationFactory.transliterate("I hunt", script, variant)
        assertThat(expected).isNotEmpty()
        assertThat(expected).isNotEqualTo(direct)
        assertThat(viewModel.uiState.value.selectedPreview).isEqualTo(expected)
        assertThat(viewModel.uiState.value.canSave).isTrue()
        viewModel.saveQuote()
        advanceUntilIdle()
        coVerify(exactly = 1) {
            quoteRepository.updateUserQuoteContent(
                match {
                    it.textLatin == "I hunt" && it.runicYounger == direct &&
                        it.renderingMode == TranslationMode.TRANSLATE && it.renderingYoungerVariant == variant
                }, loaded.textLatin, loaded.author
            )
        }
    }

    @Test
    fun `one and two character saved translations allow author only edits without changing source`() = runTest {
        listOf("I", "Go").forEach { source ->
            val loaded = testQuote.copy(
                textLatin = source, isUserCreated = true,
                runicElder = transliterationFactory.transliterate(source, RunicScript.ELDER_FUTHARK),
                runicYounger = transliterationFactory.transliterate(source, RunicScript.YOUNGER_FUTHARK),
                runicCirth = transliterationFactory.transliterate(source, RunicScript.CIRTH)
            )
            coEvery { quoteRepository.getQuoteById(1L) } returns loaded
            coEvery { quoteRepository.updateUserQuoteContent(any(), source, loaded.author) } answers { firstArg<Quote>() }
            viewModel = createEditor(1L)
            advanceUntilIdle()
            viewModel.updateAuthor("Changed author")
            assertThat(viewModel.uiState.value.canSave).isTrue()
            assertThat(viewModel.uiState.value.quoteTextError).isNull()
            viewModel.saveQuote()
            advanceUntilIdle()
            coVerify(exactly = 1) {
                quoteRepository.updateUserQuoteContent(
                    match { it.textLatin == source && it.author == "Changed author" }, source, loaded.author
                )
            }
            assertThat(viewModel.uiState.value.textLatin).isEqualTo(source)
            assertThat(viewModel.uiState.value.finished).isTrue()
        }
    }

    @Test
    fun `editor overbudget quote and author retain complete raw surrogate pairs for correction`() = runTest {
        viewModel = createEditor(0L)
        advanceUntilIdle()
        val source = "a".repeat(279) + "😀"
        val author = "a".repeat(59) + "😀"
        viewModel.updateTextLatin(source)
        viewModel.updateAuthor(author)
        val state = viewModel.uiState.value
        assertThat(state.textLatin).isEqualTo(source)
        assertThat(state.author).isEqualTo(author)
        assertThat(state.quoteCharCount).isEqualTo(281)
        assertThat(state.authorCharCount).isEqualTo(61)
        assertThat(state.quoteTextError).isEqualTo("Keep quote under 280 characters")
        assertThat(state.authorError).isEqualTo("Keep author under 60 characters")
        assertThat(state.canSave).isFalse()
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
    }

    @Test
    fun `large pastes and restored drafts remain bounded and invalid until corrected`() = runTest {
        val suffix = "😀".repeat(100_000)
        val text = "a".repeat(281)
        val author = "b".repeat(61)
        val handle = SavedStateHandle(mapOf("editor.text" to text + suffix, "editor.author" to author + suffix))
        viewModel = createEditor(0L, handle)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.textLatin).isEqualTo(text)
        assertThat(viewModel.uiState.value.author).isEqualTo(author)
        assertThat(handle.get<String>("editor.text")).isEqualTo(text)
        assertThat(handle.get<String>("editor.author")).isEqualTo(author)

        viewModel.updateTextLatin(suffix)
        viewModel.updateAuthor(suffix)
        assertThat(handle.get<String>("editor.text")).isEqualTo("😀".repeat(141))
        assertThat(handle.get<String>("editor.author")).isEqualTo("😀".repeat(31))
        assertThat(viewModel.uiState.value.runicCirthPreview).isEqualTo("😀".repeat(141))
        assertThat(viewModel.uiState.value.canSave).isFalse()
        viewModel.updateTextLatin("😀".repeat(140))
        viewModel.updateAuthor("😀".repeat(30))
        assertThat(viewModel.uiState.value.canSave).isTrue()
    }

    // ==================== Save Quote Tests - New Quote ====================

    @Test
    fun `saveQuote validates empty text`() = runTest {
        // Given: ViewModel with empty text
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateAuthor("Test Author")

        // When: Saving with empty text
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: Inline validation is shown and confirmation is not triggered
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.quoteTextError).isEqualTo("Quote is required")
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saveQuote validates empty author`() = runTest {
        // Given: ViewModel with empty author
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote")

        // When: Saving with empty author
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: Inline validation is shown and confirmation is not triggered
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.authorError).isEqualTo("Author is required")
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saveQuote validates blank text with spaces`() = runTest {
        // Given: ViewModel with blank text
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("   ")
        viewModel.updateAuthor("Test Author")

        // When: Saving with blank text
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: Inline validation is shown
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.quoteTextError).isEqualTo("Quote is required")
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saveQuote creates new quote successfully`() = runTest {
        // Given: ViewModel with valid data
        quoteId = 0L
        coEvery { quoteRepository.saveUserQuote(any()) } returns 1L

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote")
        viewModel.updateAuthor("Test Author")
        advanceUntilIdle()

        // When: Saving quote
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: Quote is saved and confirmation shown
        coVerify { quoteRepository.saveUserQuote(any()) }
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.showConfirmation).isTrue()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saveQuote includes all runic previews`() = runTest {
        // Given: ViewModel with valid data
        quoteId = 0L
        var savedQuote: Quote? = null
        coEvery { quoteRepository.saveUserQuote(any()) } coAnswers {
            savedQuote = firstArg()
            1L
        }

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Hello world")
        viewModel.updateAuthor("Author")
        advanceUntilIdle()

        // When: Saving quote
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: All runic fields are populated
        assertThat(savedQuote).isNotNull()
        assertThat(savedQuote!!.runicElder?.isNotEmpty() == true).isTrue()
        assertThat(savedQuote!!.runicYounger?.isNotEmpty() == true).isTrue()
        assertThat(savedQuote!!.runicCirth?.isNotEmpty() == true).isTrue()
    }

    @Test
    fun `saveQuote trims text and author`() = runTest {
        // Given: ViewModel with text containing extra spaces
        quoteId = 0L
        var savedQuote: Quote? = null
        coEvery { quoteRepository.saveUserQuote(any()) } coAnswers {
            savedQuote = firstArg()
            1L
        }

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("  Test quote  ")
        viewModel.updateAuthor("  Test Author  ")
        advanceUntilIdle()
        val preview = viewModel.uiState.value
        assertThat(preview.textLatin).isEqualTo("  Test quote  ")
        assertThat(preview.author).isEqualTo("  Test Author  ")
        assertThat(preview.quoteCharCount).isEqualTo("  Test quote  ".length)

        // When: Saving quote
        viewModel.saveQuote()
        advanceUntilIdle()

        // Then: Text is trimmed
        assertThat(savedQuote).isNotNull()
        assertThat(savedQuote!!.textLatin).isEqualTo("Test quote")
        assertThat(savedQuote!!.author).isEqualTo("Test Author")
        assertThat(savedQuote!!.runicElder).isEqualTo(preview.runicElderPreview)
        assertThat(savedQuote!!.runicYounger).isEqualTo(preview.runicYoungerPreview)
        assertThat(savedQuote!!.runicCirth).isEqualTo(preview.runicCirthPreview)
    }

    @Test
    fun `saveQuote sets isSaving flag`() = runTest {
        // Given: ViewModel with valid data
        quoteId = 0L
        coEvery { quoteRepository.saveUserQuote(any()) } returns 1L

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote!")
        viewModel.updateAuthor("Author")
        advanceUntilIdle()

        // When: Saving quote
        viewModel.uiState.test {
            val initial = awaitItem()
            assertThat(initial.isSaving).isFalse()

            viewModel.saveQuote()

            val saving = awaitItem()
            assertThat(saving.isSaving).isTrue()

            advanceUntilIdle()

            val saved = awaitItem()
            assertThat(saved.isSaving).isFalse()

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Save Quote Tests - Edit Quote ====================

    @Test
    fun `saveQuote updates existing quote`() = runTest {
        // Given: ViewModel editing existing quote
        val favoriteQuote = testQuote.copy(isFavorite = true)
        quoteId = 1L
        coEvery { quoteRepository.getQuoteById(1L) } returns favoriteQuote
        var savedQuote: Quote? = null
        coEvery { quoteRepository.updateUserQuoteContent(any(), any(), any()) } coAnswers {
            savedQuote = firstArg()
            firstArg<Quote>()
        }

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Updated quote")
        advanceUntilIdle()

        // When: Saving quote
        viewModel.saveQuote()
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.finished).isTrue()
        assertThat(viewModel.uiState.value.isEditable).isFalse()

        // Then: Quote is saved with original ID, original timestamp, and no create confirmation
        coVerify { quoteRepository.updateUserQuoteContent(match { it.id == 1L }, testQuote.textLatin, testQuote.author) }
        assertThat(savedQuote).isNotNull()
        assertThat(savedQuote!!.createdAt).isEqualTo(favoriteQuote.createdAt)
        assertThat(savedQuote!!.isFavorite).isTrue()
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `editing submits original source and author to the atomic content command`() = runTest {
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        coEvery { quoteRepository.updateUserQuoteContent(any(), any(), any()) } coAnswers { firstArg<Quote>() }
        viewModel = createEditor(1L)
        advanceUntilIdle()
        viewModel.updateTextLatin("Updated quote")
        viewModel.saveQuote()
        advanceUntilIdle()

        coVerify(exactly = 1) {
            quoteRepository.updateUserQuoteContent(match { it.textLatin == "Updated quote" },
                testQuote.textLatin, testQuote.author)
        }
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
    }

    // ==================== Error Handling Tests ====================

    @Test
    fun `saveQuote handles IOException`() = runTest {
        // Given: Repository throws IOException
        quoteId = 0L
        coEvery { quoteRepository.saveUserQuote(any()) } throws IOException("Database error")

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote!")
        viewModel.updateAuthor("Author")
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.saveQuote()
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(
                AddEditQuoteEvent.ShowMessage("Could not save. Your draft is still here.")
            )
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.isSaving).isFalse()
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `saveQuote handles IllegalStateException`() = runTest {
        // Given: Repository throws IllegalStateException
        quoteId = 0L
        coEvery { quoteRepository.saveUserQuote(any()) } throws IllegalStateException("Invalid state")

        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.updateTextLatin("Test quote!")
        viewModel.updateAuthor("Author")
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.saveQuote()
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(
                AddEditQuoteEvent.ShowMessage("Could not save. Copy your draft and reopen the quote.")
            )
            cancelAndIgnoreRemainingEvents()
        }

        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.showConfirmation).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleteQuote emits message when repository delete fails`() = runTest {
        quoteId = 1L
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        coEvery { quoteRepository.deleteUserQuote(1L) } throws IOException("Database error")
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.deleteQuote()
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(
                AddEditQuoteEvent.ShowMessage("Could not move this quote to trash.")
            )
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(viewModel.uiState.value.isDeleting).isFalse()
    }

    // ==================== Preferences Update Tests ====================

    @Test
    fun `preferences change updates selectedScript`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        viewModel.uiState.test {
            // Initial state
            val initial = awaitItem()
            assertThat(initial.selectedScript).isEqualTo(RunicScript.ELDER_FUTHARK)

            // When: Preferences change
            preferencesFlow.value = defaultPreferences.copy(selectedScript = RunicScript.CIRTH)
            advanceUntilIdle()

            // Then: State reflects new script
            val updated = awaitItem()
            assertThat(updated.selectedScript).isEqualTo(RunicScript.CIRTH)

            cancelAndIgnoreRemainingEvents()
        }
    }

    // ==================== Edge Cases ====================

    @Test
    fun `multiple rapid text updates generate correct previews`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Multiple rapid text updates
        viewModel.updateTextLatin("A")
        viewModel.updateTextLatin("AB")
        viewModel.updateTextLatin("ABC")
        viewModel.updateTextLatin("ABCD")
        advanceUntilIdle()

        // Then: Final preview matches final text
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo("ABCD")
            assertThat(state.runicElderPreview).isNotEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `long text generates preview correctly`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Setting long text
        val longText = "This is a very long quote that contains many words and should still generate proper runic transliterations for all three scripts."
        viewModel.updateTextLatin(longText)
        advanceUntilIdle()

        // Then: Previews are generated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo(longText)
            assertThat(state.runicElderPreview.length).isGreaterThan(longText.length / 2) // Rough check
            assertThat(state.runicYoungerPreview).isNotEmpty()
            assertThat(state.runicCirthPreview).isNotEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `quote with unicode characters is handled`() = runTest {
        // Given: ViewModel initialized
        quoteId = 0L
        viewModel = createEditor(quoteId)
        advanceUntilIdle()

        // When: Setting text with unicode
        val unicodeText = "Caf\u00E9 na\u00EFve r\u00E9sum\u00E9"
        viewModel.updateTextLatin(unicodeText)
        advanceUntilIdle()

        // Then: Previews are generated
        viewModel.uiState.test {
            val state = awaitItem()
            assertThat(state.textLatin).isEqualTo(unicodeText)
            assertThat(state.runicElderPreview).isNotEmpty()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleted quote stays finished after recreation without reloading the missing row`() = runTest {
        val handle = SavedStateHandle()
        coEvery { quoteRepository.getQuoteById(1L) } returns testQuote
        coEvery { quoteRepository.deleteUserQuote(1L) } returns
            QuoteLifecycleChange(1L, QuoteLifecycleState.ACTIVE, QuoteLifecycleState.TRASH, 0L, "delete")
        val editor = createEditor(1L, handle)
        advanceUntilIdle()
        editor.deleteQuote()
        advanceUntilIdle()
        assertThat(editor.uiState.value.finished).isTrue()
        val restored = createEditor(1L, SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        advanceUntilIdle()
        assertThat(restored.uiState.value.finished).isTrue()
        assertThat(restored.uiState.value.isEditable).isFalse()
        assertThat(restored.uiState.value.loadError).isNull()
        coVerify(exactly = 1) { quoteRepository.getQuoteById(1L) }
    }
}
