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
import android.text.Layout
import android.text.StaticLayout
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.komiyomi.KMR
import java.io.File

/**
 * Share a title as a picture: cover, title, score and type on a card (instead of a bare link).
 * The tracker link goes along as text.
 */
object KomiShareCard {

    data class Info(
        val title: String,
        val coverUrl: String?,
        val isManga: Boolean,
        /** 0–100, or null. */
        val score: Int?,
        /** e.g. "2021 · 222 ch". */
        val facts: String? = null,
        val url: String,
    )

    suspend fun share(context: Context, info: Info) {
        val file = runCatching {
            withContext(Dispatchers.IO) {
                val cover = info.coverUrl?.let { loadBitmap(context, it) }
                val card = draw(context, info, cover)
                File(context.cacheDir, "share_card.jpg").also { f ->
                    f.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                }
            }
        }.getOrElse {
            logcat(LogPriority.WARN, it) { "Share card failed" }
            context.toast(KMR.strings.catalog_error_generic)
            return
        }
        val intent = file.getUriCompat(context).toShareIntent(context, type = "image/jpeg", message = info.url)
        context.startActivity(intent)
    }

    private suspend fun loadBitmap(context: Context, url: String): Bitmap? = runCatching {
        val request = ImageRequest.Builder(context).data(url)
            // Decode no bigger than the 1080×1350 card (full-size covers can take 10+ MB)
            .size(1080, 1350).scale(Scale.FILL)
            .allowHardware(false).build()
        context.imageLoader.execute(request).image?.asDrawable(context.resources)?.toBitmap()
    }.getOrNull()

    private fun draw(context: Context, info: Info, cover: Bitmap?): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Background: the cover, zoomed to fill, under a dark gradient
        c.drawColor(Color.rgb(24, 26, 36))
        if (cover != null) {
            paint.alpha = 110
            c.drawBitmap(cover, centerCrop(cover, w, h), Rect(0, 0, w, h), paint)
            paint.alpha = 255
        }
        paint.shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            Color.argb(120, 10, 10, 18),
            Color.argb(245, 10, 10, 18),
            Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null

        // Cover, centered, with rounded corners
        val coverW = 520
        val coverH = 780
        val left = (w - coverW) / 2f
        val top = 110f
        val rect = RectF(left, top, left + coverW, top + coverH)
        if (cover != null) {
            c.save()
            c.clipPath(Path().apply { addRoundRect(rect, 36f, 36f, Path.Direction.CW) })
            c.drawBitmap(cover, centerCrop(cover, coverW, coverH), rect, paint)
            c.restore()
        }

        // Title (up to 2 lines)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 64f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(info.title, 0, info.title.length, titlePaint, w - 160)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        c.save()
        c.translate(80f, top + coverH + 56f)
        titleLayout.draw(c)
        c.restore()

        // Facts: ★ 87% · Anime · 2021 · 12 ep
        val type = context.stringResource(if (info.isManga) KMR.strings.switch_manga else KMR.strings.switch_anime)
        val facts = listOfNotNull(info.score?.let { "★ $it%" }, type, info.facts).joinToString("  ·  ")
        val factsPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            textSize = 40f
            textAlign = Paint.Align.CENTER
        }
        c.drawText(facts, w / 2f, top + coverH + 56f + titleLayout.height + 70f, factsPaint)

        // Footer
        factsPaint.apply {
            textSize = 32f
            color = Color.argb(150, 255, 255, 255)
        }
        c.drawText(context.stringResource(KMR.strings.share_card_footer), w / 2f, h - 56f, factsPaint)
        return bmp
    }

    /** The part of [src] that fills a [w]×[h] box without stretching. */
    internal fun centerCrop(src: Bitmap, w: Int, h: Int): Rect {
        val scale = maxOf(w / src.width.toFloat(), h / src.height.toFloat())
        val cw = (w / scale).toInt()
        val ch = (h / scale).toInt()
        val x = (src.width - cw) / 2
        val y = (src.height - ch) / 2
        return Rect(x, y, x + cw, y + ch)
    }
}
