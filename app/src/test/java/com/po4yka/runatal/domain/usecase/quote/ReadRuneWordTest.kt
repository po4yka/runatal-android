package com.po4yka.runatal.domain.usecase.quote

import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import org.junit.Test

class ReadRuneWordTest {
    private val factory = TransliterationFactory(
        ElderFutharkTransliterator(), YoungerFutharkTransliterator(), CirthTransliterator()
    )
    private val read = ReadRuneWord(factory)
    private val script = RunicScript.ELDER_FUTHARK
    private val variant = YoungerFutharkVariant.DEFAULT

    @Test
    fun `digraphs and expansions keep their original letter offsets`() {
        val word = factory.transliterateWordByWord("Thax!", script).wordPairs.single()
        val letters = read(word, script, variant)
        assertThat(letters.map { it.source }).containsExactly("Th", "a", "x", "x").inOrder()
        assertThat(letters.map { it.sourceStart }).containsExactly(0, 2, 3, 3).inOrder()
        assertThat(letters.first().glyph).isEqualTo("ᚦ")
    }

    @Test
    fun `each selectable glyph points to its displayed position in all scripts and variants`() {
        for (alphabet in RunicScript.entries) {
            for (form in YoungerFutharkVariant.entries) {
                val word = factory.transliterateWordByWord("wander", alphabet, form).wordPairs.single()
                val letters = read(word, alphabet, form)
                assertThat(letters.joinToString("") { it.glyph }).isEqualTo(word.runicToken)
                assertThat(letters.map { it.glyphStart }).containsExactlyElementsIn(word.runicToken.indices).inOrder()
            }
        }
    }

    @Test
    fun `custom glyphs punctuation and preexisting runes have no inferred spelling`() {
        assertThat(read(WordTransliterationPair("a", "ᚠ"), script, variant)).isEmpty()
        assertThat(read(WordTransliterationPair("!", "!"), script, variant)).isEmpty()
        assertThat(read(WordTransliterationPair("ᚠ", "ᚠ"), script, variant)).isEmpty()
    }
}
