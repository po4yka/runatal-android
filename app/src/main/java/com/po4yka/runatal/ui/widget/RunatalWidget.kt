package com.po4yka.runatal.ui.widget

import android.content.Context
import android.content.res.Resources
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.po4yka.runatal.MainActivity
import com.po4yka.runatal.domain.model.WidgetDisplayMode
import com.po4yka.runatal.domain.model.UserPreferences
import com.po4yka.runatal.domain.model.WidgetUpdateMode
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.buildRunicAccessibilityText
import com.po4yka.runatal.util.BitmapCache
import com.po4yka.runatal.util.RenderConfig
import com.po4yka.runatal.util.RenderTextAlign
import com.po4yka.runatal.util.RunicTextRenderer
import dagger.hilt.android.EntryPointAccessors
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock

private const val RUNIC_QUOTE_WIDGET_TAG = "RunatalWidget"
private const val DEFAULT_WIDGET_WIDTH = 300
private const val DEFAULT_WIDGET_HEIGHT = 151

/**
 * Glance widget aligned to the Runatal Figma widget cluster.
 */
@Suppress("TooManyFunctions")
class RunatalWidget() : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

    private var stateLoader: WidgetStateLoader = DefaultWidgetStateLoader()

    internal constructor(stateLoader: WidgetStateLoader) : this() {
        this.stateLoader = stateLoader
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val changes = WidgetInteractionState.refreshes(id.toString())
        val initialSize = GlanceAppWidgetManager(context).getAppWidgetSizes(id).firstOrNull()
            ?: DpSize(DEFAULT_WIDGET_WIDTH.dp, DEFAULT_WIDGET_HEIGHT.dp)
        val initial = stateLoader.load(context, id, initialSize)
        provideContent {
            // An open session can host several sizes. Each layout needs its own bitmap and size class.
            val size = LocalSize.current
            key(size) {
                val states = remember { stateLoader.states(context, id, size, initialSize, changes) }
                WidgetContent(states.collectAsState(initial).value)
            }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val key = glanceId.toString()
        WidgetInteractionState.clear(key)
        WidgetContentLock.mutex.withLock {
            WidgetStateCache.clear(key)
            PersistentWidgetStateCache.clear(context, key)
        }
    }

    @Composable
    private fun WidgetContent(state: WidgetState) {
        val caption = state.caption
        val openAppAction: Action = actionStartActivity<MainActivity>()
        val primaryAction = if (state.refreshOnTap) {
            actionRunCallback<RefreshQuoteAction>()
        } else {
            openAppAction
        }

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(widgetColor(state.palette.background))
                .padding(CompactWidgetMetrics.OUTER.dp)
                .semantics {
                    contentDescription = widgetAccessibilityDescription(state)
                }
                .clickable(onClick = primaryAction),
            contentAlignment = Alignment.Center
        ) {
            when {
                state.isLoading -> LoadingState(state)
                state.error != null -> ErrorState(state, openAppAction)
                caption == null -> RunesOnlyWidget(state)
                else -> when (state.sizeClass) {
                    WidgetSizeClass.COMPACT -> CompactWidget(state, caption)
                    WidgetSizeClass.MEDIUM -> MediumWidget(state, caption)
                    WidgetSizeClass.EXPANDED -> LargeWidget(state, caption)
                }
            }
        }
    }

    @Composable
    private fun LoadingState(state: WidgetState) {
        WidgetCard(state = state) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Loading quote...",
                    style = TextStyle(
                        color = widgetColor(state.palette.onSurfaceVariant),
                        fontSize = 12.sp
                    )
                )
            }
        }
    }

    @Composable
    private fun ErrorState(state: WidgetState, openAppAction: Action) {
        WidgetCard(state = state) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Widget unavailable",
                    style = TextStyle(
                        color = widgetColor(state.palette.error),
                        fontSize = 12.sp
                    )
                )
                Spacer(modifier = GlanceModifier.height(6.dp))
                Text(
                    text = "Tap to open Runatal",
                    style = TextStyle(
                        color = widgetColor(state.palette.onSurfaceVariant),
                        fontSize = 10.sp
                    ),
                    modifier = GlanceModifier.clickable(onClick = openAppAction)
                )
            }
        }
    }

    @Composable
    private fun RunesOnlyWidget(state: WidgetState) {
        val height = when (state.sizeClass) {
            WidgetSizeClass.COMPACT -> 32.dp
            WidgetSizeClass.MEDIUM -> 52.dp
            WidgetSizeClass.EXPANDED -> 86.dp
        }
        WidgetCard(state = state) { RunicImage(state, height) }
    }

    @Composable
    private fun CompactWidget(state: WidgetState, caption: WidgetCaption) {
        WidgetCard(state = state) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RuneBadge(
                    state = state,
                    size = CompactWidgetMetrics.BADGE.dp,
                    textSize = 13.sp
                )
                Spacer(modifier = GlanceModifier.width(CompactWidgetMetrics.GAP.dp))
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.Top
                ) {
                    RunicImage(
                        state = state,
                        height = CompactWidgetMetrics.RUNES.dp
                    )
                    Spacer(modifier = GlanceModifier.height(CompactWidgetMetrics.LINE_GAP.dp))
                    Text(
                        text = caption.compactText(),
                        modifier = GlanceModifier.fillMaxWidth(),
                        style = TextStyle(color = widgetColor(state.palette.onSurfaceVariant), fontSize = 12.sp),
                        maxLines = CompactWidgetMetrics.captionLines(LocalSize.current.height.value.toInt())
                    )
                }
            }
        }
    }

    @Composable
    private fun CaptionLine(state: WidgetState, caption: WidgetCaption) {
        val style = TextStyle(color = widgetColor(state.palette.onSurfaceVariant), fontSize = 10.sp)
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            if (caption.latinText.isNotEmpty()) {
                Text(caption.latinText, modifier = GlanceModifier.defaultWeight(), style = style, maxLines = 1)
            }
            if (caption.author.isNotEmpty()) {
                Text("— ${caption.author}", modifier = GlanceModifier.defaultWeight(), style = style, maxLines = 1)
            }
        }
    }

    @Composable
    private fun MediumWidget(state: WidgetState, caption: WidgetCaption) {
        WidgetCard(state = state, paddingVertical = 4.dp) {
            Column(
                modifier = GlanceModifier.fillMaxWidth()
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RuneBadge(
                        state = state,
                        size = 24.dp,
                        textSize = 9.sp
                    )
                    Spacer(modifier = GlanceModifier.width(10.dp))
                    Text(
                        text = if (state.refreshOnTap) "Runatal · Tap to refresh" else "Runatal · Today",
                        style = TextStyle(
                            color = widgetColor(state.palette.onSurfaceVariant),
                            fontSize = 10.sp
                        )
                    )
                }
                Spacer(modifier = GlanceModifier.height(4.dp))
                RunicImage(
                    state = state,
                    height = 24.dp
                )
                if (LocalSize.current.height < 144.dp) {
                    Spacer(modifier = GlanceModifier.height(4.dp))
                    CaptionLine(state, caption)
                } else {
                    if (caption.latinText.isNotEmpty()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = caption.latinText,
                            style = TextStyle(
                                color = widgetColor(state.palette.onSurfaceVariant),
                                fontSize = 12.sp
                            ),
                            maxLines = 2
                        )
                    }
                    if (caption.author.isNotEmpty()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        AuthorRow(state)
                    }
                }
            }
        }
    }

    @Composable
    private fun LargeWidget(state: WidgetState, caption: WidgetCaption) {
        WidgetCard(
            state = state,
            paddingHorizontal = 0.dp,
            paddingVertical = 0.dp
        ) {
            Column(
                modifier = GlanceModifier.fillMaxWidth()
            ) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RuneBadge(
                            state = state,
                            size = 22.dp,
                            textSize = 7.sp
                        )
                        Spacer(modifier = GlanceModifier.width(10.dp))
                        Text(
                            text = "Runatal",
                            style = TextStyle(
                                color = widgetColor(state.palette.onSurface),
                                fontSize = 12.sp
                            )
                        )
                    }
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    ScriptChip(state)
                }
                DividerLine(state)
                Column(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp)
                ) {
                    RunicImage(
                        state = state,
                        height = 42.dp
                    )
                    if (caption.latinText.isNotEmpty()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        Text(
                            text = caption.latinText,
                            style = TextStyle(
                                color = widgetColor(state.palette.onSurfaceVariant),
                                fontSize = 12.sp
                            ),
                            maxLines = 3
                        )
                    }
                    if (caption.author.isNotEmpty()) {
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        AuthorRow(state)
                    }
                }
            }
        }
    }

    @Composable
    private fun RunicImage(state: WidgetState, height: androidx.compose.ui.unit.Dp) {
        if (state.runicBitmap != null) {
            Image(
                provider = ImageProvider(state.runicBitmap),
                contentDescription = widgetAccessibilityDescription(state),
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .height(height)
            )
        } else if (state.runicText.isNotEmpty()) {
            Text(
                text = state.runicText,
                style = TextStyle(
                    color = widgetColor(state.palette.runicText),
                    fontSize = if (state.sizeClass == WidgetSizeClass.EXPANDED) 15.sp else 13.sp
                ),
                maxLines = if (state.sizeClass == WidgetSizeClass.EXPANDED) 2 else 1
            )
        }
    }

    @Composable
    private fun AuthorRow(state: WidgetState) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = GlanceModifier
                    .width(18.dp)
                    .height(1.5.dp)
                    .background(widgetColor(state.palette.onSurfaceVariant))
            ) {}
            Spacer(modifier = GlanceModifier.width(8.dp))
            Text(
                text = state.author,
                maxLines = 1,
                style = TextStyle(
                    color = widgetColor(state.palette.onSurfaceVariant),
                    fontSize = 11.sp
                )
            )
        }
    }

    @Composable
    private fun ScriptChip(state: WidgetState) {
        Box(
            modifier = GlanceModifier
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = state.scriptLabel,
                style = TextStyle(
                    color = widgetColor(state.palette.primary),
                    fontSize = 9.sp
                )
            )
        }
    }

    @Composable
    private fun RuneBadge(
        state: WidgetState,
        size: androidx.compose.ui.unit.Dp,
        textSize: androidx.compose.ui.unit.TextUnit
    ) {
        Box(
            modifier = GlanceModifier
                .size(size)
                .background(widgetColor(state.palette.primaryContainer))
                .cornerRadius(4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "\u16B1",
                style = TextStyle(
                    color = widgetColor(state.palette.primary),
                    fontSize = textSize,
                    textAlign = TextAlign.Center
                )
            )
        }
    }

    @Composable
    private fun DividerLine(state: WidgetState) {
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(1.dp)
                .background(widgetColor(state.palette.outline))
        ) {}
    }

    @Composable
    private fun WidgetCard(
        state: WidgetState,
        paddingHorizontal: androidx.compose.ui.unit.Dp =
            if (state.sizeClass == WidgetSizeClass.COMPACT) CompactWidgetMetrics.HORIZONTAL.dp else 17.dp,
        paddingVertical: androidx.compose.ui.unit.Dp =
            if (state.sizeClass == WidgetSizeClass.COMPACT) CompactWidgetMetrics.VERTICAL.dp else 15.dp,
        content: @Composable () -> Unit
    ) {
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(widgetColor(state.palette.outline))
                .cornerRadius(16.dp)
                .padding(CARD_BORDER.dp)
        ) {
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(widgetColor(state.palette.surface))
                    .cornerRadius(15.dp)
                    .padding(horizontal = paddingHorizontal, vertical = paddingVertical)
            ) {
                content()
            }
        }
    }

    private fun widgetColor(color: Int): ColorProvider = ColorProvider(Color(color))
}

