package com.po4yka.runatal.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.BuildConfig
import com.po4yka.runatal.di.IoDispatcher
import com.po4yka.runatal.di.MainDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages sharing quotes as images.
 */
@Singleton
class QuoteShareManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val imageGenerator: QuoteImageGenerator,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @param:MainDispatcher private val mainDispatcher: CoroutineDispatcher,
    private val quoteRepository: com.po4yka.runatal.domain.repository.QuoteRepository
) {
    private val exportMutex = Mutex()

    /** Returns null if the complete quote does not fit the selected template. */
    suspend fun renderQuoteImage(
        content: QuoteShareContent,
        template: ShareTemplate,
        appearance: ShareAppearance
    ): Bitmap? = withContext(ioDispatcher) {
        try {
            imageGenerator.generateQuoteImage(content, template, appearance)
        } catch (_: ShareImageOverflowException) {
            null
        }
    }

    /** Sharing constants. */
    companion object {
        private const val TAG = "QuoteShareManager"
        private const val IMAGE_LAYOUT_VERSION = "complete-layout-v2"
        private const val SHARE_DIR = "shared_quotes"
        private const val FILE_EXTENSION = "png"
        private const val MAX_CACHED_FILES = 12
        private const val UNSIGNED_BYTE_MASK = 0xff
        private const val HEX_PADDING = 0x100
        private const val HEX_RADIX = 16
    }

    /**
     * Shares a quote as an image.
     *
     * @param content Prepared text, alphabet and font shared with the preview
     * @param template Share template style preset
     * @return true if sharing was initiated successfully
     */
    suspend fun shareQuoteAsImage(
        content: QuoteShareContent,
        template: ShareTemplate = ShareTemplate.CARD,
        appearance: ShareAppearance = ShareAppearance.DARK
    ): Boolean = exportMutex.withLock {
        exportImage(content, template, appearance)
    }

    private suspend fun exportImage(
        content: QuoteShareContent,
        template: ShareTemplate,
        appearance: ShareAppearance
    ): Boolean = withContext(ioDispatcher) {
        try {
            if (!isCurrentContent(content)) return@withContext false
            val shareDir = File(context.cacheDir, SHARE_DIR).apply {
                if (!exists()) mkdirs()
            }
            val imageFile = File(
                shareDir,
                "${shareFileKey(content, template, appearance)}.$FILE_EXTENSION"
            )

            if (!imageFile.exists() || imageFile.length() == 0L) {
                val bitmap = renderQuoteImage(content, template, appearance) ?: return@withContext false
                writeBitmap(bitmap = bitmap, imageFile = imageFile)
                pruneShareDir(shareDir)
            }

            if (!isCurrentContent(content)) return@withContext false
            val authority = "${BuildConfig.APPLICATION_ID}.fileprovider"
            val imageUri: Uri = FileProvider.getUriForFile(
                context,
                authority,
                imageFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, imageUri)
                putExtra(Intent.EXTRA_TEXT, "${content.textLatin}\n— ${content.author}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooserIntent = Intent.createChooser(shareIntent, "Share Quote").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            withContext(mainDispatcher) {
                context.startActivity(chooserIntent)
            }

            true
        } catch (e: IOException) {
            Log.e(TAG, "IO error sharing quote as image", e)
            false
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No app found to handle share intent", e)
            false
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception sharing image", e)
            false
        }
    }

    /**
     * Copies quote text to the system clipboard.
     */
    fun copyQuoteToClipboard(latinText: String, author: String) {
        val clipText = "$latinText\n— $author"
        copyPlainTextToClipboard(
            label = "Runic quote",
            text = clipText
        )
    }

    /**
     * Copies any plain text to the system clipboard.
     */
    fun copyPlainTextToClipboard(label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Shares quote text only (without image).
     */
    fun shareQuoteText(latinText: String, author: String): Boolean {
        return try {
            val shareText = "$latinText\n— $author"
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            val chooserIntent = Intent.createChooser(shareIntent, "Share Quote").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            context.startActivity(chooserIntent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "No app found to handle text share intent", e)
            false
        } catch (e: SecurityException) {
            Log.e(TAG, "Security exception sharing text", e)
            false
        }
    }

    private suspend fun isCurrentContent(content: QuoteShareContent): Boolean {
        val current = quoteRepository.getQuoteById(content.quote.id) ?: return false
        return current.textLatin == content.textLatin && current.author == content.author &&
            current.renderingMode == content.quote.renderingMode &&
            current.renderingFidelity == content.quote.renderingFidelity &&
            current.renderingYoungerVariant == content.quote.renderingYoungerVariant
    }

    private fun writeBitmap(bitmap: Bitmap, imageFile: File) {
        val tempFile = File.createTempFile("quote-", ".tmp", imageFile.parentFile)
        try {
            FileOutputStream(tempFile).use { outputStream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)) {
                    throw IOException("Failed to encode share image")
                }
            }
            // Both files are on the same filesystem. Keep the old file until publication succeeds.
            if (!tempFile.renameTo(imageFile)) {
                throw IOException("Failed to move share image into cache")
            }
        } finally {
            tempFile.delete()
        }
    }

    private fun pruneShareDir(shareDir: File) {
        val cachedFiles = shareDir.listFiles()
            ?.filter { it.extension.equals(FILE_EXTENSION, ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

        cachedFiles.drop(MAX_CACHED_FILES).forEach { cachedFile ->
            cachedFile.delete()
        }
    }

    private fun shareFileKey(
        content: QuoteShareContent,
        template: ShareTemplate,
        appearance: ShareAppearance
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val payload = listOf(
            IMAGE_LAYOUT_VERSION,
            RunicTextRenderer.getFontResource(content.font, content.script).toString(),
            content.scriptLabel,
            template.name,
            appearance.name,
            content.script.name,
            content.font,
            content.runicText,
            content.textLatin,
            content.author
        ).joinToString(separator = "\u0000")
        val bytes = digest.digest(payload.toByteArray(Charsets.UTF_8))
        return bytes.joinToString(separator = "") { byte ->
            ((byte.toInt() and UNSIGNED_BYTE_MASK) + HEX_PADDING).toString(HEX_RADIX).substring(1)
        }
    }
}
