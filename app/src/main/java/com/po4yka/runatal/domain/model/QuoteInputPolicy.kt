package com.po4yka.runatal.domain.model

/** Common editable and saved-translation text bounds, measured in the existing UTF-16 unit budget. */
internal object QuoteInputPolicy {
    const val MIN_QUOTE_LENGTH = 1
    const val MAX_QUOTE_LENGTH = 280
    const val MAX_AUTHOR_LENGTH = 60

    /** Prepares the saved source without changing interior whitespace, punctuation or Unicode spelling. */
    fun prepareSourceText(text: String): String = text.trim()

    fun quoteTextError(text: String): String? = when {
        text.length < MIN_QUOTE_LENGTH || !text.hasVisibleContent() -> "Quote is required"
        text.length > MAX_QUOTE_LENGTH -> "Keep quote under $MAX_QUOTE_LENGTH characters"
        else -> null
    }

    fun authorError(author: String): String? = when {
        !author.hasVisibleContent() -> "Author is required"
        author.length > MAX_AUTHOR_LENGTH -> "Keep author under $MAX_AUTHOR_LENGTH characters"
        else -> null
    }
}

/** A mark or a control alone is not content. Preserve it when it accompanies visible text. */
internal fun String.hasVisibleContent(): Boolean = codePoints().anyMatch { codePoint ->
    Character.getType(codePoint) !in invisibleSourceTypes
}

private val invisibleSourceTypes = setOf(
    Character.CONTROL.toInt(),
    Character.FORMAT.toInt(),
    Character.NON_SPACING_MARK.toInt(),
    Character.COMBINING_SPACING_MARK.toInt(),
    Character.ENCLOSING_MARK.toInt(),
    Character.SPACE_SEPARATOR.toInt(),
    Character.LINE_SEPARATOR.toInt(),
    Character.PARAGRAPH_SEPARATOR.toInt()
)
