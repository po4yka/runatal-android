package com.po4yka.runatal.domain.model

import java.text.BreakIterator
import java.util.Locale

/** Count visible letter, number and symbol clusters, independently of the UTF-16 input budget. */
internal fun String.glyphCount(): Int {
    val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT)
    boundaries.setText(this)
    var count = 0
    var start = boundaries.first()
    var end = boundaries.next()
    while (end != BreakIterator.DONE) {
        if (containsGlyph(start, end)) count++
        start = end
        end = boundaries.next()
    }
    return count
}

private fun String.containsGlyph(start: Int, end: Int): Boolean {
    var offset = start
    while (offset < end) {
        val point = codePointAt(offset)
        if (Character.isLetterOrDigit(point) ||
            (Character.getType(point).toByte() in otherGlyphTypes && point !in cirthSeparators)
        ) return true
        offset += Character.charCount(point)
    }
    return false
}

private val otherGlyphTypes = setOf(
    Character.LETTER_NUMBER, Character.OTHER_NUMBER, Character.MATH_SYMBOL,
    Character.CURRENCY_SYMBOL, Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL, Character.PRIVATE_USE
)

// The published title-page profile encodes word separators and boundary signs in the Cirth private-use range.
private val cirthSeparators = setOf('\uE0E7'.code, '\uE0E9'.code, '\uE0EA'.code)
