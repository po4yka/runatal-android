package com.po4yka.runatal.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme

/** Let the sheet provide the transition so all quote actions are available together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunicBottomSheet(
    actions: List<BottomSheetAction>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    preview: BottomSheetQuotePreview? = null
) {
    val colors = MaterialTheme.colorScheme
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RunicExpressiveTheme.shapes.bottomSheet,
        modifier = modifier,
        containerColor = colors.surface
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            if (preview != null) QuotePreview(preview)
            actions.forEach { action -> BottomSheetActionRow(action) }
        }
    }
}

/** Only actions with consequences need a second line. */
data class BottomSheetAction(
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit
)

/** The source stays readable even when the selected script has no verified rendering. */
data class BottomSheetQuotePreview(val latinText: String, val author: String)

@Composable
private fun QuotePreview(preview: BottomSheetQuotePreview) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 22.dp).clearAndSetSemantics {
            contentDescription = buildRunicAccessibilityText(
                latinText = preview.latinText, author = preview.author, prefix = "Quote actions"
            )
        }
    ) {
        Text(preview.latinText, style = MaterialTheme.typography.titleLarge,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(preview.author, Modifier.padding(top = 6.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
    }
}

@Composable
private fun BottomSheetActionRow(action: BottomSheetAction) {
    val colors = MaterialTheme.colorScheme
    val color = if (action.isDestructive) colors.error else colors.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = action.onClick)
            .heightIn(min = 52.dp).padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(action.icon, null, Modifier.size(22.dp), tint = color)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(action.title, style = MaterialTheme.typography.bodyLarge, color = color)
            action.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
    }
}
