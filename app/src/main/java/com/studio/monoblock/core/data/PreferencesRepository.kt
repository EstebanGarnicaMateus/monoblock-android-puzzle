package com.studio.monoblock.core.data

import android.content.Context
import com.studio.monoblock.core.designsystem.ColorblindMode
import com.studio.monoblock.core.designsystem.ThemeMode
import com.studio.monoblock.core.materials.MaterialType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.PAPER,
    val material: MaterialType = MaterialType.WOOL,
    val rotateMaterialPerGame: Boolean = false,
    val colorblindMode: ColorblindMode = ColorblindMode.OFF,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val playerAlias: String = "Tu_Jugador",
    val isAdFree: Boolean = false,
    val showFpsOverlay: Boolean = false
)

class PreferencesRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("monoblock_prefs", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<UserSettings> = _settings.asStateFlow()

    private fun load(): UserSettings = UserSettings(
        themeMode = ThemeMode.entries.firstOrNull { it.id == prefs.getString("theme", "paper") } ?: ThemeMode.PAPER,
        material = MaterialType.fromId(prefs.getString("material", MaterialType.WOOL.id)),
        rotateMaterialPerGame = prefs.getBoolean("rotate_material", false),
        colorblindMode = ColorblindMode.entries.firstOrNull { it.id == prefs.getString("colorblind", "off") } ?: ColorblindMode.OFF,
        soundEnabled = prefs.getBoolean("sound", true),
        hapticsEnabled = prefs.getBoolean("haptics", true),
        playerAlias = prefs.getString("alias", "Tu_Jugador") ?: "Tu_Jugador",
        isAdFree = prefs.getBoolean("ad_free", false),
        showFpsOverlay = prefs.getBoolean("show_fps", false)
    )

    fun update(transform: (UserSettings) -> UserSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("theme", next.themeMode.id)
            .putString("material", next.material.id)
            .putBoolean("rotate_material", next.rotateMaterialPerGame)
            .putString("colorblind", next.colorblindMode.id)
            .putBoolean("sound", next.soundEnabled)
            .putBoolean("haptics", next.hapticsEnabled)
            .putString("alias", next.playerAlias)
            .putBoolean("ad_free", next.isAdFree)
            .putBoolean("show_fps", next.showFpsOverlay)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
        _settings.value = UserSettings()
    }
}
