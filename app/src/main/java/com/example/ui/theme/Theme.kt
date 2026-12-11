package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricTeal,
    onPrimary = OnElectricTeal,
    primaryContainer = ElectricTealContainer,
    onPrimaryContainer = OnElectricTealContainer,
    secondary = InstrumentCyan,
    onSecondary = GraphiteBackground,
    secondaryContainer = InstrumentCyanContainer,
    onSecondaryContainer = OnInstrumentCyanContainer,
    tertiary = ThermalAmber,
    onTertiary = GraphiteBackground,
    tertiaryContainer = ThermalAmberContainer,
    onTertiaryContainer = OnThermalAmberContainer,
    error = AlertCoral,
    onError = GraphiteBackground,
    errorContainer = AlertCoralContainer,
    onErrorContainer = OnAlertCoralContainer,
    background = GraphiteBackground,
    onBackground = TextPrimaryDark,
    surface = GraphiteSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = GraphiteSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = GraphiteBackground,
    surfaceContainerLow = GraphiteSurface,
    surfaceContainer = GraphiteSurfaceElevated,
    surfaceContainerHigh = GraphiteSurfaceHighest,
    outline = GraphiteOutline,
    outlineVariant = GraphiteOutlineSubtle
)

private val LightColorScheme = lightColorScheme(
    primary = DeepTealLight,
    onPrimary = OnDeepTealLight,
    primaryContainer = DeepTealContainerLight,
    onPrimaryContainer = OnDeepTealContainerLight,
    secondary = DeepCyanLight,
    onSecondary = LabSurface,
    secondaryContainer = DeepCyanContainerLight,
    onSecondaryContainer = OnDeepCyanContainerLight,
    tertiary = ThermalAmberLight,
    onTertiary = LabSurface,
    tertiaryContainer = ThermalAmberContainerLight,
    onTertiaryContainer = OnThermalAmberContainerLight,
    error = AlertCoralLight,
    onError = LabSurface,
    errorContainer = AlertCoralContainerLight,
    onErrorContainer = OnAlertCoralContainerLight,
    background = LabBackground,
    onBackground = TextPrimaryLight,
    surface = LabSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LabSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = LabSurface,
    surfaceContainerLow = LabBackground,
    surfaceContainer = LabSurfaceElevated,
    surfaceContainerHigh = LabSurfaceHighest,
    outline = LabOutline,
    outlineVariant = LabOutlineSubtle
)

private val ChargeLensShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ChargeLensTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalChargeLensColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ChargeLensTypography,
            shapes = ChargeLensShapes,
            content = content
        )
    }
}
