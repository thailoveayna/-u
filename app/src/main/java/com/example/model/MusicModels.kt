package com.example.model

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.ui.graphics.Color

enum class TrackSource {
    PIPED,
    SOUNDCLOUD,
    DEMO,
    LOCAL;

    companion object {
        fun fromRaw(raw: String?): TrackSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PIPED
    }
}

enum class AudioQuality(val label: String) {
    HIGH("High (Best Bitrate)"),
    MEDIUM("Balanced (~128 kbps)"),
    DATA_SAVER("Data Saver (~64 kbps)");

    companion object {
        fun fromRaw(raw: String?): AudioQuality =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HIGH
    }
}

enum class AppExperienceMode {
    MUSIC,
    KARAOKE
}

enum class KaraokeSearchSource {
    STUDIO_SYNC,     // Original studio track (100% locked LRCLIB lyrics + Pro LR4 Vocal Separator)
    YOUTUBE_KARAOKE, // Dedicated YouTube Karaoke Videos (with burned-in lyrics / Beat / Tone Nam-Nữ)
    YOUTUBE_VIDEO    // All YouTube Videos (MVs, live stages, covers, lyric videos & karaoke videos)
}

enum class SearchFilterTab {
    ALL,        // Tất cả (YouTube + SoundCloud ranked by relevance, popularity & seasonal event)
    TRACKS,     // Bài hát (Clean studio songs, <= 12 min, filters out non-songs & long sets)
    ARTISTS,    // Nghệ sĩ (Prioritizes tracks matching the searched artist name)
    SOUNDCLOUD, // SoundCloud (Dedicated SoundCloud catalog: remixes, underground, lofi, DJ sets)
    REMIX_LIVE, // Remix / Live (Remix, Mashup, Acoustic, Sped Up, Live versions)
    LONG_MIX    // Mixset dài (>= 7 min DJ sets, nonstop, mashup, full mixes)
}

enum class MoodCategory(
    val label: String,
    val searchQuery: String,
    val karaokeLabel: String,
    val karaokeSearchQuery: String
) {
    ALL("All", "top hits", "All", "top hits"),
    CHILL("Chill", "chill lofi", "Ballad", "ballad love songs"),
    FOCUS("Focus", "focus instrumental", "Acoustic", "acoustic cover"),
    WORKOUT("Workout", "workout hits", "Party", "dance party remix"),
    LATE_NIGHT("Late Night", "late night chill", "Pop Hits", "pop hits"),
    ENERGIZE("Energize", "upbeat pop", "Duet", "duet song ca"),
    INDIE("Indie", "indie hits", "Global", "english pop hits")
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class SleepTimerMode(val label: String, val durationMs: Long?) {
    OFF("Off", null),
    MIN_15("15 minutes", 15 * 60 * 1000L),
    MIN_30("30 minutes", 30 * 60 * 1000L),
    MIN_60("60 minutes", 60 * 60 * 1000L),
    END_OF_TRACK("End of track", -1L)
}

@Immutable
data class AmbientPalette(
    val primary: Color = Color(0xFF7C3AED),
    val secondary: Color = Color(0xFF22D3EE),
    val tertiary: Color = Color(0xFFEC4899)
)

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val durationSec: Int = 0,
    val sourceType: TrackSource = TrackSource.PIPED,
    val streamUrl: String = "",
    val moodTag: MoodCategory = MoodCategory.ALL,
    val ambientPalette: AmbientPalette? = null,
    val streamCount: Long = 0L,
    val vibeBadge: String = "",
    val isOfficialChannel: Boolean = false
)

private val KARAOKE_BEAT_REGEX = Regex(
    """(?i)\b(karaoke|beat|instrumental|off\s*vocal|backing\s*track|minus\s*one|nhạc\s*sống|nhac\s*song|tone\s*nam|tone\s*nữ|tone\s*nu|tông\s*nam|tông\s*nữ|no\s*vocal|ktv)\b|伴奏|カラオケ|オフボーカル"""
)

private val KARAOKE_TITLE_STRIP_REGEX = Regex(
    """(?i)[\(\[\{][^)\]}]*(?:karaoke|beat|instrumental|tone|tông|nam|nữ|nu|nhạc\s*sống|nhac\s*song|off\s*vocal|ktv|hd|4k|lyrics?|official|mv|m/v|伴奏|カラオケ)[^)\]}]*[\)\]\}]|\b(?:karaoke|beat\s*chuẩn|beat\s*chuan|beat\s*gốc|beat\s*goc|beat|instrumental|off\s*vocal|backing\s*track|tone\s*nam|tone\s*nữ|tone\s*nu|tông\s*nam|tông\s*nữ|nhạc\s*sống|nhac\s*song|ktv|hd|4k)\b|伴奏|カラオケ|オフボーカル"""
)

