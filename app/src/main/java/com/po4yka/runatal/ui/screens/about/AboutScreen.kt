package com.po4yka.runatal.ui.screens.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.po4yka.runatal.BuildConfig
import com.po4yka.runatal.ui.components.EditionHeader
import com.po4yka.runatal.ui.components.RunicArticleLinkCard
import com.po4yka.runatal.ui.components.RunicTopBar
import com.po4yka.runatal.ui.components.RunicTopBarActionStyle
import com.po4yka.runatal.ui.components.RunicTopBarIconAction

@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val versionName = remember { BuildConfig.VERSION_NAME }
    val versionCode = remember { BuildConfig.VERSION_CODE }
    var showSourceAddress by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            AboutTopBar(onNavigateBack = onNavigateBack)
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AboutHeader(
                versionName = versionName,
                versionCode = versionCode
            )

            RunicArticleLinkCard(
                title = "Source code",
                description = SOURCE_URL.removePrefix("https://"),
                trailingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                onClick = { showSourceAddress = !openSourceRepository(context) }
            )
            if (showSourceAddress) {
                Text("Cannot open the link. Copy this address to a browser.")
                SelectionContainer { Text(SOURCE_URL) }
            }

            PrivacyPolicy()

            Text("Open source licenses", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() })
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LICENSES.forEach { license ->
                    LicenseItem(license)
                }
            }

            Text("Thanks to the contributors and translators who help maintain Runatal.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private const val SOURCE_URL = "https://github.com/po4yka/runatal-android"

/** Let the user copy the URL if a browser is unavailable or blocked. */
internal fun openSourceRepository(context: Context): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, SOURCE_URL.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
private fun PrivacyPolicy() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RunicArticleLinkCard(
        title = "Privacy Policy",
        description = if (expanded) "Hide policy" else "Read on this device",
        trailingIcon = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
        onClick = { expanded = !expanded }
    )
    if (expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Runatal works offline. It stores your quotes, translations, favorites, reading history, " +
                    "search filters and settings on this device. It does not send them to a Runatal server."
            )
            Text(
                text = "Android may back up your database and settings or transfer them to another device. " +
                    "You can manage backups in Android settings."
            )
            Text(
                text = "Widgets and notifications can show quotes outside the app. Copy puts text on the system " +
                    "clipboard. Share gives the app you choose access to the text or image. " +
                    "Runatal keeps exported images in its temporary cache."
            )
            Text(
                text = "Empty Trash permanently deletes quotes in the trash. Clear app storage in Android " +
                    "settings to remove all local data. This does not remove copies you shared or backed up."
            )
        }
    }
}

@Composable
private fun AboutTopBar(onNavigateBack: () -> Unit) {
    RunicTopBar(
        navigationIcon = {
            RunicTopBarIconAction(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onNavigateBack,
                style = RunicTopBarActionStyle.Plain
            )
        },
        titleContent = {
            Text(
                text = "About",
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    )
}

@Composable
private fun AboutHeader(versionName: String, versionCode: Int) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EditionHeader()
        Text("Version $versionName · Build $versionCode", style = MaterialTheme.typography.labelMedium)
        Text("Read quotes in Elder Futhark, Younger Futhark or Tolkien’s Cirth. " +
            "A transliteration changes the writing system and keeps the original language.")
        HorizontalDivider()
    }
}

@Composable
private fun LicenseItem(license: LicenseEntry) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(license.name, style = MaterialTheme.typography.titleMedium)
        Text(license.description, style = MaterialTheme.typography.bodyMedium)
        Text(listOfNotNull(license.version, license.license).joinToString(" · "),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

private data class LicenseEntry(
    val name: String,
    val version: String? = null,
    val description: String,
    val license: String
)

private val LICENSES = listOf(
    LicenseEntry(
        name = "Material Design 3",
        description = "Google's design system for Android",
        license = "Apache-2.0"
    ),
    LicenseEntry(name = "Roboto Flex", description = "Interface text", license = "OFL-1.1"),
    LicenseEntry(name = "BabelStone Runic", description = "Futhark glyphs", license = "OFL-1.1"),
    LicenseEntry(name = "BabelStone Runic Ruled", description = "Ruled Futhark glyphs", license = "OFL-1.1"),
    LicenseEntry(name = "Fairfax HD Cirth", description = "Cirth glyphs", license = "OFL-1.1"),
    LicenseEntry(
        name = "Noto Sans Runic",
        version = "2.002",
        description = "Unicode runic glyph font by Google Fonts",
        license = "OFL-1.1"
    ),
    LicenseEntry(
        name = "Kotlin Coroutines",
        version = BuildConfig.COROUTINES_VERSION,
        description = "Asynchronous programming framework",
        license = "Apache-2.0"
    ),
    LicenseEntry(
        name = "Jetpack Compose",
        description = "Modern Android UI toolkit",
        license = "Apache-2.0"
    ),
    LicenseEntry(
        name = "Room Database",
        version = BuildConfig.ROOM_VERSION,
        description = "SQLite object mapping library",
        license = "Apache-2.0"
    ),
    LicenseEntry(
        name = "DataStore",
        version = BuildConfig.DATASTORE_VERSION,
        description = "Preferences and proto storage",
        license = "Apache-2.0"
    ),
    LicenseEntry(
        name = "Hilt",
        version = BuildConfig.HILT_VERSION,
        description = "Dependency injection for Android",
        license = "Apache-2.0"
    )
)
