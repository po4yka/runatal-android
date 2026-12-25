package com.po4yka.runatal.domain.usecase.addeditquote

import com.google.common.truth.Truth.assertThat
import com.po4yka.runatal.domain.model.QuoteInputPolicy
import org.junit.Test

class EvaluateQuoteDraftUseCaseTest {
    private val evaluate = EvaluateQuoteDraftUseCase()

    @Test
    fun `shared nonblank minimum accepts short text for creation and author only edits`() {
        listOf("I", "Go").forEach { source ->
            assertThat(evaluate(source, "User", false, "", "", true).canSave).isTrue()
            val edited = evaluate(source, "Changed author", true, source, "User", true)
            assertThat(edited.quoteTextError).isNull()
            assertThat(edited.canSave).isTrue()
            assertThat(edited.quoteCharCount).isEqualTo(source.length)
        }
    }

    @Test
    fun `quote and author require a visible base without removing Unicode from valid content`() {
        listOf("\u200B", "\u200D\uFEFF", "\u2066\u2069", "\u0301", "\t\u0000\u00A0").forEach { hidden ->
            val draft = evaluate(hidden, hidden, false, "", "", true)
            assertThat(draft.canSave).isFalse()
            assertThat(draft.quoteTextError).isEqualTo("Quote is required")
            assertThat(draft.authorError).isEqualTo("Author is required")
        }
        val visible = "A\u0301👩\u200D💻"
        assertThat(evaluate(visible, visible, false, "", "", true).canSave).isTrue()
        assertThat(QuoteInputPolicy.prepareSourceText(visible)).isEqualTo(visible)
    }

    @Test
    fun `blank source is invalid and existing quote and author budgets remain unchanged`() {
        listOf("", " ", "\t\n").forEach { blank ->
            val draft = evaluate(blank, "User", false, "", "", true)
            assertThat(draft.canSave).isFalse()
            assertThat(draft.quoteTextError).isEqualTo("Quote is required")
        }
        assertThat(evaluate("a".repeat(280), "a".repeat(60), false, "", "", true).canSave).isTrue()
        assertThat(evaluate("a".repeat(281), "User", false, "", "", true).quoteTextError)
            .isEqualTo("Keep quote under 280 characters")
        assertThat(evaluate("I", "a".repeat(61), false, "", "", true).authorError)
            .isEqualTo("Keep author under 60 characters")
        assertThat(QuoteInputPolicy.MIN_QUOTE_LENGTH).isEqualTo(1)
    }
}