private val TRAILING_SEP_REGEX = Regex("""\s*[\|•–—-]+\s*$""")
private val LEADING_SEP_REGEX = Regex("""^\s*[\|•–—-]+\s*""")
private val MULTI_SPACE_REGEX = Regex("""\s+""")
private val FIRESTORE_ID_SANITIZE_REGEX = Regex("[^a-zA-Z0-9_\\-]")

val Track.isKaraokeBeat: Boolean
    get() = KARAOKE_BEAT_REGEX.containsMatchIn(title) ||
        KARAOKE_BEAT_REGEX.containsMatchIn(artist) ||
        KARAOKE_BEAT_REGEX.containsMatchIn(vibeBadge)

val Track.isYouTubeVideo: Boolean
    get() = sourceType == TrackSource.PIPED &&
        id.length == 11 &&
        !id.startsWith("demo_") &&
        !id.startsWith("local_") &&
        !id.startsWith("sc_") &&
        id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

fun Track.karaokeCleanTitle(): String {
    val stripped = KARAOKE_TITLE_STRIP_REGEX.replace(title, " ")
        .replace(TRAILING_SEP_REGEX, "")
        .replace(LEADING_SEP_REGEX, "")
        .replace(MULTI_SPACE_REGEX, " ")
        .trim()
    return stripped.ifBlank { title.trim() }
}

@Immutable
sealed interface DownloadStatus {
    @Immutable
    data object Idle : DownloadStatus

    @Immutable
    data class Downloading(val progress: Float = 0f) : DownloadStatus

    @Immutable
    data class Downloaded(val fileSizeBytes: Long = 0L) : DownloadStatus

    @Immutable
    data class Failed(val message: String = "Download failed") : DownloadStatus
}

@Immutable
data class OfflineTrackRecord(
    val track: Track,
    val localAudioPath: String,
    val localArtworkPath: String = "",
    val fileSizeBytes: Long = 0L,
    val downloadedAtMs: Long = System.currentTimeMillis(),
    val hasCachedLyrics: Boolean = false
)

@Immutable
data class UserSettings(
    val userId: String = "",
    val displayName: String = "",
    val customInstanceUrl: String = "",
    val preferredQuality: AudioQuality = AudioQuality.HIGH
)

@Immutable
data class UserPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverUrl: String = "",
    val tracks: List<Track> = emptyList()
)

@Immutable
data class CuratedSoundCloudPlaylist(
    val id: String,
    val title: String,
    val curator: String,
    val playlistUrl: String,
    val thumbnailUrl: String = "",
    val trackCount: Int = 0,
    val vibeTag: String = ""
)

@Immutable
data class SearchHistoryEntry(
    val id: String,
    val query: String
)

@Immutable
data class ListeningHistoryEntry(
    val track: Track,
    val playCount: Int = 1,
    val lastPlayedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

@Immutable
data class LyricsLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long = 0L,
    val words: List<LyricWord> = emptyList(),
    val hasNativeWordSync: Boolean = false
)

@Immutable
sealed interface LyricsState {
    @Immutable
    data object Idle : LyricsState

    @Immutable
    data object Loading : LyricsState

    @Immutable
    data class Synced(val lines: List<LyricsLine>, val source: String) : LyricsState

    @Immutable
    data class Plain(val text: String, val source: String) : LyricsState

    @Immutable
    data object Unavailable : LyricsState
}

@Stable
sealed interface UiState<out T> {
    @Immutable
    data object Loading : UiState<Nothing>

    @Stable
    data class Success<T>(val data: T) : UiState<T>

    @Immutable
    data class Error(val message: String) : UiState<Nothing>
}

fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val mins = seconds / 60
    val secs = seconds % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = (ms / 1000L).toInt()
    return formatDuration(totalSec)
}

fun formatStreamCount(count: Long): String {
    if (count <= 0L) return ""
    return when {
        count >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1fB", count / 1_000_000_000.0)
        count >= 10_000_000L -> "${count / 1_000_000L}M"
        count >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 10_000L -> "${count / 1_000L}K"
        count >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", count / 1_000.0)
        else -> count.toString()
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
        kb >= 1.0 -> String.format(java.util.Locale.US, "%.0f KB", kb)
        else -> "$bytes B"
    }
}

fun sanitizeFirestoreId(raw: String): String {
    val cleaned = raw.replace(FIRESTORE_ID_SANITIZE_REGEX, "_")
        .trim('_')
        .take(100)
    return if (cleaned.isNotEmpty()) cleaned else "item_${raw.hashCode().toUInt()}"
}

fun searchHistoryDocId(query: String): String {
    val normalized = query.trim().lowercase(java.util.Locale.ROOT)
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(normalized.toByteArray(Charsets.UTF_8))
    val hex = buildString(32) {
        for (i in 0 until 16) {
            val b = digest[i].toInt() and 0xFF
            append("0123456789abcdef"[b ushr 4])
            append("0123456789abcdef"[b and 0x0F])
        }
    }
    return "q_$hex"
}
