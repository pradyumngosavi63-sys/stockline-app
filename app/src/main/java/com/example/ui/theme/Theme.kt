package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class StockLineExtendedColors(
    val healthy: Color = SageEmerald,
    val healthyContainer: Color = SageEmeraldContainer,
    val onHealthyContainer: Color = OnSageEmeraldContainer,
    val warning: Color = WarningTangerine,
    val warningContainer: Color = WarningTangerineContainer,
    val onWarningContainer: Color = OnWarningTangerineContainer,
    val info: Color = SlateSky,
    val infoContainer: Color = SlateSkyContainer,
    val onInfoContainer: Color = OnSlateSkyContainer,
)

val LocalExtendedColors = staticCompositionLocalOf { StockLineExtendedColors() }

private val StockLineDarkColorScheme = darkColorScheme(
    primary = CopperAmber,
    onPrimary = OnCopperAmber,
    primaryContainer = CopperAmberContainer,
    onPrimaryContainer = OnCopperAmberContainer,
    secondary = SageEmerald,
    onSecondary = OnSageEmerald,
    secondaryContainer = SageEmeraldContainer,
    onSecondaryContainer = OnSageEmeraldContainer,
    tertiary = SlateSky,
    onTertiary = OnSlateSky,
    tertiaryContainer = SlateSkyContainer,
    onTertiaryContainer = OnSlateSkyContainer,
    error = CriticalCrimson,
    onError = OnCriticalCrimson,
    errorContainer = CriticalCrimsonContainer,
    onErrorContainer = OnCriticalCrimsonContainer,
    background = ObsidianBase,
    onBackground = IvoryText,
    surface = ObsidianSurface,
    onSurface = IvoryText,
    surfaceVariant = ObsidianSurfaceContainerHigh,
    onSurfaceVariant = SilverText,
    surfaceContainerLowest = ObsidianBase,
    surfaceContainerLow = ObsidianSurfaceContainerLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceContainerHigh,
    surfaceContainerHighest = ObsidianSurfaceContainerHighest,
    outline = HairlineOutline,
    outlineVariant = HairlineOutlineVariant,
)

val StockLineShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun StockLineTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalExtendedColors provides StockLineExtendedColors(),
    ) {
        MaterialTheme(
            colorScheme = StockLineDarkColorScheme,
            typography = StockLineTypography,
            shapes = StockLineShapes,
            content = content,
        )
    }
}
