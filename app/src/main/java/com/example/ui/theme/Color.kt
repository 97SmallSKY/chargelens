package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Precision Instrument Palette — Dark Graphite & Electric Teal
val GraphiteBackground = Color(0xFF0D1117)
val GraphiteSurface = Color(0xFF141B23)
val GraphiteSurfaceElevated = Color(0xFF1C2530)
val GraphiteSurfaceHighest = Color(0xFF24303E)
val GraphiteOutline = Color(0xFF2D3B4D)
val GraphiteOutlineSubtle = Color(0xFF222D3B)

val ElectricTeal = Color(0xFF00E5B8)
val ElectricTealDark = Color(0xFF00B894)
val OnElectricTeal = Color(0xFF00241C)
val ElectricTealContainer = Color(0xFF0A362E)
val OnElectricTealContainer = Color(0xFF7AFCE0)

val InstrumentCyan = Color(0xFF38BDF8)
val InstrumentCyanContainer = Color(0xFF0D2E42)
val OnInstrumentCyanContainer = Color(0xFFBAE6FD)

val ThermalAmber = Color(0xFFF59E0B)
val ThermalAmberContainer = Color(0xFF3D2806)
val OnThermalAmberContainer = Color(0xFFFDE68A)

val AlertCoral = Color(0xFFF87171)
val AlertCoralContainer = Color(0xFF42171B)
val OnAlertCoralContainer = Color(0xFFFECACA)

val TextPrimaryDark = Color(0xFFF1F5F9)
val TextSecondaryDark = Color(0xFF94A3B8)

// Precision Instrument Palette — Crisp Lab Light Mode
val LabBackground = Color(0xFFF3F6F9)
val LabSurface = Color(0xFFFFFFFF)
val LabSurfaceElevated = Color(0xFFEAF0F5)
val LabSurfaceHighest = Color(0xFFDFE7EE)
val LabOutline = Color(0xFFCBD5E1)
val LabOutlineSubtle = Color(0xFFE2E8F0)

val DeepTealLight = Color(0xFF00796B)
val OnDeepTealLight = Color(0xFFFFFFFF)
val DeepTealContainerLight = Color(0xFFCFF6EE)
val OnDeepTealContainerLight = Color(0xFF002922)

val DeepCyanLight = Color(0xFF0284C7)
val DeepCyanContainerLight = Color(0xFFE0F2FE)
val OnDeepCyanContainerLight = Color(0xFF082F49)

val ThermalAmberLight = Color(0xFFD97706)
val ThermalAmberContainerLight = Color(0xFFFEF3C7)
val OnThermalAmberContainerLight = Color(0xFF78350F)

val AlertCoralLight = Color(0xFFDC2626)
val AlertCoralContainerLight = Color(0xFFFEE2E2)
val OnAlertCoralContainerLight = Color(0xFF7F1D1D)

val TextPrimaryLight = Color(0xFF0F172A)
val TextSecondaryLight = Color(0xFF475569)

@Immutable
data class ChargeLensExtendedColors(
    val chargingAccent: Color,
    val chargingAccentSecondary: Color,
    val dischargingAccent: Color,
    val thermalWarning: Color,
    val thermalWarningContainer: Color,
    val onThermalWarningContainer: Color,
    val chartGrid: Color,
    val cardBorder: Color,
    val positiveDelta: Color,
    val negativeDelta: Color
)

val DarkExtendedColors = ChargeLensExtendedColors(
    chargingAccent = ElectricTeal,
    chargingAccentSecondary = InstrumentCyan,
    dischargingAccent = AlertCoral,
    thermalWarning = ThermalAmber,
    thermalWarningContainer = ThermalAmberContainer,
    onThermalWarningContainer = OnThermalAmberContainer,
    chartGrid = GraphiteOutline,
    cardBorder = GraphiteOutlineSubtle,
    positiveDelta = ElectricTeal,
    negativeDelta = AlertCoral
)

val LightExtendedColors = ChargeLensExtendedColors(
    chargingAccent = DeepTealLight,
    chargingAccentSecondary = DeepCyanLight,
    dischargingAccent = AlertCoralLight,
    thermalWarning = ThermalAmberLight,
    thermalWarningContainer = ThermalAmberContainerLight,
    onThermalWarningContainer = OnThermalAmberContainerLight,
    chartGrid = LabOutline,
    cardBorder = LabOutlineSubtle,
    positiveDelta = DeepTealLight,
    negativeDelta = AlertCoralLight
)

val LocalChargeLensColors = staticCompositionLocalOf { DarkExtendedColors }
