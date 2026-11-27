package com.fleetguard.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Accent = Color(0xFFE82127)
val Surface1 = Color(0xFF111214)
val CardBg = Color(0xFF17181B)
val Divider = Color(0xFF2A2B2E)
val TextSecondary = Color(0xFFA1A1A6)
val TextTertiary = Color(0xFF6E6E73)
val StatusOk = Color(0xFF30D158)
val StatusWarn = Color(0xFFFFD60A)
val StatusCritical = Color(0xFFFF453A)
val StatusInfo = Color(0xFF0A84FF)

private val Scheme = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = Accent,
    onSecondary = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Surface1,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1D20),
    onSurfaceVariant = TextSecondary,
    outline = Divider,
    error = StatusCritical,
    secondaryContainer = Color(0xFF26272B),
    onSecondaryContainer = Color.White
)

@Composable
fun FleetGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
