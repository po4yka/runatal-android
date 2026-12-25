package com.po4yka.runatal.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.po4yka.runatal.R
import com.po4yka.runatal.domain.model.RunicScript
import com.po4yka.runatal.domain.model.displayName

/** Publisher's mark, drawn separately from the glyphs in the text. */
@Composable
internal fun EditionHeader(actions: @Composable () -> Unit = {}) {
    val ink = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 12.dp).heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(23.dp, 32.dp)) {
            fun stroke(x: Int, y: Int, endX: Int, endY: Int) {
                drawLine(ink, Offset(x.dp.toPx(), y.dp.toPx()), Offset(endX.dp.toPx(), endY.dp.toPx()), 2.dp.toPx())
            }
            stroke(3, 31, 3, 3)
            stroke(3, 3, 19, 12)
            stroke(19, 12, 3, 21)
            stroke(10, 17, 21, 30)
            stroke(9, 23, 9, 29)
            stroke(9, 1, 9, 4)
        }
        Text(
            stringResource(R.string.app_name),
            modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { heading() },
            style = if (LocalDensity.current.fontScale >= 1.4f) MaterialTheme.typography.titleLarge
            else MaterialTheme.typography.displaySmall
        )
        actions()
    }
}

/** Decorative lake print. Omit it when the text needs the vertical space. */
@Composable
internal fun LakeIllustration(modifier: Modifier = Modifier) {
    val page = MaterialTheme.colorScheme.background
    val image = if (page.luminance() < 0.5f) R.drawable.lake_night else R.drawable.lake_day
    Image(
        painter = painterResource(image),
        contentDescription = null,
        modifier = modifier.fillMaxWidth().heightIn(max = 172.dp).aspectRatio(368f / 153f),
        contentScale = ContentScale.Crop
    )
}

/** Short metadata label for a page or reference group. */
@Composable
internal fun ReadingLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(LocalLocale.current.platformLocale),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.2.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Script choice shared by the reading page and the editor. */
@Composable
internal fun ScriptPicker(
    script: RunicScript,
    onSelect: (RunicScript) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onMakeDefault: ((RunicScript) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            Text(script.displayName)
            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RunicScript.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option == RunicScript.CIRTH) "Cirth · Tolkien" else option.displayName) },
                    trailingIcon = {
                        if (option == script) Icon(Icons.Default.Check, contentDescription = "Selected")
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
            if (onMakeDefault != null) {
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Make ${script.displayName} the default") }, onClick = {
                    onMakeDefault(script)
                    expanded = false
                })
            }
        }
    }
}

/** Short choices wrap when the reader increases the system text size. */
@Composable
internal fun <T> ReadingTabs(
    items: List<T>,
    current: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
    tag: (T) -> String? = { null }
) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(if (LocalDensity.current.fontScale >= 1.4f) 10.dp else 20.dp)
    ) {
        items.forEach { item ->
            val active = current == item
            val identifier = tag(item)
            Column(
                Modifier.then(if (identifier == null) Modifier else Modifier.testTag(identifier))
                    .selectable(active, role = Role.Tab) { onSelect(item) }
                    .widthIn(min = 48.dp).heightIn(min = 48.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(label(item), style = MaterialTheme.typography.labelLarge,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                HorizontalDivider(Modifier.width(32.dp).padding(top = 6.dp), thickness = 2.dp,
                    color = if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
            }
        }
    }
}
