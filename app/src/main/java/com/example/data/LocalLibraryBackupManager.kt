package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.AudioQuality
import com.example.model.ListeningHistoryEntry
import com.example.model.MoodCategory
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BackupImportMode {
    MERGE,
    REPLACE
}

data class BackupPreferencesSnapshot(
    val regionCode: String = "",
    val preferredQuality: AudioQuality = AudioQuality.HIGH,
    val customInstanceUrl: String = "",
    val fadeTransitionEnabled: Boolean = true,
    val fadeDurationMs: Int = 3000,
    val aiCrossfadeEnabled: Boolean = true,
    val hiResDspEnabled: Boolean = true,
    val hiResDspMode: com.example.player.AiLosslessMode = com.example.player.AiLosslessMode.STUDIO_LOSSLESS,
    val liquidGlassEnabled: Boolean = true,
    val glassTransparency: Float = 0.55f,
    val snowfallEnabled: Boolean = true
)

data class ParsedLibraryBackup(
    val schemaVersion: Int,
    val exportedAtMs: Long,
    val likedSongs: List<Track>,
    val playlists: List<UserPlaylist>,
    val listeningHistory: List<ListeningHistoryEntry>,
    val preferences: BackupPreferencesSnapshot
)

/**
 * Portable JSON Library Backup & Restore engine for Local Device Mode.
 * Uses Android Storage Access Framework (SAF) URIs — zero broad storage permissions required.
 */
object LocalLibraryBackupManager {

    private const val CURRENT_SCHEMA_VERSION = 1
    private const val APP_IDENTIFIER = "AuraMusic"
    private const val MAX_BACKUP_FILE_BYTES = 10 * 1024 * 1024 // 10 MB safety ceiling

