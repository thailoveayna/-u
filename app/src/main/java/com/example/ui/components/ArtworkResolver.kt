package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Color
import coil.size.Size
import coil.transform.Transformation
import com.example.model.Track
import com.example.model.TrackSource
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
    private val SOUNDCLOUD_SIZE_REGEX = Regex("""-(?:large|t67x67|t120x120|t200x200|t300x300|badge|small|tiny)\.""")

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
                url.contains("w") && Regex("""w\d+-h\d+""").containsMatchIn(url) ->
                    url.replace(Regex("""w\d+-h\d+"""), "w$targetPx-h$targetPx")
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
     * Detects YouTube's tiny 120x90 gray placeholder returned when maxresdefault/hq720 does not exist.
     */
    fun isYouTubePlaceholderDimensions(width: Int, height: Int): Boolean {
        return width in 1..120 && height in 1..90
    }
}

/**
 * Smart Coil [Transformation] that inspects the top and bottom borders of YouTube thumbnails
 * and cleanly trims solid black letterbox bars (e.g. 4:3 hqdefault / sddefault black margins)
 * while leaving clean 16:9 / 1:1 album artwork completely untouched.
 */
object YouTubeLetterboxTrimTransformation : Transformation {
    override val cacheKey: String = "aura_yt_letterbox_trim_v2"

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
        val stepX = ((endX - startX) / sampleCols).coerceAtLeast(1)

        fun isBlackBarRow(y: Int): Boolean {
            var sumLum = 0f
            var maxLum = 0f
            var count = 0
            var x = startX
            while (x < endX) {
                val px = readable.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val lum = 0.299f * r + 0.587f * g + 0.114f * b
                sumLum += lum
                if (lum > maxLum) maxLum = lum
                count++
                x += stepX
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
