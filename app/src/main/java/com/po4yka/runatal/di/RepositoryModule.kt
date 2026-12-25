package com.po4yka.runatal.di

import com.po4yka.runatal.data.translation.AssetTranslationDatasetProvider
import com.po4yka.runatal.domain.repository.ArchiveRepository
import com.po4yka.runatal.data.repository.ArchiveRepositoryImpl
import com.po4yka.runatal.domain.repository.QuotePackRepository
import com.po4yka.runatal.data.repository.QuotePackRepositoryImpl
import com.po4yka.runatal.data.repository.QuoteRepositoryImpl
import com.po4yka.runatal.domain.repository.QuoteRepository
import com.po4yka.runatal.domain.repository.RuneReferenceRepository
import com.po4yka.runatal.data.repository.RuneReferenceRepositoryImpl
import com.po4yka.runatal.data.repository.TranslationRepositoryImpl
import com.po4yka.runatal.domain.repository.TranslationRepository
import com.po4yka.runatal.domain.translation.EreborOrthographyStore
import com.po4yka.runatal.domain.translation.HistoricalLexiconStore
import com.po4yka.runatal.domain.translation.RunicCorpusStore
import com.po4yka.runatal.domain.repository.ReadingHistoryRepository
import com.po4yka.runatal.data.repository.ReadingHistoryRepositoryImpl
import com.po4yka.runatal.data.preferences.UserPreferencesManager
import com.po4yka.runatal.domain.repository.UserPreferencesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module for providing repository implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryModule {

    /** Exposes the same singleton preferences store to each consumer. */
    @Binds
    abstract fun bindUserPreferences(impl: UserPreferencesManager): UserPreferencesRepository

    /** Binds [QuoteRepositoryImpl] as the [QuoteRepository] implementation. */
    @Binds
    @Singleton
    abstract fun bindQuoteRepository(
        impl: QuoteRepositoryImpl
    ): QuoteRepository

    /** Binds [QuotePackRepositoryImpl] as the [QuotePackRepository] implementation. */
    @Binds
    @Singleton
    abstract fun bindQuotePackRepository(
        impl: QuotePackRepositoryImpl
    ): QuotePackRepository

    /** Binds [ArchiveRepositoryImpl] as the [ArchiveRepository] implementation. */
    @Binds
    @Singleton
    abstract fun bindArchiveRepository(
        impl: ArchiveRepositoryImpl
    ): ArchiveRepository

    /** Binds [RuneReferenceRepositoryImpl] as the [RuneReferenceRepository] implementation. */
    @Binds
    @Singleton
    abstract fun bindRuneReferenceRepository(
        impl: RuneReferenceRepositoryImpl
    ): RuneReferenceRepository

    /** Binds [TranslationRepositoryImpl] as the [TranslationRepository] implementation. */
    @Binds
    @Singleton
    abstract fun bindTranslationRepository(
        impl: TranslationRepositoryImpl
    ): TranslationRepository

    /** Binds the asset-backed lexical dataset store for historical translation. */
    @Binds
    @Singleton
    abstract fun bindHistoricalLexiconStore(
        impl: AssetTranslationDatasetProvider
    ): HistoricalLexiconStore

    /** Binds the asset-backed phrase and corpus store for runic translation. */
    @Binds
    @Singleton
    abstract fun bindRunicCorpusStore(
        impl: AssetTranslationDatasetProvider
    ): RunicCorpusStore

    /** Binds the asset-backed Erebor orthography store. */
    @Binds
    @Singleton
    abstract fun bindEreborOrthographyStore(
        impl: AssetTranslationDatasetProvider
    ): EreborOrthographyStore
    /** Binds persistent reading history and activity. */
    @Binds
    abstract fun bindReadingHistoryRepository(impl: ReadingHistoryRepositoryImpl): ReadingHistoryRepository

}
