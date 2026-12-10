package komiyomi.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.ui.main.MainActivity
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/** The Anime | Manga segmented switch used on Discover, Library and Search. */
@Composable
fun AnimeMangaSwitch(
    isManga: Boolean,
    onChange: (isManga: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 7A: connected button group; the selected half turns into a full pill with a check.
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        GroupButton(stringResource(KMR.strings.switch_anime), selected = !isManga) { onChange(false) }
        GroupButton(stringResource(KMR.strings.switch_manga), selected = isManga) { onChange(true) }
    }
}

@Composable
private fun RowScope.GroupButton(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val corner by animateDpAsState(if (selected) 24.dp else 12.dp, label = "corner")
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(corner),
        color = if (selected) colors.primary else colors.surfaceContainerHigh,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        modifier = Modifier
            .weight(1f)
            .height(44.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Connected pill tabs (e.g. Filter / Sort / Display in sheets); the selected one is a full pill. */
@Composable
fun KomiPillTabs(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        titles.forEachIndexed { index, title ->
            GroupButton(title, selected = index == selectedIndex) { onSelect(index) }
        }
    }
}

/** 7A: big, heavy title for the main tabs' top bars. */
@Composable
fun KomiTabTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Black,
        maxLines = 1,
    )
}

/** 7A: filled pill text field colours (no underline). Use with shape = CircleShape. */
@Composable
fun komiPillFieldColors(): TextFieldColors {
    val container = MaterialTheme.colorScheme.surfaceContainerHighest
    return TextFieldDefaults.colors(
        focusedContainerColor = container,
        unfocusedContainerColor = container,
        disabledContainerColor = container,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )
}

/** Friendly "coming soon" empty state. */
@Composable
fun ComingSoon(
    icon: ImageVector,
    message: StringResource,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(KMR.strings.coming_soon_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** A placeholder tab: top bar, Anime | Manga switch and a "coming soon" message. */
@Composable
fun PlaceholderTabContent(
    title: StringResource,
    icon: ImageVector,
    message: StringResource,
) {
    var isManga by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { AppBar(title = stringResource(title)) },
    ) { contentPadding ->
        Column(modifier = Modifier.padding(contentPadding)) {
            AnimeMangaSwitch(isManga = isManga, onChange = { isManga = it })
            ComingSoon(icon = icon, message = message)
        }
    }
    MarkAppReady()
}

/** Hides the splash screen. Every tab that can be the first screen must call this. */
@Composable
fun MarkAppReady() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        (context as? MainActivity)?.ready = true
    }
}

/** Soft count pill (e.g. how many library titles use a source). */
@Composable
fun KomiCountPill(count: Long, modifier: Modifier = Modifier) {
    Text(
        text = "$count",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
