package app.bellterm.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode {
    System, Light, Dark;

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }
}

/** App preferences, observed by the UI and applied live. */
data class Settings(
    val themeMode: ThemeMode = ThemeMode.System,
    val terminalThemeMode: ThemeMode = ThemeMode.System,
    val darkScheme: String = "bellterm-dark",
    val lightScheme: String = "bellterm-light",
    val font: String = "jetbrains-mono",
    val fontSize: Float = 13f,
    val vibrateOnBell: Boolean = true,
    val keepScreenOn: Boolean = false,
    val extraKeyOrder: List<ExtraKeyId> = ExtraKeyId.defaults,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _settings

    private fun load(): Settings {
        val d = Settings()
        return Settings(
            themeMode = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", d.themeMode.name)!!) }.getOrDefault(d.themeMode),
            terminalThemeMode = runCatching { ThemeMode.valueOf(prefs.getString("terminal_theme_mode", d.terminalThemeMode.name)!!) }.getOrDefault(d.terminalThemeMode),
            darkScheme = prefs.getString("dark_scheme", d.darkScheme)!!,
            lightScheme = prefs.getString("light_scheme", d.lightScheme)!!,
            font = prefs.getString("font", d.font)!!,
            fontSize = prefs.getFloat("font_size", d.fontSize),
            vibrateOnBell = prefs.getBoolean("vibrate_on_bell", d.vibrateOnBell),
            keepScreenOn = prefs.getBoolean("keep_screen_on", d.keepScreenOn),
            extraKeyOrder = ExtraKeyId.fromPreference(runCatching { prefs.getString("extra_key_order_v1", null) }.getOrNull()),
        )
    }

    fun update(change: (Settings) -> Settings) {
        val changed = change(_settings.value)
        val next = changed.copy(extraKeyOrder = ExtraKeyId.fromPreference(changed.extraKeyOrder.joinToString(",") { it.preferenceId }))
        prefs.edit()
            .putString("theme_mode", next.themeMode.name)
            .putString("terminal_theme_mode", next.terminalThemeMode.name)
            .putString("dark_scheme", next.darkScheme)
            .putString("light_scheme", next.lightScheme)
            .putString("font", next.font)
            .putFloat("font_size", next.fontSize)
            .putBoolean("vibrate_on_bell", next.vibrateOnBell)
            .putBoolean("keep_screen_on", next.keepScreenOn)
            .putString("extra_key_order_v1", next.extraKeyOrder.joinToString(",") { it.preferenceId })
            .apply()
        _settings.value = next
    }

    /** The terminal size last laid out, so a new connection starts close to it. */
    var lastGrid: IntArray
        get() = intArrayOf(prefs.getInt("cols", 80), prefs.getInt("rows", 24), prefs.getInt("cw", 0), prefs.getInt("ch", 0))
        set(value) {
            prefs.edit().putInt("cols", value[0]).putInt("rows", value[1]).putInt("cw", value[2]).putInt("ch", value[3]).apply()
        }
}
