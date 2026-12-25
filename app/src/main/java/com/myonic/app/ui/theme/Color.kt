package com.myonic.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Myonic Brand Petrol Teal & Electric Aqua (inspired by existing logo #01333A / #06474A / #16C7C7)
val TealDeep = Color(0xFF06474A)
val TealDeepDark = Color(0xFF042325)
val TealMidnight = Color(0xFF012F37)
val TealSurfaceDark = Color(0xFF0A3234)
val TealContainerDark = Color(0xFF0E4548)
val TealContainerHighDark = Color(0xFF0E4346)
val TealContainerHighestDark = Color(0xFF163A3C)
val AquaBright = Color(0xFF16C7C7)
val AquaElectric = Color(0xFF0AFDFE)
val AquaSoft = Color(0xFF7BE8E8)
val AquaContainerLight = Color(0xFFD6F5F2)
val AquaContainerSoftLight = Color(0xFFE7F7F5)
val CanvasLight = Color(0xFFF4F7F6)
val SurfaceLowestLight = Color(0xFFFFFFFF)
val SurfaceLowLight = Color(0xFFECF3F1)
val SurfaceLight = Color(0xFFE4EEEC)
val SurfaceHighLight = Color(0xFFDCE7E5)
val SurfaceHighestLight = Color(0xFFD3E1DE)

val TextPrimaryLight = Color(0xFF0E2928)
val TextSecondaryLight = Color(0xFF4B6361)
val TextMutedLight = Color(0xFF6F8482)
val OutlineLight = Color(0xFFB3C4C1)
val OutlineVariantLight = Color(0xFFD8E3E0)

val TextPrimaryDark = Color(0xFFEBF4F3)
val TextSecondaryDark = Color(0xFFB0C8C6)
val TextMutedDark = Color(0xFF83A09E)
val OutlineDark = Color(0xFF8BA9A7)
val OutlineVariantDark = Color(0xFF285557)

// AMOLED pure black companion surfaces
val AmoledBackground = Color(0xFF000000)
val AmoledSurfaceLow = Color(0xFF0D1414)
val AmoledSurface = Color(0xFF131D1E)
val AmoledSurfaceHigh = Color(0xFF1A2728)
val AmoledSurfaceHighest = Color(0xFF1A2829)
val AmoledOutlineVariant = Color(0xFF2D484A)

// Semantic status colors (harmonized for WCAG contrast on light and dark containers)
val StatusEmeraldLight = Color(0xFF11704B)
val StatusEmeraldDark = Color(0xFF4CD99B)
val StatusWarningLight = Color(0xFF9F4808)
val StatusWarningDark = Color(0xFFFFA55C)
val StatusCrimsonLight = Color(0xFFB02A2A)
val StatusCrimsonDark = Color(0xFFFF7B7B)
val StatusPlannedLight = Color(0xFF066466)
val StatusPlannedDark = Color(0xFF3AD8D8)

@Immutable
data class MyonicSemanticColors(
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val missed: Color,
    val missedContainer: Color,
    val planned: Color,
    val plannedContainer: Color,
    val prAccent: Color,
    val chartPrimary: Color,
    val chartAccent: Color,
)

val LightSemanticColors = MyonicSemanticColors(
    success = StatusEmeraldLight,
    onSuccess = Color.White,
    successContainer = Color(0xFFDDF5EA),
    warning = StatusWarningLight,
    warningContainer = Color(0xFFFFEBD9),
    missed = StatusCrimsonLight,
    missedContainer = Color(0xFFFDE4E4),
    planned = StatusPlannedLight,
    plannedContainer = Color(0xFFD8F3F3),
    prAccent = Color(0xFF9A4D00),
    chartPrimary = TealDeep,
    chartAccent = Color(0xFF0A8F92),
)

val DarkSemanticColors = MyonicSemanticColors(
    success = StatusEmeraldDark,
    onSuccess = Color(0xFF042618),
    successContainer = Color(0xFF103F2D),
    warning = StatusWarningDark,
    warningContainer = Color(0xFF4A2A10),
    missed = StatusCrimsonDark,
    missedContainer = Color(0xFF4B1D1D),
    planned = StatusPlannedDark,
    plannedContainer = Color(0xFF0F4447),
    prAccent = Color(0xFFFFC24D),
    chartPrimary = AquaBright,
    chartAccent = AquaSoft,
)
