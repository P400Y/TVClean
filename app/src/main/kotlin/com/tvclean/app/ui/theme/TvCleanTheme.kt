package com.tvclean.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Samsung One UI 9 Dark visual tokens:
 * - True OLED black canvas (#000000)
 * - Elevated matte dark squircle surfaces (#17171B)
 * - Hairline structural outlines (#27272E)
 * - One UI cobalt accent (#3E82F7)
 */
object TvCleanColors {
    val CharcoalBackground = Color(0xFF000000)
    val BlackSurface = Color(0xFF17171B)
    val ElevatedSurface = Color(0xFF212127)
    val BorderHairline = Color(0xFF27272E)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF98A2B3)
    val ElectricBlue = Color(0xFF3E82F7)
    val ElectricBlueMuted = Color(0xFF2D6FE3)
    val SuccessGreen = Color(0xFF22C55E)
    val CautionAmber = Color(0xFFF59E0B)
    val DangerRed = Color(0xFFEF4444)
}

private val TvCleanOneUiDarkScheme = darkColorScheme(
    primary = TvCleanColors.ElectricBlue,
    onPrimary = Color.White,
    secondary = TvCleanColors.ElevatedSurface,
    onSecondary = TvCleanColors.TextPrimary,
    background = TvCleanColors.CharcoalBackground,
    onBackground = TvCleanColors.TextPrimary,
    surface = TvCleanColors.BlackSurface,
    onSurface = TvCleanColors.TextPrimary,
    surfaceVariant = TvCleanColors.ElevatedSurface,
    onSurfaceVariant = TvCleanColors.TextSecondary,
    outline = TvCleanColors.BorderHairline,
    error = TvCleanColors.DangerRed,
    onError = Color.White
)

private val TvCleanOneUiShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val TvCleanTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        color = TvCleanColors.TextPrimary
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        color = TvCleanColors.TextPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        color = TvCleanColors.TextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = TvCleanColors.TextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = TvCleanColors.TextSecondary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = TvCleanColors.TextSecondary
    )
)

@Composable
fun TvCleanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TvCleanOneUiDarkScheme,
        shapes = TvCleanOneUiShapes,
        typography = TvCleanTypography,
        content = content
    )
}
