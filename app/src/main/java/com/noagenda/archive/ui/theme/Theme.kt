package com.noagenda.archive.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.noagenda.archive.data.prefs.AppThemeMode

// Inspired by noagendashow.net's signature steel-blue, broadcast crimson, and emerald accents
val NaSteelBlue = Color(0xFF457B9D)
val NaSteelBlueLight = Color(0xFF6CB4E0)
val NaCrimson = Color(0xFFE63946)
val NaMint = Color(0xFF51D4A3)
val NaGold = Color(0xFFF4C430)

private val DarkColorScheme = darkColorScheme(
    primary = NaSteelBlueLight,
    onPrimary = Color(0xFF071A26),
    primaryContainer = Color(0xFF1D4159),
    onPrimaryContainer = Color(0xFFD6EEFF),
    secondary = NaMint,
    onSecondary = Color(0xFF05261A),
    secondaryContainer = Color(0xFF123C2D),
    onSecondaryContainer = Color(0xFFAEF5D9),
    tertiary = NaCrimson,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF56151B),
    onTertiaryContainer = Color(0xFFFFDADF),
    background = Color(0xFF0E1319),
    onBackground = Color(0xFFECF1F6),
    surface = Color(0xFF141B23),
    onSurface = Color(0xFFECF1F6),
    surfaceVariant = Color(0xFF1E2833),
    onSurfaceVariant = Color(0xFF9FB0C2),
    outline = Color(0xFF314050),
    outlineVariant = Color(0xFF232F3D)
)

private val LightColorScheme = lightColorScheme(
    primary = NaSteelBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2E8F7),
    onPrimaryContainer = Color(0xFF0B2E45),
    secondary = Color(0xFF1D8F68),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCBF5E5),
    onSecondaryContainer = Color(0xFF073826),
    tertiary = NaCrimson,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDAD9),
    onTertiaryContainer = Color(0xFF410006),
    background = Color(0xFFF4F6F8),
    onBackground = Color(0xFF161C22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161C22),
    surfaceVariant = Color(0xFFE5ECF2),
    onSurfaceVariant = Color(0xFF4B5C6B),
    outline = Color(0xFFB8C6D4),
    outlineVariant = Color(0xFFD7E1EA)
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
)

@Composable
fun NoAgendaTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = AppTypography,
        content = content
    )
}
