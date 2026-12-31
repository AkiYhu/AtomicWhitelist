package io.github.akiyhu.atomicwhitelist.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.akiyhu.atomicwhitelist.data.AccentColorOption
import io.github.akiyhu.atomicwhitelist.data.ColorModeOption
import io.github.akiyhu.atomicwhitelist.data.ThemeSettings
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

@Composable
fun isThemeDark(theme: ThemeSettings): Boolean {
    val systemDark = isSystemInDarkTheme()
    return theme.colorMode.isDark || (theme.colorMode.isSystem && systemDark)
}

@Composable
fun AppMiuixTheme(theme: ThemeSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isThemeDark(theme)
    val useMonet = theme.useMonet || theme.accentColor != AccentColorOption.WALLPAPER

    val seed: Color? = when {
        theme.accentColor != AccentColorOption.WALLPAPER -> Color(theme.accentColor.argb)
        useMonet && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            (if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).primary
        }
        else -> null
    }

    val colorSchemeMode = when {
        !useMonet && theme.colorMode == ColorModeOption.LIGHT -> ColorSchemeMode.Light
        !useMonet && theme.colorMode.isDark -> ColorSchemeMode.Dark
        !useMonet -> ColorSchemeMode.System
        theme.colorMode == ColorModeOption.LIGHT -> ColorSchemeMode.MonetLight
        theme.colorMode.isDark -> ColorSchemeMode.MonetDark
        else -> ColorSchemeMode.MonetSystem
    }

    val controller = remember(colorSchemeMode, seed, darkTheme) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = seed,
            isDark = darkTheme,
            paletteStyle = ThemePaletteStyle.TonalSpot,
            colorSpec = ThemeColorSpec.Spec2025
        )
    }

    MiuixTheme(controller = controller) {
        val baseColors = MiuixTheme.colorScheme
        val finalColors = if (theme.colorMode.isAmoled && darkTheme) {
            baseColors.copy(background = Color.Black, surface = Color.Black)
        } else {
            baseColors
        }
        MiuixTheme(colors = finalColors, content = content)
    }
}

@Composable
fun AppMaterialTheme(theme: ThemeSettings, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isThemeDark(theme)
    val isAmoled = theme.colorMode.isAmoled && darkTheme

    val baseScheme: ColorScheme = when {
        theme.useMonet &&
            theme.accentColor == AccentColorOption.WALLPAPER &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> curatedMaterialScheme(theme.accentColor, darkTheme)
    }

    val finalScheme = if (isAmoled) {
        baseScheme.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF151518),
            surfaceContainerHigh = Color(0xFF1D1D21)
        )
    } else {
        baseScheme
    }

    MaterialTheme(colorScheme = finalScheme, content = content)
}

@Composable
fun AppTheme(theme: ThemeSettings, content: @Composable () -> Unit) {
    AppMiuixTheme(theme) {
        AppMaterialTheme(theme) {
            content()
        }
    }
}

