package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

enum class ThemeMode(val id: String, val labelRu: String) {
    SYSTEM("system", "Системная"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная");

    companion object {
        fun fromId(id: String): ThemeMode = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

val NexaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun resolveIsDarkTheme(
    themeMode: ThemeMode,
    isIncognito: Boolean
): Boolean {
    val systemDark = isSystemInDarkTheme()
    return when {
        isIncognito -> true
        themeMode == ThemeMode.DARK -> true
        themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }
}

@Composable
fun NexaSearchTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentPreset: AccentPreset = AccentPreset.VIOLET,
    dynamicColor: Boolean = false,
    isIncognito: Boolean = false,
    uiScaleFactor: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val darkTheme = resolveIsDarkTheme(themeMode = themeMode, isIncognito = isIncognito)

    val colorScheme = when {
        isIncognito -> darkColorScheme(
            primary = NexaIncognitoAccent,
            onPrimary = Color(0xFF1B092E),
            primaryContainer = Color(0xFF342252),
            onPrimaryContainer = Color(0xFFF0E4FF),
            secondary = Color(0xFFA78BFA),
            onSecondary = Color(0xFF1A0F30),
            secondaryContainer = Color(0xFF2D1F4B),
            onSecondaryContainer = Color(0xFFE9D5FF),
            background = NexaIncognitoBg,
            onBackground = Color(0xFFF5F0FF),
            surface = NexaIncognitoSurface,
            onSurface = Color(0xFFF5F0FF),
            surfaceVariant = Color(0xFF2A2042),
            onSurfaceVariant = Color(0xFFCBBCEB),
            surfaceContainerLowest = Color(0xFF0B0814),
            surfaceContainerLow = Color(0xFF161124),
            surfaceContainer = Color(0xFF1D162E),
            surfaceContainerHigh = Color(0xFF261E3C),
            surfaceContainerHighest = Color(0xFF31274C),
            outline = Color(0xFF564480),
            outlineVariant = Color(0xFF392D58),
            error = NexaDangerRed,
            onError = Color.White
        )
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(
            primary = accentPreset.primaryDark,
            onPrimary = Color(0xFF0A0D1C),
            primaryContainer = accentPreset.primaryLight.copy(alpha = 0.28f),
            onPrimaryContainer = Color(0xFFE5EAFF),
            secondary = accentPreset.secondaryDark,
            onSecondary = Color(0xFF0A0D1C),
            secondaryContainer = accentPreset.secondaryLight.copy(alpha = 0.26f),
            onSecondaryContainer = Color(0xFFEDE9FE),
            background = NexaDarkBg,
            onBackground = Color(0xFFF1F5F9),
            surface = NexaDarkSurface,
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = NexaDarkSurfaceVariant,
            onSurfaceVariant = Color(0xFFB4C0E0),
            surfaceContainerLowest = Color(0xFF070912),
            surfaceContainerLow = Color(0xFF0F1222),
            surfaceContainer = Color(0xFF15192E),
            surfaceContainerHigh = Color(0xFF1D223D),
            surfaceContainerHighest = Color(0xFF262C4D),
            outline = Color(0xFF384068),
            outlineVariant = Color(0xFF232844),
            error = NexaDangerRed,
            onError = Color.White
        )
        else -> lightColorScheme(
            primary = accentPreset.primaryLight,
            onPrimary = Color.White,
            primaryContainer = accentPreset.primaryLight.copy(alpha = 0.14f),
            onPrimaryContainer = accentPreset.primaryLight,
            secondary = accentPreset.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = accentPreset.secondaryLight.copy(alpha = 0.14f),
            onSecondaryContainer = accentPreset.secondaryLight,
            background = NexaLightBg,
            onBackground = Color(0xFF0F172A),
            surface = NexaLightSurface,
            onSurface = Color(0xFF0F172A),
            surfaceVariant = NexaLightSurfaceVariant,
            onSurfaceVariant = Color(0xFF475569),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8FAFC),
            surfaceContainer = Color(0xFFF1F5F9),
            surfaceContainerHigh = Color(0xFFE8EDF5),
            surfaceContainerHighest = Color(0xFFDEE5F0),
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0xFFE2E8F0),
            error = NexaDangerRed,
            onError = Color.White
        )
    }

    val currentDensity = LocalDensity.current
    val scaledDensity = Density(
        density = currentDensity.density,
        fontScale = (currentDensity.fontScale * uiScaleFactor).coerceIn(0.82f, 1.32f)
    )

    CompositionLocalProvider(LocalDensity provides scaledDensity) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NexaTypography,
            shapes = NexaShapes,
            content = content
        )
    }
}
