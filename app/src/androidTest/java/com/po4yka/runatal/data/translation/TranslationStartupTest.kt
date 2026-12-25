package com.po4yka.runatal.data.translation

import android.os.Build
import android.os.StrictMode
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.po4yka.runatal.data.local.RunatalDatabase
import com.po4yka.runatal.data.repository.TranslationRepositoryImpl
import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.translation.ElderFutharkTranslationEngine
import com.po4yka.runatal.domain.translation.EreborCirthTranslationEngine
import com.po4yka.runatal.domain.translation.HistoricalTranslationService
import com.po4yka.runatal.domain.translation.TranslationEngineFactory
import com.po4yka.runatal.domain.translation.YoungerFutharkTranslationEngine
import com.po4yka.runatal.domain.transliteration.CirthTransliterator
import com.po4yka.runatal.domain.transliteration.ElderFutharkTransliterator
import com.po4yka.runatal.domain.transliteration.TransliterationFactory
import com.po4yka.runatal.domain.transliteration.YoungerFutharkTransliterator
import com.po4yka.runatal.domain.usecase.quote.ResolveQuoteRenderingUseCase
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TranslationStartupTest {
    @Test
    fun coldDirectRenderingDoesNotCreateHistoricalEnginesOrReadTheirAssetsOnMain() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val database = Room.inMemoryDatabaseBuilder(context, RunatalDatabase::class.java)
            .setDriver(AndroidSQLiteDriver()).build()
        val reads = ConcurrentLinkedQueue<String>()
        try {
            runBlocking(Dispatchers.Main) {
                val previous = StrictMode.getThreadPolicy()
                val policy = StrictMode.ThreadPolicy.Builder().detectDiskReads()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    policy.penaltyListener({ it.run() }) { violation ->
                        val provider = AssetTranslationDatasetProvider::class.java.name
                        if (violation.stackTrace.any { it.className.startsWith(provider) }) {
                            reads.add(violation.toString())
                        }
                    }
                }
                StrictMode.setThreadPolicy(policy.build())
                try {
                    val assets = AssetTranslationDatasetProvider(context)
                    val elder = ElderFutharkTransliterator()
                    val cirth = CirthTransliterator()
                    val engines = TranslationEngineFactory(
                        {
                            reads.add("Elder")
                            ElderFutharkTranslationEngine(assets, assets, elder)
                        },
                        {
                            reads.add("Younger")
                            YoungerFutharkTranslationEngine(assets, assets)
                        },
                        {
                            reads.add("Cirth")
                            EreborCirthTranslationEngine(assets, assets, cirth)
                        }
                    )
                    val repository = TranslationRepositoryImpl(
                        database.quoteDao(), database.translationRecordDao(), database.translationBackfillCompletionDao(),
                        HistoricalTranslationService(engines), engines, Dispatchers.Default
                    )
                    val direct = TransliterationFactory(elder, YoungerFutharkTransliterator(), cirth)
                    val resolve = ResolveQuoteRenderingUseCase(direct, repository)
                    val quote = Quote(1L, "Wolf", "Author", null, null, null)
                    for (script in RunicScript.entries) {
                        assertTrue(resolve(quote, script).glyphOutput.isNotBlank())
                    }
                } finally {
                    StrictMode.setThreadPolicy(previous)
                }
            }
            instrumentation.waitForIdleSync()
            assertTrue("Unexpected engine initialization or asset access: $reads", reads.isEmpty())
        } finally {
            database.close()
        }
    }
}
