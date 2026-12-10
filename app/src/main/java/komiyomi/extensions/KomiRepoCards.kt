package komiyomi.extensions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.settings.screen.browse.AnimeExtensionStoresScreen
import eu.kanade.presentation.more.settings.screen.browse.MangaExtensionReposScreen
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.ui.browse.anime.extension.AnimeExtensionUiModel
import eu.kanade.tachiyomi.ui.browse.anime.extension.AnimeExtensionsScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.extension.MangaExtensionUiModel
import eu.kanade.tachiyomi.ui.browse.manga.extension.MangaExtensionsScreenModel
import mihon.domain.extension.anime.interactor.GetAnimeExtensionStores
import mihon.domain.extensionrepo.manga.interactor.GetMangaExtensionRepo
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/*
 * Extensions tab (C2): your repositories as big rounded cards that scroll sideways, with a "+" card
 * at the end. Tap a card to show only that repo's extensions (tap again for all); long-press to manage.
 */

/** One repo card: [key] is the repo's URL as the extensions store it. */
data class KomiRepoCardInfo(val key: String, val name: String, val count: Int)

/** Repo of an extension, or null (e.g. untrusted or installed without repo info). */
fun MangaExtension.komiRepoKey(): String? = when (this) {
    is MangaExtension.Available -> repoUrl
    is MangaExtension.Installed -> repoUrl
    is MangaExtension.Untrusted -> null
}

fun AnimeExtension.komiRepoKey(): String? = when (this) {
    is AnimeExtension.Available -> store.indexUrl
    is AnimeExtension.Installed -> store?.indexUrl
    is AnimeExtension.Untrusted -> null
}

/** The list with only [repo]'s extensions (all when null); empty sections are dropped. */
fun MangaExtensionsScreenModel.State.komiFilterRepo(repo: String?): MangaExtensionsScreenModel.State =
    if (repo == null) {
        this
    } else {
        copy(
            items = items.mapValues { (_, list) -> list.filter { it.extension.komiRepoKey() == repo } }
                .filterValues { it.isNotEmpty() }
                .toMutableMap(),
        )
    }

fun AnimeExtensionsScreenModel.State.komiFilterRepo(repo: String?): AnimeExtensionsScreenModel.State =
    if (repo == null) {
        this
    } else {
        copy(
            items = items.mapValues { (_, list) -> list.filter { it.extension.komiRepoKey() == repo } }
                .filterValues { it.isNotEmpty() }
                .toMutableMap(),
        )
    }

@Composable
fun KomiMangaRepoCards(
    items: Map<*, List<MangaExtensionUiModel.Item>>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val navigator = LocalNavigator.currentOrThrow
    val getRepos = remember { Injekt.get<GetMangaExtensionRepo>() }
    val repos by getRepos.subscribeAll().collectAsState(emptyList())
    val counts = remember(items) {
        items.values.flatten().groupBy { it.extension.komiRepoKey() }.mapValues { (_, v) ->
            v.distinctBy { it.extension.pkgName }.size
        }
    }
    KomiRepoCardsRow(
        repos = repos.map { KomiRepoCardInfo(it.baseUrl, it.shortName ?: it.name, counts[it.baseUrl] ?: 0) },
        selected = selected,
        onSelect = onSelect,
        onAdd = { navigator.push(MangaExtensionReposScreen(komiOpenAdd = true)) },
        onManage = { navigator.push(MangaExtensionReposScreen()) },
    )
}

@Composable
fun KomiAnimeRepoCards(
    items: Map<*, List<AnimeExtensionUiModel.Item>>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val navigator = LocalNavigator.currentOrThrow
    val getStores = remember { Injekt.get<GetAnimeExtensionStores>() }
    val stores by getStores.subscribe().collectAsState(emptyList())
    val counts = remember(items) {
        items.values.flatten().groupBy { it.extension.komiRepoKey() }.mapValues { (_, v) ->
            v.distinctBy { it.extension.pkgName }.size
        }
    }
    KomiRepoCardsRow(
        repos = stores.map { KomiRepoCardInfo(it.indexUrl, it.name, counts[it.indexUrl] ?: 0) },
        selected = selected,
        onSelect = onSelect,
        onAdd = { navigator.push(AnimeExtensionStoresScreen(komiOpenAdd = true)) },
        onManage = { navigator.push(AnimeExtensionStoresScreen()) },
    )
}

@Composable
fun KomiRepoCardsRow(
    repos: List<KomiRepoCardInfo>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onAdd: () -> Unit,
    onManage: () -> Unit,
) {
    // A removed repo can't stay selected.
    LaunchedEffect(repos, selected) {
        if (selected != null && repos.isNotEmpty() && repos.none { it.key == selected }) onSelect(null)
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(repos, key = { it.key }) { repo ->
            RepoCard(
                repo = repo,
                isSelected = repo.key == selected,
                onClick = { onSelect(if (repo.key == selected) null else repo.key) },
                onLongClick = onManage,
            )
        }
        item(key = "add") { AddCard(onClick = onAdd, wide = repos.isEmpty()) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RepoCard(repo: KomiRepoCardInfo, isSelected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = if (isSelected) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier
            .width(150.dp)
            .height(88.dp)
            .clip(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { selected = isSelected },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = repo.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (isSelected) Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Text(
                text = pluralStringResource(KMR.plurals.repo_extension_count, repo.count, repo.count),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun AddCard(onClick: () -> Unit, wide: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier
            .width(if (wide) 220.dp else 88.dp)
            .height(88.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(12.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null)
            Text(
                text = stringResource(if (wide) KMR.strings.repo_add_first else KMR.strings.repo_add),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    }
}
