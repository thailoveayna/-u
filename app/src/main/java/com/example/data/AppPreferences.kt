package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import com.example.model.AppLanguage
import com.example.player.AiLosslessMode
import com.example.player.AudioSpectrumBus
import com.example.player.EqualizerPreset
import com.example.player.EqualizerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class VisualEffectsPrefs(
    val snowfallEnabled: Boolean = false,
    val liquidGlassEnabled: Boolean = false,
    val glassTransparency: Float = 0.55f,
    val fadeTransitionEnabled: Boolean = true,
    val fadeDurationMs: Int = 3000,
    val aiCrossfadeEnabled: Boolean = true,
    val aiLosslessUpscaleEnabled: Boolean = true,
    val aiLosslessMode: AiLosslessMode = AiLosslessMode.STUDIO_LOSSLESS
)

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    val isLowEndDevice: Boolean = Companion.initializeDeviceTier(context)
    private val defaultLiquidGlassEnabled: Boolean = !isLowEndDevice

    private val _visualEffects = MutableStateFlow(
        VisualEffectsPrefs(
            snowfallEnabled = prefs.getBoolean(KEY_SNOWFALL, false),
            liquidGlassEnabled = if (prefs.contains(KEY_LIQUID_GLASS)) {
                prefs.getBoolean(KEY_LIQUID_GLASS, defaultLiquidGlassEnabled)
            } else {
                defaultLiquidGlassEnabled
            },
            glassTransparency = prefs.getFloat(KEY_GLASS_TRANSPARENCY, 0.55f)
                .let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.55f },
            fadeTransitionEnabled = prefs.getBoolean(KEY_FADE_ENABLED, true),
            fadeDurationMs = prefs.getInt(KEY_FADE_DURATION_MS, 3000).coerceIn(600, 12_000),
            aiCrossfadeEnabled = prefs.getBoolean(KEY_AI_CROSSFADE_ENABLED, true),
            aiLosslessUpscaleEnabled = prefs.getBoolean(KEY_AI_LOSSLESS_ENABLED, true),
            aiLosslessMode = AiLosslessMode.fromName(prefs.getString(KEY_AI_LOSSLESS_MODE, null))
        )
    )
    val visualEffects: StateFlow<VisualEffectsPrefs> = _visualEffects.asStateFlow()

    private val _selectedRegionCode = MutableStateFlow(
        prefs.getString(KEY_REGION_CODE, "")?.trim()?.uppercase().orEmpty()
    )
    val selectedRegionCode: StateFlow<String> = _selectedRegionCode.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(
        AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, null))
    )
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    var hasSelectedLanguage: Boolean
        get() = prefs.getBoolean(KEY_LANGUAGE_SELECTED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LANGUAGE_SELECTED, value).apply()
        }

    var hasCompletedFirstLaunch: Boolean
        get() = prefs.getBoolean(KEY_FIRST_LAUNCH_DONE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_FIRST_LAUNCH_DONE, value).apply()
        }

    var hasPromptedLocation: Boolean
        get() = prefs.getBoolean(KEY_LOCATION_PROMPTED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_LOCATION_PROMPTED, value).apply()
        }

    var hasSeenAuthPrompt: Boolean
        get() = prefs.getBoolean(KEY_AUTH_PROMPT_SEEN, false)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTH_PROMPT_SEEN, value).apply()
        }

    var autoplayEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTOPLAY_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTOPLAY_ENABLED, value).apply()
        }

    fun setSelectedLanguage(language: AppLanguage, markOnboardingComplete: Boolean = true) {
        prefs.edit().apply {
            putString(KEY_APP_LANGUAGE, language.code)
            if (markOnboardingComplete) {
                putBoolean(KEY_LANGUAGE_SELECTED, true)
            }
            apply()
        }
        _selectedLanguage.value = language
    }

    fun refreshSelectedLanguage() {
        _selectedLanguage.value = AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, null))
    }

    fun setSnowfallEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SNOWFALL, enabled).apply()
        _visualEffects.update { it.copy(snowfallEnabled = enabled) }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
        _visualEffects.update { it.copy(liquidGlassEnabled = enabled) }
    }

    fun setGlassTransparency(transparency: Float) {
        val clamped = if (transparency.isFinite()) transparency.coerceIn(0f, 1f) else 0.55f
        prefs.edit().putFloat(KEY_GLASS_TRANSPARENCY, clamped).apply()
        _visualEffects.update { it.copy(glassTransparency = clamped) }
    }

    fun setFadeTransitionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FADE_ENABLED, enabled).apply()
        _visualEffects.update { it.copy(fadeTransitionEnabled = enabled) }
    }

    fun setFadeDurationMs(durationMs: Int) {
        val clamped = durationMs.coerceIn(600, 12_000)
        prefs.edit().putInt(KEY_FADE_DURATION_MS, clamped).apply()
        _visualEffects.update { it.copy(fadeDurationMs = clamped) }
    }

    fun setAiCrossfadeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_CROSSFADE_ENABLED, enabled).apply()
        _visualEffects.update { it.copy(aiCrossfadeEnabled = enabled) }
    }

    fun setAiLosslessUpscaleEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AI_LOSSLESS_ENABLED, enabled).apply()
        _visualEffects.update { it.copy(aiLosslessUpscaleEnabled = enabled) }
    }

    fun setAiLosslessMode(mode: AiLosslessMode) {
        prefs.edit()
            .putBoolean(KEY_AI_LOSSLESS_ENABLED, true)
            .putString(KEY_AI_LOSSLESS_MODE, mode.name)
            .apply()
        _visualEffects.update { it.copy(aiLosslessUpscaleEnabled = true, aiLosslessMode = mode) }
    }

    fun setSelectedRegionCode(code: String) {
        val normalized = code.trim().uppercase()
        prefs.edit().putString(KEY_REGION_CODE, normalized).apply()
        _selectedRegionCode.value = normalized
    }

    fun loadCachedHomeTracks(regionCode: String, moodName: String): List<com.example.model.Track> {
        val raw = prefs.getString("${KEY_HOME_CACHE_PREFIX}${regionCode}_$moodName", null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            val list = ArrayList<com.example.model.Track>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                if (id.isBlank() || title.isBlank()) continue
                val source = runCatching {
                    com.example.model.TrackSource.valueOf(obj.optString("src", "PIPED"))
                }.getOrDefault(com.example.model.TrackSource.PIPED)
                val mood = runCatching {
                    com.example.model.MoodCategory.valueOf(obj.optString("mood", moodName))
                }.getOrDefault(com.example.model.MoodCategory.ALL)
                list.add(
                    com.example.model.Track(
                        id = id,
                        title = title,
                        artist = obj.optString("artist", "Unknown Artist"),
                        thumbnailUrl = obj.optString("thumb", ""),
                        durationSec = obj.optInt("dur", 0),
                        sourceType = source,
                        streamUrl = obj.optString("url", ""),
                        moodTag = mood
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCachedHomeTracks(regionCode: String, moodName: String, tracks: List<com.example.model.Track>) {
        if (tracks.isEmpty()) return
        try {
            val arr = org.json.JSONArray()
            tracks.take(24).forEach { track ->
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("thumb", track.thumbnailUrl)
                        put("dur", track.durationSec)
                        put("src", track.sourceType.name)
                        put("url", track.streamUrl)
                        put("mood", track.moodTag.name)
                    }
                )
            }
            prefs.edit().putString("${KEY_HOME_CACHE_PREFIX}${regionCode}_$moodName", arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    var githubUpdateRepo: String
        get() = prefs.getString(KEY_GITHUB_UPDATE_REPO, "")?.trim().orEmpty()
        set(value) {
            prefs.edit().putString(KEY_GITHUB_UPDATE_REPO, value.trim()).apply()
        }

    var autoCheckUpdates: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATES, value).apply()
        }

    var skippedUpdateSignature: String
        get() = prefs.getString(KEY_SKIPPED_UPDATE_SIGNATURE, "")?.trim().orEmpty()
        set(value) {
            prefs.edit().putString(KEY_SKIPPED_UPDATE_SIGNATURE, value.trim()).apply()
        }

    var lastUpdateCheckTimeMs: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_MS, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_MS, value).apply()
        }

    // --- Studio Equalizer Persistence ---

    fun loadEqualizerSettings(): EqualizerSettings {
        val enabled = prefs.getBoolean(KEY_EQ_ENABLED, false)
        val presetName = prefs.getString(KEY_EQ_PRESET, EqualizerPreset.FLAT.name).orEmpty()
        val preset = runCatching { EqualizerPreset.valueOf(presetName) }.getOrDefault(EqualizerPreset.FLAT)
        val rawBands = prefs.getString(KEY_EQ_BANDS, null)
        val bands = if (!rawBands.isNullOrBlank()) {
            val parts = rawBands.split(",").mapNotNull { it.toFloatOrNull() }
            if (parts.size == 5) parts else preset.bandsDb
        } else {
            preset.bandsDb
        }
        val bassBoost = prefs.getFloat(KEY_EQ_BASS_BOOST, preset.bassBoost).coerceIn(0f, 1f)
        val virtualizer = prefs.getFloat(KEY_EQ_VIRTUALIZER, preset.virtualizer).coerceIn(0f, 1f)
        val preampDb = prefs.getFloat(KEY_EQ_PREAMP_DB, preset.preampDb).coerceIn(-6f, 6f)
        return EqualizerSettings(
            enabled = enabled,
            preset = preset,
            bandGainsDb = bands,
            bassBoost = bassBoost,
            virtualizer = virtualizer,
            preampDb = preampDb,
            monoAudio = prefs.getBoolean(KEY_EQ_MONO_AUDIO, false),
            stereoBalance = prefs.getFloat(KEY_EQ_STEREO_BALANCE, 0f).coerceIn(-1f, 1f),
            headphoneCrossfeed = prefs.getBoolean(KEY_EQ_CROSSFEED, false),
            nightMode = prefs.getBoolean(KEY_EQ_NIGHT_MODE, false),
            chorusDepth = prefs.getFloat(KEY_EQ_CHORUS_DEPTH, 0f).coerceIn(0f, 1f),
            flangerDepth = prefs.getFloat(KEY_EQ_FLANGER_DEPTH, 0f).coerceIn(0f, 1f),
            distortionDrive = prefs.getFloat(KEY_EQ_DISTORTION_DRIVE, 0f).coerceIn(0f, 1f),
            soundCheck = prefs.getBoolean(KEY_EQ_SOUND_CHECK, false)
        )
    }

    fun saveEqualizerSettings(settings: EqualizerSettings) {
        prefs.edit()
            .putBoolean(KEY_EQ_ENABLED, settings.enabled)
            .putString(KEY_EQ_PRESET, settings.preset.name)
            .putString(KEY_EQ_BANDS, settings.bandGainsDb.joinToString(","))
            .putFloat(KEY_EQ_BASS_BOOST, settings.bassBoost)
            .putFloat(KEY_EQ_VIRTUALIZER, settings.virtualizer)
            .putFloat(KEY_EQ_PREAMP_DB, settings.preampDb)
            .putBoolean(KEY_EQ_MONO_AUDIO, settings.monoAudio)
            .putFloat(KEY_EQ_STEREO_BALANCE, settings.stereoBalance.coerceIn(-1f, 1f))
            .putBoolean(KEY_EQ_CROSSFEED, settings.headphoneCrossfeed)
            .putBoolean(KEY_EQ_NIGHT_MODE, settings.nightMode)
            .putFloat(KEY_EQ_CHORUS_DEPTH, settings.chorusDepth.coerceIn(0f, 1f))
            .putFloat(KEY_EQ_FLANGER_DEPTH, settings.flangerDepth.coerceIn(0f, 1f))
            .putFloat(KEY_EQ_DISTORTION_DRIVE, settings.distortionDrive.coerceIn(0f, 1f))
            .putBoolean(KEY_EQ_SOUND_CHECK, settings.soundCheck)
            .apply()
    }

    // --- Persistent Disk Stream URL Cache (avoids re-extracting fresh YouTube URLs on reopen) ---

    fun loadPersistedStreamUrls(): Map<String, Triple<String, List<String>, Long>> {
        val raw = prefs.getString(KEY_STREAM_URL_CACHE, null) ?: return emptyMap()
        return try {
            val root = org.json.JSONObject(raw)
            val result = mutableMapOf<String, Triple<String, List<String>, Long>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val obj = root.optJSONObject(key) ?: continue
                val url = obj.optString("u", "")
                val ts = obj.optLong("t", 0L)
                if (url.isBlank() || ts <= 0L) continue
                val fbArr = obj.optJSONArray("f")
                val fallbacks = mutableListOf<String>()
                if (fbArr != null) {
                    for (i in 0 until fbArr.length()) {
                        val fb = fbArr.optString(i, "")
                        if (fb.isNotBlank()) fallbacks.add(fb)
                    }
                }
                result[key] = Triple(url, fallbacks, ts)
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun savePersistedStreamUrls(entries: Map<String, Triple<String, List<String>, Long>>) {
        try {
            val root = org.json.JSONObject()
            entries.entries
                .sortedByDescending { it.value.third }
                .take(80)
                .forEach { (key, triple) ->
                    val obj = org.json.JSONObject().apply {
                        put("u", triple.first)
                        put("t", triple.third)
                        val arr = org.json.JSONArray()
                        triple.second.take(3).forEach { arr.put(it) }
                        put("f", arr)
                    }
                    root.put(key, obj)
                }
            prefs.edit().putString(KEY_STREAM_URL_CACHE, root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    // --- Persistent Listening History (feeds Quick Picks & Recently Played) ---

    fun loadListeningHistory(): List<com.example.model.ListeningHistoryEntry> {
        val raw = prefs.getString(KEY_LISTENING_HISTORY, null) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            val result = ArrayList<com.example.model.ListeningHistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id", "")
                val title = obj.optString("title", "")
                if (id.isBlank() || title.isBlank()) continue
                val source = runCatching {
                    com.example.model.TrackSource.valueOf(obj.optString("src", "PIPED"))
                }.getOrDefault(com.example.model.TrackSource.PIPED)
                val mood = runCatching {
                    com.example.model.MoodCategory.valueOf(obj.optString("mood", "ALL"))
                }.getOrDefault(com.example.model.MoodCategory.ALL)
                val track = com.example.model.Track(
                    id = id,
                    title = title,
                    artist = obj.optString("artist", "Unknown Artist"),
                    thumbnailUrl = obj.optString("thumb", ""),
                    durationSec = obj.optInt("dur", 0),
                    sourceType = source,
                    streamUrl = obj.optString("url", ""),
                    moodTag = mood,
                    streamCount = obj.optLong("views", 0L),
                    vibeBadge = obj.optString("vibe", "")
                )
                result.add(
                    com.example.model.ListeningHistoryEntry(
                        track = track,
                        playCount = obj.optInt("count", 1).coerceAtLeast(1),
                        lastPlayedAtMs = obj.optLong("ts", System.currentTimeMillis())
                    )
                )
            }
            result.sortedByDescending { it.lastPlayedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveListeningHistory(entries: List<com.example.model.ListeningHistoryEntry>) {
        try {
            val arr = org.json.JSONArray()
            entries.take(50).forEach { entry ->
                val track = entry.track
                arr.put(
                    org.json.JSONObject().apply {
                        put("id", track.id)
                        put("title", track.title)
                        put("artist", track.artist)
                        put("thumb", track.thumbnailUrl)
                        put("dur", track.durationSec)
                        put("src", track.sourceType.name)
                        put("url", track.streamUrl)
                        put("mood", track.moodTag.name)
                        put("views", track.streamCount)
                        put("vibe", track.vibeBadge)
                        put("count", entry.playCount)
                        put("ts", entry.lastPlayedAtMs)
                    }
                )
            }
            prefs.edit().putString(KEY_LISTENING_HISTORY, arr.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun clearListeningHistory() {
        prefs.edit().remove(KEY_LISTENING_HISTORY).apply()
    }

    // --- Per-Track Karaoke Lyric Sync Offsets (milliseconds) ---

    fun loadLyricOffsetMs(trackId: String): Long {
        if (trackId.isBlank()) return 0L
        val raw = prefs.getString(KEY_LYRIC_OFFSETS, null) ?: return 0L
        return try {
            val root = org.json.JSONObject(raw)
            if (!root.has(trackId)) return 0L
            root.optLong(trackId, 0L).coerceIn(-25_000L, 25_000L)
        } catch (_: Exception) {
            0L
        }
    }

    fun saveLyricOffsetMs(trackId: String, offsetMs: Long) {
        if (trackId.isBlank()) return
        try {
            val raw = prefs.getString(KEY_LYRIC_OFFSETS, null)
            val root = if (raw.isNullOrBlank()) org.json.JSONObject() else org.json.JSONObject(raw)
            val clamped = offsetMs.coerceIn(-25_000L, 25_000L)
            if (clamped == 0L) {
                root.remove(trackId)
            } else {
                root.put(trackId, clamped)
            }
            // Trim oldest entries if map grows beyond 120 tracks
            if (root.length() > 120) {
                val keys = root.keys().asSequence().toList()
                val dropCount = root.length() - 120
                keys.take(dropCount).forEach { root.remove(it) }
            }
            prefs.edit().putString(KEY_LYRIC_OFFSETS, root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    companion object {
        const val LOW_END_MEMORY_CLASS_MB = 256
        const val LOW_END_CPU_CORE_THRESHOLD = 4

        @Volatile
        var isLowEndDeviceCached: Boolean = false
            private set

        /**
         * Evaluates hardware tier using RAM class, low-RAM flag, API level (AGSL requires API 33+),
         * and CPU core count. Pure function exposed for deterministic unit testing.
         */
        fun evaluateLowEndDevice(
            isLowRamDevice: Boolean,
            memoryClassMb: Int,
            sdkInt: Int,
            cpuCores: Int
        ): Boolean {
            return isLowRamDevice ||
                memoryClassMb <= LOW_END_MEMORY_CLASS_MB ||
                sdkInt < Build.VERSION_CODES.TIRAMISU ||
                cpuCores <= LOW_END_CPU_CORE_THRESHOLD
        }

        /**
         * Detects whether this device should default to flat zero-overdraw performance mode.
         */
        fun isLowEndDevice(context: Context): Boolean {
            val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val isLowRam = am?.isLowRamDevice ?: false
            val memoryClassMb = am?.memoryClass ?: LOW_END_MEMORY_CLASS_MB
            val cpuCores = Runtime.getRuntime().availableProcessors()
            return evaluateLowEndDevice(
                isLowRamDevice = isLowRam,
                memoryClassMb = memoryClassMb,
                sdkInt = Build.VERSION.SDK_INT,
                cpuCores = cpuCores
            )
        }

        /**
         * Computes and caches device tier once and synchronizes [AudioSpectrumBus.isLowEndDevice].
         */
        fun initializeDeviceTier(context: Context): Boolean {
            val lowEnd = isLowEndDevice(context)
            isLowEndDeviceCached = lowEnd
            AudioSpectrumBus.isLowEndDevice = lowEnd
            return lowEnd
        }

        private const val PREFS_NAME = "aura_app_prefs"
        private const val KEY_FIRST_LAUNCH_DONE = "has_completed_first_launch"
        private const val KEY_LOCATION_PROMPTED = "has_prompted_location"
        private const val KEY_SNOWFALL = "tet_festive_enabled_v1"
        private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
        private const val KEY_GLASS_TRANSPARENCY = "liquid_glass_transparency_v1"
        private const val KEY_FADE_ENABLED = "fade_transition_enabled"
        private const val KEY_FADE_DURATION_MS = "fade_duration_ms"
        private const val KEY_AI_CROSSFADE_ENABLED = "ai_crossfade_enabled"
        private const val KEY_AI_LOSSLESS_ENABLED = "ai_lossless_upscale_enabled_v1"
        private const val KEY_AI_LOSSLESS_MODE = "ai_lossless_upscale_mode_v1"
        private const val KEY_REGION_CODE = "selected_region_code"
        private const val KEY_HOME_CACHE_PREFIX = "home_feed_cache_"
        private const val KEY_GITHUB_UPDATE_REPO = "github_update_repo"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_SKIPPED_UPDATE_SIGNATURE = "skipped_update_signature"
        private const val KEY_LAST_UPDATE_CHECK_MS = "last_update_check_ms"
        private const val KEY_EQ_ENABLED = "eq_enabled"
        private const val KEY_EQ_PRESET = "eq_preset"
        private const val KEY_EQ_BANDS = "eq_bands_db"
        private const val KEY_EQ_BASS_BOOST = "eq_bass_boost"
        private const val KEY_EQ_VIRTUALIZER = "eq_virtualizer"
        private const val KEY_EQ_PREAMP_DB = "eq_preamp_db"
        private const val KEY_EQ_MONO_AUDIO = "eq_mono_audio"
        private const val KEY_EQ_STEREO_BALANCE = "eq_stereo_balance"
        private const val KEY_EQ_CROSSFEED = "eq_headphone_crossfeed"
        private const val KEY_EQ_NIGHT_MODE = "eq_night_mode"
        private const val KEY_EQ_CHORUS_DEPTH = "eq_chorus_depth"
        private const val KEY_EQ_FLANGER_DEPTH = "eq_flanger_depth"
        private const val KEY_EQ_DISTORTION_DRIVE = "eq_distortion_drive"
        private const val KEY_EQ_SOUND_CHECK = "eq_sound_check"
        private const val KEY_STREAM_URL_CACHE = "persisted_stream_url_cache_v1"
        private const val KEY_LISTENING_HISTORY = "listening_history_v1"
        private const val KEY_APP_LANGUAGE = "selected_app_language_v1"
        private const val KEY_LANGUAGE_SELECTED = "has_selected_app_language_v1"
        private const val KEY_LYRIC_OFFSETS = "karaoke_lyric_offsets_v1"
        private const val KEY_AUTH_PROMPT_SEEN = "has_seen_auth_prompt_v1"
        private const val KEY_AUTOPLAY_ENABLED = "autoplay_infinite_enabled"
    }
}
