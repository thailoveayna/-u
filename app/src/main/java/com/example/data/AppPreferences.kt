package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class VisualEffectsPrefs(
    val snowfallEnabled: Boolean = true,
    val liquidGlassEnabled: Boolean = true
)

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _visualEffects = MutableStateFlow(
        VisualEffectsPrefs(
            snowfallEnabled = prefs.getBoolean(KEY_SNOWFALL, true),
            liquidGlassEnabled = prefs.getBoolean(KEY_LIQUID_GLASS, true)
        )
    )
    val visualEffects: StateFlow<VisualEffectsPrefs> = _visualEffects.asStateFlow()

    var hasCompletedFirstLaunch: Boolean
        get() = prefs.getBoolean(KEY_FIRST_LAUNCH_DONE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_FIRST_LAUNCH_DONE, value).apply()
        }

    fun setSnowfallEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SNOWFALL, enabled).apply()
        _visualEffects.update { it.copy(snowfallEnabled = enabled) }
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIQUID_GLASS, enabled).apply()
        _visualEffects.update { it.copy(liquidGlassEnabled = enabled) }
    }

    companion object {
        private const val PREFS_NAME = "aura_app_prefs"
        private const val KEY_FIRST_LAUNCH_DONE = "has_completed_first_launch"
        private const val KEY_SNOWFALL = "snowfall_enabled"
        private const val KEY_LIQUID_GLASS = "liquid_glass_enabled"
    }
}
