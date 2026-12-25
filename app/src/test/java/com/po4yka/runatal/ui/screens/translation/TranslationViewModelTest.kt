package com.po4yka.runatal.ui.screens.translation

import app.cash.turbine.test
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.TranslationRepository
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import com.po4yka.runatal.domain.translation.HistoricalStage
import com.po4yka.runatal.domain.translation.HistoricalTranslationService
import com.po4yka.runatal.domain.translation.TranslationDerivationKind
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.TranslationProvenanceEntry
import com.po4yka.runatal.domain.translation.TranslationResolutionStatus
import com.po4yka.runatal.domain.translation.TranslationResult
import com.po4yka.runatal.domain.translation.TranslationTokenBreakdown
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslationViewModelTest {

    private lateinit var quoteRepository: QuoteRepository
    private lateinit var userPreferencesManager: UserPreferencesManager
    private lateinit var transliterationFactory: TransliterationFactory
    private lateinit var historicalTranslationService: HistoricalTranslationService
    private lateinit var translationRepository: TranslationRepository
    private lateinit var viewModel: TranslationViewModel

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var preferencesFlow: MutableStateFlow<UserPreferences>

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        quoteRepository = mockk(relaxed = true)
        userPreferencesManager = mockk(relaxed = true)
        historicalTranslationService = mockk(relaxed = true)
        translationRepository = mockk(relaxed = true)
        transliterationFactory = TransliterationFactory(
            elderFutharkTransliterator = ElderFutharkTransliterator(),
            youngerFutharkTransliterator = YoungerFutharkTransliterator(),
            cirthTransliterator = CirthTransliterator()
        )

        preferencesFlow = MutableStateFlow(
            UserPreferences(
                selectedScript = RunicScript.ELDER_FUTHARK,
                selectedFont = "babelstone",
                wordByWordTransliterationEnabled = false
            )
        )
        every { userPreferencesManager.userPreferencesFlow } returns preferencesFlow
        coEvery { userPreferencesManager.updateSelectedScript(any()) } coAnswers {
            preferencesFlow.value = preferencesFlow.value.copy(selectedScript = firstArg())
        }

        viewModel = TranslationViewModel(
            transliterationFactory = transliterationFactory,
            historicalTranslationService = historicalTranslationService,
            quoteRepository = quoteRepository,
            translationRepository = translationRepository,
            userPreferencesManager = userPreferencesManager,
            translationDispatcher = testDispatcher
        )
    }

    @Test
    fun `grammar notes use readable names and leave unrelated text intact`() {
        assertThat(readableGrammarNote("Selected cited inflection PRESENT_1_SINGULAR."))
            .isEqualTo("Selected cited inflection present, first person, singular.")
        assertThat(readableGrammarNote("PAST 3_PLURAL")).isEqualTo("past, third person, plural")
        assertThat(readableGrammarNote("See source A_1.")).isEqualTo("See source A_1.")
    }

    @Test
    fun `a local script does not change Today or follow a later font update`() = runTest {
        viewModel.uiState.test {
            awaitItem()
            viewModel.selectScript(RunicScript.CIRTH)
            advanceUntilIdle()
            assertThat(preferencesFlow.value.selectedScript).isEqualTo(RunicScript.ELDER_FUTHARK)
            preferencesFlow.value = preferencesFlow.value.copy(selectedFont = "noto")
            advanceUntilIdle()
            assertThat(viewModel.uiState.value.selectedScript).isEqualTo(RunicScript.CIRTH)
            assertThat(viewModel.uiState.value.selectedFont).isEqualTo("noto")
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `disabled translation ignores a restored mode and new requests`() = runTest {
        val handle = SavedStateHandle(mapOf("translation.mode" to TranslationMode.TRANSLATE.name))
        val disabled = TranslationViewModel(
            transliterationFactory, historicalTranslationService, quoteRepository,
            translationRepository, userPreferencesManager, testDispatcher, handle,
            translateFeatureEnabled = false
        )
        disabled.uiState.test {
            awaitItem()
            advanceUntilIdle()
            assertThat(disabled.uiState.value.translationMode).isEqualTo(TranslationMode.TRANSLITERATE)
            disabled.selectMode(TranslationMode.TRANSLATE)
            disabled.updateInputText("wolf")
            advanceUntilIdle()
            val state = disabled.uiState.value
            assertThat(state.translateFeatureEnabled).isFalse()
            assertThat(state.translationMode).isEqualTo(TranslationMode.TRANSLITERATE)
            assertThat(state.transliteratedText).isEqualTo(
                transliterationFactory.transliterate("wolf", RunicScript.ELDER_FUTHARK)
            )
            assertThat(handle.get<String>("translation.mode")).isEqualTo(TranslationMode.TRANSLITERATE.name)
            verify(exactly = 0) { historicalTranslationService.translate(any(), any(), any(), any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Younger variants change direct output with historical translation disabled`() = runTest {
        val direct = TranslationViewModel(
            transliterationFactory, historicalTranslationService, quoteRepository,
            translationRepository, userPreferencesManager, testDispatcher, translateFeatureEnabled = false
        )
        direct.uiState.test {
            awaitItem()
            advanceUntilIdle()
            direct.selectScript(RunicScript.YOUNGER_FUTHARK)
            direct.updateInputText("a")
            advanceUntilIdle()
            assertThat(direct.uiState.value.transliteratedText).isEqualTo("ᛅ")
            direct.selectYoungerVariant(YoungerFutharkVariant.SHORT_TWIG)
            advanceUntilIdle()
            assertThat(direct.uiState.value.transliteratedText).isEqualTo("ᛆ")
            direct.saveToLibrary()
            advanceUntilIdle()
            coVerify(exactly = 1) {
                quoteRepository.saveUserQuote(match {
                    it.renderingYoungerVariant == YoungerFutharkVariant.SHORT_TWIG && it.runicYounger == "ᛆ"
                })
            }
            verify(exactly = 0) { historicalTranslationService.translate(any(), any(), any(), any()) }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `input budget drops a whole supplementary character that cannot fit and persists exact bounded text`() = runTest {
        val handle = SavedStateHandle()
        val bounded = TranslationViewModel(
            transliterationFactory = transliterationFactory,
            historicalTranslationService = historicalTranslationService,
            quoteRepository = quoteRepository, translationRepository = translationRepository,
            userPreferencesManager = userPreferencesManager, translationDispatcher = testDispatcher,
            savedStateHandle = handle
        )
        val prefix = "a".repeat(279)
        bounded.uiState.test {
            awaitItem()
            bounded.updateInputText(prefix + "😀tail")
            advanceUntilIdle()
            assertThat(bounded.inputText.value).isEqualTo(prefix)
            assertThat(handle.get<String>("translation.input")).isEqualTo(prefix)
            assertThat(bounded.uiState.value.inputCharacterCount).isEqualTo(279)
            assertThat(bounded.uiState.value.inputText).isEqualTo(prefix)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `input budget keeps a complete supplementary character that fits and counts its two units`() = runTest {
        val text = "a".repeat(278) + "😀"
        viewModel.uiState.test {
            awaitItem()
            viewModel.updateInputText(text + "tail")
            advanceUntilIdle()
            assertThat(viewModel.inputText.value).isEqualTo(text)
            assertThat(viewModel.uiState.value.inputText).isEqualTo(text)
            assertThat(viewModel.uiState.value.inputCharacterCount).isEqualTo(280)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `ui state reflects persisted word by word default and selected font`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            preferencesFlow.value = preferencesFlow.value.copy(wordByWordTransliterationEnabled = true)
            advanceUntilIdle()

            val state = awaitItem()
            assertThat(state.wordByWordEnabled).isTrue()
            assertThat(state.selectedFont).isEqualTo("babelstone")

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggleWordByWordMode keeps local override when preferences change`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            viewModel.updateInputText("rune stone")
            advanceUntilIdle()

            val initialTranslatedState = awaitItem()
            assertThat(initialTranslatedState.wordByWordEnabled).isFalse()

            viewModel.toggleWordByWordMode()
            advanceUntilIdle()

            val locallyOverridden = awaitItem()
            assertThat(locallyOverridden.wordByWordEnabled).isTrue()

            preferencesFlow.value = preferencesFlow.value.copy(
                selectedScript = RunicScript.YOUNGER_FUTHARK,
                wordByWordTransliterationEnabled = false
            )
            advanceUntilIdle()

            val state = awaitItem()
            assertThat(state.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)
            assertThat(state.wordByWordEnabled).isTrue()

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `word breakdown updates with input and script changes`() = runTest {
        viewModel.uiState.test {
            awaitItem()

            viewModel.updateInputText("thing change")
            advanceUntilIdle()

            val elderState = awaitItem()
            assertThat(elderState.wordBreakdown).containsExactly(
                WordTransliterationPair(
                    sourceToken = "thing",
                    runicToken = transliterationFactory.transliterate("thing", RunicScript.ELDER_FUTHARK)
                ),
                WordTransliterationPair(
                    sourceToken = "change",
                    runicToken = transliterationFactory.transliterate("change", RunicScript.ELDER_FUTHARK)
                )
            ).inOrder()

            viewModel.selectScript(RunicScript.CIRTH)
            advanceUntilIdle()

            val cirthState = expectMostRecentItem()
            assertThat(cirthState.wordBreakdown).containsExactly(
                WordTransliterationPair(
                    sourceToken = "thing",
                    runicToken = transliterationFactory.transliterate("thing", RunicScript.CIRTH)
                ),
                WordTransliterationPair(
                    sourceToken = "change",
                    runicToken = transliterationFactory.transliterate("change", RunicScript.CIRTH)
                )
            ).inOrder()
            assertThat(cirthState.wordBreakdown).isNotEqualTo(elderState.wordBreakdown)

            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `translate mode surfaces derivation kind and Erebor track label`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            when (secondArg<RunicScript>()) {
                RunicScript.CIRTH -> TranslationResult(
                    sourceText = firstArg(),
                    script = RunicScript.CIRTH,
                    fidelity = thirdArg(),
                    derivationKind = TranslationDerivationKind.SEQUENCE_TRANSCRIPTION,
                    historicalStage = HistoricalStage.EREBOR_ENGLISH,
                    normalizedForm = "night",
                    diplomaticForm = "n·i·gh·t",
                    glyphOutput = "",
                    resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED,
                    confidence = 0.72f,
                    provenance = listOf(
                        TranslationProvenanceEntry(
                            sourceId = "tolkien_appendix_e",
                            referenceId = "cirth_ref_night",
                            label = "Appendix E",
                            role = "Cirth transcription reference",
                            license = "Reference only"
                        )
                    ),
                    tokenBreakdown = listOf(
                        TranslationTokenBreakdown(
                            sourceToken = "night",
                            normalizedToken = "night",
                            diplomaticToken = "n·i·gh·t",
                            glyphToken = "",
                            resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED
                        )
                    ),
                    engineVersion = "engine",
                    datasetVersion = "dataset"
                )

                RunicScript.YOUNGER_FUTHARK -> placeholderTranslation(
                    text = firstArg(),
                    script = RunicScript.YOUNGER_FUTHARK
                )

                RunicScript.ELDER_FUTHARK -> placeholderTranslation(
                    text = firstArg(),
                    script = RunicScript.ELDER_FUTHARK
                )
            }
        }

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.selectScript(RunicScript.CIRTH)
        viewModel.updateInputText("night")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.translationTrackLabel).isEqualTo("Erebor transcription")
        assertThat(viewModel.uiState.value.derivationKindLabel).isEqualTo("Sequence transcription")
        collector.cancel()
    }

    @Test
    fun `translate mode only computes the selected script`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            placeholderTranslation(
                text = firstArg(),
                script = secondArg()
            )
        }

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.selectScript(RunicScript.CIRTH)
        viewModel.updateInputText("night")
        advanceUntilIdle()

        verify(exactly = 1) {
            historicalTranslationService.translate(
                "night",
                RunicScript.CIRTH,
                TranslationFidelity.DEFAULT,
                YoungerFutharkVariant.DEFAULT
            )
        }
        verify(exactly = 0) {
            historicalTranslationService.translate("night", RunicScript.ELDER_FUTHARK, any(), any())
        }
        verify(exactly = 0) {
            historicalTranslationService.translate("night", RunicScript.YOUNGER_FUTHARK, any(), any())
        }
        collector.cancel()
    }

    @Test
    fun `typing keeps immediate input while translation rendering is debounced`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            placeholderTranslation(
                text = firstArg(),
                script = secondArg()
            )
        }

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        runCurrent()

        viewModel.updateInputText("n")
        assertThat(viewModel.inputText.value).isEqualTo("n")
        viewModel.updateInputText("ni")
        assertThat(viewModel.inputText.value).isEqualTo("ni")
        viewModel.updateInputText("night")
        assertThat(viewModel.inputText.value).isEqualTo("night")
        assertThat(viewModel.uiState.value.inputText).isEmpty()
        runCurrent()

        verify(exactly = 0) {
            historicalTranslationService.translate(any(), any(), any(), any())
        }

        advanceTimeBy(149)
        runCurrent()

        verify(exactly = 0) {
            historicalTranslationService.translate(any(), any(), any(), any())
        }

        advanceTimeBy(1)
        advanceUntilIdle()

        verify(exactly = 1) {
            historicalTranslationService.translate(
                "night",
                RunicScript.ELDER_FUTHARK,
                TranslationFidelity.DEFAULT,
                YoungerFutharkVariant.DEFAULT
            )
        }
        collector.cancel()
    }

    @Test
    fun `restored translation retains input mode fidelity and variant`() = runTest {
        val handle = SavedStateHandle()
        val original = TranslationViewModel(
            transliterationFactory, historicalTranslationService, quoteRepository,
            translationRepository, userPreferencesManager, testDispatcher, handle
        )
        original.updateInputText("Unsaved translation")
        original.selectMode(TranslationMode.TRANSLATE)
        original.selectFidelity(TranslationFidelity.DECORATIVE)
        original.selectYoungerVariant(YoungerFutharkVariant.SHORT_TWIG)
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

        val recreated = TranslationViewModel(
            transliterationFactory, historicalTranslationService, quoteRepository,
            translationRepository, userPreferencesManager, testDispatcher, restored
        )
        val collector = launch { recreated.uiState.collect { } }
        advanceUntilIdle()

        assertThat(recreated.inputText.value).isEqualTo("Unsaved translation")
        assertThat(recreated.uiState.value.translationMode).isEqualTo(TranslationMode.TRANSLATE)
        assertThat(recreated.uiState.value.selectedFidelity).isEqualTo(TranslationFidelity.DECORATIVE)
        assertThat(recreated.uiState.value.selectedYoungerVariant).isEqualTo(YoungerFutharkVariant.SHORT_TWIG)
        collector.cancel()
    }

    @Test
    fun `pending selection hides all previous translation fields`() {
        val previous = TranslationUiState(
            inputText = "night",
            transliteratedText = "ᚾ",
            normalizedForm = "nótt",
            diplomaticForm = "not",
            canSave = true,
            resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED
        )
        val requested = com.po4yka.runatal.domain.usecase.translation.TranslationPreferencesSnapshot(
            selectedScript = RunicScript.YOUNGER_FUTHARK,
            selectedFont = "noto",
            persistedWordByWordEnabled = false,
            translationMode = TranslationMode.TRANSLATE,
            fidelity = TranslationFidelity.DECORATIVE,
            youngerVariant = YoungerFutharkVariant.SHORT_TWIG
        )

        val pending = previous.forSelection("night", requested)

        assertThat(pending.translationMode).isEqualTo(TranslationMode.TRANSLATE)
        assertThat(pending.selectedFidelity).isEqualTo(TranslationFidelity.DECORATIVE)
        assertThat(pending.selectedYoungerVariant).isEqualTo(YoungerFutharkVariant.SHORT_TWIG)
        assertThat(pending.canSave).isFalse()
        assertThat(pending.transliteratedText).isEmpty()
        assertThat(pending.normalizedForm).isEmpty()
        assertThat(pending.diplomaticForm).isEmpty()
        assertThat(pending.resolutionStatus).isNull()
    }

    @Test
    fun `save rejects a result from the previous mode fidelity variant or script`() = runTest {
        every { historicalTranslationService.translate(any(), any(), any(), any()) } answers {
            placeholderTranslation(text = firstArg(), script = secondArg()).copy(
                glyphOutput = "ᚾ",
                resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED
            )
        }
        val collector = launch { viewModel.uiState.collect { } }
        viewModel.updateInputText("night")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.canSave).isTrue()

        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.saveToLibrary()
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.translationMode).isEqualTo(TranslationMode.TRANSLATE)

        viewModel.selectFidelity(TranslationFidelity.DECORATIVE)
        viewModel.saveToLibrary()
        advanceUntilIdle()
        viewModel.selectYoungerVariant(YoungerFutharkVariant.SHORT_TWIG)
        viewModel.saveToLibrary()
        advanceUntilIdle()
        viewModel.selectScript(RunicScript.YOUNGER_FUTHARK)
        viewModel.saveToLibrary()
        advanceUntilIdle()

        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        coVerify(exactly = 0) { translationRepository.saveUserQuoteWithTranslations(any(), any()) }
        assertThat(viewModel.uiState.value.selectedScript).isEqualTo(RunicScript.YOUNGER_FUTHARK)
        collector.cancel()
    }

    @Test
    fun `pending input hides previous results and cannot save the previous text`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            placeholderTranslation(text = firstArg(), script = secondArg()).copy(
                normalizedForm = firstArg(),
                glyphOutput = "ᚾ",
                resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED,
                provenance = listOf(
                    TranslationProvenanceEntry(
                        sourceId = "regression-source",
                        label = "Regression source",
                        role = "Reference",
                        license = "CC0"
                    )
                )
            )
        }

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.updateInputText("night")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.canSave).isTrue()
        assertThat(viewModel.uiState.value.transliteratedText).isNotEmpty()

        viewModel.updateInputText("night rune")
        val pending = viewModel.uiState.value.forInput(viewModel.inputText.value)

        assertThat(pending.inputText).isEqualTo("night rune")
        assertThat(pending.inputCharacterCount).isEqualTo(10)
        assertThat(pending.transliteratedText).isEmpty()
        assertThat(pending.normalizedForm).isEmpty()
        assertThat(pending.derivationKindLabel).isEmpty()
        assertThat(pending.provenance).isEmpty()
        assertThat(pending.resolutionStatus).isNull()
        assertThat(pending.canSave).isFalse()

        viewModel.saveToLibrary()
        advanceTimeBy(149)
        runCurrent()
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        coVerify(exactly = 0) { translationRepository.saveUserQuoteWithTranslations(any(), any()) }

        advanceTimeBy(1)
        advanceUntilIdle()
        val rendered = viewModel.uiState.value.forInput(viewModel.inputText.value)
        assertThat(rendered.inputText).isEqualTo("night rune")
        assertThat(rendered.transliteratedText).isNotEmpty()
        assertThat(rendered.canSave).isTrue()
        collector.cancel()
    }

    @Test
    fun `strict unavailable result exposes missing lemma explanation`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            when (secondArg<RunicScript>()) {
                RunicScript.YOUNGER_FUTHARK -> TranslationResult(
                    sourceText = firstArg(),
                    script = RunicScript.YOUNGER_FUTHARK,
                    fidelity = TranslationFidelity.STRICT,
                    derivationKind = TranslationDerivationKind.TOKEN_COMPOSED,
                    historicalStage = HistoricalStage.OLD_NORSE,
                    normalizedForm = "",
                    diplomaticForm = "",
                    glyphOutput = "",
                    requestedVariant = YoungerFutharkVariant.LONG_BRANCH.name,
                    resolutionStatus = TranslationResolutionStatus.UNAVAILABLE,
                    confidence = 0f,
                    notes = listOf("Missing Old Norse lemma for 'satellite'."),
                    unresolvedTokens = listOf("satellite"),
                    engineVersion = "engine",
                    datasetVersion = "dataset"
                )

                RunicScript.ELDER_FUTHARK -> placeholderTranslation(
                    text = firstArg(),
                    script = RunicScript.ELDER_FUTHARK
                )

                RunicScript.CIRTH -> placeholderTranslation(
                    text = firstArg(),
                    script = RunicScript.CIRTH
                )
            }
        }

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.selectScript(RunicScript.YOUNGER_FUTHARK)
        viewModel.updateInputText("satellite")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.unavailableExplanation).isEqualTo(
            "Missing lemma coverage for: satellite."
        )
        assertThat(viewModel.uiState.value.fallbackSuggestion).isEqualTo(
            "Try Readable or Decorative for a best-effort result."
        )
        collector.cancel()
    }

    @Test
    fun `preview and save prepare the same source while retaining the exact raw editing state`() = runTest {
        val saved = slot<Quote>()
        coEvery { quoteRepository.saveUserQuote(capture(saved)) } returns 21L
        val draft = " \tWolf,  king!\n "
        val collector = launch { viewModel.uiState.collect { } }
        viewModel.updateInputText(draft)
        advanceUntilIdle()
        val preview = viewModel.uiState.value

        viewModel.saveToLibrary()
        advanceUntilIdle()

        assertThat(viewModel.inputText.value).isEqualTo(draft)
        assertThat(preview.inputText).isEqualTo(draft)
        assertThat(preview.inputCharacterCount).isEqualTo(draft.length)
        assertThat(preview.canSave).isTrue()
        assertThat(saved.captured.textLatin).isEqualTo("Wolf,  king!")
        assertThat(saved.captured.runicElder).isEqualTo(preview.transliteratedText)
        assertThat(preview.wordBreakdown.map { it.sourceToken }).containsExactly("Wolf,", "king!").inOrder()
        collector.cancel()
    }

    @Test
    fun `saveToLibrary emits one shot success event`() = runTest {
        coEvery { quoteRepository.saveUserQuote(any()) } returns 21L

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.updateInputText("rune song")
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.saveToLibrary()
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(TranslationEvent.ShowMessage("Saved to library"))
            cancelAndIgnoreRemainingEvents()
        }

        collector.cancel()
    }

    @Test
    fun `saveToLibrary claims the save before its coroutine starts`() = runTest {
        coEvery { quoteRepository.saveUserQuote(any()) } returns 21L

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.updateInputText("rune song")
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.canSave).isTrue()

        viewModel.saveToLibrary()
        viewModel.saveToLibrary()
        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }

        advanceUntilIdle()
        coVerify(exactly = 1) { quoteRepository.saveUserQuote(any()) }
        assertThat(viewModel.uiState.value.isSaving).isFalse()
        assertThat(viewModel.uiState.value.canSave).isTrue()
        collector.cancel()
    }

    @Test
    fun `saveToLibrary caches structured translations in translate mode`() = runTest {
        val cachedResults = slot<List<TranslationResult>>()
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } answers {
            TranslationResult(
                sourceText = firstArg(),
                script = secondArg(),
                fidelity = thirdArg(),
                requestedVariant = if (secondArg<RunicScript>() == RunicScript.YOUNGER_FUTHARK) {
                    arg<YoungerFutharkVariant>(3).name
                } else null,
                derivationKind = TranslationDerivationKind.TOKEN_COMPOSED,
                historicalStage = when (secondArg<RunicScript>()) {
                    RunicScript.YOUNGER_FUTHARK -> HistoricalStage.OLD_NORSE
                    RunicScript.ELDER_FUTHARK -> HistoricalStage.PROTO_NORSE
                    RunicScript.CIRTH -> HistoricalStage.EREBOR_ENGLISH
                },
                normalizedForm = "${firstArg<String>().lowercase()} normalized",
                diplomaticForm = "${firstArg<String>().lowercase()} diplomatic",
                glyphOutput = "${secondArg<RunicScript>().name.lowercase()} glyphs",
                resolutionStatus = TranslationResolutionStatus.RECONSTRUCTED,
                confidence = 0.8f,
                provenance = listOf(
                    TranslationProvenanceEntry(
                        sourceId = "runor",
                        label = "Runor",
                        role = "Reference",
                        license = "Reference only"
                    )
                ),
                engineVersion = "engine",
                datasetVersion = "dataset"
            )
        }
        coEvery {
            translationRepository.saveUserQuoteWithTranslations(any(), capture(cachedResults))
        } returns 34L

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.updateInputText("night")
        advanceUntilIdle()

        viewModel.events.test {
            viewModel.saveToLibrary()
            advanceUntilIdle()

            assertThat(awaitItem()).isEqualTo(TranslationEvent.ShowMessage("Saved translation to library"))
            cancelAndIgnoreRemainingEvents()
        }

        assertThat(cachedResults.captured.map { it.script }).containsExactly(
            RunicScript.ELDER_FUTHARK,
            RunicScript.YOUNGER_FUTHARK,
            RunicScript.CIRTH
        )
        collector.cancel()
    }

    @Test
    fun `selecting fidelity and younger variant updates translation requests`() = runTest {
        every {
            historicalTranslationService.translate(any(), any(), any(), any())
        } returns placeholderTranslation(
            text = "night",
            script = RunicScript.YOUNGER_FUTHARK
        )

        val collector = launch { viewModel.uiState.collect { } }
        viewModel.selectMode(TranslationMode.TRANSLATE)
        viewModel.selectScript(RunicScript.YOUNGER_FUTHARK)
        viewModel.selectFidelity(TranslationFidelity.DECORATIVE)
        viewModel.selectYoungerVariant(YoungerFutharkVariant.SHORT_TWIG)
        viewModel.updateInputText("night")
        advanceUntilIdle()

        verify(atLeast = 1) {
            historicalTranslationService.translate(
                "night",
                RunicScript.YOUNGER_FUTHARK,
                TranslationFidelity.DECORATIVE,
                YoungerFutharkVariant.SHORT_TWIG
            )
        }
        collector.cancel()
    }

    @Test
    fun `saveToLibrary is a no op when input is blank`() = runTest {
        val collector = launch { viewModel.uiState.collect { } }

        viewModel.saveToLibrary()
        advanceUntilIdle()

        coVerify(exactly = 0) { quoteRepository.saveUserQuote(any()) }
        coVerify(exactly = 0) { translationRepository.saveUserQuoteWithTranslations(any(), any()) }
        collector.cancel()
    }

    private fun placeholderTranslation(
        text: String,
        script: RunicScript
    ): TranslationResult = TranslationResult(
        sourceText = text,
        script = script,
        fidelity = TranslationFidelity.STRICT,
        derivationKind = TranslationDerivationKind.TOKEN_COMPOSED,
        historicalStage = when (script) {
            RunicScript.YOUNGER_FUTHARK -> HistoricalStage.OLD_NORSE
            RunicScript.ELDER_FUTHARK -> HistoricalStage.PROTO_NORSE
            RunicScript.CIRTH -> HistoricalStage.EREBOR_ENGLISH
        },
        normalizedForm = "",
        diplomaticForm = "",
        glyphOutput = "",
        resolutionStatus = TranslationResolutionStatus.UNAVAILABLE,
        confidence = 0f,
        notes = listOf("placeholder"),
        unresolvedTokens = listOf(text),
        engineVersion = "engine",
        datasetVersion = "dataset"
    )

    @Test
    fun `unknown saved enum names keep the draft and use supported defaults`() = runTest {
        val handle = SavedStateHandle(mapOf(
            "translation.input" to "night",
            "translation.script" to "removed",
            "translation.mode" to "removed",
            "translation.fidelity" to "removed",
            "translation.variant" to "removed"
        ))
        val restored = TranslationViewModel(
            transliterationFactory, historicalTranslationService, quoteRepository,
            translationRepository, userPreferencesManager, testDispatcher, handle
        )
        val collector = launch { restored.uiState.collect { } }
        advanceUntilIdle()
        val state = restored.uiState.value
        assertThat(state.inputText).isEqualTo("night")
        assertThat(state.translationMode).isEqualTo(TranslationMode.DEFAULT)
        assertThat(state.selectedFidelity).isEqualTo(TranslationFidelity.DEFAULT)
        assertThat(state.selectedYoungerVariant).isEqualTo(YoungerFutharkVariant.DEFAULT)
        collector.cancel()
    }

    @Test
    fun `local script selection preserves the draft without writing the global preference`() = runTest {
        coEvery { userPreferencesManager.updateSelectedScript(any()) } throws java.io.IOException("disk")
        viewModel.updateInputText("night")
        viewModel.selectScript(RunicScript.CIRTH)
        advanceUntilIdle()
        coVerify(exactly = 0) { userPreferencesManager.updateSelectedScript(any()) }
        assertThat(viewModel.inputText.value).isEqualTo("night")
    }
}
