package com.example.data

import android.content.Context
import com.example.model.AnalyticsRange
import com.example.model.AnalyticsSnapshot
import com.example.model.AppTextScale
import com.example.model.ArtistListeningSummary
import com.example.model.AudioQuality
import com.example.model.BlocklistState
import com.example.model.CustomEqPreset
import com.example.model.GenreListeningSummary
import com.example.model.ListeningSessionRecord
import com.example.model.LyricWord
import com.example.model.LyricsLine
import com.example.model.LyricsPreferences
import com.example.model.LyricsProvider
import com.example.model.LyricsSourceOption
import com.example.model.LyricsState
import com.example.model.MoodCategory
import com.example.model.NetworkQualityPrefs
import com.example.model.SecureDnsPreset
import com.example.model.Track
import com.example.player.EqualizerPreset
import com.example.player.EqualizerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent preferences & analytics store for AuraMusic v2.9 features:
 * - Custom lyrics provider ordering, word-by-word priority, YT transcripts, romanization, pinned track lyrics
 * - Per-output device Equalizer + DSP profiles & custom named EQ presets
 * - Blocked songs, blocked artists, disliked songs & auto-skip toggle
 * - Secure DNS (DoH), Wi-Fi / Mobile / Download granular quality, Downloaded-only mode, data-saver art
 * - App-wide text size scaling
 * - Detailed listening session analytics (top genres, top artists, first-listened dates, total playtime)
 */
