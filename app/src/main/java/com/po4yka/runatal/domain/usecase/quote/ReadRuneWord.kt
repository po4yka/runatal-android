package com.po4yka.runatal.domain.usecase.quote

import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import javax.inject.Inject

/** The original spelling that produced a single displayed rune. A letter can produce two runes. */
internal data class RuneLetter(val glyph: String, val source: String, val sourceStart: Int, val glyphStart: Int)

/** Uses the active renderer to recognize its digraphs. Rejects any unverified alignment. */
internal class ReadRuneWord @Inject constructor(private val factory: TransliterationFactory) {
    operator fun invoke(
        pair: WordTransliterationPair,
        script: RunicScript,
        variant: YoungerFutharkVariant
    ): List<RuneLetter> {
        val source = pair.sourceToken
        val rendered = StringBuilder()
        val result = mutableListOf<RuneLetter>()
        fun render(part: String) = factory.transliterate(part, script, variant)
        var start = 0
        while (start < source.length) {
            val next = source.offsetByCodePoints(start, 1)
            val end = if (next < source.length) source.offsetByCodePoints(next, 1) else next
            val single = source.substring(start, next)
            val both = source.substring(start, end)
            val joined = next < end && render(both) != render(single) + render(source.substring(next, end))
            val spelling = if (joined) both else single
            val output = render(spelling)
            output.forEachIndexed { index, char ->
                if (char.isRune(script) && spelling != output) {
                    result.add(RuneLetter(char.toString(), spelling, start, rendered.length + index))
                }
            }
            rendered.append(output)
            start += spelling.length
        }
        return if (rendered.toString() == pair.runicToken) result else emptyList()
    }

    private fun Char.isRune(script: RunicScript): Boolean =
        if (script == RunicScript.CIRTH) this in '\uE080'..'\uE0FF' else this in '\u16A0'..'\u16FF'
}
