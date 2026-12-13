package com.brainstorm.tv.data

import android.content.Context
import com.brainstorm.engine.TimerMode

enum class Narration(val title: String) { AUTO("For younger players"), ALWAYS("Everyone"), OFF("Never") }

/** Everything on the Settings screen. Volumes run from 0 to 10. */
data class Settings(
    val musicVolume: Int = 5,
    val effectsVolume: Int = 8,
    val presenterVolume: Int = 10,
    val presenter: Boolean = true,
    val narration: Narration = Narration.AUTO,
    val voice: String? = null,
    val explanations: Boolean = true,
    val timers: TimerMode = TimerMode.NORMAL,
    val adaptive: Boolean = true,
    val seasonal: Boolean = true,
    /** Whether a Classic game has a mystery wheel round. */
    val mystery: Boolean = true,
    val reducedMotion: Boolean = false,
    val largeText: Boolean = false,
    val highContrast: Boolean = false,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): Settings {
        val d = Settings()
        return Settings(
            musicVolume = prefs.getInt("music", d.musicVolume).coerceIn(0, 10),
            effectsVolume = prefs.getInt("effects", d.effectsVolume).coerceIn(0, 10),
            presenterVolume = prefs.getInt("voiceVolume", d.presenterVolume).coerceIn(0, 10),
            presenter = prefs.getBoolean("presenter", d.presenter),
            narration = Narration.entries.firstOrNull { it.name == prefs.getString("narration", null) } ?: d.narration,
            voice = prefs.getString("voice", null),
            explanations = prefs.getBoolean("explanations", d.explanations),
            timers = TimerMode.entries.firstOrNull { it.name == prefs.getString("timers", null) } ?: d.timers,
            adaptive = prefs.getBoolean("adaptive", d.adaptive),
            seasonal = prefs.getBoolean("seasonal", d.seasonal),
            mystery = prefs.getBoolean("mystery", d.mystery),
            reducedMotion = prefs.getBoolean("reducedMotion", d.reducedMotion),
            largeText = prefs.getBoolean("largeText", d.largeText),
            highContrast = prefs.getBoolean("highContrast", d.highContrast),
        )
    }

    fun save(s: Settings) {
        prefs.edit()
            .putInt("music", s.musicVolume)
            .putInt("effects", s.effectsVolume)
            .putInt("voiceVolume", s.presenterVolume)
            .putBoolean("presenter", s.presenter)
            .putString("narration", s.narration.name)
            .putString("voice", s.voice)
            .putBoolean("explanations", s.explanations)
            .putString("timers", s.timers.name)
            .putBoolean("adaptive", s.adaptive)
            .putBoolean("seasonal", s.seasonal)
            .putBoolean("mystery", s.mystery)
            .putBoolean("reducedMotion", s.reducedMotion)
            .putBoolean("largeText", s.largeText)
            .putBoolean("highContrast", s.highContrast)
            .apply()
    }

    var lastChampion: String?
        get() = prefs.getString("champion", null)
        set(value) = prefs.edit().putString("champion", value).apply()
}
