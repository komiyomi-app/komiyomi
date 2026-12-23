package komiyomi.extensions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.i18n.stringResource

/** One source row on the extension info page (manga and anime use the same layout). */
data class KomiExtSource(val id: Long, val title: String, val enabled: Boolean, val configurable: Boolean)

/**
 * Extension info page, Material 3 Expressive: a tinted identity card with chips, one card with
 * the sources, an incognito card, and Uninstall at the bottom. Rare actions live in the ⋮ menu.
 */
@Composable
fun KomiExtensionDetails(
    contentPadding: PaddingValues,
    icon: @Composable (Modifier) -> Unit,
    name: String,
    versionName: String,
    language: String,
    isNsfw: Boolean,
    repoName: String?,
    banner: (@Composable () -> Unit)?,
    sources: List<KomiExtSource>,
    incognito: Boolean,
    onIncognitoChange: (Boolean) -> Unit,
    onSourceClick: (Long) -> Unit,
    onSourceBrowse: (Long) -> Unit,
    onSourcePreferences: (Long) -> Unit,
    onAgeRatingClick: () -> Unit,
    onUninstall: () -> Unit,
    onUpdate: (() -> Unit)? = null,
    updating: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    ScrollbarLazyColumn(contentPadding = contentPadding) {
        if (banner != null) item { banner() }

        item(key = "identity") {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.secondaryContainer,
                contentColor = colors.onSecondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Surface(shape = RoundedCornerShape(20.dp), color = colors.surface) {
                        icon(Modifier.padding(6.dp).size(56.dp))
                    }
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            InfoChip("v$versionName")
                            InfoChip(language)
                            if (isNsfw) {
                                InfoChip(
                                    text = stringResource(MR.strings.ext_nsfw_short),
                                    container = colors.errorContainer,
                                    content = colors.onErrorContainer,
                                    onClick = onAgeRatingClick,
                                )
                            }
                        }
                        if (repoName != null) {
                            Text(
                                text = stringResource(KMR.strings.ext_from_repo, repoName),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (sources.isNotEmpty()) {
            item(key = "sources-title") {
                Text(
                    text = stringResource(KMR.strings.ext_sources_enabled, sources.count { it.enabled }, sources.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 6.dp),
                )
            }
            itemsIndexed(sources, key = { _, it -> it.id }) { index, source ->
                val first = index == 0
                val last = index == sources.lastIndex
                val shape = RoundedCornerShape(
                    topStart = if (first) 24.dp else 4.dp,
                    topEnd = if (first) 24.dp else 4.dp,
                    bottomStart = if (last) 24.dp else 4.dp,
                    bottomEnd = if (last) 24.dp else 4.dp,
                )
                Surface(
                    shape = shape,
                    color = colors.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 1.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { onSourceBrowse(source.id) }
                            .padding(start = 16.dp, end = 12.dp)
                            .height(56.dp),
                    ) {
                        Text(
                            text = source.title,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (source.configurable) {
                            IconButton(onClick = { onSourcePreferences(source.id) }) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = stringResource(MR.strings.label_settings),
                                    tint = colors.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(checked = source.enabled, onCheckedChange = { onSourceClick(source.id) })
                    }
                }
            }
        }

        item(key = "incognito") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable { onIncognitoChange(!incognito) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = colors.onSurfaceVariant)
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(MR.strings.pref_incognito_mode), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = stringResource(MR.strings.pref_incognito_mode_extension_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Switch(checked = incognito, onCheckedChange = onIncognitoChange)
                }
            }
        }

        item(key = "uninstall") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            ) {
                // Update only shows when the repo has a newer version
                if (onUpdate != null) {
                    Button(
                        onClick = onUpdate,
                        enabled = !updating,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                    ) {
                        if (updating) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                                color = LocalContentColor.current,
                            )
                        } else {
                            Icon(
                                Icons.Outlined.SystemUpdateAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(stringResource(MR.strings.ext_update), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Button(
                    onClick = onUninstall,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.errorContainer,
                        contentColor = colors.onErrorContainer,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(MR.strings.ext_uninstall), modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun InfoChip(
    text: String,
    container: Color = MaterialTheme.colorScheme.surface,
    content: Color = MaterialTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = Modifier
            .clip(CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
