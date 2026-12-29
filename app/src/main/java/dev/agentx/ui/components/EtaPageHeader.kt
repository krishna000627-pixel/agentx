package dev.agentx.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.agentx.theme.LocalUiSurfaceConfig
import dev.agentx.theme.adjustBlur
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

/**
 * Shared Eta-styled top bar matching Settings/Appearance (large serif title + minimal chevron back + crisp actions).
 */
@Composable
internal fun EtaPageHeader(
    title: String,
    scrollBehavior: ScrollBehavior,
    isScrolled: Boolean,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val surface = MaterialTheme.colorScheme.surface
    val config = LocalUiSurfaceConfig.current
    GlassTopAppBar(
        title = title,
        expandable = true,
        scrollBehavior = scrollBehavior,
        isContentScrolled = isScrolled,
        backdrop = null,
        material = GlassTopAppBarDefaults.buttonMaterial().adjustBlur(config.blurPercent),
        progressiveBlur = false,
        titleBlurRadius = 0.dp,
        bandBrush = SolidColor(surface),
        navigationIcon = {
            Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                ChatCircleButton(onClick = onBack, backdrop = null) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronBackward),
                        contentDescription = "Back",
                        modifier = Modifier.size(28.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        actions = actions
    )
}

@Composable
internal fun EtaHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(22.dp),
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        )
    }
}
