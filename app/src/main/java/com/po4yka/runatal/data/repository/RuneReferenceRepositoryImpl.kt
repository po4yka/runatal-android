package com.po4yka.runatal.data.repository

import com.po4yka.runatal.domain.repository.RuneReferenceRepository
import com.po4yka.runatal.data.local.dao.RuneReferenceDao
import com.po4yka.runatal.data.local.entity.RuneReferenceEntity
import com.po4yka.runatal.data.seed.RuneReferenceCanonicalIdentity
import com.po4yka.runatal.data.seed.RuneReferenceSeedData
import com.po4yka.runatal.domain.model.RuneReference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Implementation of RuneReferenceRepository.
 * Maps data layer entities to domain models.
 */
@Singleton
class RuneReferenceRepositoryImpl @Inject constructor(
    private val runeReferenceDao: RuneReferenceDao
) : RuneReferenceRepository {

    private val sequenceByKey = listOf(
        RuneReferenceSeedData.getElderFutharkRunes(),
        RuneReferenceSeedData.getYoungerFutharkRunes()
    ).flatMap { script ->
        script.mapIndexed { index, rune -> RuneReferenceCanonicalIdentity.key(rune) to index }
    }.toMap()

    override fun getBookmarkedRunesFlow(): Flow<List<RuneReference>> = runeReferenceDao.getBookmarkedFlow()
        .map { rows -> rows.map { it.toDomain() } }

    override fun observeBookmark(id: Long): Flow<Boolean> = runeReferenceDao.observeBookmark(id)

    override suspend fun toggleBookmark(id: Long) {
        storageWrite { runeReferenceDao.toggleBookmark(id) }
    }

    override suspend fun seedIfNeeded() {
        storageWrite {
            runeReferenceDao.seedCanonicalReferences(
                RuneReferenceSeedData.getCanonicalReferences(), RuneReferenceSeedData.getKnownLegacyReferences()
            )
        }
    }

    override fun getAllRunesFlow(): Flow<List<RuneReference>> {
        return runeReferenceDao.getAllFlow().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun getRunesByScriptFlow(script: String): Flow<List<RuneReference>> {
        return runeReferenceDao.getByScriptFlow(script).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getRuneById(id: Long): RuneReference? {
        return storageRead { runeReferenceDao.getById(id)?.toDomain() }
    }

    override suspend fun insertAllRunes(runes: List<RuneReference>) {
        storageWrite { runeReferenceDao.insertAll(runes.map { it.toEntity() }) }
    }

    private fun RuneReferenceEntity.toDomain() = RuneReference(
        id = id,
        character = character,
        name = name,
        pronunciation = pronunciation,
        meaning = meaning,
        history = history,
        script = script,
        sequenceIndex = canonicalKey?.let(sequenceByKey::get)
    )

    private fun RuneReference.toEntity() = RuneReferenceEntity(
        id = id,
        character = character,
        name = name,
        pronunciation = pronunciation,
        meaning = meaning,
        history = history,
        script = script
    )
}
