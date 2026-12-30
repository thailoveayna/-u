package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.palette.graphics.Palette
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Size
import coil.transform.Transformation
import com.example.data.DemoCatalog
import com.example.data.NetworkQualityHelper
import com.example.data.OfflineDownloadManager
import com.example.model.AmbientPalette
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * Resolves the highest-resolution album/video artwork URLs across YouTube Music, YouTube,
 * SoundCloud, and local files, with ordered HD fallback cascades so blurry low-res thumbnails
 * and 120x90 YouTube placeholders are eliminated.
 */
object ArtworkUrlResolver {

    private val YT_VIDEO_ID_FROM_URL = Regex("""(?:/vi/|/vi_webp/)([A-Za-z0-9_-]{11})/""")
    private val GOOGLE_WH_REGEX = Regex("""=w\d+-h\d+[^&\s]*""")
    private val GOOGLE_S_REGEX = Regex("""=s\d+[^&\s]*""")
    private val GOOGLE_PLAIN_WH_REGEX = Regex("""w\d+-h\d+""")
    private val SOUNDCLOUD_SIZE_REGEX = Regex("""-(?:large|t67x67|t120x120|t200x200|t300x300|badge|small|tiny)\.""")

    @Volatile
    private var compactArtworkCachedValue: Boolean = false
    @Volatile
    private var compactArtworkLastCheckMs: Long = 0L
    private const val COMPACT_CHECK_TTL_MS = 10_000L