    fun defaultBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "auramusic_backup_$stamp.json"
    }

    fun serializeToJson(
        likedSongs: List<Track>,
        playlists: List<UserPlaylist>,
        listeningHistory: List<ListeningHistoryEntry>,
        userSettings: UserSettings,
        visualEffects: VisualEffectsPrefs,
        regionCode: String
    ): String {
        val root = JSONObject().apply {
            put("app", APP_IDENTIFIER)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAtMs", System.currentTimeMillis())

            put(
                "preferences",
                JSONObject().apply {
                    put("regionCode", regionCode.trim().uppercase(Locale.ROOT))
                    put("preferredQuality", userSettings.preferredQuality.name)
                    put("customInstanceUrl", userSettings.customInstanceUrl.trim())
                    put("fadeTransitionEnabled", visualEffects.fadeTransitionEnabled)
                    put("fadeDurationMs", visualEffects.fadeDurationMs.coerceIn(600, 12_000))
                    put("aiCrossfadeEnabled", visualEffects.aiCrossfadeEnabled)
                    put("hiResDspEnabled", visualEffects.aiLosslessUpscaleEnabled)
                    put("hiResDspMode", visualEffects.aiLosslessMode.name)
                    put("liquidGlassEnabled", visualEffects.liquidGlassEnabled)
                    put("glassTransparency", visualEffects.glassTransparency.coerceIn(0f, 1f).toDouble())
                    put("snowfallEnabled", visualEffects.snowfallEnabled)
                }
            )

            put(
                "likedSongs",
                JSONArray().apply {
                    likedSongs.forEach { put(trackToJson(it)) }
                }
            )

            put(
                "playlists",
                JSONArray().apply {
                    playlists.forEach { pl ->
                        put(
                            JSONObject().apply {
                                put("id", pl.id)
                                put("name", pl.name)
                                put("description", pl.description)
                                put("coverUrl", pl.coverUrl)
                                put(
                                    "tracks",
                                    JSONArray().apply {
                                        pl.tracks.forEach { put(trackToJson(it)) }
                                    }
                                )
                            }
                        )
                    }
                }
            )

            put(
                "listeningHistory",
                JSONArray().apply {
                    listeningHistory.take(50).forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("track", trackToJson(entry.track))
                                put("playCount", entry.playCount.coerceAtLeast(1))
                                put("lastPlayedAtMs", entry.lastPlayedAtMs)
                            }
                        )
                    }
                }
            )
        }
        return root.toString(2)
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        jsonContent: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Cannot open destination document")
            out.use { stream ->
                stream.write(jsonContent.toByteArray(Charsets.UTF_8))
                stream.flush()
            }
        }
    }

    suspend fun parseAndValidateFromUri(
        context: Context,
        uri: Uri
    ): Result<ParsedLibraryBackup> = withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > MAX_BACKUP_FILE_BYTES) {
                    throw IllegalArgumentException("Backup file is too large (max 10 MB)")
                }
                bytes
            } ?: throw IllegalStateException("Cannot read selected file")

            val rawText = rawBytes.toString(Charsets.UTF_8).trim()
            if (rawText.isEmpty() || !rawText.startsWith("{")) {
                throw IllegalArgumentException("Invalid JSON format")
            }

            parseBackupJson(rawText)
        }
    }

    fun parseBackupJson(rawJson: String): ParsedLibraryBackup {
        val root = JSONObject(rawJson)
        val app = root.optString("app", "")
        val version = root.optInt("schemaVersion", 0)
        val hasLibraryPayload = root.has("likedSongs") || root.has("playlists") || root.has("listeningHistory") || root.has("preferences")
        if ((app.isNotBlank() && !app.equals(APP_IDENTIFIER, ignoreCase = true)) ||
            (version !in 1..CURRENT_SCHEMA_VERSION && !hasLibraryPayload)
        ) {
            throw IllegalArgumentException("File is not a valid AuraMusic backup")
        }

        val exportedAtMs = root.optLong("exportedAtMs", System.currentTimeMillis())

        val prefsObj = root.optJSONObject("preferences")
        val prefs = BackupPreferencesSnapshot(
            regionCode = prefsObj?.optString("regionCode", "")?.trim()?.uppercase(Locale.ROOT).orEmpty(),
            preferredQuality = AudioQuality.fromRaw(prefsObj?.optString("preferredQuality", AudioQuality.HIGH.name)),
            customInstanceUrl = prefsObj?.optString("customInstanceUrl", "")?.trim()?.take(300).orEmpty(),
            fadeTransitionEnabled = prefsObj?.optBoolean("fadeTransitionEnabled", true) ?: true,
            fadeDurationMs = (prefsObj?.optInt("fadeDurationMs", 3000) ?: 3000).coerceIn(600, 12_000),
            aiCrossfadeEnabled = prefsObj?.optBoolean("aiCrossfadeEnabled", true) ?: true,
            hiResDspEnabled = prefsObj?.optBoolean("hiResDspEnabled", true) ?: true,
            hiResDspMode = com.example.player.AiLosslessMode.fromName(prefsObj?.optString("hiResDspMode", null)),
            liquidGlassEnabled = prefsObj?.optBoolean("liquidGlassEnabled", true) ?: true,
            glassTransparency = (prefsObj?.optDouble("glassTransparency", 0.55) ?: 0.55)
                .toFloat()
                .let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.55f },
            snowfallEnabled = prefsObj?.optBoolean("snowfallEnabled", true) ?: true
        )

        val likedArr = root.optJSONArray("likedSongs") ?: JSONArray()
        val likedSongs = buildList {
            val seen = HashSet<String>()
            for (i in 0 until likedArr.length()) {
                val track = likedArr.optJSONObject(i)?.let(::jsonToTrack) ?: continue
                if (seen.add(track.id)) add(track)
            }
        }

        val playlistsArr = root.optJSONArray("playlists") ?: JSONArray()
        val playlists = buildList {
            for (i in 0 until playlistsArr.length()) {
                val obj = playlistsArr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim().take(100)
                if (name.isBlank()) continue
                val id = obj.optString("id", "").trim().ifBlank { "imported_pl_${i}_${name.hashCode().toUInt()}" }
                val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
                val tracks = buildList {
                    val seen = HashSet<String>()
                    for (j in 0 until tracksArr.length()) {
                        val t = tracksArr.optJSONObject(j)?.let(::jsonToTrack) ?: continue
                        if (seen.add(t.id)) add(t)
                    }
                }.take(100)
                add(
                    UserPlaylist(
                        id = id,
                        name = name,
                        description = obj.optString("description", "").trim().take(300),
                        coverUrl = obj.optString("coverUrl", "").ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() },
                        tracks = tracks
                    )
                )
            }
        }

        val historyArr = root.optJSONArray("listeningHistory") ?: JSONArray()
        val listeningHistory = buildList {
            val seen = HashSet<String>()
            for (i in 0 until historyArr.length()) {
                val obj = historyArr.optJSONObject(i) ?: continue
                val trackObj = obj.optJSONObject("track") ?: obj
                val track = jsonToTrack(trackObj) ?: continue
                if (!seen.add(track.id)) continue
                add(
                    ListeningHistoryEntry(
                        track = track,
                        playCount = obj.optInt("playCount", obj.optInt("count", 1)).coerceAtLeast(1),
                        lastPlayedAtMs = obj.optLong("lastPlayedAtMs", obj.optLong("ts", System.currentTimeMillis()))
                    )
                )
            }
        }.sortedByDescending { it.lastPlayedAtMs }.take(50)

        return ParsedLibraryBackup(
            schemaVersion = if (version > 0) version else CURRENT_SCHEMA_VERSION,
            exportedAtMs = exportedAtMs,
            likedSongs = likedSongs,
            playlists = playlists,
            listeningHistory = listeningHistory,
            preferences = prefs
        )
    }

    private fun trackToJson(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("thumbnailUrl", track.thumbnailUrl)
        put("durationSec", track.durationSec)
        put("sourceType", track.sourceType.name)
        put("streamUrl", if (track.sourceType == TrackSource.PIPED) "" else track.streamUrl)
        put("moodTag", track.moodTag.name)
        put("streamCount", track.streamCount)
        put("isOfficialChannel", track.isOfficialChannel)
    }

    private fun jsonToTrack(obj: JSONObject): Track? {
        val id = obj.optString("id", "").trim()
        val title = obj.optString("title", "").trim()
        if (id.isBlank() || title.isBlank()) return null
        val source = TrackSource.fromRaw(obj.optString("sourceType", TrackSource.PIPED.name))
        val mood = runCatching {
            MoodCategory.valueOf(obj.optString("moodTag", MoodCategory.ALL.name))
        }.getOrDefault(MoodCategory.ALL)
        return Track(
            id = id,
            title = title,
            artist = obj.optString("artist", "Unknown Artist").trim().ifBlank { "Unknown Artist" },
            thumbnailUrl = obj.optString("thumbnailUrl", "").trim(),
            durationSec = obj.optInt("durationSec", 0).coerceAtLeast(0),
            sourceType = source,
            streamUrl = obj.optString("streamUrl", "").trim(),
            moodTag = mood,
            streamCount = obj.optLong("streamCount", 0L).coerceAtLeast(0L),
            isOfficialChannel = obj.optBoolean("isOfficialChannel", false),
            ambientPalette = DemoCatalog.tracks.firstOrNull { it.id == id }?.ambientPalette
        )
    }
}
