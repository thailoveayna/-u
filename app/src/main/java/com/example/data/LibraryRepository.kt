package com.example.data

import android.content.Context
import com.example.model.AudioQuality
import com.example.model.SearchHistoryEntry
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.model.sanitizeFirestoreId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

interface LibraryRepository {
    fun observeUserSettings(): Flow<UserSettings>
    suspend fun saveUserSettings(customInstanceUrl: String, preferredQuality: AudioQuality): Result<Unit>
    fun observeLikedSongs(): Flow<List<Track>>
    suspend fun toggleLikedSong(track: Track, currentlyLiked: Boolean): Result<Boolean>
    fun observePlaylists(): Flow<List<UserPlaylist>>
    suspend fun createPlaylist(name: String, description: String = "", initialTrack: Track? = null): Result<String>
    suspend fun updatePlaylistTracks(playlist: UserPlaylist, updatedTracks: List<Track>): Result<Unit>
    suspend fun renamePlaylist(playlistId: String, newName: String): Result<Unit>
    suspend fun deletePlaylist(playlistId: String): Result<Unit>
    fun observeSearchHistory(): Flow<List<SearchHistoryEntry>>
    suspend fun recordSearchQuery(query: String): Result<Unit>
    suspend fun deleteSearchHistoryItem(entryId: String): Result<Unit>
}

/**
 * Device-local repository used when the user chooses "Continue as Guest".
 * Never touches Firebase Auth or Firestore; persists likes, playlists, search history,
 * and custom Piped/Invidious server URL locally in SharedPreferences.
 */
class LocalGuestLibraryRepository(context: Context) : LibraryRepository {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    private val _likedSongs = MutableStateFlow(loadLikedSongs())
    private val _playlists = MutableStateFlow(loadPlaylists())
    private val _searchHistory = MutableStateFlow(loadSearchHistory())

    companion object {
        private const val PREFS_NAME = "auramusic_guest_library_v1"
        private const val KEY_INSTANCE_URL = "custom_instance_url"
        private const val KEY_QUALITY = "preferred_quality"
        private const val KEY_LIKED = "liked_songs_json"
        private const val KEY_PLAYLISTS = "playlists_json"
        private const val KEY_HISTORY = "search_history_json"
    }

    override fun observeUserSettings(): Flow<UserSettings> = _settings.asStateFlow()

    override suspend fun saveUserSettings(
        customInstanceUrl: String,
        preferredQuality: AudioQuality
    ): Result<Unit> {
        val cleanUrl = customInstanceUrl.trim().take(300)
        prefs.edit()
            .putString(KEY_INSTANCE_URL, cleanUrl)
            .putString(KEY_QUALITY, preferredQuality.name)
            .apply()
        _settings.value = UserSettings(
            userId = "guest",
            displayName = "Guest",
            customInstanceUrl = cleanUrl,
            preferredQuality = preferredQuality
        )
        return Result.success(Unit)
    }

    override fun observeLikedSongs(): Flow<List<Track>> = _likedSongs.asStateFlow()

    override suspend fun toggleLikedSong(track: Track, currentlyLiked: Boolean): Result<Boolean> {
        val current = _likedSongs.value
        val updated = if (currentlyLiked) {
            current.filterNot { it.id == track.id }
        } else {
            listOf(track) + current.filterNot { it.id == track.id }
        }
        _likedSongs.value = updated
        persistLikedSongs(updated)
        return Result.success(!currentlyLiked)
    }

    override fun observePlaylists(): Flow<List<UserPlaylist>> = _playlists.asStateFlow()

    override suspend fun createPlaylist(
        name: String,
        description: String,
        initialTrack: Track?
    ): Result<String> {
        val cleanName = name.trim().take(100)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Playlist name cannot be empty"))
        val newId = "guest_pl_${UUID.randomUUID().toString().take(8)}"
        val tracks = if (initialTrack != null) listOf(initialTrack) else emptyList()
        val playlist = UserPlaylist(
            id = newId,
            name = cleanName,
            description = description.trim().take(300),
            coverUrl = initialTrack?.thumbnailUrl.orEmpty(),
            tracks = tracks
        )
        val updated = listOf(playlist) + _playlists.value
        _playlists.value = updated
        persistPlaylists(updated)
        return Result.success(newId)
    }

    override suspend fun updatePlaylistTracks(
        playlist: UserPlaylist,
        updatedTracks: List<Track>
    ): Result<Unit> {
        val bounded = updatedTracks.take(100)
        val updated = _playlists.value.map { existing ->
            if (existing.id == playlist.id) {
                existing.copy(
                    tracks = bounded,
                    coverUrl = bounded.firstOrNull()?.thumbnailUrl.orEmpty()
                )
            } else existing
        }
        _playlists.value = updated
        persistPlaylists(updated)
        return Result.success(Unit)
    }