    /**
     * Cached wrapper around [NetworkQualityHelper.shouldUseCompactArtwork] so scrolling
     * LazyColumn rows never trigger ConnectivityManager Binder IPC per item.
     */
    fun shouldUseCompactArtworkCached(context: Context): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - compactArtworkLastCheckMs >= COMPACT_CHECK_TTL_MS) {
            compactArtworkCachedValue = runCatching {
                NetworkQualityHelper.shouldUseCompactArtwork(context.applicationContext)
            }.getOrDefault(false)
            compactArtworkLastCheckMs = now
        }
        return compactArtworkCachedValue
    }

    fun upgradeThumbnailUrl(
        rawUrl: String,
        videoId: String? = null,
        preferHeroResolution: Boolean = true
    ): String {
        val url = rawUrl.trim()
        if (url.isBlank()) {
            val cleanId = videoId?.takeIf { it.length == 11 }
            return if (cleanId != null) {
                "https://i.ytimg.com/vi/$cleanId/${if (preferHeroResolution) "maxresdefault" else "hq720"}.jpg"
            } else {
                ""
            }
        }

        // 1. YouTube Music / Google Photos square album art (zero black bars, scales cleanly up to 1200px)
        if (url.contains("lh3.googleusercontent.com") || url.contains("yt3.ggpht.com")) {
            val targetPx = if (preferHeroResolution) 1200 else 544
            return when {
                GOOGLE_WH_REGEX.containsMatchIn(url) ->
                    url.replace(GOOGLE_WH_REGEX, "=w$targetPx-h$targetPx-l90-rj")
                GOOGLE_S_REGEX.containsMatchIn(url) ->
                    url.replace(GOOGLE_S_REGEX, "=s$targetPx-c-k-c0x00ffffff-no-rj")
                url.contains("w") && GOOGLE_PLAIN_WH_REGEX.containsMatchIn(url) ->
                    url.replace(GOOGLE_PLAIN_WH_REGEX, "w$targetPx-h$targetPx")
                else -> url
            }
        }

        // 2. SoundCloud artwork (-large is only 100x100; upgrade to crisp 500x500)
        if (url.contains("sndcdn.com")) {
            return if (SOUNDCLOUD_SIZE_REGEX.containsMatchIn(url)) {
                url.replace(SOUNDCLOUD_SIZE_REGEX, "-t500x500.")
            } else {
                url
            }
        }

        // 3. YouTube video thumbnails (upgrade mqdefault/hqdefault to maxresdefault or hq720)
        if (url.contains("ytimg.com") || url.contains("img.youtube.com")) {
            val extractedId = YT_VIDEO_ID_FROM_URL.find(url)?.groupValues?.getOrNull(1)
                ?: videoId?.takeIf { it.length == 11 }
            if (extractedId != null) {
                return "https://i.ytimg.com/vi/$extractedId/${if (preferHeroResolution) "maxresdefault" else "hq720"}.jpg"
            }
        }

        return url
    }

    /**
     * Returns an ordered, deduplicated HD fallback list for a [Track].
     * Callers advance through this list if a high-res URL 404s or returns YouTube's 120x90 gray placeholder.
     */
    fun buildCandidateUrls(track: Track, isHero: Boolean): List<String> {
        val raw = track.thumbnailUrl.trim()
        val candidates = LinkedHashSet<String>()

        if (raw.startsWith("file://") || raw.startsWith("/")) {
            candidates.add(raw)
            return candidates.toList()
        }

        val isGoogleMusicArt = raw.contains("lh3.googleusercontent.com") || raw.contains("yt3.ggpht.com")
        if (isGoogleMusicArt) {
            if (isHero) {
                candidates.add(upgradeThumbnailUrl(raw, preferHeroResolution = true))
            }
            candidates.add(upgradeThumbnailUrl(raw, preferHeroResolution = false))
            candidates.add(raw)
            return candidates.toList()
        }

        if (track.sourceType == TrackSource.SOUNDCLOUD || raw.contains("sndcdn.com")) {
            if (raw.startsWith("http")) {
                candidates.add(upgradeThumbnailUrl(raw, preferHeroResolution = true))
                candidates.add(raw)
            }
            return candidates.toList()
        }

        val ytId = YT_VIDEO_ID_FROM_URL.find(raw)?.groupValues?.getOrNull(1)
            ?: track.id.takeIf { track.sourceType == TrackSource.PIPED && it.length == 11 }

        if (ytId != null) {
            if (isHero) {
                candidates.add("https://i.ytimg.com/vi/$ytId/maxresdefault.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/hq720.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/sddefault.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/hqdefault.jpg")
            } else {
                candidates.add("https://i.ytimg.com/vi/$ytId/hq720.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/maxresdefault.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/sddefault.jpg")
                candidates.add("https://i.ytimg.com/vi/$ytId/hqdefault.jpg")
            }
        }

        if (raw.startsWith("http")) {
            candidates.add(raw)
        }
        return candidates.toList()
    }

    /**
     * YouTube thumbnails (especially 4:3 sddefault / hqdefault or letterboxed MVs) frequently include
     * solid black bars at the top & bottom. Square Google Music covers do not need trimming.
     */
    fun needsLetterboxTrimCheck(url: String): Boolean {
        return url.contains("ytimg.com") || url.contains("img.youtube.com")
    }

    /**
     * List-optimized variant: in scrolling lists (`isHero = false`), 16:9 `maxresdefault`/`hq720`/`mqdefault`
     * thumbnails are cropped cleanly by `ContentScale.Crop` and stay on fast GPU Hardware Bitmaps;
     * only legacy 4:3 `hqdefault`/`sddefault` URLs (or hero covers) require software letterbox trimming.
     */
    fun needsLetterboxTrimCheck(url: String, isHero: Boolean): Boolean {
        if (!needsLetterboxTrimCheck(url)) return false
        if (isHero) return true
        return url.contains("/hqdefault.") || url.contains("/sddefault.") || url.contains("/0.")
    }

    /**
     * Detects YouTube's tiny 120x90 gray placeholder returned when maxresdefault/hq720 does not exist.
     */
    fun isYouTubePlaceholderDimensions(width: Int, height: Int): Boolean {
        return width in 1..120 && height in 1..90
    }
}

/**
 * Lock-free in-memory index of downloaded offline artwork files so [TrackArtwork] never runs
 * synchronous `File.exists()` / `mkdirs()` / `length()` syscalls on the UI thread during scrolling.
 */
object OfflineArtworkPathIndex {
    private val indexScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val warmed = AtomicBoolean(false)
    private val stemToPath = ConcurrentHashMap<String, String>()

