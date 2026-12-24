package com.metawiz.securedot.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Strict traffic-light palette for SecureDot — zero neon gradients. */
object SignalColors {
    val SafeEmerald = Color(0xFF10B981)
    val SafeContainerLight = Color(0xFFE6F7F0)
    val SafeContainerDark = Color(0xFF0E3226)
    val SafeTextLight = Color(0xFF065F46)
    val SafeTextDark = Color(0xFF6EE7B7)

    val AnalyzingAmber = Color(0xFFF59E0B)
    val AnalyzingContainerLight = Color(0xFFFEF3C7)
    val AnalyzingContainerDark = Color(0xFF3A2807)
    val AnalyzingTextLight = Color(0xFF92400E)
    val AnalyzingTextDark = Color(0xFFFCD34D)

    val ThreatCrimson = Color(0xFFD32F2F)
    val ThreatContainerLight = Color(0xFFFDECEC)
    val ThreatContainerDark = Color(0xFF3E1212)
    val ThreatTextLight = Color(0xFF991B1B)
    val ThreatTextDark = Color(0xFFFCA5A5)
}

private val DaylightColors = lightColorScheme(
    primary = SignalColors.SafeEmerald,
    onPrimary = Color(0xFF0C2922),
    primaryContainer = SignalColors.SafeContainerLight,
    onPrimaryContainer = SignalColors.SafeTextLight,
    secondary = Color(0xFF1F2937),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1EFEB),
    onSecondaryContainer = Color(0xFF0C2922),
    tertiary = SignalColors.AnalyzingAmber,
    onTertiary = Color(0xFF0C2922),
    error = SignalColors.ThreatCrimson,
    onError = Color.White,
    errorContainer = SignalColors.ThreatContainerLight,
    onErrorContainer = SignalColors.ThreatTextLight,
    background = Color(0xFFF4FAF8),
    onBackground = Color(0xFF0C2922),
    surface = Color.White,
    onSurface = Color(0xFF0C2922),
    surfaceVariant = Color(0xFFEAF3F0),
    onSurfaceVariant = Color(0xFF4C625D),
    outline = Color(0xFF9DAFA9),
    outlineVariant = Color(0xFFDCE9E5),
)

private val ShowcaseDarkColors = darkColorScheme(
    primary = SignalColors.SafeEmerald,
    onPrimary = Color(0xFF04261B),
    primaryContainer = SignalColors.SafeContainerDark,
    onPrimaryContainer = SignalColors.SafeTextDark,
    secondary = Color(0xFFE5E7EB),
    onSecondary = Color(0xFF0C2922),
    secondaryContainer = Color(0xFF25262C),
    onSecondaryContainer = Color(0xFFF4F3EF),
    tertiary = SignalColors.AnalyzingAmber,
    onTertiary = Color(0xFF0C2922),
    error = SignalColors.ThreatCrimson,
    onError = Color.White,
    errorContainer = SignalColors.ThreatContainerDark,
    onErrorContainer = SignalColors.ThreatTextDark,
    background = Color(0xFF121316),
    onBackground = Color(0xFFF4F3EF),
    surface = Color(0xFF1B2426),
    onSurface = Color(0xFFF4F3EF),
    surfaceVariant = Color(0xFF1D1F24),
    onSurfaceVariant = Color(0xFFC7C6CC),
    outline = Color(0xFF3A3D45),
    outlineVariant = Color(0xFF292C33),
)

/** Senior-friendly high-legibility typography: 16sp–18sp+ body text and clear hierarchy. */
private val SecureDotTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 18.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 18.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
    ),
)

@Composable
fun SecureDotTheme(
    darkMode: Boolean = false,
    largeText: Boolean = false,
    content: @Composable () -> Unit,
) {
    val system = LocalDensity.current
    val density = if (largeText) Density(system.density, maxOf(system.fontScale, 1.28f)) else system
    CompositionLocalProvider(LocalDensity provides density) {
        MaterialTheme(
            colorScheme = if (darkMode) ShowcaseDarkColors else DaylightColors,
            typography = SecureDotTypography,
            content = content,
        )
    }
}