    override suspend fun renamePlaylist(playlistId: String, newName: String): Result<Unit> {
        val clean = newName.trim().take(100)
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Playlist name cannot be empty"))
        val updated = _playlists.value.map { existing ->
            if (existing.id == playlistId) existing.copy(name = clean) else existing
        }
        _playlists.value = updated
        persistPlaylists(updated)
        return Result.success(Unit)
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> {
        val updated = _playlists.value.filterNot { it.id == playlistId }
        _playlists.value = updated
        persistPlaylists(updated)
        return Result.success(Unit)
    }

    override fun observeSearchHistory(): Flow<List<SearchHistoryEntry>> = _searchHistory.asStateFlow()

    override suspend fun recordSearchQuery(query: String): Result<Unit> {
        val clean = query.trim().take(150)
        if (clean.isEmpty()) return Result.success(Unit)
        val id = sanitizeFirestoreId("q_${clean.lowercase()}")
        val updated = (listOf(SearchHistoryEntry(id = id, query = clean)) +
            _searchHistory.value.filterNot { it.id == id }).take(15)
        _searchHistory.value = updated
        persistSearchHistory(updated)
        return Result.success(Unit)
    }

    override suspend fun deleteSearchHistoryItem(entryId: String): Result<Unit> {
        val updated = _searchHistory.value.filterNot { it.id == entryId }
        _searchHistory.value = updated
        persistSearchHistory(updated)
        return Result.success(Unit)
    }

    /**
     * Atomically applies an imported JSON backup into local device storage using either
     * [BackupImportMode.MERGE] (preserve existing + append missing) or [BackupImportMode.REPLACE].
     */
    fun restoreLibraryData(
        likedSongs: List<Track>,
        playlists: List<UserPlaylist>,
        mode: BackupImportMode
    ) {
        val finalLiked = when (mode) {
            BackupImportMode.REPLACE -> likedSongs.distinctBy { it.id }
            BackupImportMode.MERGE -> (_likedSongs.value + likedSongs).distinctBy { it.id }
        }
        val finalPlaylists = when (mode) {
            BackupImportMode.REPLACE -> playlists.distinctBy { it.id }
            BackupImportMode.MERGE -> {
                val merged = _playlists.value.associateBy { it.id }.toMutableMap()
                for (incoming in playlists) {
                    val existing = merged[incoming.id]
                    if (existing != null) {
                        val combinedTracks = (existing.tracks + incoming.tracks).distinctBy { it.id }.take(100)
                        merged[incoming.id] = existing.copy(
                            tracks = combinedTracks,
                            coverUrl = existing.coverUrl.ifBlank { combinedTracks.firstOrNull()?.thumbnailUrl.orEmpty() }
                        )
                    } else {
                        merged[incoming.id] = incoming
                    }
                }
                merged.values.toList()
            }
        }
        _likedSongs.value = finalLiked
        _playlists.value = finalPlaylists
        persistLikedSongs(finalLiked)
        persistPlaylists(finalPlaylists)
    }

    // --- JSON Serialization Helpers ---

    private fun loadSettings(): UserSettings {
        return UserSettings(
            userId = "guest",
            displayName = "Guest",
            customInstanceUrl = prefs.getString(KEY_INSTANCE_URL, "").orEmpty(),
            preferredQuality = AudioQuality.fromRaw(prefs.getString(KEY_QUALITY, AudioQuality.HIGH.name))
        )
    }

    private fun loadLikedSongs(): List<Track> {
        val raw = prefs.getString(KEY_LIKED, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::jsonToTrack) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistLikedSongs(tracks: List<Track>) {
        val arr = JSONArray()
        tracks.forEach { arr.put(trackToJson(it)) }
        prefs.edit().putString(KEY_LIKED, arr.toString()).apply()
    }

    private fun loadPlaylists(): List<UserPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val tracksArr = obj.optJSONArray("tracks") ?: JSONArray()
                val tracks = (0 until tracksArr.length()).mapNotNull { j ->
                    tracksArr.optJSONObject(j)?.let(::jsonToTrack)
                }
                UserPlaylist(
                    id = obj.optString("id", "pl_$i"),
                    name = obj.optString("name", "Playlist"),
                    description = obj.optString("description", ""),
                    coverUrl = obj.optString("coverUrl", ""),
                    tracks = tracks
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistPlaylists(playlists: List<UserPlaylist>) {
        val arr = JSONArray()
        playlists.forEach { pl ->
            val tracksArr = JSONArray()
            pl.tracks.forEach { tracksArr.put(trackToJson(it)) }
            arr.put(
                JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("description", pl.description)
                    put("coverUrl", pl.coverUrl)
                    put("tracks", tracksArr)
                }
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    private fun loadSearchHistory(): List<SearchHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val q = obj.optString("query", "").trim()
                if (q.isBlank()) null else SearchHistoryEntry(
                    id = obj.optString("id", sanitizeFirestoreId("q_$q")),
                    query = q
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistSearchHistory(entries: List<SearchHistoryEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("query", entry.query)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun trackToJson(track: Track): JSONObject = JSONObject().apply {
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("thumbnailUrl", track.thumbnailUrl)
        put("durationSec", track.durationSec)
        put("sourceType", track.sourceType.name)
        put("streamUrl", if (track.sourceType == TrackSource.PIPED) "" else track.streamUrl)
    }

    private fun jsonToTrack(obj: JSONObject): Track {
        val id = obj.optString("id", "")
        return Track(
            id = id.ifBlank { "track_${obj.hashCode()}" },
            title = obj.optString("title", "Untitled"),
            artist = obj.optString("artist", "Unknown Artist"),
            thumbnailUrl = obj.optString("thumbnailUrl", ""),
            durationSec = obj.optInt("durationSec", 0).coerceAtLeast(0),
            sourceType = TrackSource.fromRaw(obj.optString("sourceType", TrackSource.PIPED.name)),
            streamUrl = obj.optString("streamUrl", ""),
            ambientPalette = DemoCatalog.tracks.firstOrNull { it.id == id }?.ambientPalette
        )
    }
}
