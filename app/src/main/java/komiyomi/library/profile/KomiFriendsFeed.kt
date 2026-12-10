package komiyomi.library.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistInterceptor
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.jsonMime
import komiyomi.details.TitleDetailsScreen
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import logcat.LogPriority
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** What the people you follow on AniList watched and read lately. Read-only; tap opens the title. */
class KomiFriendsFeedScreen : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val anilist = remember { Injekt.get<TrackerManager>().aniList }
        var items by remember { mutableStateOf<List<FeedActivity>?>(null) }
        var failed by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            if (!anilist.isLoggedIn) return@LaunchedEffect
            try {
                items = KomiFriendsFeed.load(anilist)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Friends feed failed" }
                failed = true
            }
        }

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(KMR.strings.friends_title),
                    navigateUp = navigator::pop,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { padding ->
            val list = items
            when {
                !anilist.isLoggedIn -> EmptyScreen(KMR.strings.stats_need_login, modifier = Modifier.padding(padding))
                failed -> EmptyScreen(KMR.strings.catalog_error_generic, modifier = Modifier.padding(padding))
                list == null -> Row(
                    modifier = Modifier.padding(padding).fillMaxWidth().padding(top = 64.dp),
                    horizontalArrangement = Arrangement.Center,
                ) { LoadingIndicator() }
                list.isEmpty() -> EmptyScreen(KMR.strings.friends_empty, modifier = Modifier.padding(padding))
                else -> LazyColumn(contentPadding = padding) {
                    items(list, key = { it.id }) { activity ->
                        FeedRow(activity) {
                            navigator.push(
                                TitleDetailsScreen(
                                    id = activity.mediaId,
                                    isAnime = !activity.isManga,
                                    trackerId = TrackerManager.ANILIST,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedRow(activity: FeedActivity, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = activity.avatar,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(CircleShape),
        )
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        ) {
            Text(
                text = activity.user,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = activity.summary,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = relativeTimeSpanString(activity.createdAt * 1000),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AsyncImage(
            model = activity.cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(width = 44.dp, height = 64.dp).clip(RoundedCornerShape(8.dp)),
        )
    }
}

data class FeedActivity(
    val id: Long,
    val user: String,
    val avatar: String?,
    /** e.g. "watched episode 3 - 5 of Frieren". */
    val summary: String,
    val createdAt: Long,
    val mediaId: Long,
    val isManga: Boolean,
    val cover: String?,
)

object KomiFriendsFeed {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun load(tracker: Anilist): List<FeedActivity> = withIOContext {
        val client = Injekt.get<NetworkHelper>().client.newBuilder()
            .addInterceptor(AnilistInterceptor(tracker, tracker.getPassword()))
            .build()
        val body = buildJsonObject { put("query", QUERY) }
        val page = client.newCall(POST("https://graphql.anilist.co/", body = body.toString().toRequestBody(jsonMime)))
            .await()
            .use { response ->
                if (!response.isSuccessful) throw HttpException(response.code)
                json.decodeFromString<Response>(response.body.string()).data.Page
            }
        page.activities.mapNotNull { a ->
            val media = a.media ?: return@mapNotNull null
            val user = a.user ?: return@mapNotNull null
            val title = media.title.userPreferred.orEmpty()
            val action = listOfNotNull(a.status, a.progress).joinToString(" ")
            FeedActivity(
                id = a.id,
                user = user.name,
                avatar = user.avatar?.medium,
                summary = if (a.progress != null) "$action of $title" else "$action $title",
                createdAt = a.createdAt,
                mediaId = media.id,
                isManga = media.type == "MANGA",
                cover = media.coverImage?.medium,
            )
        }
    }

    private const val QUERY = """
        query {
          Page(perPage: 40) {
            activities(isFollowing: true, type_in: [ANIME_LIST, MANGA_LIST], sort: ID_DESC) {
              ... on ListActivity {
                id
                status
                progress
                createdAt
                user { name avatar { medium } }
                media { id type title { userPreferred } coverImage { medium } }
              }
            }
          }
        }
    """

    @Serializable private data class Response(val data: Data)

    @Serializable private data class Data(val Page: PageData)

    @Serializable private data class PageData(val activities: List<Activity> = emptyList())

    @Serializable private data class Activity(
        val id: Long = 0,
        val status: String? = null,
        val progress: String? = null,
        val createdAt: Long = 0,
        val user: User? = null,
        val media: Media? = null,
    )

    @Serializable private data class User(val name: String, val avatar: Image? = null)

    @Serializable private data class Media(
        val id: Long,
        val type: String? = null,
        val title: Title = Title(),
        val coverImage: Image? = null,
    )

    @Serializable private data class Title(val userPreferred: String? = null)

    @Serializable private data class Image(val medium: String? = null)
}
