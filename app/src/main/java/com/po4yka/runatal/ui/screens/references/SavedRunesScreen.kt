package com.po4yka.runatal.ui.screens.references

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.EmptyState
import com.po4yka.runatal.ui.components.RunicText
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction

/** Bookmarked runes open their authoritative reference detail. */
@Composable
internal fun SavedRunesScreen(
    onNavigateBack: () -> Unit,
    onSelectRune: (Long) -> Unit,
    viewModel: SavedRunesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        RunicTopBar(
            navigationIcon = { RunicTopBarIconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", onNavigateBack) },
            titleContent = {
                Text("Saved runes", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
        )
    }) { padding ->
        when (val current = state) {
            SavedRunesUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }
            is SavedRunesUiState.Error -> Text(current.message, Modifier.padding(padding).padding(20.dp))
            is SavedRunesUiState.Ready -> LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp)
            ) {
                if (current.runes.isEmpty()) item {
                    EmptyState(Icons.Default.BookmarkBorder, "No saved runes",
                        "Open a rune and tap the bookmark to keep it here.")
                }
                items(current.runes, key = { it.id }) { rune ->
                    val script = RunicScript.fromKey(rune.script) ?: RunicScript.DEFAULT
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelectRune(rune.id) }.padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        RunicText(rune.character, script = script, accessibilityText = rune.name,
                            fontSize = 40.sp, overrideLineHeight = 56.sp)
                        Column(Modifier.weight(1f)) {
                            Text(rune.name, style = MaterialTheme.typography.titleLarge)
                            Text("${script.displayName} · ${rune.readingMeaning}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
