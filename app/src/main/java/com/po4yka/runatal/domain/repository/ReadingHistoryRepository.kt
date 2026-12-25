package com.po4yka.runatal.domain.repository

import com.po4yka.runatal.domain.model.Quote
import java.io.IOException
import com.po4yka.runatal.domain.model.QuoteReading
import com.po4yka.runatal.domain.model.ReadingStats
import com.po4yka.runatal.domain.model.RunicScript
import kotlinx.coroutines.flow.Flow

/** Persists actual reading activity, independently of quote creation. */
interface ReadingHistoryRepository {
    /** Records one reading per quote, script and day. */
    suspend fun recordRead(quoteId: Long, script: RunicScript)
    /** Most recent readings with their still-available quotes. */
    fun readings(): Flow<List<QuoteReading>>
    /** Up to four distinct active quotes in reading order. */
    fun recentQuotes(): Flow<List<Quote>>
    /** Persisted activity and contiguous reading streak. */
    fun stats(): Flow<ReadingStats>
}

/** A failed history write must not prevent reading. */
internal suspend fun ReadingHistoryRepository.tryRecordRead(quoteId: Long, script: RunicScript): Boolean =
    try {
        recordRead(quoteId, script)
        true
    } catch (_: IOException) {
        // The unique day, quote and script key also covers a lost acknowledgement.
        try {
            recordRead(quoteId, script)
            true
        } catch (_: IOException) {
            false
        }
    }
