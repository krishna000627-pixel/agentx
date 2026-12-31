package dev.agentx.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.ChatAutoTitle
import dev.agentx.data.preferences.GlassSurfacesSetting

/**
 * Quiet single-line frosted-glass chip shown in place of a raw ```agentx-title fenced block.
 */
@Composable
internal fun ChatTitleChipView(raw: String, modifier: Modifier = Modifier) {
    val title = ChatAutoTitle.extractCleanTitle(raw) ?: return
    val surfaces by GlassSurfacesSetting.config.collectAsState()
    val shape = RoundedCornerShape(999.dp)
    val colors = MaterialTheme.colorScheme
    val surfaceMod = if (surfaces.titleChips) {
        Modifier.chatGlass(shape, ChatSurface.FLOATING, opacity = 0.90f)
    } else {
        Modifier.clip(shape).background(colors.surfaceContainerLow, shape)
            .border(BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f)), shape)
    }
    Row(
        modifier = modifier
            .padding(vertical = 2.dp)
            .then(surfaceMod)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            Icons.Outlined.DriveFileRenameOutline,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = colors.onSurfaceVariant
        )
        Text(
            "Chat title → $title",
            fontSize = 11.5.sp,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
