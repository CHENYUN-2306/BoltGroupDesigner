package com.chenyun.boltgroupdesigner.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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

@Composable
fun BoltTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Blue, secondary = Navy, background = Background,
            surface = Color.White, onBackground = Ink, onSurface = Ink,
            onSurfaceVariant = SecondaryInk, outlineVariant = Divider,
            error = Color(0xFFB42318), secondaryContainer = Color(0xFFDCE9F7),
            onSecondaryContainer = Navy,
        ),
        content = content,
    )
}