internal fun widgetAccessibilityDescription(state: WidgetState): String {
    return when {
        state.isLoading -> "Runatal widget loading quote"
        state.error != null -> "Runatal widget unavailable. Tap to open app."
        else -> buildRunicAccessibilityText(
            latinText = state.latinText.ifBlank { state.runicText },
            author = state.author,
            scriptLabel = state.scriptLabel,
            prefix = if (state.refreshOnTap) {
                "Runatal widget. Double tap to refresh quote"
            } else {
                "Runatal widget. Double tap to open quote"
            }
        )
    }
}

internal interface WidgetStateLoader {
    suspend fun load(context: Context, id: GlanceId, size: DpSize): WidgetState
}

internal fun WidgetStateLoader.states(
    context: Context,
    id: GlanceId,
    size: DpSize,
    initialSize: DpSize,
    changes: Flow<Long>
): Flow<WidgetState> = changes.onStart {
    if (size != initialSize) emit(0L)
}.map { load(context, id, size) }

internal class DefaultWidgetStateLoader : WidgetStateLoader {

    override suspend fun load(context: Context, id: GlanceId, size: DpSize): WidgetState {
        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java
        )
        val quoteRepository = entryPoint.quoteRepository()
        val preferencesManager = entryPoint.userPreferencesManager()
        val ioDispatcher = entryPoint.ioDispatcher()

