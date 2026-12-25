package com.po4yka.runatal.util

import com.po4yka.runatal.domain.model.Quote
import com.po4yka.runatal.domain.model.ResolvedQuoteRendering
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.po4yka.runatal.BuildConfig
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import android.app.Application
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class QuoteShareManagerTest {

    private val context = RuntimeEnvironment.getApplication()
    private val shareDir = File(context.cacheDir, "shared_quotes")

    @Before
    fun attachShareProvider() {
        // Robolectric changes the cache directory per test. Attach the real provider to refresh its path roots.
        val info = context.packageManager.resolveContentProvider(
            "${BuildConfig.APPLICATION_ID}.fileprovider", PackageManager.GET_META_DATA
        )
        FileProvider().attachInfo(context, requireNotNull(info))
    }

    @After
    fun tearDown() {
        shareDir.deleteRecursively()
    }

    @Test
    fun `missing text share app returns a recoverable failure`() = runTest {
        val blocked = object : android.content.ContextWrapper(context) {
            override fun startActivity(intent: android.content.Intent) {
                throw android.content.ActivityNotFoundException()
            }
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = QuoteShareManager(blocked, mockk(), dispatcher, dispatcher, mockk())
        assertThat(manager.shareQuoteText("Text", "Author")).isFalse()
    }

    @Test
    fun `overflow produces no preview or export and writes no partial file`() = runTest {
        val imageGenerator = mockk<QuoteImageGenerator>()
        every { imageGenerator.generateQuoteImage(any(), any(), any()) } throws ShareImageOverflowException()
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = mockk<com.po4yka.runatal.domain.repository.QuoteRepository>()
        val quote = Quote(1L, "a" + "\n".repeat(278) + "z", "Writer", null, null, null)
        coEvery { repository.getQuoteById(1L) } returns quote
        val content = QuoteShareContent(quote, RunicScript.ELDER_FUTHARK, "noto", rendering("ᚠ"))
        val manager = QuoteShareManager(context, imageGenerator, dispatcher, dispatcher, repository)

        assertThat(manager.renderQuoteImage(content, ShareTemplate.CARD, ShareAppearance.DARK)).isNull()
        assertThat(manager.shareQuoteAsImage(content)).isFalse()
        assertThat(shareDir.listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun `overlapping exports serialize before cache lookup and publish one complete file`() = runTest {
        val renderer = mockk<QuoteImageGenerator>()
        every { renderer.generateQuoteImage(any(), any(), any()) } returns
            Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = mockk<com.po4yka.runatal.domain.repository.QuoteRepository>()
        val quote = Quote(1L, "Two requests", "Archivist", null, null, null)
        val content = QuoteShareContent(quote, RunicScript.ELDER_FUTHARK, "noto", rendering("ᚠ"))
        val release = CompletableDeferred<Unit>()
        var reads = 0
        coEvery { repository.getQuoteById(1L) } coAnswers {
            reads++
            release.await()
            quote
        }
        val manager = QuoteShareManager(context, renderer, dispatcher, dispatcher, repository)
        val first = async(dispatcher) { manager.shareQuoteAsImage(content) }
        val second = async(dispatcher) { manager.shareQuoteAsImage(content) }
        assertThat(reads).isEqualTo(1)
        release.complete(Unit)
        assertThat(first.await()).isTrue()
        assertThat(second.await()).isTrue()
        verify(exactly = 1) { renderer.generateQuoteImage(any(), any(), any()) }
        val file = shareDir.listFiles().orEmpty().single()
        assertThat(file.extension).isEqualTo("png")
        assertThat(file.length()).isGreaterThan(0L)
    }

    @Test
    fun `shareQuoteAsImage reuses cached file for identical content`() = runTest {
        val imageGenerator = mockk<QuoteImageGenerator>()
        every {
            imageGenerator.generateQuoteImage(any(), any(), any())
        } returns Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)

        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val repository = mockk<com.po4yka.runatal.domain.repository.QuoteRepository>()
        coEvery { repository.getQuoteById(1L) } returns
            Quote(1L, "Runes remember.", "Archivist", null, null, null)
        val manager = QuoteShareManager(
            context = context,
            imageGenerator = imageGenerator,
            ioDispatcher = dispatcher,
            mainDispatcher = dispatcher,
            quoteRepository = repository
        )

        val content = QuoteShareContent(
            Quote(1L, "Runes remember.", "Archivist", null, null, null),
            RunicScript.ELDER_FUTHARK, "noto", rendering("\u16A0\u16A2")
        )
        // Simulate an existing export from the renderer that clipped long input.
        val legacyPayload = listOf(ShareTemplate.CARD.name, ShareAppearance.DARK.name, content.script.name,
            content.font, content.runicText, content.textLatin, content.author).joinToString("\u0000")
        val legacyKey = MessageDigest.getInstance("SHA-256").digest(legacyPayload.toByteArray())
            .joinToString("") { "%02x".format(it) }
        shareDir.mkdirs()
        File(shareDir, "$legacyKey.png").writeBytes(byteArrayOf(1, 2, 3))
        val firstResult = manager.shareQuoteAsImage(
            content = content,
            template = ShareTemplate.CARD,
            appearance = ShareAppearance.DARK
        )
        val secondResult = manager.shareQuoteAsImage(
            content = content,
            template = ShareTemplate.CARD,
            appearance = ShareAppearance.DARK
        )

        assertThat(firstResult).isTrue()
        assertThat(secondResult).isTrue()
        verify(exactly = 1) {
            imageGenerator.generateQuoteImage(
                content,
                ShareTemplate.CARD,
                ShareAppearance.DARK
            )
        }

        manager.shareQuoteAsImage(content.copy(font = "babelstone"))
        manager.shareQuoteAsImage(content.copy(script = RunicScript.CIRTH))

        verify(exactly = 3) { imageGenerator.generateQuoteImage(any(), any(), any()) }
        assertThat(shareDir.listFiles()?.count { it.extension == "png" }).isEqualTo(4)
        coEvery { repository.getQuoteById(1L) } returns null
        assertThat(manager.shareQuoteAsImage(content)).isFalse()
        verify(exactly = 3) { imageGenerator.generateQuoteImage(any(), any(), any()) }
        coEvery { repository.getQuoteById(1L) } returns content.quote andThen null
        assertThat(manager.shareQuoteAsImage(content, ShareTemplate.VERSE)).isFalse()
        verify(exactly = 4) { imageGenerator.generateQuoteImage(any(), any(), any()) }
    }
    private fun rendering(glyphs: String) = ResolvedQuoteRendering(
        glyphs, emptyList(), TranslationMode.TRANSLITERATE, "Transliteration"
    )

}
