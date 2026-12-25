package com.po4yka.runatal.data.local.dao

import androidx.room3.Embedded
import com.po4yka.runatal.data.local.entity.QuoteEntity
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import com.po4yka.runatal.data.local.entity.QuoteReadEntity
import com.po4yka.runatal.data.local.entity.ReadingDayEntity
import kotlinx.coroutines.flow.Flow

internal data class ReadingRow(
    @Embedded val quote: QuoteEntity,
    val script: String,
    val readAt: Long
) {
    val quoteId: Long get() = quote.id
}

/** Transactional reading history and content-free activity dates. */
@Dao
internal interface ReadingHistoryDao {
    @Transaction
    suspend fun record(read: QuoteReadEntity) {
        if (!quoteExists(read.quoteId)) return
        insertRead(read)
        insertDay(ReadingDayEntity(read.epochDay))
    }

    @Query("SELECT EXISTS(SELECT 1 FROM quotes WHERE id = :quoteId AND lifecycleState = 'ACTIVE')")
    suspend fun quoteExists(quoteId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRead(read: QuoteReadEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDay(day: ReadingDayEntity)

    @Query(
        "SELECT q.*, r.script, r.readAt FROM quote_reads r JOIN quotes q ON q.id = r.quoteId " +
            "WHERE q.lifecycleState = 'ACTIVE' ORDER BY r.readAt DESC, r.id DESC LIMIT 500"
    )
    fun readings(): Flow<List<ReadingRow>>

    // Fetch one extra row because the selected quote can also be in the history.
    @Query(
        "SELECT q.* FROM quotes q JOIN quote_reads r ON q.id = r.quoteId " +
            "WHERE q.lifecycleState = 'ACTIVE' GROUP BY q.id " +
            "ORDER BY MAX(r.readAt) DESC, MAX(r.id) DESC LIMIT 4"
    )
    fun recentQuotes(): Flow<List<QuoteEntity>>

    @Query("SELECT epochDay FROM reading_days ORDER BY epochDay ASC")
    fun days(): Flow<List<Long>>
}
