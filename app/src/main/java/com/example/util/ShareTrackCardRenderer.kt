package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.data.DemoCatalog
import com.example.data.OfflineDownloadManager
import com.example.model.Track
import com.example.ui.components.ArtworkUrlResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders a crisp 1080×1350 Obsidian Aurora Share Image Card (track artwork, title, artist,
 * optional lyric quote, and AuraMusic crest) and shares it via FileProvider (`image/png`).
 */
object ShareTrackCardRenderer {

    const val CARD_WIDTH = 1080
    const val CARD_HEIGHT = 1350

    suspend fun renderAndShareCard(
        context: Context,
        track: Track,
        lyricQuote: String?,
        accentArgb: Int
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val artwork = loadTrackArtworkBitmap(context, track)
            val bitmap = renderCardBitmap(
                track = track,
                artwork = artwork,
                lyricQuote = lyricQuote?.trim()?.takeIf { it.isNotBlank() },
                accentArgb = accentArgb
            )
            val shareDir = File(context.cacheDir, "shared_cards").apply { if (!exists()) mkdirs() }
            // Keep cache tidy
            shareDir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(6)?.forEach {
                runCatching { it.delete() }
            }
            val outFile = File(shareDir, "auramusic_card_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()
            artwork?.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "${track.title} — ${track.artist} • AuraMusic")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Track Card").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                context.startActivity(chooser)
            }
            outFile
        }
    }

    fun renderCardBitmap(
        track: Track,
        artwork: Bitmap?,
        lyricQuote: String?,
        accentArgb: Int
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH, CARD_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // 1. Deep Obsidian Aurora backdrop gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(),
                intArrayOf(0xFF070A14.toInt(), 0xFF10162B.toInt(), 0xFF060811.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH.toFloat(), CARD_HEIGHT.toFloat(), bgPaint)

        // 2. Ambient Aurora blooms
        val accentWithAlpha = (accentArgb and 0x00FFFFFF) or 0x55000000
        val cyanWithAlpha = 0x3D22D3EE
        val topBloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                CARD_WIDTH * 0.24f, CARD_HEIGHT * 0.18f, 620f,
                intArrayOf(accentWithAlpha, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(CARD_WIDTH * 0.24f, CARD_HEIGHT * 0.18f, 620f, topBloom)

        val bottomBloom = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                CARD_WIDTH * 0.80f, CARD_HEIGHT * 0.84f, 560f,
                intArrayOf(cyanWithAlpha, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(CARD_WIDTH * 0.80f, CARD_HEIGHT * 0.84f, 560f, bottomBloom)

        // 3. Frosted glass card frame
        val cardRect = RectF(72f, 84f, CARD_WIDTH - 72f, CARD_HEIGHT - 84f)
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x30FFFFFF }
        val cardInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA0C1121.toInt() }
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0x45FFFFFF
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardFill)
        canvas.drawRoundRect(cardRect, 56f, 56f, cardInner)
        canvas.drawRoundRect(cardRect, 56f, 56f, cardStroke)

        // 4. Rounded Album Artwork
        val artSize = if (lyricQuote.isNullOrBlank()) 640f else 540f
        val artLeft = (CARD_WIDTH - artSize) / 2f
        val artTop = 160f
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        val artPath = Path().apply { addRoundRect(artRect, 40f, 40f, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(artPath)
        if (artwork != null && !artwork.isRecycled) {
            val src = centerCropRect(artwork.width, artwork.height)
            canvas.drawBitmap(artwork, src, artRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val fallbackGrad = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    artRect.left, artRect.top, artRect.right, artRect.bottom,
                    intArrayOf(accentArgb or 0xFF000000.toInt(), 0xFF22D3EE.toInt()),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(artRect, fallbackGrad)
        }
        canvas.restore()
        canvas.drawRoundRect(artRect, 40f, 40f, cardStroke)

        // 5. Title & Artist
        val contentLeft = 136f
        val contentWidth = (CARD_WIDTH - 272)
        val titleTop = artRect.bottom + 54f
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(track.title, 0, track.title.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(contentLeft, titleTop)
        titleLayout.draw(canvas)
        canvas.restore()

        val artistTop = titleTop + titleLayout.height + 16f
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xCCCBD5E1.toInt()
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val artistLayout = StaticLayout.Builder
            .obtain(track.artist, 0, track.artist.length, artistPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(1)
            .build()
        canvas.save()
        canvas.translate(contentLeft, artistTop)
        artistLayout.draw(canvas)
        canvas.restore()

        // 6. Optional Lyric Quote Pill
        if (!lyricQuote.isNullOrBlank()) {
            val quoteTop = artistTop + artistLayout.height + 36f
            val quoteText = "“$lyricQuote”"
            val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF67E8F9.toInt()
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            val quoteLayout = StaticLayout.Builder
                .obtain(quoteText, 0, quoteText.length, quotePaint, contentWidth - 48)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(3)
                .build()
            val quoteBox = RectF(
                contentLeft,
                quoteTop,
                CARD_WIDTH - contentLeft,
                quoteTop + quoteLayout.height + 44f
            )
            val quoteBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2222D3EE }
            val quoteBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = 0x5522D3EE
            }
            canvas.drawRoundRect(quoteBox, 28f, 28f, quoteBg)
            canvas.drawRoundRect(quoteBox, 28f, 28f, quoteBorder)
            canvas.save()
            canvas.translate(contentLeft + 24f, quoteTop + 22f)
            quoteLayout.draw(canvas)
            canvas.restore()
        }

        // 7. AuraMusic Brand Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xAA94A3B8.toInt()
            textSize = 28f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.14f
        }
        canvas.drawText("AURAMUSIC • OBSIDIAN AURORA", CARD_WIDTH / 2f, CARD_HEIGHT - 134f, footerPaint)
        return bitmap
    }

    private fun centerCropRect(width: Int, height: Int): Rect {
        val side = minOf(width, height)
        val x = (width - side) / 2
        val y = (height - side) / 2
        return Rect(x, y, x + side, y + side)
    }

    private suspend fun loadTrackArtworkBitmap(context: Context, track: Track): Bitmap? {
        DemoCatalog.drawableResForKey(track.thumbnailUrl)?.let { resId ->
            return BitmapFactory.decodeResource(context.resources, resId)
        }
        OfflineDownloadManager.getOfflineArtworkFile(context, track.id)?.let { local ->
            BitmapFactory.decodeFile(local.absolutePath)?.let { return it }
        }
        if (track.thumbnailUrl.startsWith("/")) {
            val f = File(track.thumbnailUrl)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        }
        val candidates = ArtworkUrlResolver.buildCandidateUrls(track, isHero = true)
        val loader = Coil.imageLoader(context)
        for (url in candidates) {
            val req = ImageRequest.Builder(context)
                .data(url)
                .allowHardware(false)
                .size(640, 640)
                .build()
            val res = runCatching { loader.execute(req) }.getOrNull()
            val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            if (bmp != null && !ArtworkUrlResolver.isYouTubePlaceholderDimensions(bmp.width, bmp.height)) {
                return bmp.copy(Bitmap.Config.ARGB_8888, false)
            }
        }
        return null
    }
}
