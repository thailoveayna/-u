package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VisualEffectsPrefs(
    val snowfallEnabled: Boolean = true,
    val liquidGlassEnabled: Boolean = true,
    val fadeTransitionEnabled: Boolean = true,
    val fadeDurationMs: Int = 3000
)

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _visualEffects = MutableStateFlow(
        VisualEffectsPrefs(
            snowfallEnabled = prefs.getBoolean(KEY_SNOWFALL, true),
            liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS, true),
            fadeTransitionEnabled = prefs.getBoolean(KEY_FADE_ENABLED, true),
            fadeDurationMs = prefs.getInt(KEY_FADE_DURATION_MS, 3000).coerceIn(600, 6000)
        )
    )
    val visualEffects: StateFlow<VisualEffectsPrefs> = _visualEffects.asStateFlow()

    private val _selectedRegionCode = MutableStateFlow(
        prefs.getString(KEY_REGION_CODE, "")?.trim()?.uppercase().orEmpty()
    )
    val selectedRegionCode: StateFlow<String> = _selectedRegionCode.asStateFlow()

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

    fun setSnowfallEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SNOWFALL, enabled).apply()
        _visualEffects.update { it.copy(snowfallEnabled = enabled) }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
        _visualEffects.update { it.copy(liquidGlassEnabled = enabled) }
    }

    fun setFadeTransitionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FADE_ENABLED, enabled).apply()
        _visualEffects.update { it.copy(fadeTransitionEnabled = enabled) }
    }

    fun setFadeDurationMs(durationMs: Int) {
        val clamped = durationMs.coerceIn(600, 6000)
        prefs.edit().putInt(KEY_FADE_DURATION_MS, clamped).apply()
        _visualEffects.update { it.copy(fadeDurationMs = clamped) }
    }

    fun setSelectedRegionCode(code: String) {
        val normalized = code.trim().uppercase()
        prefs.edit().putString(KEY_REGION_CODE, normalized).apply()
        _selectedRegionCode.value = normalized
    }

    companion object {
        private const val PREFS_NAME = "aura_app_prefs"
        private const val KEY_FIRST_LAUNCH_DONE = "has_completed_first_launch"
        private const val KEY_LOCATION_PROMPTED = "has_prompted_location"
        private const val KEY_SNOWFALL = "snowfall_enabled"
        private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
        private const val KEY_FADE_ENABLED = "fade_transition_enabled"
        private const val KEY_FADE_DURATION_MS = "fade_duration_ms"
        private const val KEY_REGION_CODE = "selected_region_code"
    }
}