private fun curatedMaterialScheme(accent: AccentColorOption, dark: Boolean): ColorScheme {
    return when (accent) {
        AccentColorOption.EMERALD -> if (dark) {
            darkColorScheme(
                primary = Color(0xFF81DB9E), onPrimary = Color(0xFF00391B),
                primaryContainer = Color(0xFF00522A), onPrimaryContainer = Color(0xFF9DF8B8),
                secondary = Color(0xFFB6CCB8), secondaryContainer = Color(0xFF1B3A26),
                onSecondaryContainer = Color(0xFFD2E8D3), tertiaryContainer = Color(0xFF284F37),
                onTertiaryContainer = Color(0xFFBDF2CD)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF176B3A), onPrimary = Color.White,
                primaryContainer = Color(0xFFA6F5BD), onPrimaryContainer = Color(0xFF00210D),
                secondary = Color(0xFF4F6353), secondaryContainer = Color(0xFFD7F2DC),
                onSecondaryContainer = Color(0xFF0D2013), tertiaryContainer = Color(0xFFBCEBD0),
                onTertiaryContainer = Color(0xFF062013)
            )
        }

        AccentColorOption.VIOLET -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFCFBCFF), onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378A), onPrimaryContainer = Color(0xFFE9DDFF),
                secondary = Color(0xFFCBC2DB), secondaryContainer = Color(0xFF332D41),
                onSecondaryContainer = Color(0xFFE8DEF8), tertiaryContainer = Color(0xFF4A3C6B),
                onTertiaryContainer = Color(0xFFE9DDFF)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF6750A4), onPrimary = Color.White,
                primaryContainer = Color(0xFFE9DDFF), onPrimaryContainer = Color(0xFF22005D),
                secondary = Color(0xFF625B71), secondaryContainer = Color(0xFFE8DEF8),
                onSecondaryContainer = Color(0xFF1E192B), tertiaryContainer = Color(0xFFDCD0F7),
                onTertiaryContainer = Color(0xFF211442)
            )
        }

        AccentColorOption.CORAL -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFFFB599), onPrimary = Color(0xFF5A1D00),
                primaryContainer = Color(0xFF7D2E0A), onPrimaryContainer = Color(0xFFFFDBCE),
                secondary = Color(0xFFE7BDB0), secondaryContainer = Color(0xFF442A20),
                onSecondaryContainer = Color(0xFFFFDBCE), tertiaryContainer = Color(0xFF5D3524),
                onTertiaryContainer = Color(0xFFFFDBCE)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFFA74316), onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDBCE), onPrimaryContainer = Color(0xFF380E00),
                secondary = Color(0xFF77574B), secondaryContainer = Color(0xFFFFE2D8),
                onSecondaryContainer = Color(0xFF2C160C), tertiaryContainer = Color(0xFFFCD6C8),
                onTertiaryContainer = Color(0xFF381404)
            )
        }

        AccentColorOption.SAKURA -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFFFB0C9), onPrimary = Color(0xFF650032),
                primaryContainer = Color(0xFF8C144A), onPrimaryContainer = Color(0xFFFFD9E3),
                secondary = Color(0xFFE3BDC7), secondaryContainer = Color(0xFF442932),
                onSecondaryContainer = Color(0xFFFFD9E3), tertiaryContainer = Color(0xFF5D2D41),
                onTertiaryContainer = Color(0xFFFFD9E3)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFFA2315F), onPrimary = Color.White,
                primaryContainer = Color(0xFFFFD9E3), onPrimaryContainer = Color(0xFF3E001C),
                secondary = Color(0xFF75565F), secondaryContainer = Color(0xFFFFD9E3),
                onSecondaryContainer = Color(0xFF2C121A), tertiaryContainer = Color(0xFFFCD6D9),
                onTertiaryContainer = Color(0xFF321117)
            )
        }

        AccentColorOption.BLUE, AccentColorOption.WALLPAPER -> if (dark) {
            darkColorScheme(
                primary = Color(0xFFAEC6FF), onPrimary = Color(0xFF00315B),
                primaryContainer = Color(0xFF00497F), onPrimaryContainer = Color(0xFFD6E3FF),
                secondary = Color(0xFFC0C7DD), secondaryContainer = Color(0xFF2B3245),
                onSecondaryContainer = Color(0xFFD9E2F9), tertiaryContainer = Color(0xFF3A485F),
                onTertiaryContainer = Color(0xFFD6E3FF)
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF2864DC), onPrimary = Color.White,
                primaryContainer = Color(0xFFD9E2FF), onPrimaryContainer = Color(0xFF001945),
                secondary = Color(0xFF575E71), secondaryContainer = Color(0xFFD9E2FF),
                onSecondaryContainer = Color(0xFF141B2C), tertiaryContainer = Color(0xFFC7D6FF),
                onTertiaryContainer = Color(0xFF001B4D)
            )
        }
    }
}
