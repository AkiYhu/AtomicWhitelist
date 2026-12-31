package io.github.akiyhu.atomicwhitelist.data

import androidx.compose.ui.graphics.ImageBitmap

enum class UiStyle(val key: String, val label: String) {
    MIUIX("miuix", "Miuix"),
    MD3("md3", "Material 3");

    companion object {
        fun fromKey(key: String?): UiStyle = entries.firstOrNull { it.key == key } ?: MIUIX
    }
}

enum class ColorModeOption(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色"),
    DARK("dark", "深色"),
    AMOLED("amoled", "纯黑");

    val isSystem: Boolean get() = this == SYSTEM
    val isDark: Boolean get() = this == DARK || this == AMOLED
    val isAmoled: Boolean get() = this == AMOLED

    companion object {
        fun fromKey(key: String?): ColorModeOption =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class AccentColorOption(val argb: Int, val label: String) {
    WALLPAPER(0, "壁纸"),
    BLUE(0xFF3482FF.toInt(), "海蓝"),
    EMERALD(0xFF2EAD65.toInt(), "翡翠"),
    VIOLET(0xFF7B61FF.toInt(), "紫藤"),
    CORAL(0xFFE86A33.toInt(), "珊瑚"),
    SAKURA(0xFFD84B84.toInt(), "樱粉");

    companion object {
        fun fromArgb(argb: Int): AccentColorOption =
            entries.firstOrNull { it.argb == argb } ?: WALLPAPER
    }
}

data class ThemeSettings(
    val uiStyle: UiStyle = UiStyle.MIUIX,
    val colorMode: ColorModeOption = ColorModeOption.SYSTEM,
    val useMonet: Boolean = true,
    val accentColor: AccentColorOption = AccentColorOption.WALLPAPER,
    val floatingBottomBar: Boolean = false
)

data class AppEntry(
    val packageName: String,
    val label: String,
    val isMediaLikely: Boolean,
    val isSystemApp: Boolean,
    val isInstalled: Boolean = true,
    val icon: ImageBitmap? = null
)

enum class PickerMode(val title: String, val hint: String) {
    ADD("添加应用", "勾选后会追加到白名单，可在原子随身听编辑页「其他音源」中选择"),
    EXCLUDE("排除应用", "被排除的应用会从原子随身听的所有白名单中移除")
}
