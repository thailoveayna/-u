package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.model.AudioQuality
import com.example.model.SearchHistoryEntry
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.UserPlaylist
import com.example.model.UserSettings
import com.example.model.sanitizeFirestoreId
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserSettingsDoc(
    val userId: String = "",
    val displayName: String = "",
    val customInstanceUrl: String = "",
    val preferredQuality: String = AudioQuality.HIGH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LikedSongDoc(
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Long = 0L,
    val sourceType: String = TrackSource.PIPED.name,
    val streamUrl: String = "",
    @ServerTimestamp val likedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudLibraryRepository(private val db: FirebaseFirestore) : LibraryRepository {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        require(!uid.isNullOrBlank()) { "User must be signed in with Google before accessing Firestore." }
        return uid
    }

    // --- USER SETTINGS ---

    override fun observeUserSettings(): Flow<UserSettings> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        UserSettings(
                            userId = uid,
                            displayName = auth.currentUser?.displayName.orEmpty(),
                            customInstanceUrl = "",
                            preferredQuality = AudioQuality.HIGH
                        )
                    } else {
                        val doc = snapshot.toObject(
                            UserSettingsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        UserSettings(
                            userId = doc?.userId?.ifBlank { uid } ?: uid,
                            displayName = doc?.displayName ?: auth.currentUser?.displayName.orEmpty(),
                            customInstanceUrl = doc?.customInstanceUrl.orEmpty(),
                            preferredQuality = AudioQuality.fromRaw(doc?.preferredQuality)
                        )
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    override suspend fun saveUserSettings(
        customInstanceUrl: String,
        preferredQuality: AudioQuality
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val cleanUrl = customInstanceUrl.trim().take(300)
            val displayName = (auth.currentUser?.displayName ?: "Listener").take(100)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to displayName,
                        "customInstanceUrl" to cleanUrl,
                        "preferredQuality" to preferredQuality.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to displayName,
                        "customInstanceUrl" to cleanUrl,
                        "preferredQuality" to preferredQuality.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- LIKED SONGS ---

    override fun observeLikedSongs(): Flow<List<Track>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/likedSongs"
        emitAll(
            db.collection("users").document(uid).collection("likedSongs")
                .orderBy("likedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { docSnap ->
                        val doc = docSnap.toObject(
                            LikedSongDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: return@mapNotNull null
                        val tid = doc.trackId.ifBlank { docSnap.id }
                        Track(
                            id = tid,
                            title = doc.title.ifBlank { "Untitled" },
                            artist = doc.artist.ifBlank { "Unknown Artist" },
                            thumbnailUrl = doc.thumbnailUrl,
                            durationSec = doc.durationSec.toInt().coerceAtLeast(0),
                            sourceType = TrackSource.fromRaw(doc.sourceType),
                            streamUrl = doc.streamUrl,
                            ambientPalette = DemoCatalog.tracks.firstOrNull { it.id == tid }?.ambientPalette
                        )
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun toggleLikedSong(track: Track, currentlyLiked: Boolean): Result<Boolean> {
        val docId = sanitizeFirestoreId(track.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/likedSongs/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("likedSongs").document(docId)
            docPath = docRef.path
            if (currentlyLiked) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val existing = docRef.get().await()
                if (existing.exists()) {
                    docRef.update(
                        mapOf(
                            "title" to track.title.take(250).ifBlank { "Untitled" },
                            "artist" to track.artist.take(200).ifBlank { "Unknown Artist" },
                            "thumbnailUrl" to track.thumbnailUrl.take(1000),
                            "durationSec" to track.durationSec.coerceIn(0, 86400),
                            "sourceType" to track.sourceType.name,
                            "streamUrl" to (if (track.sourceType == TrackSource.PIPED) "" else track.streamUrl.take(2000)),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    val payload = mapOf(
                        "trackId" to track.id.take(200).ifBlank { docId },
                        "title" to track.title.take(250).ifBlank { "Untitled" },
                        "artist" to track.artist.take(200).ifBlank { "Unknown Artist" },
                        "thumbnailUrl" to track.thumbnailUrl.take(1000),
                        "durationSec" to track.durationSec.coerceIn(0, 86400),
                        "sourceType" to track.sourceType.name,
                        "streamUrl" to (if (track.sourceType == TrackSource.PIPED) "" else track.streamUrl.take(2000)),
                        "likedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(payload).await()
                }
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (currentlyLiked) OperationType.DELETE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- PLAYLISTS ---

    override fun observePlaylists(): Flow<List<UserPlaylist>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/playlists"
        emitAll(
            db.collection("users").document(uid).collection("playlists")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.map { docSnap ->
                        val rawData = docSnap.data.orEmpty()
                        val rawTracks = (rawData["tracks"] as? List<*>)
                            ?.mapNotNull { entry -> (entry as? Map<*, *>)?.let(::mapToTrack) }
                            ?: emptyList()
                        UserPlaylist(
                            id = docSnap.id,
                            name = (rawData["name"] as? String).orEmpty().ifBlank { "Untitled Playlist" },
                            description = (rawData["description"] as? String).orEmpty(),
                            coverUrl = (rawData["coverUrl"] as? String).orEmpty(),
                            tracks = rawTracks
                        )
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun createPlaylist(name: String, description: String, initialTrack: Track?): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Playlist name cannot be empty" }
            val cleanDesc = description.trim().take(300)
            val docRef = db.collection("users").document(uid).collection("playlists").document()
            docPath = docRef.path
            val initialTracks = if (initialTrack != null) listOf(trackToMap(initialTrack)) else emptyList()
            val coverUrl = initialTrack?.thumbnailUrl.orEmpty().take(1000)
            val payload = mapOf(
                "name" to cleanName,
                "description" to cleanDesc,
                "coverUrl" to coverUrl,
                "tracks" to initialTracks,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun updatePlaylistTracks(playlist: UserPlaylist, updatedTracks: List<Track>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists/${playlist.id}"
        return try {
            val uid = requireUserId()
            require(playlist.id.isNotBlank()) { "Playlist ID required" }
            val bounded = updatedTracks.take(100)
            val docRef = db.collection("users").document(uid).collection("playlists").document(playlist.id)
            docPath = docRef.path
            val coverUrl = bounded.firstOrNull()?.thumbnailUrl.orEmpty().take(1000)
            docRef.update(
                mapOf(
                    "coverUrl" to coverUrl,
                    "tracks" to bounded.map(::trackToMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun renamePlaylist(playlistId: String, newName: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            val cleanName = newName.trim().take(100)
            require(cleanName.isNotEmpty()) { "Playlist name cannot be empty" }
            val docRef = db.collection("users").document(uid).collection("playlists").document(playlistId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deletePlaylist(playlistId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/playlists/$playlistId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("playlists").document(playlistId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- SEARCH HISTORY ---

    override fun observeSearchHistory(): Flow<List<SearchHistoryEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/searchHistory"
        emitAll(
            db.collection("users").document(uid).collection("searchHistory")
                .orderBy("searchedAt", Query.Direction.DESCENDING)
                .limit(15)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { docSnap ->
                        val q = docSnap.getString("query")?.trim().orEmpty()
                        if (q.isBlank()) null else SearchHistoryEntry(id = docSnap.id, query = q)
                    }
                }
                .catch { error ->
                    logIfActiveUser(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun recordSearchQuery(query: String): Result<Unit> {
        val cleanQuery = query.trim().take(150)
        if (cleanQuery.isEmpty()) return Result.success(Unit)
        val docId = com.example.model.searchHistoryDocId(cleanQuery)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searchHistory/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("searchHistory").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(mapOf("searchedAt" to FieldValue.serverTimestamp())).await()
            } else {
                docRef.set(
                    mapOf(
                        "query" to cleanQuery,
                        "searchedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    override suspend fun deleteSearchHistoryItem(entryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searchHistory/$entryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("searchHistory").document(entryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- HELPERS ---

    private fun trackToMap(track: Track): Map<String, Any> = mapOf(
        "trackId" to track.id.take(200),
        "title" to track.title.take(250).ifBlank { "Untitled" },
        "artist" to track.artist.take(200).ifBlank { "Unknown Artist" },
        "thumbnailUrl" to track.thumbnailUrl.take(1000),
        "durationSec" to track.durationSec.coerceIn(0, 86400),
        "sourceType" to track.sourceType.name,
        "streamUrl" to (if (track.sourceType == TrackSource.PIPED) "" else track.streamUrl.take(2000))
    )

    private fun mapToTrack(map: Map<*, *>): Track {
        val tid = (map["trackId"] as? String).orEmpty()
        return Track(
            id = tid.ifBlank { "track_${map.hashCode()}" },
            title = (map["title"] as? String).orEmpty().ifBlank { "Untitled" },
            artist = (map["artist"] as? String).orEmpty().ifBlank { "Unknown Artist" },
            thumbnailUrl = (map["thumbnailUrl"] as? String).orEmpty(),
            durationSec = (map["durationSec"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
            sourceType = TrackSource.fromRaw(map["sourceType"] as? String),
            streamUrl = (map["streamUrl"] as? String).orEmpty(),
            ambientPalette = DemoCatalog.tracks.firstOrNull { it.id == tid }?.ambientPalette
        )
    }

    private fun logIfActiveUser(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
