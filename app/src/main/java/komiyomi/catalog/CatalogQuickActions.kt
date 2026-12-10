package komiyomi.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.share.KomiShareCard
import komiyomi.ui.KomiBottomSheet
import komiyomi.ui.rememberKomiHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource

/** The tracker page of a title in a cover row. */
fun CatalogMedia.trackerUrl(): String {
    val type = if (isManga) "manga" else "anime"
    return if (trackerId == CatalogProvider.MAL) "https://myanimelist.net/$type/$id" else "https://anilist.co/$type/$id"
}

/**
 * Long-press a cover (Discover, Search) for quick actions without opening the title page:
 * Plan to watch/read on the tracker (when logged in), open on the tracker, share as a picture or link.
 * [content] gets the long-press handler to pass to the covers.
 */
@Composable
fun CatalogQuickActionsHost(content: @Composable (onLongClick: (CatalogMedia) -> Unit) -> Unit) {
    var selected by remember { mutableStateOf<CatalogMedia?>(null) }
    val haptics = rememberKomiHaptics()
    // Outlives the sheet, so work started from it isn't cancelled when it closes
    val scope = rememberCoroutineScope()
    content { media ->
        haptics.longPress()
        selected = media
    }
    selected?.let { media ->
        CatalogQuickActionsSheet(media = media, scope = scope, onDismissRequest = { selected = null })
    }
}

@Composable
private fun CatalogQuickActionsSheet(media: CatalogMedia, scope: CoroutineScope, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberKomiHaptics()
    val provider = remember(media.trackerId) { CatalogProvider.forTracker(media.trackerId) }
    val url = media.trackerUrl()

    KomiBottomSheet(onDismissRequest = onDismissRequest) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            AsyncImage(
                model = media.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .height(72.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Text(
                text = media.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        if (provider.canEditUserEntry) {
            val planText = stringResource(if (media.isManga) MR.strings.plan_to_read else AYMR.strings.plan_to_watch)
            val doneText = stringResource(KMR.strings.quick_added_to_plan, planText)
            val failText = stringResource(KMR.strings.catalog_error_generic)
            Action(Icons.Outlined.BookmarkAdd, planText) {
                scope.launch {
                    val ok = runCatching {
                        withIOContext {
                            val existing = provider.userEntry(media.id, media.isManga)
                            // Don't overwrite a title the user already has on their list
                            if (existing == null) {
                                komiyomi.tracking.KomiPendingEdits.save(
                                    media.trackerId,
                                    media.id,
                                    media.isManga,
                                    CatalogUserEntry("PLANNING", 0, null),
                                )
                            }
                        }
                    }.isSuccess
                    if (ok) haptics.confirm()
                    context.toast(if (ok) doneText else failText)
                }
                onDismissRequest()
            }
        }
        Action(
            Icons.Outlined.Public,
            stringResource(
                if (media.trackerId ==
                    CatalogProvider.MAL
                ) {
                    KMR.strings.details_open_on_mal
                } else {
                    KMR.strings.details_open_on_anilist
                },
            ),
        ) {
            context.openInBrowser(url)
            onDismissRequest()
        }
        Action(Icons.Outlined.Image, stringResource(KMR.strings.share_as_image)) {
            scope.launch {
                KomiShareCard.share(
                    context,
                    KomiShareCard.Info(media.title, media.coverUrl, media.isManga, media.score, url = url),
                )
            }
            onDismissRequest()
        }
        Action(Icons.Outlined.Share, stringResource(KMR.strings.share_link)) {
            context.startActivity(url.toUri().toShareIntent(context, type = "text/plain"))
            onDismissRequest()
        }
    }
}

@Composable
private fun Action(icon: ImageVector, text: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(text) },
        leadingContent = { Icon(icon, contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    )
}
