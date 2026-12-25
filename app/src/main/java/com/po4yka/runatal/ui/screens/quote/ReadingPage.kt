package com.po4yka.runatal.ui.screens.quote

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.automirrored.filled.Segment
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.QuoteShareContent
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.domain.translation.TranslationMode
import com.po4yka.runatal.ui.components.QuoteRenderingDetails
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.WordByWordBreakdown
import com.po4yka.runatal.ui.components.toggleStateDescription
import com.po4yka.runatal.ui.navigation.RuneExample
import com.po4yka.runatal.ui.theme.RunicTextRole
import com.po4yka.runatal.ui.theme.RunicTypeRoles
import com.po4yka.runatal.ui.theme.SupportingTextRole
import com.po4yka.runatal.util.rememberHapticFeedback

/** The same reading measure and verified output for Today, history and the library. */
@Composable
internal fun ReadingPage(
    content: QuoteShareContent,
    caption: String,
    showOriginal: Boolean,
    byWord: Boolean,
    onWords: () -> Unit,
    onScript: (RunicScript) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onOpenRune: (Long, RuneExample) -> Unit,
    onAnother: (() -> Unit)? = null,
    onReturnToday: (() -> Unit)? = null
) {
    val rendering = content.rendering
    val study = byWord && rendering.wordBreakdown.isNotEmpty() && showOriginal
    BackHandler(enabled = study, onBack = onWords)
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            ReadingLabel(caption)
            ScriptComparison(content, onScript, changesDefault = onAnother != null)
        }
        if (study) {
            WordToggle(true, onWords)
            WordByWordBreakdown(
                wordPairs = rendering.wordBreakdown,
                selectedScript = content.script,
                selectedFont = content.font,
                onOpenRune = onOpenRune,
                variant = content.quote.renderingYoungerVariant,
                direct = rendering.mode == TranslationMode.TRANSLITERATE,
                modifier = Modifier.fillMaxWidth().testTag("quote_word_breakdown")
            )
        } else {
            ReadingText(content, showOriginal)
        }
        QuoteRenderingDetails(rendering)
        if (showOriginal && rendering.wordBreakdown.isEmpty() && rendering.notes.isEmpty()) {
            Text(stringResource(R.string.source_unavailable), style = MaterialTheme.typography.bodyMedium)
        }
        if (!study && showOriginal && rendering.wordBreakdown.isNotEmpty()) WordToggle(false, onWords)
        HorizontalDivider()
        ReadingActions(content.quote.isFavorite, onSave, onShare, onAnother)
        if (onReturnToday != null) {
            TextButton(onClick = onReturnToday) { Text(stringResource(R.string.ui_return_today)) }
        }
    }
}

@Composable
private fun ReadingText(content: QuoteShareContent, showOriginal: Boolean) {
    Spacer(Modifier.height(14.dp))
    if (content.rendering.isAvailable) {
        RunicText(
            text = content.runicText,
            script = content.script,
            font = content.font,
            role = RunicTextRole.QuoteHero,
            modifier = Modifier.fillMaxWidth(),
            accessibilityText = if (showOriginal) content.script.displayName else content.textLatin
        )
    }
    if (showOriginal || !content.rendering.isAvailable) {
        Spacer(Modifier.height(20.dp))
        HorizontalDivider(Modifier.width(36.dp), thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(content.textLatin, style = RunicTypeRoles.supporting(SupportingTextRole.QuoteTransliteration))
    }
    Text(
        content.author,
        modifier = Modifier.padding(top = 12.dp, bottom = 22.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge
    )
}

@Composable
private fun WordToggle(active: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (active) R.string.return_to_text else R.string.read_by_word)
    Row(
        Modifier.testTag("quote_word_by_word_toggle")
            .semantics {
                selected = active
                stateDescription = toggleStateDescription(active)
            }
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.Segment, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ReadingAction(
    icon: ImageVector,
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier.clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 56.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ReadingActions(saved: Boolean, onSave: () -> Unit, onShare: () -> Unit, onAnother: (() -> Unit)?) {
    val haptic = rememberHapticFeedback()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ReadingAction(
            if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
            stringResource(if (saved) R.string.ui_saved else R.string.ui_save),
            stringResource(if (saved) R.string.remove_saved_quote else R.string.save_quote),
            Modifier.semantics { stateDescription = toggleStateDescription(saved) }
        ) {
            haptic.lightToggle()
            onSave()
        }
        ReadingAction(
            Icons.Default.Share, stringResource(R.string.ui_share), stringResource(R.string.share_quote),
            onClick = onShare
        )
        if (onAnother != null) {
            ReadingAction(
                Icons.Default.Shuffle, stringResource(R.string.ui_another), stringResource(R.string.ui_random),
                onClick = onAnother
            )
        }
    }
}