        val widgetKey = id.toString()
        val widgetWidth = size.width.value.toInt()
        val widgetHeight = size.height.value.toInt()
        val sizeClass = RunatalWidgetMetrics.resolveSizeClass(widgetHeight)

        return withContext(ioDispatcher) {
            WidgetContentLock.mutex.withLock {
                try {
                    val today = LocalDate.now()
                    val preferences = preferencesManager.readWidgetPreferences()
                    val displayMode = WidgetDisplayMode.fromPersistedValue(preferences.widgetDisplayMode)
                    val updateMode = WidgetUpdateMode.fromPersistedValue(preferences.widgetUpdateMode)
                    val randomRequested = WidgetInteractionState.consumeRandomQuoteRequest(widgetKey)
                    val palette = resolveWidgetPalette(context, preferences)
                    val renderEnvironment = widgetRenderEnvironment(context, palette, preferences)

                    // Only a manual selection can survive a date change. Always validate the source again.
                    val selectionDate = today.takeUnless { updateMode == WidgetUpdateMode.MANUAL }
                    val cachedId = WidgetStateCache.quoteId(widgetKey, selectionDate)
                        ?: PersistentWidgetStateCache.quoteId(context, widgetKey, selectionDate)
                    val quote = selectWidgetQuote(quoteRepository, displayMode, updateMode, randomRequested, cachedId)
                    val rendering = quote?.let {
                        entryPoint.resolveQuoteRenderingUseCase()(it, preferences.selectedScript)
                    }
                    val expectedContent = widgetQuoteContent(quote, rendering)
                    val normalizedRunicText = expectedContent.runicText

                    if (!randomRequested) {
                        val cachedState = WidgetStateCache.get(
                            widgetKey = widgetKey,
                            currentDate = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            expectedContent = expectedContent
                        )
                        if (cachedState != null) {
                            return@withContext cachedState.copy(
                                sizeClass = sizeClass,
                                palette = palette
                            )
                        }

                        val persistedState = PersistentWidgetStateCache.get(
                            context = context,
                            widgetKey = widgetKey,
                            currentDate = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            expectedContent = expectedContent,
                            palette = palette,
                            sizeClass = sizeClass
                        )
                        if (persistedState != null) {
                            WidgetStateCache.put(
                                widgetKey = widgetKey,
                                date = today,
                                preferences = preferences,
                                widgetWidth = widgetWidth,
                                widgetHeight = widgetHeight,
                                renderEnvironment = renderEnvironment,
                                state = persistedState
                            )
                            return@withContext persistedState
                        }
                    }

                    if (quote != null) {
                        val textSize = RunatalWidgetMetrics.runicTextSize(sizeClass, preferences)
                        val maxWidth = RunatalWidgetMetrics.maxRunicWidthPx(
                            resources = context.resources,
                            widgetWidthDp = widgetWidth,
                            sizeClass = sizeClass
                        )
                        val fontResource = RunicTextRenderer.getFontResource(
                            preferences.selectedFont, preferences.selectedScript
                        )
                        val renderConfig = RenderConfig(
                            text = normalizedRunicText,
                            fontResource = fontResource,
                            textSizeSp = textSize,
                            textColor = palette.runicText,
                            backgroundColor = null,
                            maxWidth = maxWidth,
                            textAlign = RenderTextAlign.START,
                            maxLines = if (sizeClass == WidgetSizeClass.EXPANDED) 2 else 1
                        )
                        val bitmapCacheKey = BitmapCache.generateKey(
                            config = renderConfig,
                            textSizePx = android.util.TypedValue.applyDimension(
                                android.util.TypedValue.COMPLEX_UNIT_SP,
                                textSize,
                                context.resources.displayMetrics
                            )
                        )
                        val runicBitmap = BitmapCache.get(bitmapCacheKey) ?: try {
                            val bitmap = RunicTextRenderer.renderTextToBitmap(context, renderConfig)
                            BitmapCache.put(bitmapCacheKey, bitmap)
                            bitmap
                        } catch (e: IOException) {
                            Log.e(RUNIC_QUOTE_WIDGET_TAG, "Failed to render runic text bitmap", e)
                            null
                        } catch (e: OutOfMemoryError) {
                            Log.e(RUNIC_QUOTE_WIDGET_TAG, "Out of memory rendering widget bitmap", e)
                            null
                        }

                        val newState = WidgetState(
                            quoteId = quote.id,
                            runicText = normalizedRunicText,
                            runicBitmap = runicBitmap,
                            latinText = quote.textLatin,
                            author = quote.author,
                            scriptLabel = checkNotNull(rendering).label,
                            modeLabel = displayMode.displayName,
                            updateModeLabel = updateMode.displayName,
                            updateMode = updateMode,
                            palette = palette,
                            sizeClass = sizeClass,
                            displayMode = displayMode,
                            isLoading = false
                        )

                        WidgetStateCache.put(
                            widgetKey = widgetKey,
                            date = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            state = newState
                        )
                        PersistentWidgetStateCache.put(
                            context = context,
                            widgetKey = widgetKey,
                            date = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            state = newState,
                            bitmapCacheKey = bitmapCacheKey
                        )
                        newState
                    } else {
                        val emptyState = WidgetState(
                            latinText = "No quote available",
                            scriptLabel = RunicScript.DEFAULT.displayName,
                            modeLabel = displayMode.displayName,
                            updateModeLabel = updateMode.displayName,
                            updateMode = updateMode,
                            palette = palette,
                            sizeClass = sizeClass,
                            displayMode = displayMode
                        )
                        WidgetStateCache.put(
                            widgetKey = widgetKey,
                            date = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            state = emptyState
                        )
                        PersistentWidgetStateCache.put(
                            context = context,
                            widgetKey = widgetKey,
                            date = today,
                            preferences = preferences,
                            widgetWidth = widgetWidth,
                            widgetHeight = widgetHeight,
                            renderEnvironment = renderEnvironment,
                            state = emptyState,
                            bitmapCacheKey = null
                        )
                        emptyState
                    }
                } catch (e: IOException) {
                    Log.e(RUNIC_QUOTE_WIDGET_TAG, "IO error loading widget state", e)
                    WidgetState(
                        latinText = "",
                        palette = WidgetPalette.default(),
                        sizeClass = sizeClass,
                        displayMode = WidgetDisplayMode.RUNE_LATIN,
                        error = e.message
                    )
                }
            }
        }
    }
}

