package komiyomi.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.drawable.toBitmap
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Scale
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.flow.first
import logcat.LogPriority
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.history.manga.repository.MangaHistoryRepository
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.i18n.komiyomi.KMR
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Your year": what you watched and read this calendar year, from the phone's own history
 * (no tracker needed), drawn as a picture to share.
 */
object KomiYearReview {

    data class Top(val title: String, val cover: Any, val count: Int)

    data class Review(
        val year: Int,
        val anime: Int,
        val episodes: Int,
        val manga: Int,
        val chapters: Int,
        val hours: Int,
        val top: List<Top>,
    ) {
        val isEmpty get() = episodes == 0 && chapters == 0
    }

    suspend fun load(): Review = withIOContext {
        val year = LocalDate.now().year
        val from = LocalDate.of(year, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val tops = mutableListOf<Top>()
        var minutes = 0L

        // Anime: one history row per episode watched
        var anime = 0
        var episodes = 0
        val animeRepo = Injekt.get<AnimeHistoryRepository>()
        val getEpisodes = Injekt.get<GetEpisodesByAnimeId>()
        animeRepo.getAnimeHistory("").first().distinctBy { it.animeId }.forEach { latest ->
            val rows = animeRepo.getHistoryByAnimeId(latest.animeId).filter { (it.seenAt?.time ?: 0) >= from }
            if (rows.isEmpty()) return@forEach
            anime++
            episodes += rows.size
            val lengths = getEpisodes.await(latest.animeId).associate { it.id to it.totalSeconds }
            minutes += rows.sumOf { (lengths[it.episodeId]?.takeIf { s -> s > 0 } ?: DEFAULT_EPISODE_SECONDS) / 60 }
            tops += Top(latest.title, latest.coverData, rows.size)
        }

        // Manga: one history row per chapter read, with the time spent
        var manga = 0
        var chapters = 0
        val mangaRepo = Injekt.get<MangaHistoryRepository>()
        mangaRepo.getMangaHistory("").first().distinctBy { it.mangaId }.forEach { latest ->
            val rows = mangaRepo.getHistoryByMangaId(latest.mangaId).filter { (it.readAt?.time ?: 0) >= from }
            if (rows.isEmpty()) return@forEach
            manga++
            chapters += rows.size
            minutes += rows.sumOf { it.readDuration } / 60_000
            tops += Top(latest.title, latest.coverData, rows.size)
        }

        Review(
            year,
            anime,
            episodes,
            manga,
            chapters,
            (minutes / 60).toInt(),
            tops.sortedByDescending {
                it.count
            }.take(3),
        )
    }

    suspend fun share(context: Context, review: Review) {
        val file = runCatching {
            withIOContext {
                val covers = review.top.map { loadBitmap(context, it.cover) }
                val card = draw(context, review, covers)
                File(context.cacheDir, "year_card.jpg").also { f ->
                    f.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                }
            }
        }.getOrElse {
            logcat(LogPriority.WARN, it) { "Year card failed" }
            context.toast(KMR.strings.catalog_error_generic)
            return
        }
        context.startActivity(file.getUriCompat(context).toShareIntent(context, type = "image/jpeg"))
    }

    private suspend fun loadBitmap(context: Context, data: Any): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context).data(data)
            // Decode no bigger than the 1080×1350 card (full-size covers can take 10+ MB)
            .size(1080, 1350).scale(Scale.FILL)
            .allowHardware(false).build()
        context.imageLoader.execute(request).image?.asDrawable(context.resources)?.toBitmap()
    }.getOrNull()

    private fun draw(context: Context, r: Review, covers: List<Bitmap?>): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Background: the top title's cover, dimmed, under a gradient
        c.drawColor(Color.rgb(24, 26, 36))
        covers.firstOrNull()?.let {
            paint.alpha = 90
            c.drawBitmap(it, KomiShareCard.centerCrop(it, w, h), Rect(0, 0, w, h), paint)
            paint.alpha = 255
        }
        paint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            Color.argb(150, 10, 10, 18),
            Color.argb(250, 10, 10, 18),
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        val center = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
        }
        center.textSize = 88f
        center.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        c.drawText(context.stringResource(KMR.strings.year_title, r.year.toString()), w / 2f, 170f, center)

        // Top 3 covers with their titles
        val coverW = 280
        val coverH = 420
        val gap = 40
        val count = covers.size
        val startX = (w - (count * coverW + (count - 1) * gap)) / 2f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }
        covers.forEachIndexed { i, cover ->
            val left = startX + i * (coverW + gap)
            val rect = RectF(left, 240f, left + coverW, 240f + coverH)
            c.save()
            c.clipPath(Path().apply { addRoundRect(rect, 28f, 28f, Path.Direction.CW) })
            if (cover != null) {
                c.drawBitmap(cover, KomiShareCard.centerCrop(cover, coverW, coverH), rect, paint)
            } else {
                c.drawColor(Color.rgb(60, 62, 76))
            }
            c.restore()
            val title = TextUtils.ellipsize(r.top[i].title, titlePaint, coverW.toFloat(), TextUtils.TruncateAt.END)
            c.drawText(title.toString(), left + coverW / 2f, 240f + coverH + 48f, titlePaint)
        }

        // Numbers
        center.textSize = 54f
        var y = 860f
        if (r.episodes > 0) {
            c.drawText(
                context.pluralStringResource(KMR.plurals.year_anime, r.episodes, r.episodes, r.anime),
                w / 2f,
                y,
                center,
            )
            y += 90f
        }
        if (r.chapters > 0) {
            c.drawText(
                context.pluralStringResource(KMR.plurals.year_manga, r.chapters, r.chapters, r.manga),
                w / 2f,
                y,
                center,
            )
            y += 90f
        }
        center.typeface = Typeface.DEFAULT
        center.textSize = 44f
        center.color = Color.argb(220, 255, 255, 255)
        c.drawText(context.stringResource(KMR.strings.year_hours, r.hours), w / 2f, y + 10f, center)

        center.textSize = 32f
        center.color = Color.argb(150, 255, 255, 255)
        c.drawText(context.stringResource(KMR.strings.share_card_footer), w / 2f, h - 56f, center)
        return bmp
    }

    private const val DEFAULT_EPISODE_SECONDS = 24 * 60L
}
