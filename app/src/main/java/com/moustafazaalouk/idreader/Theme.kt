package com.moustafazaalouk.idreader

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Teal = Color(0xFF2FBF9E)
val Graphite = Color(0xFF0F1417)
val Surface1 = Color(0xFF161D21)
val Surface2 = Color(0xFF1D262B)
val Ink = Color(0xFFE9EFF2)
val Muted = Color(0xFF98A8AF)
val Warn = Color(0xFFE8B44C)
val Danger = Color(0xFFE2685F)
val Hairline = Color(0xFF2C3A41)

private val Colors = darkColorScheme(
    primary = Teal,
    onPrimary = Color(0xFF04231C),
    secondary = Color(0xFF8FB8AE),
    onSecondary = Color(0xFF04231C),
    background = Graphite,
    onBackground = Ink,
    surface = Surface1,
    onSurface = Ink,
    surfaceVariant = Surface2,
    onSurfaceVariant = Muted,
    error = Danger,
    onError = Color.White,
    outline = Hairline
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp)
)

@Composable
fun IdReaderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
}
