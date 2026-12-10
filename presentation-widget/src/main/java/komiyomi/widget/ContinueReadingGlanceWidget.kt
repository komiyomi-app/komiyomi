package komiyomi.widget

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import coil3.annotation.ExperimentalCoilApi
import coil3.asDrawable
import coil3.executeBlocking
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.transform.RoundedCornersTransformation
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.util.system.dpToPx
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.map
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.i18n.komiyomi.KMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.widget.R
import tachiyomi.presentation.widget.components.manga.LockedMangaWidget
import tachiyomi.presentation.widget.util.appWidgetBackgroundRadius
import tachiyomi.presentation.widget.util.appWidgetInnerRadius
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Manga twin of ContinueWatchingGlanceWidget (D3): the last few manga from history and their next chapter.
 * Tapping a row opens the title. Pattern copied from BaseAnimeUpdatesGridGlanceWidget.
 */
class ContinueReadingGlanceWidget(
    private val context: Context = Injekt.get<Application>(),
    private val getHistory: GetMangaHistory = Injekt.get(),
    private val getNextChapters: GetNextChapters = Injekt.get(),
    private val preferences: SecurityPreferences = Injekt.get(),
) : GlanceAppWidget() {

    override val sizeMode = SizeMode.Exact

    @SuppressLint("RestrictedApi")
    private val foreground = ColorProvider(R.color.appwidget_on_secondary_container)
    private val background = ImageProvider(R.drawable.appwidget_background)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val locked = preferences.useAuthenticator().get()
        val containerModifier = GlanceModifier
            .fillMaxSize()
            .background(background)
            .appWidgetBackground()
            .padding(8.dp)
            .appWidgetBackgroundRadius()

        // How many rows fit in the biggest placed copy of this widget.
        val manager = GlanceAppWidgetManager(context)
        val maxHeight = manager.getGlanceIds(javaClass)
            .flatMap { manager.getAppWidgetSizes(it) }
            .maxOfOrNull { it.height.value } ?: 0f
        val rowCount = ((maxHeight - 16f) / ROW_HEIGHT_DP).toInt().coerceIn(1, MAX_ROWS)

        provideContent {
            if (locked) {
                LockedMangaWidget(foreground = foreground, modifier = containerModifier)
                return@provideContent
            }
            val flow = remember {
                getHistory.subscribe("").map { it.prepareData(rowCount) }
            }
            val data by flow.collectAsState(initial = null)
            ContinueReadingContent(data, foreground, containerModifier)
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private suspend fun List<MangaHistoryWithRelations>.prepareData(rowCount: Int): ImmutableList<Item> {
        val widthPx = COVER_WIDTH_DP.dpToPx
        val heightPx = COVER_HEIGHT_DP.dpToPx
        val roundPx = context.resources.getDimension(R.dimen.appwidget_inner_radius)
        return withIOContext {
            this@prepareData
                .sortedByDescending { it.readAt?.time ?: 0L }
                .distinctBy { it.mangaId }
                .take(rowCount)
                .map { history ->
                    val next = getNextChapters.await(history.mangaId, history.chapterId).firstOrNull()
                    val request = ImageRequest.Builder(context)
                        .data(history.coverData)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .precision(Precision.EXACT)
                        .size(widthPx, heightPx)
                        .scale(Scale.FILL)
                        .let {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                it.transformations(RoundedCornersTransformation(roundPx))
                            } else {
                                it
                            }
                        }
                        .build()
                    val bitmap = context.imageLoader.executeBlocking(request)
                        .image
                        ?.asDrawable(context.resources)
                        ?.toBitmap()
                    Item(
                        mangaId = history.mangaId,
                        title = history.title,
                        nextChapter = next?.chapterNumber?.let(::formatChapter),
                        cover = bitmap,
                    )
                }
                .toImmutableList()
        }
    }

    data class Item(val mangaId: Long, val title: String, val nextChapter: String?, val cover: Bitmap?)

    companion object {
        private const val MAX_ROWS = 6
        private const val ROW_HEIGHT_DP = 64f
        private const val COVER_WIDTH_DP = 36
        private const val COVER_HEIGHT_DP = 54

        fun formatChapter(number: Double): String =
            if (number % 1.0 == 0.0) number.toLong().toString() else number.toString()
    }
}

class ContinueReadingGlanceReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget
        get() = ContinueReadingGlanceWidget()
}

@Composable
private fun ContinueReadingContent(
    data: ImmutableList<ContinueReadingGlanceWidget.Item>?,
    contentColor: ColorProvider,
    modifier: GlanceModifier,
) {
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        when {
            data == null -> CircularProgressIndicator(color = contentColor)
            data.isEmpty() -> Text(
                text = stringResource(KMR.strings.widget_continue_reading_empty),
                style = TextStyle(color = contentColor),
            )
            else -> Column(modifier = GlanceModifier.fillMaxSize()) {
                data.forEach { row -> ContinueReadingRow(row, contentColor) }
            }
        }
    }
}

@Composable
private fun ContinueReadingRow(row: ContinueReadingGlanceWidget.Item, contentColor: ColorProvider) {
    val intent = Intent(LocalContext.current, Class.forName(Constants.MAIN_ACTIVITY)).apply {
        action = Constants.SHORTCUT_MANGA
        putExtra(Constants.MANGA_EXTRA, row.mangaId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // https://issuetracker.google.com/issues/238793260
        addCategory(row.mangaId.toString())
    }
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(actionStartActivity(intent)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            provider = row.cover?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.appwidget_cover_error),
            contentDescription = null,
            modifier = GlanceModifier.size(width = 36.dp, height = 54.dp).appWidgetInnerRadius(),
            contentScale = androidx.glance.layout.ContentScale.Crop,
        )
        Spacer(modifier = GlanceModifier.width(8.dp))
        Column {
            Text(
                text = row.title,
                maxLines = 1,
                style = TextStyle(color = contentColor, fontWeight = FontWeight.Medium, fontSize = 14.sp),
            )
            Text(
                text = row.nextChapter
                    ?.let { stringResource(KMR.strings.widget_next_chapter, it) }
                    ?: stringResource(KMR.strings.widget_all_caught_up),
                maxLines = 1,
                style = TextStyle(color = contentColor, fontSize = 12.sp),
            )
        }
    }
}
