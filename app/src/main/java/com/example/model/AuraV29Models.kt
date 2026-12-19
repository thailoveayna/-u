package com.example.model

import com.example.player.EqualizerSettings

enum class LyricsProvider(val displayName: String, val supportsWordTiming: Boolean) {
    LRCLIB("LRCLIB", true),
    NETEASE("NetEase", true),
    KUGOU("KuGou", true),
    LRC_RED("lrc.red", true),
    YOUTUBE_TRANSCRIPT("YouTube Transcripts", false);

    companion object {
        fun fromRaw(raw: String?): LyricsProvider? = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
    }
}

data class LyricsSourceOption(
    val provider: LyricsProvider,
    val enabled: Boolean = true
)

data class LyricsPreferences(
    val sources: List<LyricsSourceOption> = listOf(
        LyricsSourceOption(LyricsProvider.LRCLIB, true),
        LyricsSourceOption(LyricsProvider.NETEASE, true),
        LyricsSourceOption(LyricsProvider.KUGOU, true),
        LyricsSourceOption(LyricsProvider.LRC_RED, true),
        LyricsSourceOption(LyricsProvider.YOUTUBE_TRANSCRIPT, true)
    ),
    val preferWordByWord: Boolean = true,
    val preferYoutubeTranscripts: Boolean = false,
    val allowAutoCaptions: Boolean = true,
    val showRomanization: Boolean = false
)

data class LyricsCandidate(
    val id: String,
    val provider: LyricsProvider,
    val sourceLabel: String,
    val title: String,
    val artist: String,
    val isWordSynced: Boolean,
    val isSynced: Boolean,
    val state: LyricsState,
    val previewLine: String = ""
)

enum class SecureDnsPreset(val displayName: String, val dohUrl: String) {
    SYSTEM("System Default", ""),
    CLOUDFLARE("Cloudflare (1.1.1.1)", "https://cloudflare-dns.com/dns-query"),
    GOOGLE("Google (8.8.8.8)", "https://dns.google/resolve"),
    ADGUARD("AdGuard DNS", "https://dns.adguard-dns.com/resolve"),
    QUAD9("Quad9 (9.9.9.9)", "https://dns.quad9.net:5053/dns-query"),
    CUSTOM("Custom DoH URL", "");

    companion object {
        fun fromRaw(raw: String?): SecureDnsPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

data class NetworkQualityPrefs(
    val wifiQuality: AudioQuality = AudioQuality.HIGH,
    val mobileQuality: AudioQuality = AudioQuality.MEDIUM,
    val downloadQuality: AudioQuality = AudioQuality.HIGH,
    val smallArtworkOnMobileData: Boolean = false,
    val downloadedOnlyMode: Boolean = false,
    val autoDownloadPlaylistTracks: Boolean = false,
    val secureDnsPreset: SecureDnsPreset = SecureDnsPreset.SYSTEM,
    val customDnsUrl: String = ""
)

enum class AppTextScale(val label: String, val multiplier: Float) {
    SMALL("Small", 0.90f),
    DEFAULT("Default", 1.00f),
    LARGE("Large", 1.14f);

    companion object {
        fun fromRaw(raw: String?): AppTextScale =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

data class CustomEqPreset(
    val id: String,
    val name: String,
    val settings: EqualizerSettings
)

data class BlocklistState(
    val blockedTrackIds: Set<String> = emptySet(),
    val blockedTrackLabels: Map<String, String> = emptyMap(),
    val blockedArtists: Set<String> = emptySet(),
    val dislikedTrackIds: Set<String> = emptySet(),
    val skipDislikedSongs: Boolean = true
) {
    fun isTrackBlocked(track: Track): Boolean {
        if (track.id in blockedTrackIds) return true
        val normArtist = track.artist.trim().lowercase()
        if (normArtist.isNotEmpty() && blockedArtists.any { normArtist.contains(it.lowercase()) }) {
            return true
        }
        return false
    }

    fun isTrackDisliked(trackId: String): Boolean = trackId in dislikedTrackIds
}

enum class AnalyticsRange(val days: Int?) {
    SEVEN_DAYS(7),
    THIRTY_DAYS(30),
    ALL_TIME(null)
}

data class ListeningSessionRecord(
    val trackId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val moodTag: MoodCategory,
    val listenedMs: Long,
    val timestampMs: Long
)

data class ArtistListeningSummary(
    val artist: String,
    val totalListenedMs: Long,
    val playCount: Int,
    val firstListenedAtMs: Long,
    val topTrackTitle: String,
    val thumbnailUrl: String
)

data class GenreListeningSummary(
    val mood: MoodCategory,
    val totalListenedMs: Long,
    val playCount: Int,
    val shareFraction: Float
)

data class AnalyticsSnapshot(
    val range: AnalyticsRange = AnalyticsRange.THIRTY_DAYS,
    val totalListenedMs: Long = 0L,
    val totalSessions: Int = 0,
    val topGenres: List<GenreListeningSummary> = emptyList(),
    val topArtists: List<ArtistListeningSummary> = emptyList(),
    val recentSessions: List<ListeningSessionRecord> = emptyList()
)
