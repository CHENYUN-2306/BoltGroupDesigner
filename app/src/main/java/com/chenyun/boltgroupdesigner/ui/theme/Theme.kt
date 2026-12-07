package com.chenyun.boltgroupdesigner.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chenyun.boltgroupdesigner.data.local.ThemeMode
import androidx.compose.ui.graphics.Color

val Ink = Color(0xFF1C1C1E)
val SecondaryInk = Color(0xFF636366)
val Blue = Color(0xFF245B99)
val Navy = Color(0xFF173B68)
val Background = Color(0xFFF2F2F7)
val Divider = Color(0xFFD1D1D6)
val Success = Color(0xFF34C759)
val Warning = Color(0xFFFF9500)
val Danger = Color(0xFFFF3B30)

object DesignTokens {
    val spacing = 12.dp
    val pageGutter = 16.dp
    val cardRadius = 18.dp
    val touch = 48.dp
    val raised = 1.dp
    const val motionMillis = 140
}

private val light = lightColorScheme(
    primary = Color(0xFF0064D2), secondary = Navy, background = Background,
    surface = Color.White, onBackground = Ink, onSurface = Ink,
    onSurfaceVariant = SecondaryInk, outlineVariant = Divider,
    surfaceVariant = Color(0xFFEAF0F8), error = Color(0xFFB42318),
    secondaryContainer = Color(0xFFDCE9F7), onSecondaryContainer = Navy,
)
private val dark = darkColorScheme(
    primary = Color(0xFF58A6FF), secondary = Color(0xFFB3D6FF), background = Color(0xFF0D1117),
    surface = Color(0xFF161B22), onBackground = Color(0xFFF0F6FC), onSurface = Color(0xFFF0F6FC),
    onSurfaceVariant = Color(0xFF9BA7B4), outlineVariant = Color(0xFF343D49),
    surfaceVariant = Color(0xFF202B39), error = Color(0xFFFFA59E),
    secondaryContainer = Color(0xFF1A3858), onSecondaryContainer = Color(0xFFCAE4FF),
)
private val type = Typography(
    headlineSmall = TextStyle(fontSize = 23.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 25.sp),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 35.sp),
)
private val shapes = Shapes(medium = RoundedCornerShape(12.dp),large = RoundedCornerShape(DesignTokens.cardRadius))

@Composable
fun BoltTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val isDark = when (mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    MaterialTheme(colorScheme = if (isDark) dark else light, typography = type, shapes = shapes, content = content)
}
