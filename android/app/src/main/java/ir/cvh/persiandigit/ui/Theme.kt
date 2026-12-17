package ir.cvh.persiandigit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AiLabColors {
    val Background = Color(0xFF0B1020)
    val Surface = Color(0xFF131B33)
    val SurfaceElevated = Color(0xFF1A2545)
    val Border = Color(0xFF28365E)
    val Cyan = Color(0xFF38BDF8)
    val Violet = Color(0xFFA78BFA)
    val Emerald = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Rose = Color(0xFFFB7185)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextMuted = Color(0xFF94A3B8)
}

private val AiLabDarkScheme = darkColorScheme(
    primary = AiLabColors.Cyan,
    onPrimary = Color(0xFF071324),
    secondary = AiLabColors.Violet,
    onSecondary = Color(0xFF140D2E),
    tertiary = AiLabColors.Emerald,
    background = AiLabColors.Background,
    onBackground = AiLabColors.TextPrimary,
    surface = AiLabColors.Surface,
    onSurface = AiLabColors.TextPrimary,
    surfaceVariant = AiLabColors.SurfaceElevated,
    onSurfaceVariant = AiLabColors.TextMuted,
    outline = AiLabColors.Border
)

private val AiLabTypography = Typography(
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun PersianDigitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AiLabDarkScheme,
        typography = AiLabTypography,
        content = content
    )
}
