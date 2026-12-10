package komiyomi.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import komiyomi.ui.rememberKomiHaptics
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import tachiyomi.domain.category.anime.interactor.SetSortModeForAnimeCategory
import tachiyomi.domain.category.manga.interactor.SetSortModeForMangaCategory
import tachiyomi.domain.library.anime.model.AnimeLibrarySort
import tachiyomi.domain.library.manga.model.MangaLibrarySort
import tachiyomi.i18n.MR
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** One title on the Reorder screen. [cover] is anything Coil can load (the entry itself works). */
data class KomiReorderItem(val id: Long, val title: String, val cover: Any?)

/**
 * C19 drag-and-drop library order: drag titles of one category by their handle, then Save.
 * Saving stores the order ([KomiLibraryOrder]) and switches the category to "Custom order".
 */
class KomiReorderLibraryScreen(
    private val isManga: Boolean,
    private val categoryId: Long?,
    private val items: List<KomiReorderItem>,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val order = remember {
            val positions = KomiLibraryOrder.positions(isManga)
            mutableStateListOf<KomiReorderItem>().apply {
                // Start from the saved custom order; new titles go last, A–Z
                addAll(items.sortedWith(compareBy({ positions[it.id] ?: Int.MAX_VALUE }, { it.title.lowercase() })))
            }
        }
        val listState = rememberLazyListState()

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.library_reorder),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(MR.strings.action_save)) },
                    icon = { Icon(Icons.Outlined.Check, contentDescription = null) },
                    onClick = {
                        scope.launch {
                            KomiLibraryOrder.save(isManga, order.map { it.id })
                            if (isManga) {
                                Injekt.get<SetSortModeForMangaCategory>().await(
                                    categoryId,
                                    MangaLibrarySort.Type.Custom,
                                    MangaLibrarySort.Direction.Ascending,
                                )
                            } else {
                                Injekt.get<SetSortModeForAnimeCategory>().await(
                                    categoryId,
                                    AnimeLibrarySort.Type.Custom,
                                    AnimeLibrarySort.Direction.Ascending,
                                )
                            }
                            navigator.pop()
                        }
                    },
                )
            },
        ) { paddingValues ->
            val haptics = rememberKomiHaptics()
            val reorderState = rememberReorderableLazyListState(listState, paddingValues) { from, to ->
                haptics.tick()
                // from/to count the hint row (index 0), so shift by one
                val fromIndex = from.index - 1
                val toIndex = to.index - 1
                if (fromIndex in order.indices && toIndex in order.indices) {
                    order.add(toIndex, order.removeAt(fromIndex))
                }
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = paddingValues.calculateTopPadding(),
                    bottom = paddingValues.calculateBottomPadding() + 96.dp,
                ),
            ) {
                item(key = "hint") {
                    Text(
                        text = stringResource(KMR.strings.library_reorder_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(order, key = { it.id }) { item ->
                    ReorderableItem(reorderState, key = item.id) { dragging ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (dragging) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            shadowElevation = if (dragging) 6.dp else 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp),
                            ) {
                                AsyncImage(
                                    model = item.cover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .height(56.dp)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 12.dp),
                                )
                                Icon(
                                    Icons.Outlined.DragHandle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .draggableHandle(onDragStarted = { haptics.longPress() })
                                        .padding(8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
