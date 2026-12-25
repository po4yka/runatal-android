package com.po4yka.runatal.domain.repository

import com.po4yka.runatal.domain.model.RuneReference
import kotlinx.coroutines.flow.Flow

/**
 * Repository interface for rune reference operations.
 * Returns domain models (RuneReference) instead of data entities.
 */
interface RuneReferenceRepository {

    /**
     * Synchronizes canonical rune identities and unmodified metadata while preserving custom references.
     */
    suspend fun seedIfNeeded()

    /**
     * Gets all rune references as a reactive Flow.
     */
    fun getAllRunesFlow(): Flow<List<RuneReference>>

    /**
     * Gets rune references filtered by script type.
     */
    fun getRunesByScriptFlow(script: String): Flow<List<RuneReference>>

    /**
     * Gets a single rune reference by ID.
     */
    suspend fun getRuneById(id: Long): RuneReference?

    /**
     * Inserts multiple rune references.
     */
    suspend fun insertAllRunes(runes: List<RuneReference>)
    /** Persisted bookmarked runes. */
    fun getBookmarkedRunesFlow(): Flow<List<RuneReference>>
    /** Live bookmark state for a reference. */
    fun observeBookmark(id: Long): Flow<Boolean>
    /** Atomically toggles a rune bookmark. */
    suspend fun toggleBookmark(id: Long)

}
