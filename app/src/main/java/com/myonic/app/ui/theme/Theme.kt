package com.myonic.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.myonic.app.data.preferences.ThemeMode

private val MyonicLightColorScheme = lightColorScheme(
    primary = TealDeep,
    onPrimary = Color.White,
    primaryContainer = AquaContainerLight,
    onPrimaryContainer = TealMidnight,
    secondary = StatusPlannedLight,
    onSecondary = Color.White,
    secondaryContainer = AquaContainerSoftLight,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = AquaBright,
    onTertiary = TealDeepDark,
    tertiaryContainer = Color(0xFFCBF7F7),
    onTertiaryContainer = TealMidnight,
    background = CanvasLight,
    onBackground = TextPrimaryLight,
    surface = CanvasLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SurfaceLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = SurfaceLowestLight,
    surfaceContainerLow = SurfaceLowLight,
    surfaceContainer = SurfaceLight,
    surfaceContainerHigh = SurfaceHighLight,
    surfaceContainerHighest = SurfaceHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = StatusCrimsonLight,
    onError = Color.White,
    errorContainer = Color(0xFFFDE4E4),
    onErrorContainer = Color(0xFF540D0D),
)

private val MyonicDarkColorScheme = darkColorScheme(
    primary = AquaBright,
    onPrimary = TealDeepDark,
    primaryContainer = TealContainerHighDark,
    onPrimaryContainer = AquaContainerLight,
    secondary = AquaSoft,
    onSecondary = TealDeepDark,
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = StatusEmeraldDark,
    onTertiary = Color(0xFF042618),
    tertiaryContainer = Color(0xFF103F2D),
    onTertiaryContainer = Color(0xFFC8F7DF),
    background = TealDeepDark,
    onBackground = TextPrimaryDark,
    surface = TealDeepDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = TealContainerDark,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF02191B),
    surfaceContainerLow = TealSurfaceDark,
    surfaceContainer = TealContainerDark,
    surfaceContainerHigh = TealContainerHighDark,
    surfaceContainerHighest = TealContainerHighestDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = StatusCrimsonDark,
    onError = Color(0xFF470B0B),
    errorContainer = Color(0xFF5A1D1D),
    onErrorContainer = Color(0xFFFFDADA),
)

val LocalMyonicSemanticColors = staticCompositionLocalOf { LightSemanticColors }

object MyonicTheme {
    val semantic: MyonicSemanticColors
        @Composable get() = LocalMyonicSemanticColors.current
}

@Composable
fun MyonicTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColors: Boolean = false,
    useAmoledDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val baseColorScheme = when {
        useDynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> MyonicDarkColorScheme
        else -> MyonicLightColorScheme
    }

    val colorScheme = if (darkTheme && useAmoledDark) {
        baseColorScheme.copy(
            background = AmoledBackground,
            surface = AmoledBackground,
            surfaceContainerLowest = AmoledBackground,
            surfaceContainerLow = AmoledSurfaceLow,
            surfaceContainer = AmoledSurface,
            surfaceContainerHigh = AmoledSurfaceHigh,
            surfaceContainerHighest = AmoledSurfaceHighest,
            outlineVariant = AmoledOutlineVariant,
        )
    } else {
        baseColorScheme
    }

    val semanticColors = if (darkTheme) {
        if (useDynamicColors) {
            DarkSemanticColors.copy(
                chartPrimary = colorScheme.primary,
                chartAccent = colorScheme.tertiary,
            )
        } else {
            DarkSemanticColors
        }
    } else {
        if (useDynamicColors) {
            LightSemanticColors.copy(
                chartPrimary = colorScheme.primary,
                chartAccent = colorScheme.secondary,
            )
        } else {
            LightSemanticColors
        }
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalMyonicSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MyonicTypography,
            shapes = MyonicShapes,
            content = content,
        )
    }
}
