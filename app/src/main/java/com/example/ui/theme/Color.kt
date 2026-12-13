package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AccentPreset(
    val id: String,
    val labelRu: String,
    val primaryLight: Color,
    val secondaryLight: Color,
    val primaryDark: Color,
    val secondaryDark: Color
) {
    VIOLET(
        id = "violet",
        labelRu = "Индиго-фиолетовый",
        primaryLight = Color(0xFF4F46E5),
        secondaryLight = Color(0xFF7C3AED),
        primaryDark = Color(0xFF818CF8),
        secondaryDark = Color(0xFFA78BFA)
    ),
    BLUE(
        id = "blue",
        labelRu = "Электрик синий",
        primaryLight = Color(0xFF2563EB),
        secondaryLight = Color(0xFF4F46E5),
        primaryDark = Color(0xFF60A5FA),
        secondaryDark = Color(0xFF818CF8)
    ),
    TEAL(
        id = "teal",
        labelRu = "Изумрудный",
        primaryLight = Color(0xFF0D9488),
        secondaryLight = Color(0xFF0284C7),
        primaryDark = Color(0xFF2DD4BF),
        secondaryDark = Color(0xFF38BDF8)
    ),
    ROSE(
        id = "rose",
        labelRu = "Рубиновый",
        primaryLight = Color(0xFFE11D48),
        secondaryLight = Color(0xFF9333EA),
        primaryDark = Color(0xFFFB7185),
        secondaryDark = Color(0xFFC084FC)
    ),
    AMBER(
        id = "amber",
        labelRu = "Янтарный",
        primaryLight = Color(0xFFD97706),
        secondaryLight = Color(0xFFEA580C),
        primaryDark = Color(0xFFFBBF24),
        secondaryDark = Color(0xFFFB923C)
    );

    companion object {
        fun fromId(id: String): AccentPreset = entries.firstOrNull { it.id == id } ?: VIOLET
    }
}

val NexaDarkBg = Color(0xFF0B0D18)
val NexaDarkSurface = Color(0xFF131628)
val NexaDarkSurfaceVariant = Color(0xFF1C2038)
val NexaLightBg = Color(0xFFF6F7FB)
val NexaLightSurface = Color(0xFFFFFFFF)
val NexaLightSurfaceVariant = Color(0xFFEAECEF)
val NexaIncognitoBg = Color(0xFF110D1C)
val NexaIncognitoSurface = Color(0xFF1D162E)
val NexaIncognitoAccent = Color(0xFFC084FC)
val NexaSecureGreen = Color(0xFF10B981)
val NexaWarningAmber = Color(0xFFF59E0B)
val NexaDangerRed = Color(0xFFEF4444)
