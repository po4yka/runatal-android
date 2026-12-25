package com.po4yka.runatal.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RunicTextMetricsTest {
    @Test
    fun `combining marks and joined emoji count with their base characters`() {
        assertThat("😀".glyphCount()).isEqualTo(1)
        assertThat("A\u0301 👩\u200D💻 ᚠ".glyphCount()).isEqualTo(3)
        assertThat("ᚠ\u0301, ᚢ!\u2066\u2069".glyphCount()).isEqualTo(2)
    }

    @Test
    fun `punctuation controls and isolated marks are not glyphs`() {
        assertThat("".glyphCount()).isEqualTo(0)
        assertThat("\u0301\t\n\u200B\u200D:.,!?—᛫".glyphCount()).isEqualTo(0)
    }

    @Test
    fun `published Cirth word and boundary signs do not inflate the letter count`() {
        val theLord = "\uE0E9\uE08A\uE0BA\uE0E7\uE09E\uE0B3\uE08B\uE088\uE0EA"
        assertThat(theLord.glyphCount()).isEqualTo(6)
    }
}
