package komiyomi.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import komiyomi.ui.CookieShape
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * 3A: the storage step as a picture, a folder map and two choices.
 * The automatic folder is set up as soon as the step opens; "Custom folder" opens the picker.
 * "How this works" opens a short guide sheet (no web links).
 */
@Composable
internal fun KomiStorageStepContent(
    locationText: String,
    isSet: Boolean,
    isDefault: Boolean,
    customText: String,
    onUseDefault: () -> Unit,
    onPickCustom: () -> Unit,
) {
    var showGuide by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FolderPicture()
        Text(
            text = stringResource(KMR.strings.storage_headline),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = stringResource(KMR.strings.storage_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        FolderMap()
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (isSet) colors.secondaryContainer else colors.errorContainer,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = if (isSet) Icons.Filled.CheckCircle else Icons.Outlined.FolderOff,
                    contentDescription = null,
                    tint = if (isSet) colors.onSecondaryContainer else colors.onErrorContainer,
                )
                Text(
                    locationText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSet) colors.onSecondaryContainer else colors.onErrorContainer,
                )
            }
        }
        ChoiceCard(
            icon = Icons.Outlined.AutoAwesome,
            title = stringResource(KMR.strings.storage_choice_auto_title),
            body = stringResource(KMR.strings.storage_choice_auto_body),
            selected = isDefault,
            onClick = onUseDefault,
        )
        ChoiceCard(
            icon = Icons.Outlined.CreateNewFolder,
            title = customText,
            body = stringResource(KMR.strings.storage_choice_custom_body),
            selected = isSet && !isDefault,
            onClick = onPickCustom,
        )
        TextButton(onClick = { showGuide = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.HelpOutline, contentDescription = null)
            Text(stringResource(KMR.strings.storage_how_it_works), modifier = Modifier.padding(start = 8.dp))
        }
    }

    if (showGuide) {
        StorageGuideSheet(
            onDismiss = { showGuide = false },
        )
    }
}

/** A selectable card with a radio button: the automatic folder or a custom one. */
@Composable
private fun ChoiceCard(
    icon: ImageVector,
    title: String,
    body: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, colors.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) colors.onPrimaryContainer else colors.primary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}

/** A small folder tree: what the Komiyomi folder holds. Drawn from icons so it follows the theme. */
@Composable
private fun FolderMap() {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Folder, contentDescription = null, tint = colors.primary)
                Text(
                    stringResource(KMR.strings.storage_map_root),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            FolderMapRow(
                Icons.Outlined.Download,
                colors.tertiaryContainer,
                colors.onTertiaryContainer,
                KMR.strings.storage_map_downloads,
            )
            FolderMapRow(
                Icons.Outlined.History,
                colors.secondaryContainer,
                colors.onSecondaryContainer,
                KMR.strings.storage_map_backups,
            )
            FolderMapRow(
                Icons.Outlined.Inventory2,
                colors.primaryContainer,
                colors.onPrimaryContainer,
                KMR.strings.storage_map_local,
                last = true,
            )
        }
    }
}

@Composable
private fun FolderMapRow(
    icon: ImageVector,
    container: Color,
    content: Color,
    label: StringResource,
    last: Boolean = false,
) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Tree connector: "├─" or "└─"
        Box(modifier = Modifier.size(width = 28.dp, height = 36.dp)) {
            Box(
                modifier = Modifier
                    .padding(start = 11.dp)
                    .size(width = 2.dp, height = if (last) 18.dp else 36.dp)
                    .background(line),
            )
            Box(
                modifier = Modifier
                    .padding(start = 11.dp, top = 17.dp)
                    .size(width = 14.dp, height = 2.dp)
                    .background(line),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(container),
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** A big folder with a download badge, drawn from icons so it follows the theme colours. */
@Composable
private fun FolderPicture() {
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.primaryContainer),
    ) {
        Icon(
            imageVector = Icons.Filled.Folder,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(96.dp),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(x = 44.dp, y = (-34).dp)
                .size(44.dp)
                .clip(CookieShape())
                .background(colors.tertiaryContainer),
        ) {
            Icon(Icons.Outlined.Download, contentDescription = null, tint = colors.onTertiaryContainer)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StorageGuideSheet(onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(MR.strings.onboarding_storage_help_action),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
            )
            GuideRow(
                Icons.Outlined.CreateNewFolder,
                colors.primaryContainer,
                colors.onPrimaryContainer,
                stringResource(KMR.strings.storage_guide_new_title),
                stringResource(KMR.strings.storage_guide_new_body),
            )
            GuideRow(
                Icons.Outlined.Inventory2,
                colors.tertiaryContainer,
                colors.onTertiaryContainer,
                stringResource(KMR.strings.storage_guide_all_title),
                stringResource(KMR.strings.storage_guide_all_body),
            )
            GuideRow(
                Icons.Outlined.History,
                colors.secondaryContainer,
                colors.onSecondaryContainer,
                stringResource(KMR.strings.storage_guide_move_title),
                stringResource(KMR.strings.storage_guide_move_body),
            )
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(stringResource(KMR.strings.storage_guide_got_it))
            }
        }
    }
}

@Composable
private fun GuideRow(icon: ImageVector, container: Color, content: Color, title: String, body: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(container),
        ) {
            Icon(icon, contentDescription = null, tint = content)
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