class AuraV29Preferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _lyricsPrefs = MutableStateFlow(loadLyricsPrefs())
    val lyricsPrefs: StateFlow<LyricsPreferences> = _lyricsPrefs.asStateFlow()

    private val _networkPrefs = MutableStateFlow(loadNetworkPrefs())
    val networkPrefs: StateFlow<NetworkQualityPrefs> = _networkPrefs.asStateFlow()

    private val _textScale = MutableStateFlow(AppTextScale.fromRaw(prefs.getString(KEY_TEXT_SCALE, null)))
    val textScale: StateFlow<AppTextScale> = _textScale.asStateFlow()

    private val _blocklist = MutableStateFlow(loadBlocklist())
    val blocklist: StateFlow<BlocklistState> = _blocklist.asStateFlow()

    private val _customEqPresets = MutableStateFlow(loadCustomEqPresets())
    val customEqPresets: StateFlow<List<CustomEqPreset>> = _customEqPresets.asStateFlow()

    private val _perOutputEqEnabled = MutableStateFlow(prefs.getBoolean(KEY_PER_OUTPUT_EQ_ENABLED, true))
    val perOutputEqEnabled: StateFlow<Boolean> = _perOutputEqEnabled.asStateFlow()

    private val _sessions = MutableStateFlow(loadListeningSessions())
    val sessions: StateFlow<List<ListeningSessionRecord>> = _sessions.asStateFlow()

    // --- Lyrics Preferences & Per-Track Pinned Lyrics ---

    fun updateLyricsPrefs(transform: (LyricsPreferences) -> LyricsPreferences) {
        val next = transform(_lyricsPrefs.value)
        _lyricsPrefs.value = next
        saveLyricsPrefs(next)
    }

    private fun loadLyricsPrefs(): LyricsPreferences {
        val rawSources = prefs.getString(KEY_LYRICS_SOURCES, null)
        val parsedSources = if (!rawSources.isNullOrBlank()) {
            runCatching {
                val arr = JSONArray(rawSources)
                val seen = LinkedHashSet<LyricsProvider>()
                val list = mutableListOf<LyricsSourceOption>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val provider = LyricsProvider.fromRaw(obj.optString("p")) ?: continue
                    if (seen.add(provider)) {
                        list.add(LyricsSourceOption(provider, obj.optBoolean("e", true)))
                    }
                }
                LyricsProvider.entries.forEach { p ->
                    if (seen.add(p)) list.add(LyricsSourceOption(p, true))
                }
                list
            }.getOrNull()
        } else null

        return LyricsPreferences(
            sources = parsedSources ?: LyricsPreferences().sources,
            preferWordByWord = prefs.getBoolean(KEY_LYRICS_WORD_BY_WORD, true),
            preferYoutubeTranscripts = prefs.getBoolean(KEY_LYRICS_PREFER_YT, false),
            allowAutoCaptions = prefs.getBoolean(KEY_LYRICS_AUTO_CAPTIONS, true),
            showRomanization = prefs.getBoolean(KEY_LYRICS_ROMANIZATION, false)
        )
    }

    private fun saveLyricsPrefs(value: LyricsPreferences) {
        val arr = JSONArray()
        value.sources.forEach { opt ->
            arr.put(JSONObject().apply {
                put("p", opt.provider.name)
                put("e", opt.enabled)
            })
        }
        prefs.edit()
            .putString(KEY_LYRICS_SOURCES, arr.toString())
            .putBoolean(KEY_LYRICS_WORD_BY_WORD, value.preferWordByWord)
            .putBoolean(KEY_LYRICS_PREFER_YT, value.preferYoutubeTranscripts)
            .putBoolean(KEY_LYRICS_AUTO_CAPTIONS, value.allowAutoCaptions)
            .putBoolean(KEY_LYRICS_ROMANIZATION, value.showRomanization)
            .apply()
    }

    fun savePinnedLyrics(trackId: String, state: LyricsState) {
        if (trackId.isBlank()) return
        runCatching {
            val root = prefs.getString(KEY_PINNED_LYRICS, null)
                ?.takeIf { it.isNotBlank() }
                ?.let { JSONObject(it) }
                ?: JSONObject()
            val obj = JSONObject()
            when (state) {
                is LyricsState.Synced -> {
                    obj.put("type", "SYNCED")
                    obj.put("source", state.source)
                    val linesArr = JSONArray()
                    state.lines.forEach { line ->
                        linesArr.put(JSONObject().apply {
                            put("t", line.timeMs)
                            put("e", line.endTimeMs)
                            put("x", line.text)
                            put("n", line.hasNativeWordSync)
                            if (line.words.isNotEmpty()) {
                                val wArr = JSONArray()
                                line.words.forEach { w ->
                                    wArr.put(JSONObject().apply {
                                        put("x", w.text)
                                        put("s", w.startMs)
                                        put("e", w.endMs)
                                    })
                                }
                                put("w", wArr)
                            }
                        })
                    }
                    obj.put("lines", linesArr)
                }
                is LyricsState.Plain -> {
                    obj.put("type", "PLAIN")
                    obj.put("source", state.source)
                    obj.put("plain", state.text)
                }
                else -> return
            }
            root.put(trackId, obj)
            if (root.length() > 40) {
                val keys = root.keys().asSequence().toList()
                keys.take(root.length() - 40).forEach { root.remove(it) }
            }
            prefs.edit().putString(KEY_PINNED_LYRICS, root.toString()).apply()
        }
    }

    fun loadPinnedLyrics(trackId: String): LyricsState? {
        if (trackId.isBlank()) return null
        val raw = prefs.getString(KEY_PINNED_LYRICS, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val obj = root.optJSONObject(trackId) ?: return null
            val source = obj.optString("source", "Pinned")
            when (obj.optString("type")) {
                "SYNCED" -> {
                    val arr = obj.optJSONArray("lines") ?: return null
                    val lines = ArrayList<LyricsLine>(arr.length())
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val text = item.optString("x", "").trim()
                        if (text.isEmpty()) continue
                        val wArr = item.optJSONArray("w")
                        val words = if (wArr != null) {
                            ArrayList<LyricWord>(wArr.length()).apply {
                                for (j in 0 until wArr.length()) {
                                    val wObj = wArr.optJSONObject(j) ?: continue
                                    add(LyricWord(wObj.optString("x"), wObj.optLong("s"), wObj.optLong("e")))
                                }
                            }
                        } else emptyList()
                        lines.add(
                            LyricsLine(
                                timeMs = item.optLong("t"),
                                text = text,
                                endTimeMs = item.optLong("e"),
                                words = words,
                                hasNativeWordSync = item.optBoolean("n", false)
                            )
                        )
                    }
                    if (lines.isNotEmpty()) LyricsState.Synced(LyricsService.enrichWordTimings(lines), "$source (Pinned)") else null
                }
                "PLAIN" -> {
                    val plain = obj.optString("plain", "").trim()
                    if (plain.isNotEmpty()) LyricsState.Plain(plain, "$source (Pinned)") else null
                }
                else -> null
            }
        }.getOrNull()
    }

    fun clearPinnedLyrics(trackId: String) {
        if (trackId.isBlank()) return
        runCatching {
            val raw = prefs.getString(KEY_PINNED_LYRICS, null) ?: return
            val root = JSONObject(raw)
            root.remove(trackId)
            prefs.edit().putString(KEY_PINNED_LYRICS, root.toString()).apply()
        }
    }

    // --- Network, Secure DNS & Download Preferences ---

    fun updateNetworkPrefs(transform: (NetworkQualityPrefs) -> NetworkQualityPrefs) {
        val next = transform(_networkPrefs.value)
        _networkPrefs.value = next
        saveNetworkPrefs(next)
    }

    private fun loadNetworkPrefs(): NetworkQualityPrefs {
        return NetworkQualityPrefs(
            wifiQuality = AudioQuality.fromRaw(prefs.getString(KEY_WIFI_QUALITY, AudioQuality.HIGH.name)),
            mobileQuality = AudioQuality.fromRaw(prefs.getString(KEY_MOBILE_QUALITY, AudioQuality.MEDIUM.name)),
            downloadQuality = AudioQuality.fromRaw(prefs.getString(KEY_DOWNLOAD_QUALITY, AudioQuality.HIGH.name)),
            smallArtworkOnMobileData = prefs.getBoolean(KEY_SMALL_ART_MOBILE, false),
            downloadedOnlyMode = prefs.getBoolean(KEY_DOWNLOADED_ONLY, false),
            autoDownloadPlaylistTracks = prefs.getBoolean(KEY_AUTO_DOWNLOAD_PLAYLIST, false),
            secureDnsPreset = SecureDnsPreset.fromRaw(prefs.getString(KEY_DNS_PRESET, SecureDnsPreset.SYSTEM.name)),
            customDnsUrl = prefs.getString(KEY_CUSTOM_DNS_URL, "").orEmpty()
        )
    }

    private fun saveNetworkPrefs(value: NetworkQualityPrefs) {
        prefs.edit()
            .putString(KEY_WIFI_QUALITY, value.wifiQuality.name)
            .putString(KEY_MOBILE_QUALITY, value.mobileQuality.name)
            .putString(KEY_DOWNLOAD_QUALITY, value.downloadQuality.name)
            .putBoolean(KEY_SMALL_ART_MOBILE, value.smallArtworkOnMobileData)
            .putBoolean(KEY_DOWNLOADED_ONLY, value.downloadedOnlyMode)
            .putBoolean(KEY_AUTO_DOWNLOAD_PLAYLIST, value.autoDownloadPlaylistTracks)
            .putString(KEY_DNS_PRESET, value.secureDnsPreset.name)
            .putString(KEY_CUSTOM_DNS_URL, value.customDnsUrl.trim())
            .apply()
    }

    // --- App-Wide Text Size Scale ---

    fun setTextScale(scale: AppTextScale) {
        prefs.edit().putString(KEY_TEXT_SCALE, scale.name).apply()
        _textScale.value = scale
    }

    // --- Blocklist (Blocked Songs, Blocked Artists, Disliked Songs) ---

    fun blockTrack(track: Track) {
        _blocklist.update { cur ->
            val next = cur.copy(
                blockedTrackIds = cur.blockedTrackIds + track.id,
                blockedTrackLabels = cur.blockedTrackLabels + (track.id to "${track.title} — ${track.artist}")
            )
            saveBlocklist(next)
            next
        }
    }

    fun unblockTrack(trackId: String) {
        _blocklist.update { cur ->
            val next = cur.copy(
                blockedTrackIds = cur.blockedTrackIds - trackId,
                blockedTrackLabels = cur.blockedTrackLabels - trackId
            )
            saveBlocklist(next)
            next
        }
    }

    fun blockArtist(artist: String) {
        val clean = artist.trim()
        if (clean.isBlank()) return
        _blocklist.update { cur ->
            val next = cur.copy(blockedArtists = cur.blockedArtists + clean)
            saveBlocklist(next)
            next
        }
    }

    fun unblockArtist(artist: String) {
        _blocklist.update { cur ->
            val next = cur.copy(blockedArtists = cur.blockedArtists - artist)
            saveBlocklist(next)
            next
        }
    }

    fun toggleDislikeTrack(trackId: String): Boolean {
        var nowDisliked = false
        _blocklist.update { cur ->
            val nextSet = if (trackId in cur.dislikedTrackIds) {
                nowDisliked = false
                cur.dislikedTrackIds - trackId
            } else {
                nowDisliked = true
                cur.dislikedTrackIds + trackId
            }
            val next = cur.copy(dislikedTrackIds = nextSet)
            saveBlocklist(next)
            next
        }
        return nowDisliked
    }

    fun setSkipDislikedSongs(enabled: Boolean) {
        _blocklist.update { cur ->
            val next = cur.copy(skipDislikedSongs = enabled)
            saveBlocklist(next)
            next
        }
    }

    private fun loadBlocklist(): BlocklistState {
        return runCatching {
            val raw = prefs.getString(KEY_BLOCKLIST, null) ?: return BlocklistState()
            val obj = JSONObject(raw)
            val ids = mutableSetOf<String>()
            val labels = mutableMapOf<String, String>()
            val tracksObj = obj.optJSONObject("tracks")
            tracksObj?.keys()?.forEach { id ->
                ids.add(id)
                labels[id] = tracksObj.optString(id, id)
            }
            val artists = mutableSetOf<String>()
            val artistsArr = obj.optJSONArray("artists")
            if (artistsArr != null) {
                for (i in 0 until artistsArr.length()) {
                    val a = artistsArr.optString(i).trim()
                    if (a.isNotEmpty()) artists.add(a)
                }
            }
            val disliked = mutableSetOf<String>()
            val dislikedArr = obj.optJSONArray("disliked")
            if (dislikedArr != null) {
                for (i in 0 until dislikedArr.length()) {
                    val d = dislikedArr.optString(i).trim()
                    if (d.isNotEmpty()) disliked.add(d)
                }
            }
            BlocklistState(
                blockedTrackIds = ids,
                blockedTrackLabels = labels,
                blockedArtists = artists,
                dislikedTrackIds = disliked,
                skipDislikedSongs = obj.optBoolean("skipDisliked", true)
            )
        }.getOrDefault(BlocklistState())
    }

    private fun saveBlocklist(state: BlocklistState) {
        runCatching {
            val obj = JSONObject().apply {
                val tObj = JSONObject()
                state.blockedTrackIds.forEach { id ->
                    tObj.put(id, state.blockedTrackLabels[id] ?: id)
                }
                put("tracks", tObj)
                put("artists", JSONArray(state.blockedArtists.toList()))
                put("disliked", JSONArray(state.dislikedTrackIds.toList()))
                put("skipDisliked", state.skipDislikedSongs)
            }
            prefs.edit().putString(KEY_BLOCKLIST, obj.toString()).apply()
        }
    }

    // --- Per-Output Device EQ Profiles & Custom Named EQ Presets ---

    fun setPerOutputEqEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PER_OUTPUT_EQ_ENABLED, enabled).apply()
        _perOutputEqEnabled.value = enabled
    }

    fun saveEqProfileForOutput(deviceKey: String, settings: EqualizerSettings) {
        if (deviceKey.isBlank()) return
        runCatching {
            val root = prefs.getString(KEY_PER_OUTPUT_EQ_MAP, null)
                ?.takeIf { it.isNotBlank() }
                ?.let { JSONObject(it) }
                ?: JSONObject()
            root.put(deviceKey, serializeEq(settings))
            prefs.edit().putString(KEY_PER_OUTPUT_EQ_MAP, root.toString()).apply()
        }
    }

    fun loadEqProfileForOutput(deviceKey: String): EqualizerSettings? {
        if (deviceKey.isBlank()) return null
        return runCatching {
            val raw = prefs.getString(KEY_PER_OUTPUT_EQ_MAP, null) ?: return null
            val obj = JSONObject(raw).optJSONObject(deviceKey) ?: return null
            deserializeEq(obj)
        }.getOrNull()
    }

    fun saveCustomEqPreset(name: String, settings: EqualizerSettings): CustomEqPreset {
        val cleanName = name.trim().take(32).ifBlank { "Custom EQ" }
        val preset = CustomEqPreset(
            id = "eq_${System.currentTimeMillis()}",
            name = cleanName,
            settings = settings.copy(enabled = true, preset = EqualizerPreset.CUSTOM)
        )
        _customEqPresets.update { cur ->
            val next = (listOf(preset) + cur.filterNot { it.name.equals(cleanName, ignoreCase = true) }).take(12)
            saveCustomEqPresetsList(next)
            next
        }
        return preset
    }

    fun deleteCustomEqPreset(id: String) {
        _customEqPresets.update { cur ->
            val next = cur.filterNot { it.id == id }
            saveCustomEqPresetsList(next)
            next
        }
    }

    private fun loadCustomEqPresets(): List<CustomEqPreset> {
        return runCatching {
            val raw = prefs.getString(KEY_CUSTOM_EQ_PRESETS, null) ?: return emptyList()
            val arr = JSONArray(raw)
            val list = ArrayList<CustomEqPreset>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val name = obj.optString("name")
                val eqObj = obj.optJSONObject("eq") ?: continue
                if (id.isNotBlank() && name.isNotBlank()) {
                    list.add(CustomEqPreset(id, name, deserializeEq(eqObj)))
                }
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun saveCustomEqPresetsList(list: List<CustomEqPreset>) {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("name", item.name)
                put("eq", serializeEq(item.settings))
            })
        }
        prefs.edit().putString(KEY_CUSTOM_EQ_PRESETS, arr.toString()).apply()
    }

    private fun serializeEq(s: EqualizerSettings): JSONObject = JSONObject().apply {
        put("en", s.enabled)
        put("pr", s.preset.name)
        put("b", s.bandGainsDb.joinToString(","))
        put("bb", s.bassBoost.toDouble())
        put("vt", s.virtualizer.toDouble())
        put("pa", s.preampDb.toDouble())
        put("mono", s.monoAudio)
        put("bal", s.stereoBalance.toDouble())
        put("xf", s.headphoneCrossfeed)
        put("nm", s.nightMode)
        put("ch", s.chorusDepth.toDouble())
        put("fl", s.flangerDepth.toDouble())
        put("dr", s.distortionDrive.toDouble())
    }

    private fun deserializeEq(obj: JSONObject): EqualizerSettings {
        val preset = runCatching { EqualizerPreset.valueOf(obj.optString("pr", "FLAT")) }
            .getOrDefault(EqualizerPreset.FLAT)
        val rawBands = obj.optString("b", "")
        val bands = rawBands.split(",").mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 5 } ?: preset.bandsDb
        return EqualizerSettings(
            enabled = obj.optBoolean("en", false),
            preset = preset,
            bandGainsDb = bands,
            bassBoost = obj.optDouble("bb", preset.bassBoost.toDouble()).toFloat().coerceIn(0f, 1f),
            virtualizer = obj.optDouble("vt", preset.virtualizer.toDouble()).toFloat().coerceIn(0f, 1f),
            preampDb = obj.optDouble("pa", preset.preampDb.toDouble()).toFloat().coerceIn(-6f, 6f),
            monoAudio = obj.optBoolean("mono", false),
            stereoBalance = obj.optDouble("bal", 0.0).toFloat().coerceIn(-1f, 1f),
            headphoneCrossfeed = obj.optBoolean("xf", false),
            nightMode = obj.optBoolean("nm", false),
            chorusDepth = obj.optDouble("ch", 0.0).toFloat().coerceIn(0f, 1f),
            flangerDepth = obj.optDouble("fl", 0.0).toFloat().coerceIn(0f, 1f),
            distortionDrive = obj.optDouble("dr", 0.0).toFloat().coerceIn(0f, 1f)
        )
    }

    // --- Listening Sessions & Analytics ---

    fun recordListeningSession(track: Track, listenedMs: Long) {
        val safeDuration = listenedMs.coerceIn(10_000L, 1_800_000L)
        val record = ListeningSessionRecord(
            trackId = track.id,
            title = track.title,
            artist = track.artist.ifBlank { "Unknown Artist" },
            thumbnailUrl = track.thumbnailUrl,
            moodTag = track.moodTag,
            listenedMs = safeDuration,
            timestampMs = System.currentTimeMillis()
        )
        _sessions.update { cur ->
            val next = (listOf(record) + cur).take(400)
            saveListeningSessions(next)
            next
        }
    }

    fun computeAnalytics(range: AnalyticsRange): AnalyticsSnapshot {
        val now = System.currentTimeMillis()
        val cutoff = range.days?.let { now - it.toLong() * 86_400_000L } ?: 0L
        val filtered = _sessions.value.filter { it.timestampMs >= cutoff }
        val totalMs = filtered.sumOf { it.listenedMs }

        val topGenres = filtered
            .groupBy { it.moodTag }
            .map { (mood, list) ->
                val ms = list.sumOf { it.listenedMs }
                GenreListeningSummary(
                    mood = mood,
                    totalListenedMs = ms,
                    playCount = list.size,
                    shareFraction = if (totalMs > 0L) (ms.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
                )
            }
            .sortedByDescending { it.totalListenedMs }
            .take(6)

        val topArtists = filtered
            .groupBy { it.artist.trim().ifBlank { "Unknown Artist" } }
            .map { (artist, list) ->
                val topTrack = list.groupBy { it.title }.maxByOrNull { it.value.size }?.key.orEmpty()
                ArtistListeningSummary(
                    artist = artist,
                    totalListenedMs = list.sumOf { it.listenedMs },
                    playCount = list.size,
                    firstListenedAtMs = list.minOfOrNull { it.timestampMs } ?: now,
                    topTrackTitle = topTrack,
                    thumbnailUrl = list.firstOrNull { it.thumbnailUrl.isNotBlank() }?.thumbnailUrl.orEmpty()
                )
            }
            .sortedByDescending { it.totalListenedMs }
            .take(10)

        return AnalyticsSnapshot(
            range = range,
            totalListenedMs = totalMs,
            totalSessions = filtered.size,
            topGenres = topGenres,
            topArtists = topArtists,
            recentSessions = filtered.take(20)
        )
    }

    private fun loadListeningSessions(): List<ListeningSessionRecord> {
        return runCatching {
            val raw = prefs.getString(KEY_SESSIONS, null) ?: return emptyList()
            val arr = JSONArray(raw)
            val list = ArrayList<ListeningSessionRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val title = obj.optString("t")
                if (id.isBlank() || title.isBlank()) continue
                val mood = runCatching { MoodCategory.valueOf(obj.optString("m", "ALL")) }
                    .getOrDefault(MoodCategory.ALL)
                list.add(
                    ListeningSessionRecord(
                        trackId = id,
                        title = title,
                        artist = obj.optString("a", "Unknown Artist"),
                        thumbnailUrl = obj.optString("img", ""),
                        moodTag = mood,
                        listenedMs = obj.optLong("dur", 120_000L),
                        timestampMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun saveListeningSessions(list: List<ListeningSessionRecord>) {
        runCatching {
            val arr = JSONArray()
            list.take(400).forEach { s ->
                arr.put(JSONObject().apply {
                    put("id", s.trackId)
                    put("t", s.title)
                    put("a", s.artist)
                    put("img", s.thumbnailUrl)
                    put("m", s.moodTag.name)
                    put("dur", s.listenedMs)
                    put("ts", s.timestampMs)
                })
            }
            prefs.edit().putString(KEY_SESSIONS, arr.toString()).apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "aura_v29_prefs"
        private const val KEY_LYRICS_SOURCES = "lyrics_sources_v1"
        private const val KEY_LYRICS_WORD_BY_WORD = "lyrics_word_by_word_v1"
        private const val KEY_LYRICS_PREFER_YT = "lyrics_prefer_yt_v1"
        private const val KEY_LYRICS_AUTO_CAPTIONS = "lyrics_auto_captions_v1"
        private const val KEY_LYRICS_ROMANIZATION = "lyrics_romanization_v1"
        private const val KEY_PINNED_LYRICS = "pinned_lyrics_v1"
        private const val KEY_WIFI_QUALITY = "wifi_quality_v1"
        private const val KEY_MOBILE_QUALITY = "mobile_quality_v1"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality_v1"
        private const val KEY_SMALL_ART_MOBILE = "small_art_mobile_v1"
        private const val KEY_DOWNLOADED_ONLY = "downloaded_only_v1"
        private const val KEY_AUTO_DOWNLOAD_PLAYLIST = "auto_dl_playlist_v1"
        private const val KEY_DNS_PRESET = "dns_preset_v1"
        private const val KEY_CUSTOM_DNS_URL = "custom_dns_url_v1"
        private const val KEY_TEXT_SCALE = "text_scale_v1"
        private const val KEY_BLOCKLIST = "blocklist_v1"
        private const val KEY_PER_OUTPUT_EQ_ENABLED = "per_output_eq_enabled_v1"
        private const val KEY_PER_OUTPUT_EQ_MAP = "per_output_eq_map_v1"
        private const val KEY_CUSTOM_EQ_PRESETS = "custom_eq_presets_v1"
        private const val KEY_SESSIONS = "listening_sessions_v1"
    }
}
