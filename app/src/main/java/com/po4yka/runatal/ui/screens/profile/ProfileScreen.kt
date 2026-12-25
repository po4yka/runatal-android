package com.po4yka.runatal.ui.screens.profile

import com.po4yka.runatal.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.SettingItem
import com.po4yka.runatal.ui.util.rememberQuoteShareManager
import java.time.format.DateTimeFormatter

/**
 * Profile screen displaying user statistics and menu items.
 */
@Composable
fun ProfileScreen(
    onNavigateBack: () -> Unit = {},
    onNavigateToHistory: () -> Unit,
    onNavigateToSavedRunes: () -> Unit,
    viewModel: ProfileViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val invitation = androidx.compose.ui.res.pluralStringResource(
        R.plurals.share_streak, state.streakDays, state.streakDays
    )
    val shareManager = rememberQuoteShareManager()
    ProfileContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onNavigateToHistory = onNavigateToHistory,
        onNavigateToSavedRunes = onNavigateToSavedRunes,
        onShare = {
            val shared = shareManager.shareQuoteText(
                invitation + " " +
                    "https://github.com/po4yka/runatal-android",
                "Runatal"
            )
            if (!shared) android.widget.Toast.makeText(
                context, "Cannot open sharing. Try again.", android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    )
}

@Composable
internal fun ProfileContent(
    state: ProfileUiState,
    onNavigateBack: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSavedRunes: () -> Unit,
    onShare: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        RunicTopBar(navigationIcon = {
            IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        }) { Text("Profile", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            when {
                state.isLoading -> CircularProgressIndicator()
                state.unavailable -> Text("Statistics unavailable. Retrying…")
                else -> ProfileStatistics(state)
            }
            SettingItem("Reading history", onClick = onNavigateToHistory, role = Role.Button,
                trailing = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) })
            SettingItem("Saved runes", onClick = onNavigateToSavedRunes, role = Role.Button,
                trailing = { Icon(Icons.AutoMirrored.Filled.ArrowForward, null) })
            if (!state.isLoading && !state.unavailable) {
                SettingItem("Share profile", onClick = onShare, role = Role.Button,
                    trailing = { Icon(Icons.Default.Share, null) })
            }
        }
    }
}

@Composable
private fun ProfileStatistics(state: ProfileUiState) {
    Text(if (state.streakDays == 0) "Reading activity" else "${state.streakDays}-day streak",
        style = MaterialTheme.typography.displaySmall)
    state.firstReadDate?.let { date ->
        val format = DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG)
        Text("Reading since " + date.format(format))
    }
    HorizontalDivider()
    listOf("Quotes" to state.totalQuotes, "Saved" to state.favoriteCount, "Mine" to state.createdCount)
        .forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label)
                Text(value.toString(), style = MaterialTheme.typography.titleLarge)
            }
        }
    HorizontalDivider()
}
