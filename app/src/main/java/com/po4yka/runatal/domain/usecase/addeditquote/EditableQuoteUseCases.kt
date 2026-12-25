package com.po4yka.runatal.domain.usecase.addeditquote

import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.QuoteInputPolicy
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.TranslationFidelity
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.translation.TranslationResolutionStatus
import com.po4yka.runatal.domain.translation.YoungerFutharkVariant
import com.po4yka.runatal.domain.usecase.translation.BuildHistoricalTranslationBundleUseCase
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import javax.inject.Inject

internal data class QuotePreviewSet(
    val elder: String = "",
    val younger: String = "",
    val cirth: String = ""
)

internal data class QuoteDraftEvaluation(
    val quoteTextError: String?,
    val authorError: String?,
    val quoteCharCount: Int,
    val authorCharCount: Int,
    val hasUnsavedChanges: Boolean,
    val canSave: Boolean
)

internal data class SaveEditableQuoteRequest(
    val quoteId: Long,
    val textLatin: String,
    val author: String,
    val existingQuote: Quote?,
    val createdAtMillis: Long,
    val isEditing: Boolean,
    val initialTextLatin: String,
    val initialAuthor: String
)

internal data class SaveEditableQuoteResult(
    val savedQuote: Quote
)

internal class AddEditQuoteEditorInteractors @Inject constructor(
    val loadEditableQuoteUseCase: LoadEditableQuoteUseCase,
    val buildQuotePreviewsUseCase: BuildQuotePreviewsUseCase,
    val evaluateQuoteDraftUseCase: EvaluateQuoteDraftUseCase,
    val saveEditableQuoteUseCase: SaveEditableQuoteUseCase,
    private val buildHistoricalBundle: BuildHistoricalTranslationBundleUseCase
) {
    // Drafts must never write to the translation cache of the persisted quote.
    suspend fun historicalPreviews(source: String, quote: Quote): QuotePreviewSet {
        val variant = quote.renderingYoungerVariant
        val bundle = buildHistoricalBundle(source, quote.renderingFidelity, variant)
        fun availableOutput(script: RunicScript): String {
            val requestedVariant = if (script == RunicScript.YOUNGER_FUTHARK) variant.name else null
            return bundle.resultFor(script)?.takeIf {
                val matches = it.sourceText == source && it.script == script &&
                    it.fidelity == quote.renderingFidelity && it.requestedVariant == requestedVariant
                matches && it.resolutionStatus != TranslationResolutionStatus.UNAVAILABLE
            }?.glyphOutput.orEmpty()
        }
        return QuotePreviewSet(
            availableOutput(RunicScript.ELDER_FUTHARK),
            availableOutput(RunicScript.YOUNGER_FUTHARK),
            availableOutput(RunicScript.CIRTH)
        )
    }
}

internal class BuildQuotePreviewsUseCase @Inject constructor(
    private val transliterationFactory: TransliterationFactory
) {

    operator fun invoke(
        text: String,
        preservedQuote: Quote? = null
    ): QuotePreviewSet {
        val source = QuoteInputPolicy.prepareSourceText(text)
        val preserved = preservedQuote?.takeIf { it.textLatin == source }
        val variant = preservedQuote?.renderingYoungerVariant ?: YoungerFutharkVariant.DEFAULT
        val youngerScript = RunicScript.YOUNGER_FUTHARK
        // A stored default rendering may predate variant-aware saving. Preserve only custom overrides.
        val customYounger = preserved?.runicYounger?.takeIf {
            it.isNotBlank() && it != transliterationFactory.transliterate(source, youngerScript)
        }
        return QuotePreviewSet(
            elder = preserved?.runicElder?.takeIf { it.isNotBlank() }
                ?: transliterationFactory.transliterate(source, RunicScript.ELDER_FUTHARK),
            younger = customYounger ?: transliterationFactory.transliterate(source, youngerScript, variant),
            cirth = preserved?.runicCirth?.takeIf { it.isNotBlank() }
                ?: transliterationFactory.transliterate(source, RunicScript.CIRTH)
        )
    }
}

