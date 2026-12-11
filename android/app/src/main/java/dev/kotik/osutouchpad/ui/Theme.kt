package dev.kotik.osutouchpad.ui

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Material You: на Android 12+ берём палитру из обоев пользователя,
 * иначе — свой зелёно-фиолетовый сид.
 */
private val FallbackDark = darkColorScheme(
    primary = Color(0xFF6FE3B4),
    onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF00513D),
    onPrimaryContainer = Color(0xFF8CF8C5),
    secondary = Color(0xFFB7CBBF),
    onSecondary = Color(0xFF22342B),
    secondaryContainer = Color(0xFF384B41),
    onSecondaryContainer = Color(0xFFD3E8DA),
    tertiary = Color(0xFFC3B7F5),
    onTertiary = Color(0xFF2C2154),
    tertiaryContainer = Color(0xFF43386C),
    onTertiaryContainer = Color(0xFFE5DEFF),
    background = Color(0xFF0B0F14),
    onBackground = Color(0xFFE2E6E3),
    surface = Color(0xFF0B0F14),
    onSurface = Color(0xFFE2E6E3),
    surfaceVariant = Color(0xFF3F4944),
    onSurfaceVariant = Color(0xFFBFC9C2),
    outline = Color(0xFF89938D),
    outlineVariant = Color(0xFF3F4944),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainerLowest = Color(0xFF06080B),
    surfaceContainerLow = Color(0xFF12161B),
    surfaceContainer = Color(0xFF161B21),
    surfaceContainerHigh = Color(0xFF1D232A),
    surfaceContainerHighest = Color(0xFF262D35),
)

private val OsuTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1.5).sp),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
        headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun OsuPadTheme(amoled: Boolean = false, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else {
        FallbackDark
    }

    val scheme = if (amoled) {
        base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = Color(0xFF07090C),
            surfaceContainer = Color(0xFF0B0E12),
            surfaceContainerHigh = Color(0xFF12161C),
            surfaceContainerHighest = Color(0xFF181D24),
        )
    } else {
        base
    }

    MaterialTheme(colorScheme = scheme, typography = OsuTypography, content = content)
}
