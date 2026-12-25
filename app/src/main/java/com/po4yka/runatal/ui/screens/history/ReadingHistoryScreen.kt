package com.po4yka.runatal.ui.screens.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName
import com.po4yka.runatal.ui.components.ReadingLabel
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarIconAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Real reading history reachable from Today and Profile. */
@Composable
internal fun ReadingHistoryScreen(
    onNavigateBack: () -> Unit,
    onReadQuote: (Long, RunicScript) -> Unit,
    viewModel: ReadingHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(topBar = {
        RunicTopBar(
            navigationIcon = {
                RunicTopBarIconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back", onNavigateBack)
            },
            titleContent = {
                Text("Reading history", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
        )
    }) { padding ->
        when (val current = state) {
            ReadingHistoryUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                CircularProgressIndicator()
            }
            is ReadingHistoryUiState.Error -> Text(current.message, Modifier.padding(padding).padding(20.dp))
            is ReadingHistoryUiState.Ready -> {
                val zone = ZoneId.systemDefault()
                val days = remember(current.readings, zone) {
                    current.readings.groupBy { Instant.ofEpochMilli(it.readAt).atZone(zone).toLocalDate() }
                }
                LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp)) {
                    item {
                        val stats = current.stats
                        val total = pluralStringResource(R.plurals.reading_days, stats.totalDays, stats.totalDays)
                        if (current.readings.isEmpty()) {
                            Text("Open a quote on Today to start your reading history.")
                        } else {
                            val summary = if (stats.streakDays < 2) total else "$total · ${stats.streakDays}-day streak"
                            Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    days.forEach { (date, readings) ->
                        item {
                            ReadingLabel(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)),
                                Modifier.padding(top = 24.dp, bottom = 8.dp))
                        }
                        items(readings) { reading ->
                            val time = Instant.ofEpochMilli(reading.readAt).atZone(zone)
                                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
                            Column(
                                Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                    onReadQuote(reading.quote.id, reading.script)
                                }.padding(vertical = 12.dp)
                            ) {
                                Text(reading.quote.textLatin, style = MaterialTheme.typography.titleLarge)
                                Text(reading.quote.author, Modifier.padding(top = 6.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${reading.script.displayName} · $time",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
