package com.oneclick.cleaner.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

// 다크 모드 퍼플 팔레트 (배경 #121016, 카드 #1E1A26, 메인 보라색 #A855F7)
private val DarkPurpleColorScheme = darkColorScheme(
    primary = Color(0xFFA855F7),
    onPrimary = Color(0xFF1F003D),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFF3E8FF),
    secondary = Color(0xFFC084FC),
    onSecondary = Color(0xFF2B0A4B),
    secondaryContainer = Color(0xFF2D223B),
    onSecondaryContainer = Color(0xFFE9D5FF),
    tertiary = Color(0xFFE879F9),
    onTertiary = Color(0xFF3B0764),
    tertiaryContainer = Color(0xFF581C87),
    onTertiaryContainer = Color(0xFFFAE8FF),
    background = Color(0xFF121016),
    onBackground = Color(0xFFF3EFFA),
    surface = Color(0xFF121016),
    onSurface = Color(0xFFF3EFFA),
    surfaceVariant = Color(0xFF1E1A26),
    onSurfaceVariant = Color(0xFFCAC4D5),
    surfaceContainerLowest = Color(0xFF0D0B10),
    surfaceContainerLow = Color(0xFF18151F),
    surfaceContainer = Color(0xFF1E1A26),
    surfaceContainerHigh = Color(0xFF272231),
    surfaceContainerHighest = Color(0xFF322C3E),
    outline = Color(0xFF494158),
    outlineVariant = Color(0xFF2E283A),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF5C1919),
    onErrorContainer = Color(0xFFFEE2E2)
)

// 라이트 모드 퍼플 팔레트 (배경 #FAF8FF, 메인 보라색 #6D28D9)
private val LightPurpleColorScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = Color(0xFF3B0764),
    tertiary = Color(0xFF9333EA),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFAE8FF),
    onTertiaryContainer = Color(0xFF4A044E),
    background = Color(0xFFFAF8FF),
    onBackground = Color(0xFF1A1523),
    surface = Color(0xFFFAF8FF),
    onSurface = Color(0xFF1A1523),
    surfaceVariant = Color(0xFFF1ECF9),
    onSurfaceVariant = Color(0xFF4F465E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF5F1FC),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEDE7F8),
    surfaceContainerHighest = Color(0xFFE5DDF3),
    outline = Color(0xFFD0C7E1),
    outlineVariant = Color(0xFFE4DDF2),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val AppTypography = Typography()

@Composable
fun OneClickCleanerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val colorScheme = if (isDark) DarkPurpleColorScheme else LightPurpleColorScheme
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !isDark
            insetsController.isAppearanceLightNavigationBars = !isDark
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
