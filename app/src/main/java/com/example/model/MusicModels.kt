package com.example.model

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

enum class MoodCategory(val label: String, val searchQuery: String) {
    ALL("All", "trending music hits"),
    CHILL("Chill", "chill lo-fi ambient beats"),
    FOCUS("Focus", "deep focus synth instrumental"),
    WORKOUT("Workout", "electronic workout bass energy"),
    LATE_NIGHT("Late Night", "late night synthwave midnight drive"),
    ENERGIZE("Energize", "upbeat indie pop dance"),
    INDIE("Indie", "indie dreamy acoustic electronic")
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

data class AmbientPalette(
    val primary: Color = Color(0xFF7C3AED),
    val secondary: Color = Color(0xFF22D3EE),
    val tertiary: Color = Color(0xFFEC4899)
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val durationSec: Int = 0,
    val sourceType: TrackSource = TrackSource.PIPED,
    val streamUrl: String = "",
    val moodTag: MoodCategory = MoodCategory.ALL,
    val ambientPalette: AmbientPalette? = null
)

data class UserSettings(
    val userId: String = "",
    val displayName: String = "",
    val customInstanceUrl: String = "",
    val preferredQuality: AudioQuality = AudioQuality.HIGH
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverUrl: String = "",
    val tracks: List<Track> = emptyList()
)

data class SearchHistoryEntry(
    val id: String,
    val query: String
)

data class LyricsLine(
    val timeMs: Long,
    val text: String
)

sealed interface LyricsState {
    data object Idle : LyricsState
    data object Loading : LyricsState
    data class Synced(val lines: List<LyricsLine>, val source: String) : LyricsState
    data class Plain(val text: String, val source: String) : LyricsState
    data object Unavailable : LyricsState
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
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

fun sanitizeFirestoreId(raw: String): String {
    val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        .trim('_')
        .take(100)
    return if (cleaned.isNotEmpty()) cleaned else "item_${raw.hashCode().toUInt()}"
}
