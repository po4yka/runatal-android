package com.po4yka.runatal.data.local.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import com.po4yka.runatal.data.local.entity.PackQuoteEntity
import com.po4yka.runatal.data.local.entity.QuoteEntity
import com.po4yka.runatal.data.local.entity.QuotePackEntity
import com.po4yka.runatal.domain.model.QuotePackContentCatalog
import kotlinx.coroutines.flow.Flow

private const val PACKS_WITH_AVAILABLE_COUNTS =
    "SELECT p.id,p.name,p.description,p.coverRune,p.isInLibrary," +
        "CASE WHEN p.isInLibrary=1 THEN (SELECT COUNT(*) FROM pack_quotes pq " +
        "JOIN quotes q ON q.id=pq.quoteId WHERE pq.packId=p.id AND q.lifecycleState='ACTIVE') " +
        "ELSE p.quoteCount END AS quoteCount FROM quote_packs p "

private const val DISPOSABLE_PACK_CONTENT =
    "canonicalKey LIKE 'pack:%' AND isFavorite=0 AND isUserCreated=0 AND lifecycleState='ACTIVE' " +
        "AND runicElder IS NULL AND runicYounger IS NULL AND runicCirth IS NULL " +
        "AND NOT EXISTS (SELECT 1 FROM quote_reads WHERE quoteId=quotes.id) " +
        "AND NOT EXISTS (SELECT 1 FROM translation_records WHERE quoteId=quotes.id AND isBackfilled=0) " +
        "AND NOT EXISTS (SELECT 1 FROM pack_quotes WHERE quoteId=quotes.id AND packId<>:packId) "

/** Owns the atomic pack, quote-content and membership aggregate. */
@Dao
interface QuotePackDao : PackContentMutations {
    /** Observes all pack metadata. */
    @Query(PACKS_WITH_AVAILABLE_COUNTS + "ORDER BY p.id ASC")
    fun getAllFlow(): Flow<List<QuotePackEntity>>

    /** Gets persisted membership state before an atomic command. */
    @Query(PACKS_WITH_AVAILABLE_COUNTS + "WHERE p.id = :id")
    suspend fun getById(id: Long): QuotePackEntity?

    /** Observes installed packs. */
    @Query(PACKS_WITH_AVAILABLE_COUNTS + "WHERE p.isInLibrary = 1 ORDER BY p.id ASC")
    fun getLibraryPacksFlow(): Flow<List<QuotePackEntity>>

    /** Searches pack metadata. */
    @Query(PACKS_WITH_AVAILABLE_COUNTS + "WHERE p.name LIKE '%' || :query || '%' " +
        "OR p.description LIKE '%' || :query || '%' ORDER BY p.id ASC")
    fun search(query: String): Flow<List<QuotePackEntity>>

    /** Inserts missing packs without cascading deletion of memberships. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(pack: QuotePackEntity): Long

    /** Updates metadata in place. */
    @Update
    suspend fun update(pack: QuotePackEntity)

    /** Refreshes truthful metadata and materializes installed packs in one transaction. */
    @Transaction
    suspend fun seedCanonicalPacks(packs: List<QuotePackEntity>, content: Map<Long, List<QuoteEntity>>) {
        packs.forEach { canonical ->
            insert(canonical)
            val existing = checkNotNull(getById(canonical.id))
            val quotes = content.getValue(canonical.id)
            val synced = canonical.copy(isInLibrary = existing.isInLibrary, quoteCount = quotes.size)
            if (synced.isInLibrary) installContent(synced.id, quotes)
            update(synced.copy(quoteCount = if (synced.isInLibrary) availableCount(synced.id) else quotes.size))
        }
    }

    /** Toggles persisted state, content and joins together; callers cannot race stale copies. */
    @Transaction
    suspend fun toggleLibrary(packId: Long, content: List<QuoteEntity>): QuotePackEntity {
        val current = checkNotNull(getById(packId)) { "Pack not found" }
        check(content.isNotEmpty()) { "No quote content is available for this pack" }
        return setLibraryMembership(packId, !current.isInLibrary, content)
    }

    /** Idempotently adds or removes real content and commits the membership flag together. */
    @Transaction
    suspend fun setLibraryMembership(
        packId: Long,
        isInLibrary: Boolean,
        content: List<QuoteEntity>
    ): QuotePackEntity {
        val current = checkNotNull(getById(packId)) { "Pack not found" }
        check(content.isNotEmpty()) { "No quote content is available for this pack" }
        if (isInLibrary) {
            installContent(packId, content)
        } else {
            removeObsolete(packId, emptyList())
        }
        val count = if (isInLibrary) availableCount(packId) else content.size
        val updated = current.copy(isInLibrary = isInLibrary, quoteCount = count)
        update(updated)
        return updated
    }

    /** Resolve reader links only for active members, including reused library rows. */
    @Query("SELECT q.* FROM quotes q JOIN pack_quotes p ON p.quoteId=q.id " +
        "WHERE p.packId=:packId AND q.lifecycleState='ACTIVE'")
    suspend fun activeMembers(packId: Long): List<QuoteEntity>

