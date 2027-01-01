package dev.agentx.swarkatha.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.agentx.swarkatha.data.AppTheme
import dev.agentx.ui.settings.components.settingsCardColor

/**
 * Matches Swar Katha to Mission Hall's sleek Dribbble Dark Bento × Liquid Glass styling
 * using AgentX's live Material 3 / Eta theme roles (light, dark, pure black, and Monet).
 */
@Composable
fun DivyaAmarTheme(
    appTheme: AppTheme = AppTheme.MIDNIGHT_VIOLET,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val cardBase = settingsCardColor()

    IsDarkAppTheme = dark
    ObsidianBg = Color.Transparent
    DeepSurface = scheme.surface
    CardSurface = cardBase.copy(alpha = if (dark) 0.78f else 0.92f)
    CardElevated = scheme.surfaceContainerHigh.copy(alpha = if (dark) 0.86f else 0.96f)
    CardBorder = (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.18f else 0.08f)
    GlassFill = cardBase.copy(alpha = if (dark) 0.72f else 0.88f)
    GlassFillStrong = cardBase.copy(alpha = if (dark) 0.90f else 0.96f)
    GlassStroke = (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.22f else 0.10f)
    PurpleGlowTop = scheme.primary.copy(alpha = if (dark) 0.18f else 0.09f)
    PurpleGlowMid = scheme.surface
    AccentOrange = scheme.primary
    AccentAmber = scheme.primary
    AccentGlow = scheme.primary.copy(alpha = 0.28f)
    TextPrimary = scheme.onSurface
    TextSecondary = scheme.onSurfaceVariant
    TextMuted = scheme.onSurfaceVariant.copy(alpha = 0.72f)

    content()
}
