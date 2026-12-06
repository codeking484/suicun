package cn.suicun.money.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Forest = Color(0xFF245B45)
val Leaf = Color(0xFFDDEBC6)
val ExpenseColor = Color(0xFFB66A45)
val Palette = listOf(Color(0xFF44856A), Color(0xFFC38B4E), Color(0xFF658CAD), Color(0xFF9980AD), Color(0xFFCB7E83), Color(0xFF779771))
private val LightColors = lightColorScheme(
    primary = Forest, onPrimary = Color.White, primaryContainer = Color(0xFFE1EDDE), onPrimaryContainer = Color(0xFF244D39),
    secondary = Color(0xFF6C7D51), secondaryContainer = Color(0xFFEBEEDC), onSecondaryContainer = Forest,
    tertiary = Color(0xFFA06F3A), background = Color(0xFFF7F8F3), surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFF0F2EB), onSurface = Color(0xFF222E27), onSurfaceVariant = Color(0xFF778078),
    outline = Color(0xFFB6BEB4), outlineVariant = Color(0xFFE6EAE0), error = Color(0xFFAC4B42)
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFABD4B7), onPrimary = Color(0xFF153725), primaryContainer = Color(0xFF284E3B), onPrimaryContainer = Color(0xFFE1F0DD),
    secondary = Color(0xFFBECEA5), secondaryContainer = Color(0xFF394530), onSecondaryContainer = Color(0xFFE1F0DD),
    background = Color(0xFF121914), surface = Color(0xFF1D2720), surfaceVariant = Color(0xFF29342B),
    onSurface = Color(0xFFE3EAE1), onSurfaceVariant = Color(0xFFA5B2A4), outlineVariant = Color(0xFF344237), error = Color(0xFFFFB4A9)
)
@Composable
fun SuicunTheme(mode: String = "SYSTEM", content: @Composable () -> Unit) {
    val dark = mode == "DARK" || (mode == "SYSTEM" && isSystemInDarkTheme())
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = Typography(
        headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 40.sp, fontWeight = FontWeight.SemiBold),
        headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
        headlineSmall = TextStyle(fontSize = 23.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 22.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 19.sp),
        labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
        labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(fontSize = 10.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
    ), content = content)
}