internal suspend fun selectWidgetQuote(
    repository: com.po4yka.runatal.domain.repository.QuoteRepository,
    mode: WidgetDisplayMode,
    updateMode: WidgetUpdateMode,
    randomRequested: Boolean,
    cachedId: Long?
): com.po4yka.runatal.domain.model.Quote? = when {
    updateMode != WidgetUpdateMode.MANUAL && mode != WidgetDisplayMode.DAILY_RANDOM_TAP -> repository.quoteOfTheDay()
    randomRequested -> repository.randomQuote()
    cachedId != null ->
        repository.getQuoteById(cachedId) ?: repository.quoteOfTheDay()
    else -> repository.quoteOfTheDay()
}

internal fun widgetQuoteContent(
    quote: com.po4yka.runatal.domain.model.Quote?,
    rendering: com.po4yka.runatal.domain.model.ResolvedQuoteRendering?
): WidgetQuoteContent = if (quote == null) {
    WidgetQuoteContent(0, "No quote available", "", "", RunicScript.DEFAULT.displayName)
} else {
    val resolved = checkNotNull(rendering)
    WidgetQuoteContent(quote.id, quote.textLatin, quote.author, resolved.glyphOutput, resolved.label)
}

private const val CARD_BORDER = 1

/** Share the available width between the compact layout and the bitmap renderer. */
/** The author follows the source so that ellipsis always preserves the source first. */
internal fun WidgetCaption.compactText(): String =
    listOf(latinText, author).filter { it.isNotBlank() }.joinToString(" — ")

