package com.po4yka.runatal.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.po4yka.runatal.ui.theme.RunicExpressiveTheme

/** Confirmation with wrapping controls and scrollable content for short windows. */
@Composable
fun ConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = "Cancel",
    icon: ImageVector = Icons.Filled.Warning,
    confirmIcon: ImageVector? = null,
    isDestructive: Boolean = true,
    supportingContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val spacing = RunicExpressiveTheme.spacing

    RunicDialogSurface(
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        Icon(icon, null, Modifier.size(RunicExpressiveTheme.icons.standard),
            tint = if (isDestructive) colors.error else colors.primary)
        Spacer(modifier = Modifier.height(spacing.comfortable))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onSurface,
            modifier = Modifier.fillMaxWidth().semantics { heading() }
        )
        Spacer(modifier = Modifier.height(spacing.medium))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        if (supportingContent != null) {
            Spacer(modifier = Modifier.height(spacing.comfortable))
            supportingContent()
        }
        Spacer(modifier = Modifier.height(spacing.roomy))
        RunicDialogButtonRow(
            dismissLabel = dismissLabel,
            confirmLabel = confirmLabel,
            confirmIcon = confirmIcon,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
            containerColor = if (isDestructive) colors.error else colors.secondary,
            contentColor = if (isDestructive) colors.onError else colors.onSecondary
        )
    }
}

@Composable
internal fun RunicDialogSurface(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val spacing = RunicExpressiveTheme.spacing
    val strokes = RunicExpressiveTheme.strokes

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = modifier
                .widthIn(max = 480.dp).fillMaxWidth()
                .padding(horizontal = spacing.roomy, vertical = spacing.medium),
            shape = RunicExpressiveTheme.shapes.dialog,
            tonalElevation = RunicExpressiveTheme.elevations.overlay,
            color = colors.surfaceContainerLow,
            border = BorderStroke(
                width = strokes.subtle,
                color = colors.outlineVariant.copy(alpha = 0.72f)
            )
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(
                    start = spacing.spacious,
                    end = spacing.spacious,
                    top = spacing.roomy + spacing.micro,
                    bottom = spacing.roomy
                ),
                horizontalAlignment = Alignment.Start,
                content = content
            )
        }
    }
}

@Composable
internal fun RunicDialogButtonRow(
    dismissLabel: String,
    confirmLabel: String,
    confirmIcon: ImageVector?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    containerColor: Color,
    contentColor: Color
) {
    val spacing = RunicExpressiveTheme.spacing
    val controls = RunicExpressiveTheme.controls
    val icons = RunicExpressiveTheme.icons
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.medium, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.heightIn(min = controls.minimumTouchTarget)
        ) {
            Text(
                text = dismissLabel,
                style = MaterialTheme.typography.labelLarge
            )
        }
        Button(
            onClick = onConfirm,
            modifier = Modifier.heightIn(min = controls.minimumTouchTarget),
            colors = ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor
            ),
            shape = RunicExpressiveTheme.shapes.segmentedControl
        ) {
            if (confirmIcon != null) {
                Icon(
                    imageVector = confirmIcon,
                    contentDescription = null,
                    modifier = Modifier.size(icons.compact)
                )
                Spacer(modifier = Modifier.width(spacing.compact))
            }
            Text(
                text = confirmLabel,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

/** Show what the action affects without a second panel inside the dialog. */
@Composable
internal fun DialogQuotePreview(text: String, author: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider()
        Text(text.ifBlank { "Untitled quote" }, style = MaterialTheme.typography.titleLarge,
            maxLines = 3, overflow = TextOverflow.Ellipsis)
        Text(author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
