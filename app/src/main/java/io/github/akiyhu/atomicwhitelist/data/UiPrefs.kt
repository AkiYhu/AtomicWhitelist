package io.github.akiyhu.atomicwhitelist.data

import android.content.Context

/** UI-only preferences (kept separate from the hook config JSON). */
class UiPrefs(context: Context) {
    private val sp = context.getSharedPreferences("ui_prefs", Context.MODE_PRIVATE)

    fun load(): ThemeSettings = ThemeSettings(
        uiStyle = UiStyle.fromKey(sp.getString("ui_style", null)),
        colorMode = ColorModeOption.fromKey(sp.getString("color_mode", null)),
        useMonet = sp.getBoolean("use_monet", true),
        accentColor = AccentColorOption.fromArgb(sp.getInt("accent_color", 0)),
        floatingBottomBar = sp.getBoolean("floating_bottom_bar", false)
    )

    fun save(settings: ThemeSettings) {
        sp.edit()
            .putString("ui_style", settings.uiStyle.key)
            .putString("color_mode", settings.colorMode.key)
            .putBoolean("use_monet", settings.useMonet)
            .putInt("accent_color", settings.accentColor.argb)
            .putBoolean("floating_bottom_bar", settings.floatingBottomBar)
            .apply()
    }
}
