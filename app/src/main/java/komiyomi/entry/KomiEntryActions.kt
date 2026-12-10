package komiyomi.entry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.tachiyomi.util.system.toast
import komiyomi.details.TitleDetailsScreen
import komiyomi.merge.MergedSettingsDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR

/**
 * Komiyomi items for the `⋮` menu of Aniyomi's anime/manga title screen (EntryToolbar):
 * "Recommendations" (K15), "Change source" (K11), "Clean title" (C26), "Edit info" (C4),
 * "Merge with…" / "Merged settings" (C1) and "Source order" (D5).
 */
@Stable
class KomiEntryActions internal constructor(
    val entryId: Long,
    val isAnime: Boolean,
    val onRecommendations: () -> Unit,
    canChangeSource: Boolean,
    /** Null hides the menu item: shown for library entries whose title has noise to strip. */
    val onCleanTitle: (() -> Unit)? = null,
    /** C1: this entry is a merged entry (source = MergedSource). */
    isMerged: Boolean = false,
) {
    internal var showChangeSource by mutableStateOf(false)
    internal var showEditInfo by mutableStateOf(false)
    internal var showMerge by mutableStateOf(false)
    internal var showMergedSettings by mutableStateOf(false)
    internal var showSourceOrder by mutableStateOf(false)

    /** C1 "Merge with…": library entries, merged or not. */
    val onMerge: (() -> Unit)? = if (canChangeSource) ({ showMerge = true }) else null

    /** C1 "Merged settings": merged entries only. */
    val onMergedSettings: (() -> Unit)? = if (isMerged) ({ showMergedSettings = true }) else null

    /** D5 "Source order": merged entries only (the only entries with more than one source). */
    val onSourceOrder: (() -> Unit)? = if (isMerged) ({ showSourceOrder = true }) else null

    /** Null hides the menu item: only library entries can be edited. */
    val onEditInfo: (() -> Unit)? = if (canChangeSource) ({ showEditInfo = true }) else null

    /** Null hides the menu item: only library entries can change source. */
    val onChangeSource: (() -> Unit)? = if (canChangeSource && !isMerged) ({ showChangeSource = true }) else null
}

@Composable
fun rememberKomiEntryActions(
    entryId: Long,
    isAnime: Boolean,
    title: String,
    canChangeSource: Boolean,
    isMerged: Boolean = false,
): KomiEntryActions {
    val navigator = LocalNavigator.currentOrThrow
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolver = remember { EntryAnilistResolver() }
    return remember(entryId, isAnime, title, canChangeSource, isMerged) {
        KomiEntryActions(
            entryId = entryId,
            isAnime = isAnime,
            onRecommendations = {
                scope.launch {
                    val anilistId = try {
                        resolver.resolve(isAnime, entryId, title)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) { "Could not find $title on AniList" }
                        null
                    }
                    if (anilistId == null) {
                        context.toast(KMR.strings.entry_recommendations_not_found)
                    } else {
                        navigator.push(TitleDetailsScreen(anilistId, isAnime, scrollToRecommendations = true))
                    }
                }
            },
            canChangeSource = canChangeSource,
            isMerged = isMerged,
            onCleanTitle = cleanTitle(title)?.takeIf { canChangeSource }?.let { cleaned ->
                {
                    scope.launch {
                        if (saveCleanTitle(entryId, isAnime, cleaned)) {
                            context.toast(KMR.strings.entry_clean_title_done)
                        }
                    }
                }
            },
        )
    }
}

/** Dialogs/sheets opened from [KomiEntryActions]. Call it inside the title screen's `Content()`. */
@Composable
fun Screen.KomiEntryOverlays(actions: KomiEntryActions) {
    if (actions.showEditInfo) {
        EditInfoDialog(
            entryId = actions.entryId,
            isAnime = actions.isAnime,
            onDismissRequest = { actions.showEditInfo = false },
        )
    }
    if (actions.showMergedSettings || actions.showSourceOrder) {
        MergedSettingsDialog(
            mergeId = actions.entryId,
            isAnime = actions.isAnime,
            sourceOrderOnly = actions.showSourceOrder,
            onDismissRequest = {
                actions.showMergedSettings = false
                actions.showSourceOrder = false
            },
        )
    }
    if (actions.showMerge) {
        ChangeSourceFlow(
            entryId = actions.entryId,
            isAnime = actions.isAnime,
            onDismiss = { actions.showMerge = false },
            merge = true,
        )
        return
    }
    if (!actions.showChangeSource) return
    ChangeSourceFlow(
        entryId = actions.entryId,
        isAnime = actions.isAnime,
        onDismiss = { actions.showChangeSource = false },
    )
}
