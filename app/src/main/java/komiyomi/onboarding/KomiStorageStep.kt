package komiyomi.onboarding

import androidx.compose.foundation.background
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
import komiyomi.ui.CookieShape
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/**
 * 3A: the storage step as a picture, one status row and a big button.
 * "How this works" opens a short guide sheet (no web links).
 */
@Composable
internal fun KomiStorageStepContent(
    locationText: String,
    isSet: Boolean,
    actionText: String,
    onAction: () -> Unit,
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
        Button(
            onClick = onAction,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            Icon(Icons.Outlined.CreateNewFolder, contentDescription = null)
            Text(actionText, modifier = Modifier.padding(start = 8.dp))
        }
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
