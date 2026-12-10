package komiyomi.entry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen

/**
 * Library multi-select → ⋮ → Change source: runs the one-title Change source flow for each
 * selected title in turn ("2 of 5" on the sheet). Closing a sheet skips that title.
 * [onFinished] gets how many were moved.
 */
@Composable
internal fun Screen.KomiBulkChangeSource(
    entryIds: List<Long>,
    isAnime: Boolean,
    onFinished: (moved: Int) -> Unit,
) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var moved by rememberSaveable { mutableIntStateOf(0) }
    val entryId = entryIds.getOrNull(index)
    if (entryId == null) {
        LaunchedEffect(Unit) { onFinished(moved) }
        return
    }
    key(entryId) {
        ChangeSourceFlow(
            entryId = entryId,
            isAnime = isAnime,
            onDismiss = { index++ },
            onMigrated = {
                moved++
                index++
            },
            progressLabel = "${index + 1} / ${entryIds.size}",
        )
    }
}
