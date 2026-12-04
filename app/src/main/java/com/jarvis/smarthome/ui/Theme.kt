package com.jarvis.smarthome.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF070B16)
val NavyDeep = Color(0xFF05070F)
val Card = Color(0xFF121A2C)
val CardEdge = Color(0xFF24304A)
val Gold = Color(0xFFD7B15A)
val GoldSoft = Color(0xFFF0D48A)
val Cream = Color(0xFFF6F0E4)
val Muted = Color(0xFF9AA4B8)
val Live = Color(0xFF8FE3B0)
val Danger = Color(0xFFE08A8A)

private val scheme = darkColorScheme(
    primary = Gold,
    onPrimary = NavyDeep,
    secondary = GoldSoft,
    background = Navy,
    surface = Card,
    onBackground = Cream,
    onSurface = Cream,
    error = Danger
)

private val type = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        letterSpacing = 4.sp,
        color = Cream
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        color = Cream
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Cream
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
        color = Muted
    )
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
