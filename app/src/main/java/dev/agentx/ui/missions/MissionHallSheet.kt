package dev.agentx.ui.missions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.missions.MissionCategory
import dev.agentx.data.missions.MissionHallStore
import dev.agentx.data.missions.MissionItem
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.settingsCardColor

/**
 * Native AgentX-styled Mission Hall sheet (Daily · Active · Rewards).
 * Uses the exact same grouped card colors, borders, shapes, and outline icons as the rest of AgentX.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionHallSheet(
    modelId: String = "",
    onLaunchPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        MissionHallStore.init(context)
        MissionHallStore.ensureDailyCatalog(modelId)
    }

    val missions by MissionHallStore.missions.collectAsState()
    val progress by MissionHallStore.progress.collectAsState()
    val refreshing by MissionHallStore.isRefreshing.collectAsState()
    val error by MissionHallStore.error.collectAsState()

    var tab by remember { mutableIntStateOf(0) } // 0 = Daily, 1 = Active, 2 = Rewards
    var filter by remember { mutableStateOf<MissionCategory?>(null) }
    var completing by remember { mutableStateOf<MissionItem?>(null) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val cardColor = settingsCardColor()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainer,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.EmojiEvents, null, tint = colors.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Mission Hall",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = { MissionHallStore.refreshDaily(modelId, force = true) }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Refresh missions", tint = colors.onSurfaceVariant)
                    }
                }
            }

            // Compact Level / XP / Daily Streak bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                color = cardColor,
                border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.45f))
            ) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Level ${progress.level} · ${progress.xp} XP",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.LocalFireDepartment, null, tint = AppColors.warning, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${progress.streakDays}d streak",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (progress.xpInLevel.toFloat() / progress.xpForNext.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp)
                    )
                }
            }

            // Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeCount = missions.count { it.accepted && !it.completed }
                val doneCount = missions.count { it.completed }
                FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Daily", fontSize = 12.sp) })
                FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Active ($activeCount)", fontSize = 12.sp) })
                FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Rewards ($doneCount)", fontSize = 12.sp) })
            }

            // Category filters on Daily tab
            if (tab == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All", fontSize = 11.5.sp) })
                    MissionCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = filter == cat,
                            onClick = { filter = if (filter == cat) null else cat },
                            label = { Text("${cat.label} ${cat.sharePercent}%", fontSize = 11.5.sp) }
                        )
                    }
                }
            }

            error?.let {
                Text(
                    text = it,
                    fontSize = 11.5.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.4f))

            val shown = remember(missions, tab, filter) {
                when (tab) {
                    0 -> missions.filter { !it.dismissed && !it.completed && (filter == null || it.category == filter) }
                    1 -> missions.filter { it.accepted && !it.completed }
                    else -> missions.filter { it.completed }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (shown.isEmpty()) {
                    Text(
                        text = when (tab) {
                            1 -> "No active missions yet. Accept one from Daily."
                            2 -> "Complete a mission to unlock its typed reward prompt or blueprint."
                            else -> "All caught up for today — tap Refresh for a new batch."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 16.dp)
                    )
                }
                shown.forEach { m ->
                    MissionCard(
                        mission = m,
                        cardColor = cardColor,
                        isRewardsTab = tab == 2,
                        onBookmark = { MissionHallStore.toggleBookmark(m.id) },
                        onDismiss = { MissionHallStore.dismiss(m.id) },
                        onAccept = {
                            MissionHallStore.accept(m.id)
                            onDismiss()
                            onLaunchPrompt(m.acceptPrompt)
                        },
                        onComplete = { completing = m },
                        onLaunchReward = {
                            onDismiss()
                            onLaunchPrompt(m.rewardPrompt)
                        }
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    completing?.let { m ->
        var deliverable by remember(m.id) { mutableStateOf(m.payoff) }
        AlertDialog(
            onDismissRequest = { completing = null },
            title = { Text("Complete Mission", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Log what you built or learned IRL to unlock: ${m.rewardTitle}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = deliverable,
                        onValueChange = { deliverable = it },
                        label = { Text("Deliverable (link / APK / note)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    MissionHallStore.complete(m.id, deliverable)
                    completing = null
                    tab = 2
                }) { Text("Unlock Reward (+${m.xpReward} XP)") }
            },
            dismissButton = {
                TextButton(onClick = { completing = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MissionCard(
    mission: MissionItem,
    cardColor: androidx.compose.ui.graphics.Color,
    isRewardsTab: Boolean,
    onBookmark: () -> Unit,
    onDismiss: () -> Unit,
    onAccept: () -> Unit,
    onComplete: () -> Unit,
    onLaunchReward: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cardColor,
        border = BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.45f))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${mission.category.label} · ${mission.estimate} · +${mission.xpReward} XP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.primary,
                    modifier = Modifier.weight(1f)
                )
                if (!mission.completed) {
                    IconButton(onClick = onBookmark, modifier = Modifier.size(28.dp)) {
                        Icon(
                            if (mission.bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (mission.bookmarked) colors.primary else colors.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (!mission.accepted) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            Text(mission.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.onSurface)
            Text(mission.pitch, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(
                text = if (isRewardsTab) "Reward: ${mission.rewardTitle} (${mission.category.rewardKind})"
                else "Payoff: ${mission.payoff} · Unlocks ${mission.category.rewardKind}",
                fontSize = 11.5.sp,
                color = colors.onSurfaceVariant
            )
            if (isRewardsTab && mission.deliverable.isNotBlank()) {
                Text(
                    text = "Shipped: ${mission.deliverable} (${mission.completedDate})",
                    fontSize = 11.5.sp,
                    color = AppColors.success
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRewardsTab || mission.completed) {
                    Button(onClick = onLaunchReward, shape = RoundedCornerShape(999.dp)) {
                        Icon(Icons.Outlined.RocketLaunch, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Launch Reward Prompt", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    if (!mission.accepted) {
                        Button(onClick = onAccept, shape = RoundedCornerShape(999.dp)) {
                            Text("Accept Mission", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedButton(onClick = onComplete, shape = RoundedCornerShape(999.dp)) {
                        Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Mark Done", fontSize = 12.5.sp)
                    }
                }
            }
        }
    }
}
