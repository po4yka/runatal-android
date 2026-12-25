package com.po4yka.runatal.domain.usecase.quote

import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.domain.repository.tryRecordRead
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.ResolvedQuoteRendering
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.transliteration.WordTransliterationPair
import javax.inject.Inject

internal data class QuotePresentation(
    val quote: Quote,
    val runicText: String,
    val wordBreakdown: List<WordTransliterationPair>,
    val recentQuotes: List<QuoteRecentPresentationItem>,
    val rendering: ResolvedQuoteRendering
)

internal data class QuoteRecentPresentationItem(
    val quote: Quote,
    val runicText: String,
    val rendering: ResolvedQuoteRendering
)

internal data class LoadedQuoteSurface(
    val quote: Quote,
    val recorded: Boolean,
    val presentation: QuotePresentation
)

internal enum class QuoteSurfaceSource {
    DAILY,
    RANDOM
}

internal class BuildQuotePresentationUseCase @Inject constructor(
    private val resolveQuoteRenderingUseCase: ResolveQuoteRenderingUseCase
) {

    suspend fun renderRecent(quote: Quote, script: RunicScript): QuoteRecentPresentationItem {
        val rendering = resolveQuoteRenderingUseCase(quote, script)
        return QuoteRecentPresentationItem(quote, rendering.glyphOutput, rendering)
    }

    suspend operator fun invoke(
        quote: Quote,
        selectedScript: RunicScript,
        recentQuoteCandidates: List<Quote>
    ): QuotePresentation {
        val resolvedQuote = resolveQuoteRenderingUseCase(quote, selectedScript)
        val recentQuotes = recentQuoteCandidates.map { recentQuote ->
            renderRecent(recentQuote, selectedScript)
        }

        return QuotePresentation(
            quote = quote,
            runicText = resolvedQuote.glyphOutput,
            wordBreakdown = resolvedQuote.wordBreakdown,
            recentQuotes = recentQuotes,
            rendering = resolvedQuote
        )
    }

}

internal class LoadQuoteSurfaceUseCase @Inject constructor(
    private val quoteRepository: QuoteRepository,
    private val buildQuotePresentationUseCase: BuildQuotePresentationUseCase,
    private val readingHistoryRepository: ReadingHistoryRepository
) {

    suspend operator fun invoke(
        source: QuoteSurfaceSource,
        selectedScript: RunicScript
    ): LoadedQuoteSurface? {
        val quote = when (source) {
            QuoteSurfaceSource.DAILY -> quoteRepository.quoteOfTheDay()
            QuoteSurfaceSource.RANDOM -> quoteRepository.randomQuote()
        } ?: return null

        val presentation = buildQuotePresentationUseCase(quote, selectedScript, emptyList())
        val recorded = readingHistoryRepository.tryRecordRead(quote.id, selectedScript)
        return LoadedQuoteSurface(quote, recorded, presentation)
    }
}