internal object CompactWidgetMetrics {
    const val OUTER = 4
    const val HORIZONTAL = 8
    const val VERTICAL = 4
    const val BADGE = 28
    const val GAP = 8
    const val RUNES = 18
    const val LINE_GAP = 2
    const val SIDE_SPACE = 2 * (OUTER + CARD_BORDER + HORIZONTAL) + BADGE + GAP
    private const val CAPTION_LINE_HEIGHT = 16

    fun captionLines(height: Int): Int =
        ((height - VERTICAL_SPACE - RUNES - LINE_GAP) / CAPTION_LINE_HEIGHT).coerceIn(1, 2)

    const val VERTICAL_SPACE = 2 * (OUTER + CARD_BORDER + VERTICAL)
}

internal object RunatalWidgetMetrics {
    private const val COMPACT_WIDGET_HEIGHT = 100
    private const val MEDIUM_WIDGET_HEIGHT = 180
    private const val TEXT_SIZE_COMPACT = 12f
    private const val TEXT_SIZE_MEDIUM = 14f
    private const val TEXT_SIZE_LARGE = 15f

    fun runicTextSize(sizeClass: WidgetSizeClass, preferences: UserPreferences): Float {
        return when (sizeClass) {
            WidgetSizeClass.COMPACT -> TEXT_SIZE_COMPACT
            WidgetSizeClass.MEDIUM -> TEXT_SIZE_MEDIUM
            WidgetSizeClass.EXPANDED -> TEXT_SIZE_LARGE
        } * preferences.runicFontScale
    }

    fun maxRunicWidthPx(
        resources: Resources,
        widgetWidthDp: Int,
        sizeClass: WidgetSizeClass
    ): Int {
        val density = resources.displayMetrics.density
        val contentWidthDp = when (sizeClass) {
            WidgetSizeClass.COMPACT -> widgetWidthDp - CompactWidgetMetrics.SIDE_SPACE
            WidgetSizeClass.MEDIUM -> widgetWidthDp - 70
            WidgetSizeClass.EXPANDED -> widgetWidthDp - 72
        }.coerceAtLeast(120)
        return (contentWidthDp * density).toInt()
    }

    fun resolveSizeClass(widgetHeight: Int): WidgetSizeClass {
        return when {
            widgetHeight < COMPACT_WIDGET_HEIGHT -> WidgetSizeClass.COMPACT
            widgetHeight < MEDIUM_WIDGET_HEIGHT -> WidgetSizeClass.MEDIUM
            else -> WidgetSizeClass.EXPANDED
        }
    }
}