internal class LoadEditableQuoteUseCase @Inject constructor(
    private val quoteRepository: QuoteRepository
) {
    suspend operator fun invoke(quoteId: Long): Quote? =
        quoteRepository.getQuoteById(quoteId)?.takeIf { it.isUserCreated }
}

internal class EvaluateQuoteDraftUseCase @Inject constructor() {

    operator fun invoke(
        textLatin: String,
        author: String,
        isEditing: Boolean,
        initialTextLatin: String,
        initialAuthor: String,
        hasAttemptedSave: Boolean
    ): QuoteDraftEvaluation {
        val rawQuoteTextError = QuoteInputPolicy.quoteTextError(textLatin)

        val rawAuthorError = QuoteInputPolicy.authorError(author)

        val quoteTextError = rawQuoteTextError?.takeIf { hasAttemptedSave || textLatin.isNotBlank() }
        val authorError = rawAuthorError?.takeIf { hasAttemptedSave || author.isNotBlank() }

        val hasUnsavedChanges = if (isEditing) {
            QuoteInputPolicy.prepareSourceText(textLatin) != QuoteInputPolicy.prepareSourceText(initialTextLatin) ||
                author.trim() != initialAuthor.trim()
        } else {
            textLatin.isNotBlank() || author.isNotBlank()
        }

        return QuoteDraftEvaluation(
            quoteTextError = quoteTextError,
            authorError = authorError,
            quoteCharCount = textLatin.length,
            authorCharCount = author.length,
            hasUnsavedChanges = hasUnsavedChanges,
            canSave = rawQuoteTextError == null && rawAuthorError == null && hasUnsavedChanges
        )
    }

}

internal class SaveEditableQuoteUseCase @Inject constructor(
    private val quoteRepository: QuoteRepository,
    private val buildQuotePreviewsUseCase: BuildQuotePreviewsUseCase
) {

    suspend operator fun invoke(request: SaveEditableQuoteRequest): SaveEditableQuoteResult {
        check(QuoteInputPolicy.quoteTextError(request.textLatin) == null) { "Enter valid quote text before saving." }
        check(QuoteInputPolicy.authorError(request.author) == null) { "Enter a valid author before saving." }
        val trimmedText = QuoteInputPolicy.prepareSourceText(request.textLatin)
        val trimmedAuthor = request.author.trim()
        val previews = buildQuotePreviewsUseCase(trimmedText, request.existingQuote)
        val createdAt = if (request.isEditing && request.createdAtMillis != 0L) {
            request.createdAtMillis
        } else {
            System.currentTimeMillis()
        }

        val quote = Quote(
            id = request.quoteId,
            textLatin = trimmedText,
            author = trimmedAuthor,
            runicElder = previews.elder,
            runicYounger = previews.younger,
            runicCirth = previews.cirth,
            isUserCreated = true,
            isFavorite = request.existingQuote?.isFavorite ?: false,
            createdAt = createdAt,
            renderingMode = request.existingQuote?.renderingMode ?: TranslationMode.TRANSLITERATE,
            renderingFidelity = request.existingQuote?.renderingFidelity ?: TranslationFidelity.DEFAULT,
            renderingYoungerVariant = request.existingQuote?.renderingYoungerVariant ?: YoungerFutharkVariant.DEFAULT
        )

        val savedQuote = if (quote.id == 0L) {
            quote.copy(id = quoteRepository.saveUserQuote(quote))
        } else {
            val previous = checkNotNull(request.existingQuote) { "Load the quote before editing its content." }
            check(previous.id == quote.id) { "The loaded quote does not match this editor." }
            quoteRepository.updateUserQuoteContent(
                quote = quote,
                expectedTextLatin = request.initialTextLatin,
                expectedAuthor = request.initialAuthor
            )
        }
        return SaveEditableQuoteResult(savedQuote = savedQuote)
    }
}
