package com.qiangzhe.yingshi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// 品牌色：琥珀金 + 深蓝黑。夜间看片不刺眼，也贴合高刷 OLED 屏。
val Amber = Color(0xFFFFB547)
val AmberDeep = Color(0xFFF2871C)
val AmberSoft = Color(0xFFFFD9A0)
val Night = Color(0xFF0B0F17)
val NightElevated = Color(0xFF141B27)
val NightCard = Color(0xFF1A2231)
val NightLine = Color(0xFF2A3547)
val Mist = Color(0xFF9AA7BD)
val Snow = Color(0xFFF2F5FA)
val Jade = Color(0xFF3DDC97)
val Coral = Color(0xFFFF6B6B)

private val DarkScheme = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF2A1700),
    primaryContainer = Color(0xFF4A3005),
    onPrimaryContainer = AmberSoft,
    secondary = Color(0xFF7FB7FF),
    onSecondary = Color(0xFF002C4F),
    tertiary = Jade,
    background = Night,
    onBackground = Snow,
    surface = NightElevated,
    onSurface = Snow,
    surfaceVariant = NightCard,
    onSurfaceVariant = Mist,
    outline = NightLine,
    outlineVariant = Color(0xFF202A3A),
    error = Coral,
)

private val LightScheme = lightColorScheme(
    primary = AmberDeep,
    onPrimary = Color.White,
    primaryContainer = AmberSoft,
    onPrimaryContainer = Color(0xFF3A2200),
    secondary = Color(0xFF2F6FD0),
    background = Color(0xFFF7F8FB),
    onBackground = Color(0xFF111723),
    surface = Color.White,
    onSurface = Color(0xFF111723),
    surfaceVariant = Color(0xFFEEF1F6),
    onSurfaceVariant = Color(0xFF556075),
    outline = Color(0xFFD5DBE6),
    error = Color(0xFFD93A3A),
)

/** 全局统一的渐变与常用尺寸，避免各页面各写一套。 */
object QzShapes {
    val cardRadius = 18.dp
    val posterRadius = 14.dp
    val chipRadius = 50
}

val BrandGradient = Brush.linearGradient(listOf(Amber, AmberDeep))
val HeroGradient = Brush.verticalGradient(
    listOf(Color(0x000B0F17), Color(0xCC0B0F17), Color(0xFF0B0F17))
)

val LocalDarkTheme = staticCompositionLocalOf { true }

private val QzTypography = Typography(
    displaySmall = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun QiangzheTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val scheme = if (darkTheme) DarkScheme else LightScheme
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = scheme,
            typography = QzTypography,
            content = content,
        )
    }
}
