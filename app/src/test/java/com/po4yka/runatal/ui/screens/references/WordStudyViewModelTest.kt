package com.po4yka.runatal.ui.screens.references

import androidx.lifecycle.viewModelScope
import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.repository.RuneReferenceRepository
import com.po4yka.runatal.domain.model.RuneReference
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import com.po4yka.runatal.domain.usecase.quote.ReadRuneWord
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WordStudyViewModelTest {
    private val repository = mockk<RuneReferenceRepository>()
    private val factory = TransliterationFactory(
        ElderFutharkTransliterator(), YoungerFutharkTransliterator(), CirthTransliterator()
    )
    private val elder = RuneReference(1, "ᚠ", "Fehu", "f", "Wealth", "History", "elder_futhark")
    private val younger = elder.copy(id = 2, name = "Fé", script = "younger_futhark")

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        coEvery { repository.seedIfNeeded() } returns Unit
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `one glyph in two scripts opens only the reference from the visible script`() = runTest {
        every { repository.getAllRunesFlow() } returns flowOf(listOf(elder, younger))
        val model = WordStudyViewModel(repository, factory, ReadRuneWord(factory))
        val ready = model.uiState.first { !it.loading }
        assertThat(ready.lookup(RunicScript.ELDER_FUTHARK, "ᚠ")).isEqualTo(elder)
        assertThat(ready.lookup(RunicScript.YOUNGER_FUTHARK, "ᚠ")).isEqualTo(younger)
        assertThat(ready.lookup(RunicScript.CIRTH, "ᚠ")).isNull()
        model.viewModelScope.cancel()
    }

    @Test
    fun `two references for the same form do not create an arbitrary link`() {
        val catalogue = WordStudyUiState(listOf(elder, elder.copy(id = 3)), loading = false)
        assertThat(catalogue.lookup(RunicScript.ELDER_FUTHARK, "ᚠ")).isNull()
    }
}
