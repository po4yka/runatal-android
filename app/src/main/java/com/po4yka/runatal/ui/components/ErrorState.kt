package com.po4yka.runatal.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/** Keep retry reachable even in a short window. */
@Composable
fun ErrorState(
    title: String,
    description: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Filled.Warning,
    retryLabel: String = "Try again"
) {
    EmptyState(icon, title, description, modifier, primaryActionLabel = retryLabel, onPrimaryAction = onRetry)
}
