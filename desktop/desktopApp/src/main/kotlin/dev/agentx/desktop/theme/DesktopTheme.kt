package dev.agentx.desktop.theme

import dev.agentx.desktop.profile.DesktopAppearancePrefs
import dev.agentx.desktop.profile.DesktopThemeMode
import dev.agentx.i18n.LocalLanguageVersion
import dev.agentx.i18n.appLayoutDirection
import dev.agentx.theme.Accent
import dev.agentx.theme.EtaScheme
import dev.agentx.theme.EtaSurface
import dev.agentx.theme.FontScaleDefaults
import dev.agentx.theme.LocalAppFontScale
import dev.agentx.theme.LocalBaseScheme
import dev.agentx.theme.LocalChatFontScale
import dev.agentx.theme.LocalChatScheme
import dev.agentx.theme.LocalIsDarkTheme
import dev.agentx.theme.LocalUiSurfaceConfig
import dev.agentx.theme.SharedThemeState
import dev.agentx.theme.UiSurfaceConfig
import dev.agentx.theme.buildBaseScheme
import dev.agentx.theme.homeChat
import dev.agentx.theme.rememberController
import dev.agentx.ui.components.LocalAgentLogoPainter
import dev.agentx.ui.components.LocalTalkBackOn
import dev.agentx.ui.foundation.DefaultUiPopupDelegate
import dev.agentx.ui.foundation.LocalReducedMotion
import dev.agentx.ui.foundation.LocalUiBackHandler
import dev.agentx.ui.foundation.LocalUiHaptics
import dev.agentx.ui.foundation.LocalUiPopupDelegate
import dev.agentx.ui.foundation.LocalUiSelectionHost
import dev.agentx.ui.foundation.LocalUiWindowChrome
import dev.agentx.ui.foundation.NoOpUiHaptics
import dev.agentx.ui.foundation.UiBackHandlerDelegate
import dev.agentx.ui.foundation.UiSelectionHost
import dev.agentx.ui.foundation.UiWindowChrome
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import java.awt.Color as AwtColor
import java.awt.Toolkit
import java.awt.Window
import java.awt.datatransfer.StringSelection

private const val MAX_CLIPBOARD_CHARS = 250_000

private object DesktopUiSelectionHost : UiSelectionHost {
    override fun copyText(label: String, text: String, sensitive: Boolean): Boolean {
        if (text.length > MAX_CLIPBOARD_CHARS) return false
        return runCatching {
            val clipboard = Toolkit.getDefaultToolkit().systemClipboard
            clipboard.setContents(StringSelection(text), null)
            true
        }.getOrDefault(false)
    }
}

private val DesktopBackHandler = UiBackHandlerDelegate { _, _ -> }

/**
 * Root desktop theme bridging AntiGem's shared Eta theme system, independent app/chat font scaling,
 * bundled/custom fonts, RTL layout direction, and platform UI slots.
 */
@Composable
internal fun DesktopTheme(
    prefs: DesktopAppearancePrefs,
    languageVersion: Int = 0,
    rtl: Boolean = false,
    window: Window? = null,
    effectsAvailableOverride: Boolean? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val normalized = remember(prefs) { prefs.normalized() }
    DesktopFonts.apply(normalized)

    val systemDark = isSystemInDarkTheme()
    val systemMode = normalized.themeMode == DesktopThemeMode.SYSTEM
    val darkTheme = when (normalized.themeMode) {
        DesktopThemeMode.DARK -> true
        DesktopThemeMode.LIGHT -> false
        else -> systemDark
    }
    val appearance = remember(normalized) { normalized.toEtaAppearance() }
    // Pass sdk = 30 on desktop so Monet + System falls back deterministically to Eta's Blue seed.
    val dayController = appearance.rememberController(dark = false, system = systemMode, sdk = 30) {
        Accent.BLUE.seed ?: Color(0xFF4285F4)
    }
    val nightController = appearance.rememberController(dark = true, system = systemMode, sdk = 30) {
        Accent.BLUE.seed ?: Color(0xFF4285F4)
    }
    val day = buildBaseScheme(appearance, dark = false, controller = dayController, languageVersion = languageVersion)
    val night = buildBaseScheme(appearance, dark = true, controller = nightController, languageVersion = languageVersion)
    val base = if (darkTheme) night else day
    val chat = remember(base, appearance, darkTheme) {
        EtaScheme(base.colors.homeChat(appearance, darkTheme), darkTheme, base.theme.name)
    }
    SharedThemeState.publish(day.theme, night.theme, darkTheme)

    if (window != null) {
        val bgArgb = base.material.surface.toArgb()
        SideEffect {
            window.background = AwtColor(bgArgb, true)
        }
    }

    val effectsAvailable = remember(effectsAvailableOverride) {
        effectsAvailableOverride ?: DesktopBackdropSupport.probeEffectsAvailable()
    }
    val surfaceConfig = remember(normalized, effectsAvailable) {
        UiSurfaceConfig(
            effects = normalized.blurEffects,
            effectsAvailable = effectsAvailable,
            blurPercent = normalized.resolvedStrength().percent,
            menuMotion = normalized.menuMotion && !normalized.reducedMotion,
            motionSupported = true,
        )
    }

    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, normalized.appFontScale) {
        Density(baseDensity.density, baseDensity.fontScale * normalized.appFontScale)
    }
    val windowDpSize = LocalWindowInfo.current.containerDpSize
    val windowChrome = remember(windowDpSize) {
        UiWindowChrome(windowDpSize = windowDpSize, safeDrawingInsets = WindowInsets(0, 0, 0, 0))
    }
    val selectionColors = remember(base.material.primary) {
        TextSelectionColors(
            handleColor = base.material.primary,
            backgroundColor = base.material.primary.copy(alpha = 0.28f),
        )
    }
    val layoutDirection = appLayoutDirection(rtl)

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalAppFontScale provides normalized.appFontScale,
        LocalChatFontScale provides normalized.chatFontScale,
        LocalLanguageVersion provides languageVersion,
        LocalLayoutDirection provides layoutDirection,
        LocalBaseScheme provides base,
        LocalChatScheme provides chat,
        LocalIsDarkTheme provides darkTheme,
        LocalUiSurfaceConfig provides surfaceConfig,
        LocalUiHaptics provides NoOpUiHaptics,
        LocalReducedMotion provides normalized.reducedMotion,
        LocalUiWindowChrome provides windowChrome,
        LocalUiBackHandler provides DesktopBackHandler,
        LocalUiPopupDelegate provides DefaultUiPopupDelegate,
        LocalUiSelectionHost provides DesktopUiSelectionHost,
        LocalAgentLogoPainter provides DesktopAgentLogoPainter,
        LocalTalkBackOn provides false,
        LocalTextSelectionColors provides selectionColors,
    ) {
        EtaSurface(base) {
            DesktopBackdropWindow(surfaceConfig = surfaceConfig, content = content)
        }
    }
}

/**
 * Wraps chat message content so it scales strictly by `chatFontScale`, independent of `appFontScale`
 * (matching Android's `AppFontScale.forMessages` contract).
 */
@Composable
internal fun ChatTextScaleScope(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val appScale = LocalAppFontScale.current
    val chatScale = LocalChatFontScale.current
    val messageDensity = remember(density, appScale, chatScale) {
        Density(density.density, FontScaleDefaults.forMessages(density.fontScale, appScale, chatScale))
    }
    CompositionLocalProvider(LocalDensity provides messageDensity, content = content)
}
