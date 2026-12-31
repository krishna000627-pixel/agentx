package dev.agentx.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.ChatAutoTitle
import dev.agentx.data.preferences.GlassSurfacesSetting

/**
 * Polished frosted-glass event chip shown in place of a raw ```agentx-title fenced block.
 */
@Composable
internal fun ChatTitleChipView(raw: String, modifier: Modifier = Modifier) {
    val title = ChatAutoTitle.extractCleanTitle(raw) ?: return
    val surfaces by GlassSurfacesSetting.config.collectAsState()
    val shape = RoundedCornerShape(999.dp)
    val colors = MaterialTheme.colorScheme
    val surfaceMod = if (surfaces.titleChips) {
        Modifier.chatGlass(shape, ChatSurface.FLOATING, opacity = 0.76f, allowLiveBackdrop = false)
            .border(BorderStroke(0.75.dp, colors.primary.copy(alpha = 0.30f)), shape)
    } else {
        Modifier.clip(shape)
            .background(colors.primaryContainer.copy(alpha = 0.32f), shape)
            .border(BorderStroke(0.75.dp, colors.primary.copy(alpha = 0.25f)), shape)
    }
    Row(
        modifier = modifier
            .padding(vertical = 3.dp)
            .then(surfaceMod)
            .padding(start = 5.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(colors.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(11.5.dp),
                tint = colors.primary
            )
        }
        Text(
            "Title",
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.onSurfaceVariant
        )
        Text(
            title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
