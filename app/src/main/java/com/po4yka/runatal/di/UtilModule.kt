package com.po4yka.runatal.di

import com.po4yka.runatal.BuildConfig
import com.po4yka.runatal.util.SystemTimeProvider
import com.po4yka.runatal.util.TimeProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/** Selects the build setting for historical translation controls. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ExperimentalTranslate

/**
 * Hilt module for providing utility implementations.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class UtilModule {

    @Binds
    @Singleton
    /** Binds [SystemTimeProvider] as the [TimeProvider] implementation. */
    abstract fun bindTimeProvider(
        impl: SystemTimeProvider
    ): TimeProvider

    /** Supplies the production feature flag for this build variant. */
    companion object {
        /** Reads the flag that Gradle sets for the current build. */
        @Provides
        @ExperimentalTranslate
        fun provideExperimentalTranslate(): Boolean = BuildConfig.ENABLE_EXPERIMENTAL_TRANSLATE
    }
}
