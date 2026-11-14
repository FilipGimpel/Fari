package com.gimpel.fari.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Composable
fun FariTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalFariExtraColors provides if (darkTheme) DarkFariExtraColors else LightFariExtraColors,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = FariTypography,
            shapes = FariShapes,
            content = content,
        )
    }
}

/** Additional semantic colors for surfaces that do not have a Material color role. */
data class FariExtraColors(
    val subtleText: Color,
    val positiveContainer: Color,
    val featureGreenContainer: Color,
    val featureWarmContainer: Color,
    val filteredTagContainer: Color,
    val filteredTagContent: Color,
)

private val LightFariExtraColors = FariExtraColors(
    subtleText = SubtleText,
    positiveContainer = PositiveContainer,
    featureGreenContainer = FeatureGreenContainer,
    featureWarmContainer = FeatureWarmContainer,
    filteredTagContainer = Color(0xFFF3E8D3),
    filteredTagContent = Color(0xFF7A5A1D),
)

private val DarkFariExtraColors = FariExtraColors(
    subtleText = Color(0xFFAAB3AB),
    positiveContainer = Color(0xFF244B35),
    featureGreenContainer = Color(0xFF254532),
    featureWarmContainer = Color(0xFF4D3029),
    filteredTagContainer = Color(0xFF3A3325),
    filteredTagContent = Color(0xFFE7C98A),
)

private val LocalFariExtraColors = staticCompositionLocalOf { LightFariExtraColors }

object FariColors {
    val subtleText: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.subtleText
    val positiveContainer: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.positiveContainer
    val featureGreenContainer: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.featureGreenContainer
    val featureWarmContainer: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.featureWarmContainer
    val filteredTagContainer: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.filteredTagContainer
    val filteredTagContent: Color
        @Composable @ReadOnlyComposable get() = LocalFariExtraColors.current.filteredTagContent
}