    fun warmAsync(context: Context) {
        if (!warmed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        indexScope.launch {
            refreshSync(appContext)
        }
    }

    fun refreshAsync(context: Context) {
        val appContext = context.applicationContext
        indexScope.launch {
            refreshSync(appContext)
        }
    }

    fun getCachedPath(trackId: String): String? {
        if (trackId.isBlank()) return null
        val stem = OfflineDownloadManager.safeFileStem(trackId)
        return stemToPath[stem]
    }

    fun registerPath(trackId: String, absolutePath: String) {
        if (trackId.isBlank() || absolutePath.isBlank()) return
        stemToPath[OfflineDownloadManager.safeFileStem(trackId)] = absolutePath
    }

    private fun refreshSync(appContext: Context) {
        runCatching {
            val dir = OfflineDownloadManager.getOfflineDir(appContext)
            val files = dir.listFiles() ?: return
            val updated = HashMap<String, String>(files.size)
            for (file in files) {
                val name = file.name
                if (name.endsWith(".jpg") && file.length() > 512L) {
                    val stem = name.removeSuffix(".jpg")
                    updated[stem] = file.absolutePath
                }
            }
            stemToPath.clear()
            stemToPath.putAll(updated)
        }
    }
}

/**
 * Off-main-thread dominant color / [AmbientPalette] extractor with aggressive downsampling
 * (`<= 64px`, `RGB_565`, `maximumColorCount = 8`) executed strictly on [Dispatchers.Default]
 * and backed by a bounded in-memory cache so revisiting tracks does zero repeat Palette work.
 */
object ArtworkPaletteCache {
    private const val MAX_CACHE_ENTRIES = 96
    private const val PALETTE_DECODE_PX = 64
    private const val PALETTE_RESIZE_AREA = 48 * 48

    private val cache = ConcurrentHashMap<String, AmbientPalette>()
    private val defaultPalette = AmbientPalette()

    fun getCached(trackId: String): AmbientPalette? =
        if (trackId.isBlank()) null else cache[trackId]

    fun putCached(trackId: String, palette: AmbientPalette) {
        if (trackId.isBlank()) return
        if (cache.size >= MAX_CACHE_ENTRIES && !cache.containsKey(trackId)) {
            val iterator = cache.keys.iterator()
            var removed = 0
            while (iterator.hasNext() && removed < MAX_CACHE_ENTRIES / 4) {
                iterator.next()
                iterator.remove()
                removed++
            }
        }
        cache[trackId] = palette
    }

    fun clear() {
        cache.clear()
    }

    /**
     * Extracts and caches an [AmbientPalette] from a pre-decoded [Bitmap] strictly on
     * [Dispatchers.Default] using an aggressively downsampled area budget.
     */
    suspend fun extractFromBitmap(cacheKey: String, bitmap: Bitmap): AmbientPalette {
        getCached(cacheKey)?.let { return it }
        val extracted = withContext(Dispatchers.Default) {
            val readable = if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.RGB_565, false)
            } else {
                bitmap
            }
            if (readable == null || readable.isRecycled) return@withContext defaultPalette
            try {
                val palette = Palette.from(readable)
                    .maximumColorCount(8)
                    .resizeBitmapArea(PALETTE_RESIZE_AREA)
                    .generate()
                val primaryInt = palette.getVibrantColor(
                    palette.getDominantColor(0xFF7C3AED.toInt())
                )
                val secondaryInt = palette.getLightVibrantColor(
                    palette.getMutedColor(0xFF22D3EE.toInt())
                )
                val tertiaryInt = palette.getDarkVibrantColor(
                    palette.getDarkMutedColor(0xFFEC4899.toInt())
                )
                AmbientPalette(
                    primary = ComposeColor(primaryInt),
                    secondary = ComposeColor(secondaryInt),
                    tertiary = ComposeColor(tertiaryInt)
                )
            } catch (_: Throwable) {
                defaultPalette
            } finally {
                if (readable !== bitmap) {
                    readable.recycle()
                }
            }
        }
        putCached(cacheKey, extracted)
        return extracted
    }

    /**
     * Fetches a tiny downsampled thumbnail on [Dispatchers.IO] and extracts its [AmbientPalette]
     * strictly on [Dispatchers.Default], returning a cached result immediately on repeat calls.
     */
    suspend fun extractOrGet(context: Context, track: Track): AmbientPalette {
        if (track.ambientPalette != null) {
            putCached(track.id, track.ambientPalette)
            return track.ambientPalette
        }
        getCached(track.id)?.let { return it }

        val appContext = context.applicationContext
        val bitmap: Bitmap? = withContext(Dispatchers.IO) {
            val sampleOpts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            DemoCatalog.drawableResForKey(track.thumbnailUrl)?.let { resId ->
                BitmapFactory.decodeResource(appContext.resources, resId, sampleOpts)
            } ?: OfflineArtworkPathIndex.getCachedPath(track.id)?.let { localPath ->
                val f = File(localPath)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, sampleOpts) else null
            } ?: if (track.thumbnailUrl.startsWith("/")) {
                val f = File(track.thumbnailUrl)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath, sampleOpts) else null
            } else {
                val candidates = ArtworkUrlResolver.buildCandidateUrls(track, isHero = false)
                val loader = Coil.imageLoader(appContext)
                var resolved: Bitmap? = null
                for (url in candidates) {
                    val req = ImageRequest.Builder(appContext)
                        .data(url)
                        .allowHardware(false)
                        .allowRgb565(true)
                        .crossfade(false)
                        .size(PALETTE_DECODE_PX, PALETTE_DECODE_PX)
                        .precision(Precision.INEXACT)
                        .build()
                    val result = runCatching { loader.execute(req) }.getOrNull()
                    val bmp = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                    if (bmp != null && !ArtworkUrlResolver.isYouTubePlaceholderDimensions(bmp.width, bmp.height)) {
                        resolved = bmp
                        break
                    }
                }
                resolved
            }
        }

        return if (bitmap != null) {
            extractFromBitmap(track.id, bitmap)
        } else {
            defaultPalette
        }
    }
}