    /** Counts content currently visible from an installed pack. */
    @Query("SELECT COUNT(*) FROM pack_quotes JOIN quotes ON quotes.id=pack_quotes.quoteId " +
        "WHERE packId=:packId AND lifecycleState='ACTIVE'")
    suspend fun availableCount(packId: Long): Int
}

/** Common Room operations for membership commands and edits to quotes that installed packs reuse. */
interface PackContentMutations {
    /** Reuses identical library content, including favorite, user and shared quotes. */
    @Query("SELECT * FROM quotes WHERE textLatin=:text AND author=:author " +
        "ORDER BY CASE WHEN canonicalKey=:key THEN 0 WHEN lifecycleState='ACTIVE' THEN 1 ELSE 2 END, id LIMIT 1")
    suspend fun findContent(text: String, author: String, key: String): QuoteEntity?

    /** Inserts pack-owned canonical content without replacing any existing row. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertContent(quote: QuoteEntity): Long

    /** Idempotently attaches existing quote content. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMembership(membership: PackQuoteEntity)

    /** Keeps only the current catalogue membership for this pack. */
    @Query("DELETE FROM pack_quotes WHERE packId=:packId AND quoteId NOT IN (:keepIds)")
    suspend fun detachObsolete(packId: Long, keepIds: List<Long>)

    /** Deletes obsolete content only when this pack owns the last unprotected copy. */
    @Query("DELETE FROM quotes WHERE " + DISPOSABLE_PACK_CONTENT +
        "AND id IN (SELECT quoteId FROM pack_quotes WHERE packId=:packId) AND id NOT IN (:keepIds)")
    suspend fun deleteObsolete(packId: Long, keepIds: List<Long>)

    /** Finds a previous revision even when its text or attribution changed. */
    @Query("SELECT * FROM quotes WHERE canonicalKey=:key")
    suspend fun findRevision(key: String): QuoteEntity?

    /** Only a membership in this pack proves that an unprotected old revision can be removed. */
    @Query("DELETE FROM quotes WHERE canonicalKey=:key AND " + DISPOSABLE_PACK_CONTENT +
        "AND id IN (SELECT quoteId FROM pack_quotes WHERE packId=:packId)")
    suspend fun deleteOldRevision(packId: Long, key: String): Int

    /** Keep protected or proven detached revisions and their dependent data under the original id. */
    @Query("UPDATE quotes SET canonicalKey=NULL WHERE canonicalKey=:key AND isUserCreated=0 " +
        "AND lifecycleState='ACTIVE' AND (:published OR NOT (" + DISPOSABLE_PACK_CONTENT + "))")
    suspend fun preserveOldRevision(packId: Long, key: String, published: Boolean): Int

    /** Honors explicit permanent deletion when materializing bundled content. */
    @Query("SELECT EXISTS(SELECT 1 FROM canonical_quote_tombstones WHERE canonicalKey=:key)")
    suspend fun wasPurged(key: String): Boolean

    /** Rebuilds the membership from the current catalogue in the caller's transaction. */
    @Transaction
    suspend fun installContent(packId: Long, content: List<QuoteEntity>) {
        check(content.distinctBy { it.canonicalKey }.size == content.size) { "Duplicate pack content identity" }
        // Retire all changed sources first. A revision can reuse another entry's former text.
        val revisions = content.mapNotNull { quote ->
            check(!quote.isUserCreated && quote.id == 0L) { "Pack content must use database-assigned identities" }
            val key = checkNotNull(quote.canonicalKey)
            check(key.startsWith("pack:$packId:")) { "Content belongs to another pack" }
            if (wasPurged(key)) return@mapNotNull null
            quote to prepareRevision(packId, key, quote)
        }
        val keepIds = revisions.map { (quote, previousId) ->
            val key = checkNotNull(quote.canonicalKey)
            val quoteId = previousId ?: findContent(quote.textLatin, quote.author, key)?.id ?: insertContent(quote)
            check(quoteId > 0L) { "Pack content identity conflicts with an existing quote" }
            insertMembership(PackQuoteEntity(packId, quoteId))
            quoteId
        }
        removeObsolete(packId, keepIds)
    }

    private suspend fun prepareRevision(packId: Long, key: String, quote: QuoteEntity): Long? {
        val old = findRevision(key)
        if (old != null) {
            // A catalogue update must never undo a hide, archive or move to trash.
            if (old.lifecycleState != "ACTIVE" || (old.textLatin == quote.textLatin && old.author == quote.author)) {
                return old.id
            }
            val published = QuotePackContentCatalog.wasPublished(packId, key, old.textLatin, old.author)
            check(deleteOldRevision(packId, key) == 1 || preserveOldRevision(packId, key, published) == 1) {
                "Pack content identity conflicts with an existing quote"
            }
        }
        return null
    }

    /** Removes outdated joins and unprotected quotes together. */
    @Transaction
    suspend fun removeObsolete(packId: Long, keepIds: List<Long>) {
        deleteObsolete(packId, keepIds)
        detachObsolete(packId, keepIds)
    }
}
