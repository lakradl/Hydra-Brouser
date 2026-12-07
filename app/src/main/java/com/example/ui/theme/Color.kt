package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Single source of truth for Hydra Browser's semantic color tokens in Compose,
 * mirrored verbatim from res/values/colors.xml and res/values-night/colors.xml.
 */
object HydraLightTokens {
    val Primary = Color(0xFF0284C7)
    val OnPrimary = Color(0xFFFFFFFF)
    val PrimaryContainer = Color(0xFFDFF2FE)
    val OnPrimaryContainer = Color(0xFF075985)

    val Secondary = Color(0xFF0D9488)
    val OnSecondary = Color(0xFFFFFFFF)
    val SecondaryContainer = Color(0xFFCCFBF1)
    val OnSecondaryContainer = Color(0xFF115E59)

    val Tertiary = Color(0xFF6D28D9)
    val OnTertiary = Color(0xFFFFFFFF)
    val TertiaryContainer = Color(0xFFEDE9FE)
    val OnTertiaryContainer = Color(0xFF4C1D95)

    val Background = Color(0xFFF5F8FC)
    val OnBackground = Color(0xFF0F172A)
    val Surface = Color(0xFFFFFFFF)
    val OnSurface = Color(0xFF0F172A)
    val SurfaceVariant = Color(0xFFEAF0F8)
    val OnSurfaceVariant = Color(0xFF475569)
    val SurfaceContainerLow = Color(0xFFF8FAFD)
    val SurfaceContainer = Color(0xFFF0F5FB)
    val SurfaceContainerHigh = Color(0xFFE4ECF6)
    val SurfaceContainerHighest = Color(0xFFD9E4F2)

    val Outline = Color(0xFFCBD5E1)
    val OutlineVariant = Color(0xFFE2E8F0)

    val Error = Color(0xFFDC2626)
    val OnError = Color(0xFFFFFFFF)
    val ErrorContainer = Color(0xFFFEE2E2)
    val OnErrorContainer = Color(0xFF991B1B)

    val Success = Color(0xFF059669)
    val SuccessContainer = Color(0xFFD1FAE5)
    val OnSuccessContainer = Color(0xFF065F46)

    val Warning = Color(0xFFD97706)
    val WarningContainer = Color(0xFFFEF3C7)
    val OnWarningContainer = Color(0xFF92400E)

    val IncognitoBar = Color(0xFF2E1065)
    val IncognitoOnBar = Color(0xFFF5F3FF)
}

object HydraDarkTokens {
    val Primary = Color(0xFF38BDF8)
    val OnPrimary = Color(0xFF062033)
    val PrimaryContainer = Color(0xFF0C334F)
    val OnPrimaryContainer = Color(0xFFBAE6FD)

    val Secondary = Color(0xFF2DD4BF)
    val OnSecondary = Color(0xFF042F2E)
    val SecondaryContainer = Color(0xFF113B3A)
    val OnSecondaryContainer = Color(0xFF99F6E4)

    val Tertiary = Color(0xFFA78BFA)
    val OnTertiary = Color(0xFF1E103D)
    val TertiaryContainer = Color(0xFF2E1F54)
    val OnTertiaryContainer = Color(0xFFDDD6FE)

    val Background = Color(0xFF090E1A)
    val OnBackground = Color(0xFFF1F5F9)
    val Surface = Color(0xFF101726)
    val OnSurface = Color(0xFFF1F5F9)
    val SurfaceVariant = Color(0xFF192338)
    val OnSurfaceVariant = Color(0xFF94A3B8)
    val SurfaceContainerLow = Color(0xFF0D1422)
    val SurfaceContainer = Color(0xFF131C2E)
    val SurfaceContainerHigh = Color(0xFF1A263D)
    val SurfaceContainerHighest = Color(0xFF22314D)

    val Outline = Color(0xFF334155)
    val OutlineVariant = Color(0xFF1E293B)

    val Error = Color(0xFFF87171)
    val OnError = Color(0xFF450A0A)
    val ErrorContainer = Color(0xFF45141A)
    val OnErrorContainer = Color(0xFFFECACA)

    val Success = Color(0xFF34D399)
    val SuccessContainer = Color(0xFF0C3B2E)
    val OnSuccessContainer = Color(0xFFA7F3D0)

    val Warning = Color(0xFFFBBF24)
    val WarningContainer = Color(0xFF422B0B)
    val OnWarningContainer = Color(0xFFFDE68A)

    val IncognitoBar = Color(0xFF211342)
    val IncognitoOnBar = Color(0xFFEDE9FE)
}

/**
 * Named semantic profile / tab-group color tokens so no raw hex strings are scattered across UI.
 */
enum class ProfileColorToken(
    val key: String,
    val label: String,
    val lightColor: Color,
    val darkColor: Color
) {
    CYAN("cyan", "Ocean Cyan", Color(0xFF0284C7), Color(0xFF38BDF8)),
    TEAL("teal", "Hydra Teal", Color(0xFF0D9488), Color(0xFF2DD4BF)),
    VIOLET("violet", "Royal Violet", Color(0xFF7C3AED), Color(0xFFA78BFA)),
    ROSE("rose", "Crimson Rose", Color(0xFFE11D48), Color(0xFFFB7185)),
    AMBER("amber", "Solar Amber", Color(0xFFD97706), Color(0xFFFBBF24)),
    EMERALD("emerald", "Forest Emerald", Color(0xFF059669), Color(0xFF34D399)),
    INDIGO("indigo", "Cobalt Indigo", Color(0xFF4F46E5), Color(0xFF818CF8)),
    SLATE("slate", "Graphite Slate", Color(0xFF475569), Color(0xFF94A3B8));

    fun resolve(isDark: Boolean): Color = if (isDark) darkColor else lightColor

    companion object {
        fun fromKey(key: String?): ProfileColorToken =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: CYAN
    }
}
