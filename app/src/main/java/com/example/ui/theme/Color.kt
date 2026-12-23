package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class AccentPreset(
    val id: String,
    val labelRu: String,
    val primaryLight: Color,
    val secondaryLight: Color,
    val containerLight: Color,
    val onContainerLight: Color,
    val primaryDark: Color,
    val secondaryDark: Color,
    val containerDark: Color,
    val onContainerDark: Color
) {
    VIOLET(
        id = "violet",
        labelRu = "Индиго-фиолетовый",
        primaryLight = Color(0xFF4F46E5),
        secondaryLight = Color(0xFF7C3AED),
        containerLight = Color(0xFFE0E4FF),
        onContainerLight = Color(0xFF1D1B5E),
        primaryDark = Color(0xFF818CF8),
        secondaryDark = Color(0xFFA78BFA),
        containerDark = Color(0xFF292E4F),
        onContainerDark = Color(0xFFE9ECFF)
    ),
    BLUE(
        id = "blue",
        labelRu = "Электрик синий",
        primaryLight = Color(0xFF2563EB),
        secondaryLight = Color(0xFF4F46E5),
        containerLight = Color(0xFFDBEAFE),
        onContainerLight = Color(0xFF132E6B),
        primaryDark = Color(0xFF60A5FA),
        secondaryDark = Color(0xFF818CF8),
        containerDark = Color(0xFF1E3252),
        onContainerDark = Color(0xFFE2EEFF)
    ),
    TEAL(
        id = "teal",
        labelRu = "Изумрудный",
        primaryLight = Color(0xFF0D9488),
        secondaryLight = Color(0xFF0284C7),
        containerLight = Color(0xFFCCFBF1),
        onContainerLight = Color(0xFF0B3B36),
        primaryDark = Color(0xFF2DD4BF),
        secondaryDark = Color(0xFF38BDF8),
        containerDark = Color(0xFF163D3B),
        onContainerDark = Color(0xFFDBFFF9)
    ),
    ROSE(
        id = "rose",
        labelRu = "Рубиновый",
        primaryLight = Color(0xFFE11D48),
        secondaryLight = Color(0xFF9333EA),
        containerLight = Color(0xFFFFE4E8),
        onContainerLight = Color(0xFF610C22),
        primaryDark = Color(0xFFFB7185),
        secondaryDark = Color(0xFFC084FC),
        containerDark = Color(0xFF4A1F2C),
        onContainerDark = Color(0xFFFFE4E9)
    ),
    AMBER(
        id = "amber",
        labelRu = "Янтарный",
        primaryLight = Color(0xFFD97706),
        secondaryLight = Color(0xFFEA580C),
        containerLight = Color(0xFFFEF3C7),
        onContainerLight = Color(0xFF573004),
        primaryDark = Color(0xFFFBBF24),
        secondaryDark = Color(0xFFFB923C),
        containerDark = Color(0xFF473314),
        onContainerDark = Color(0xFFFFF3D1)
    );

    companion object {
        fun fromId(id: String): AccentPreset = entries.firstOrNull { it.id == id } ?: VIOLET
    }
}

val NexaDarkBg = Color(0xFF0E1016)
val NexaDarkSurface = Color(0xFF161922)
val NexaDarkSurfaceVariant = Color(0xFF222633)
val NexaLightBg = Color(0xFFF6F7FB)
val NexaLightSurface = Color(0xFFFFFFFF)
val NexaLightSurfaceVariant = Color(0xFFEAECEF)
val NexaIncognitoBg = Color(0xFF110D1C)
val NexaIncognitoSurface = Color(0xFF1D162E)
val NexaIncognitoAccent = Color(0xFFC084FC)
val NexaSecureGreen = Color(0xFF10B981)
val NexaWarningAmber = Color(0xFFF59E0B)
val NexaDangerRed = Color(0xFFEF4444)
