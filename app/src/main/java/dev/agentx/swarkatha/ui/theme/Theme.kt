package dev.agentx.swarkatha.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import dev.agentx.swarkatha.data.AppTheme

/**
 * Restyles all Swar Katha screens using AgentX's live Material 3 / Eta theme tokens
 * (follows light, dark, pure black, and Monet automatically) while preserving 100% of
 * Swar Katha's exact features, audio engine, voice separation, and backup logic.
 */
@Composable
fun DivyaAmarTheme(
    appTheme: AppTheme = AppTheme.MIDNIGHT_VIOLET,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f

    // Keep Swar Katha semantic tokens synced to AgentX's active scheme.
    IsDarkAppTheme = dark
    ObsidianBg = scheme.surface
    DeepSurface = scheme.surface
    CardSurface = if (dark && scheme.surface == androidx.compose.ui.graphics.Color.Black) {
        androidx.compose.ui.graphics.Color(0xFF1B1B1B)
    } else scheme.surfaceContainer
    CardElevated = scheme.surfaceContainerHigh
    CardBorder = scheme.outlineVariant.copy(alpha = 0.45f)
    GlassFill = scheme.surfaceContainerHigh.copy(alpha = if (dark) 0.72f else 0.85f)
    GlassFillStrong = scheme.surfaceContainer.copy(alpha = if (dark) 0.92f else 0.96f)
    GlassStroke = scheme.onSurface.copy(alpha = if (dark) 0.16f else 0.10f)
    PurpleGlowTop = scheme.primary.copy(alpha = if (dark) 0.22f else 0.10f)
    PurpleGlowMid = scheme.surface
    AccentOrange = scheme.primary
    AccentAmber = scheme.primary
    AccentGlow = scheme.primary.copy(alpha = 0.28f)
    TextPrimary = scheme.onSurface
    TextSecondary = scheme.onSurfaceVariant
    TextMuted = scheme.onSurfaceVariant.copy(alpha = 0.72f)

    // Preserve active MaterialTheme & Typography from AgentX directly.
    content()
}
