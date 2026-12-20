package com.localmusic.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF000000)
val Surface1 = Color(0xFF121212)
val Surface2 = Color(0xFF1C1C1E)
val Surface3 = Color(0xFF262629)
val Stroke = Color(0xFF2C2C30)
val Accent = Color(0xFFFF4D5E)
val TextMain = Color(0xFFF3F3F3)
val TextSub = Color(0xFF9B9B9F)

private val Colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1216),
    onPrimaryContainer = Color(0xFFFFD9DC),
    secondary = Surface3,
    onSecondary = TextMain,
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSub,
    outline = Stroke,
    outlineVariant = Stroke,
    error = Color(0xFFFF6B6B)
)

@Composable
fun LocalMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = Typography(),
        content = content
    )
}
