package komiyomi.extensions

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.browse.AnimeExtensionStoresScreen
import eu.kanade.presentation.more.settings.screen.browse.MangaExtensionReposScreen
import eu.kanade.presentation.util.Screen
import komiyomi.ui.CookieShape
import kotlinx.coroutines.launch
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

/**
 * Generic "How to add a repository" guide. Never names or links a specific repository.
 * 4B: a swipe story, one picture and one line per step; the long text hides under "Details".
 *
 * @param isManga which repository list "Open repositories" goes to.
 * @param backToLabel if set (e.g. a title name when pushed from a title screen),
 *   shows a "Back to …" button that returns to the previous screen.
 */
class RepoGuideScreen(
    private val isManga: Boolean = false,
    private val backToLabel: String? = null,
) : Screen() {

    private class Page(
        val icon: ImageVector,
        val badge: ImageVector,
        val title: StringResource,
        val summary: StringResource,
        val details: List<StringResource>,
    )

    private val pages = listOf(
        Page(
            Icons.Outlined.Extension,
            Icons.Outlined.Public,
            KMR.strings.repo_guide_p0_title,
            KMR.strings.repo_guide_p0_summary,
            listOf(KMR.strings.repo_guide_intro, KMR.strings.repo_guide_what_body),
        ),
        Page(
            Icons.Outlined.Link,
            Icons.Outlined.ContentCopy,
            KMR.strings.repo_guide_p1_title,
            KMR.strings.repo_guide_p1_summary,
            listOf(KMR.strings.repo_guide_step1_body),
        ),
        Page(
            Icons.Outlined.AddLink,
            Icons.Outlined.ContentPaste,
            KMR.strings.repo_guide_p2_title,
            KMR.strings.repo_guide_p2_summary,
            listOf(KMR.strings.repo_guide_step2_body),
        ),
        Page(
            Icons.Outlined.Extension,
            Icons.Outlined.Download,
            KMR.strings.repo_guide_p3_title,
            KMR.strings.repo_guide_p3_summary,
            listOf(KMR.strings.repo_guide_step3_body),
        ),
    )

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val pagerState = rememberPagerState { pages.size }
        val scope = rememberCoroutineScope()
        val isLast = pagerState.currentPage == pages.lastIndex

        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(KMR.strings.repo_guide_title),
                    navigateUp = navigator::pop,
                )
            },
        ) { contentPadding ->
            Column(
                modifier = Modifier
                    .padding(contentPadding)
                    .fillMaxSize(),
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f),
                ) { index ->
                    PageContent(pages[index], index)
                }
                PageDots(pages.size, pagerState.currentPage, Modifier.align(Alignment.CenterHorizontally))
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (pagerState.currentPage > 0) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                },
                                modifier = Modifier.height(56.dp),
                            ) {
                                Text(stringResource(KMR.strings.repo_guide_previous))
                            }
                        }
                        Button(
                            onClick = {
                                if (isLast) {
                                    navigator.push(
                                        if (isManga) MangaExtensionReposScreen() else AnimeExtensionStoresScreen(),
                                    )
                                } else {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (isLast) KMR.strings.repo_guide_open_repos else KMR.strings.repo_guide_next,
                                ),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    if (backToLabel != null) {
                        OutlinedButton(
                            onClick = navigator::pop,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(KMR.strings.repo_guide_back_to, backToLabel))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PageContent(page: Page, index: Int) {
        var showDetails by rememberSaveable(index) { mutableStateOf(false) }
        val rotation by animateFloatAsState(if (showDetails) 180f else 0f, label = "chevron")
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Picture(page.icon, page.badge)
            Text(
                text = stringResource(KMR.strings.repo_guide_step_of, index + 1, pages.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = stringResource(page.title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = stringResource(page.summary),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDetails = !showDetails }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Text(
                            stringResource(KMR.strings.repo_guide_details),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.rotate(rotation))
                    }
                    AnimatedVisibility(visible = showDetails) {
                        Column(
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            page.details.forEach {
                                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    /** A big icon in a round badge on a coloured panel, with a small cookie-shaped badge. */
    @Composable
    private fun Picture(icon: ImageVector, badge: ImageVector) {
        val colors = MaterialTheme.colorScheme
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(colors.primaryContainer),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(128.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
            ) {
                Icon(icon, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(64.dp))
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(x = 58.dp, y = (-50).dp)
                    .size(56.dp)
                    .clip(CookieShape())
                    .background(colors.tertiaryContainer),
            ) {
                Icon(badge, contentDescription = null, tint = colors.onTertiaryContainer)
            }
        }
    }

    @Composable
    private fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.padding(top = 8.dp)) {
            repeat(count) { index ->
                val width by animateDpAsState(if (index == current) 24.dp else 8.dp, label = "dotWidth")
                val color by animateColorAsState(
                    if (index ==
                        current
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "dotColor",
                )
                Spacer(
                    Modifier
                        .width(width)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(color),
                )
            }
        }
    }
}