/**
 * Smart Coil [Transformation] that inspects the top and bottom borders of YouTube thumbnails
 * and cleanly trims solid black letterbox bars (e.g. 4:3 hqdefault / sddefault black margins)
 * while leaving clean 16:9 / 1:1 album artwork completely untouched.
 * Uses batched `getPixels` row reads to minimize JNI overhead on low-end CPUs.
 */
object YouTubeLetterboxTrimTransformation : Transformation {
    override val cacheKey: String = "aura_yt_letterbox_trim_v3"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 80 || h < 80) return input

        val readable = if (input.config == Bitmap.Config.HARDWARE) {
            input.copy(Bitmap.Config.ARGB_8888, false) ?: return input
        } else {
            input
        }

        val maxScan = (h * 0.24f).toInt().coerceAtLeast(8)
        val sampleCols = 16
        val startX = (w * 0.08f).toInt()
        val endX = (w * 0.92f).toInt().coerceAtLeast(startX + 1)
        val spanWidth = endX - startX
        val stepX = (spanWidth / sampleCols).coerceAtLeast(1)
        val rowPixels = IntArray(spanWidth)

        fun isBlackBarRow(y: Int): Boolean {
            readable.getPixels(rowPixels, 0, spanWidth, startX, y, spanWidth, 1)
            var sumLum = 0f
            var maxLum = 0f
            var count = 0
            var idx = 0
            while (idx < spanWidth) {
                val px = rowPixels[idx]
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                sumLum += lum
                if (lum > maxLum) maxLum = lum
                count++
                idx += stepX
            }
            if (count == 0) return false
            val avgLum = sumLum / count
            return avgLum <= 11f && maxLum <= 22f
        }

        var topTrim = 0
        while (topTrim < maxScan && isBlackBarRow(topTrim)) {
            topTrim++
        }

        var bottomTrim = 0
        while (bottomTrim < maxScan && isBlackBarRow(h - 1 - bottomTrim)) {
            bottomTrim++
        }

        // Guard: only trim when BOTH top and bottom have symmetric letterbox bars
        // (prevents ever cropping legitimately dark artwork that only fades dark at one edge).
        val aspectRatio = w.toFloat() / h.toFloat()
        val isLikelyFourByThree = abs(aspectRatio - (4f / 3f)) < 0.08f
        val minBarThreshold = if (isLikelyFourByThree) (h * 0.04f).toInt() else (h * 0.06f).toInt()

        val hasSymmetricBars = topTrim >= minBarThreshold &&
            bottomTrim >= minBarThreshold &&
            abs(topTrim - bottomTrim) <= (h * 0.06f).toInt().coerceAtLeast(10)

        if (!hasSymmetricBars) {
            if (readable !== input) readable.recycle()
            return input
        }

        // Add 2px anti-bleed inset so JPEG ringing along the black border is also removed
        val finalTop = (topTrim + 2).coerceAtMost(h / 3)
        val finalBottom = (bottomTrim + 2).coerceAtMost(h / 3)
        val croppedHeight = h - finalTop - finalBottom
        if (croppedHeight < (h * 0.45f).toInt()) {
            if (readable !== input) readable.recycle()
            return input
        }

        val cropped = Bitmap.createBitmap(readable, 0, finalTop, w, croppedHeight)
        if (readable !== input) readable.recycle()
        return cropped
    }
}
