package com.drhany.smilecamera.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MidnightNavy = Color(0xFF071B3A)
val RoyalMedicalBlue = Color(0xFF1557C0)
val ElectricCyan = Color(0xFF19C7D9)
val PureWhite = Color(0xFFFFFFFF)
val CoolSilver = Color(0xFFD8E1EA)

private val Scheme = darkColorScheme(
    primary = RoyalMedicalBlue,
    onPrimary = PureWhite,
    secondary = ElectricCyan,
    onSecondary = MidnightNavy,
    background = MidnightNavy,
    onBackground = PureWhite,
    surface = Color(0xFF0B2447),
    onSurface = PureWhite,
    surfaceVariant = Color(0xFF123058),
    onSurfaceVariant = CoolSilver,
    outline = CoolSilver
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PureWhite),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = PureWhite),
    bodyMedium = TextStyle(fontSize = 14.sp, color = CoolSilver),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = CoolSilver)
)

@Composable
fun DrHanySmileCameraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}
