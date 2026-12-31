// Placement follows Eta's AgentChatBody.kt (Mangi-11/Eta 0fbbd4b, GPL-3.0).
// AgentX keeps the count / timer countdown circle static and independent of the message list,
// and lets you 1-tap any running command to watch its live output in the normal Terminal screen.
package dev.agentx.ui.chat

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.BackgroundTasksTracker
import dev.agentx.data.agent.CommandState
import dev.agentx.data.agent.RunningCommand
import dev.agentx.data.agent.RunningCommandKillScope
import dev.agentx.data.local.LocalEnvironmentManager
import dev.agentx.data.local.LocalTerminalManager
import dev.agentx.data.preferences.JumpButtonConfig
import dev.agentx.data.preferences.JumpButtonPosition
import dev.agentx.data.remote.HostFileUri
import dev.agentx.i18n.L
import dev.agentx.theme.ChatType
import dev.agentx.ui.components.ChatDropdownMenu
import dev.agentx.ui.components.ChatMenuDivider
import dev.agentx.ui.components.ChatMenuKind
import dev.agentx.ui.components.ChatSurface
import dev.agentx.ui.components.chatAnchor
import dev.agentx.ui.components.chatGlass
import dev.agentx.ui.components.formatDuration
import dev.agentx.ui.components.rememberChatAnchor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun RunningCommandButton(
    viewModel: ChatViewModel,
    chat: String,
    config: JumpButtonConfig,
    planPillVisible: Boolean = false,
    embedded: Boolean = false,
    onOpenTerminal: () -> Unit = {}
) {
    val context = LocalContext.current
    val commands by viewModel.runningCommands.collectAsState()
    val allTasks by BackgroundTasksTracker.tasks.collectAsState()

    val rows = remember(commands, chat) {
        commands.filter { it.conversationId == chat && it.state != CommandState.UNCONFIRMED }
    }
    val schedules = remember(allTasks, chat) {
        allTasks.filter { it.isSchedule && (it.chatId == chat || it.chatId.isBlank()) }
    }
    if (rows.isEmpty() && schedules.isEmpty()) return

    // Tick every second only when a schedule countdown needs live seconds on the circle (or when the menu is open).
    var open by remember(chat) { mutableStateOf(false) }
    val needClock = schedules.isNotEmpty() || open
    val now by produceState(initialValue = System.currentTimeMillis(), needClock) {
        while (needClock) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }

    val anchor = rememberChatAnchor(chat)
    val scope = rememberCoroutineScope()
    var pending by remember(chat) { mutableStateOf<RunningCommand?>(null) }
    var failed by remember(chat) { mutableStateOf<RunningCommand?>(null) }
    val side = when {
        embedded && config.preset == dev.agentx.data.preferences.FloatingControlsPreset.RIGHT_FOCUS -> JumpButtonPosition.RIGHT
        embedded -> JumpButtonPosition.LEFT
        config.preset == dev.agentx.data.preferences.FloatingControlsPreset.BALANCED -> JumpButtonPosition.RIGHT
        config.preset == dev.agentx.data.preferences.FloatingControlsPreset.LEFT_DOCK -> JumpButtonPosition.LEFT
        else -> JumpButtonPosition.LEFT
    }
    val right = side == JumpButtonPosition.RIGHT
    val stackAbovePlan = !embedded && config.preset == dev.agentx.data.preferences.FloatingControlsPreset.LEFT_DOCK && planPillVisible

    val soonestRemainingMs = remember(schedules, now) {
        schedules.mapNotNull { t ->
            t.remainingMs(now)?.coerceAtLeast(0L)
        }.minOrNull()
    }
    val badgeText = when {
        rows.isNotEmpty() -> if (rows.size > 99) "99+" else rows.size.toString()
        soonestRemainingMs != null -> formatCompactCountdown(soonestRemainingMs)
        else -> schedules.size.toString()
    }
    val headerLabel = when {
        rows.isNotEmpty() && schedules.isNotEmpty() -> "${rows.size} running · ${schedules.size} timer${if (schedules.size == 1) "" else "s"}"
        rows.isNotEmpty() -> L.chat.commands.running(rows.size)
        else -> "${schedules.size} schedule timer${if (schedules.size == 1) "" else "s"}"
    }
    val showDualTimer = rows.isNotEmpty() && soonestRemainingMs != null

    if (embedded) {
        Row(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .chatAnchor(anchor, 18.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = { open = !open }
                )
                .semantics {
                    contentDescription = headerLabel
                    liveRegion = LiveRegionMode.Polite
                }
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                if (rows.isNotEmpty()) Icons.Outlined.Terminal else Icons.Outlined.Schedule,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = if (rows.isEmpty() && soonestRemainingMs != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                badgeText,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (rows.isEmpty() && soonestRemainingMs != null) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            if (showDualTimer) {
                Text(
                    formatCompactCountdown(soonestRemainingMs!!),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    } else Box(
        Modifier.widthIn(max = 820.dp)
            .padding(bottom = if (stackAbovePlan) 42.dp else 0.dp)
            .jumpPlacement(config.copy(position = side, sideOffsetDp = 10))
            .size(width = 52.dp, height = if (showDualTimer) 62.dp else 48.dp)
            .chatAnchor(anchor, 24.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClick = { open = !open }
            )
            .semantics {
                contentDescription = headerLabel
                liveRegion = LiveRegionMode.Polite
            },
        contentAlignment = if (showDualTimer) Alignment.TopCenter else Alignment.Center
    ) {
        Box(
            Modifier.size(40.dp).shadow(2.dp, CircleShape)
                .chatGlass(CircleShape, ChatSurface.FLOATING).padding(4.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                badgeText,
                modifier = Modifier.clearAndSetSemantics {},
                style = ChatType.title.copy(
                    color = if (rows.isEmpty() && soonestRemainingMs != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 16.sp),
                maxLines = 1
            )
        }
        if (showDualTimer) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .shadow(1.dp, CircleShape)
                    .chatGlass(CircleShape, ChatSurface.FLOATING)
                    .padding(horizontal = 6.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    formatCompactCountdown(soonestRemainingMs!!),
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    ChatDropdownMenu(
        anchor = anchor, expanded = open, onDismissRequest = { open = false },
        kind = ChatMenuKind.Commands, maxWidth = 316.dp, maxHeight = 420.dp,
        horizontalAlignment = if (right != rtl) Alignment.End else Alignment.Start
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Icon(
                if (rows.isNotEmpty()) Icons.Outlined.Terminal else Icons.Outlined.Schedule,
                null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(headerLabel, style = ChatType.title, color = MaterialTheme.colorScheme.onSurface)
        }
        if (schedules.isNotEmpty()) {
            ScheduleRows(schedules, now)
        }
        if (rows.isNotEmpty()) {
            CommandRows(
                rows = rows,
                now = now,
                pending = pending,
                failed = failed,
                openInTerminal = { command ->
                    open = false
                    openCommandInTerminal(context, command, onOpenTerminal)
                },
                stopCommand = { command ->
                    if (pending == null) {
                        failed = null
                        pending = command
                        scope.launch {
                            try {
                                if (!viewModel.killRunningCommand(command)) failed = command
                            } finally {
                                pending = null
                            }
                        }
                    }
                }
            )
        }
    }
}

private fun formatCompactCountdown(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return when {
        sec < 60 -> "${sec}s"
        sec < 3600 -> "${sec / 60}m"
        else -> "${sec / 3600}h"
    }
}

@Composable
private fun ScheduleRows(schedules: List<BackgroundTasksTracker.TrackedTask>, now: Long) {
    val colors = MaterialTheme.colorScheme
    for (task in schedules) {
        key(task.id) {
            ChatMenuDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    task.title.ifBlank { task.description.ifBlank { "Scheduled timer" } },
                    style = ChatType.section,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val rem = task.remainingMs(now)
                val elapsed = formatDuration((now - task.startedAtMs).coerceAtLeast(0L))
                val stateText = if (rem != null) {
                    if (rem > 0L) "Timer · ${formatDuration(rem)} left (${elapsed} elapsed)"
                    else "Timer firing · $elapsed"
                } else {
                    "Timer · $elapsed elapsed"
                }
                Text(stateText, style = ChatType.effort, color = colors.primary)
            }
        }
    }
}

@Composable
private fun CommandRows(
    rows: List<RunningCommand>,
    now: Long,
    pending: RunningCommand?,
    failed: RunningCommand?,
    openInTerminal: (RunningCommand) -> Unit,
    stopCommand: (RunningCommand) -> Unit
) {
    var confirming by remember { mutableStateOf<RunningCommand?>(null) }
    val colors = MaterialTheme.colorScheme
    for (command in rows) {
        key(command.agent, command.conversationId, command.id, command.startedAtMs) {
            ChatMenuDivider()
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { openInTerminal(command) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val turn = command.killScope == RunningCommandKillScope.TURN
                val stopping = command.state == CommandState.STOPPING || pending == command
                val confirm = confirming == command && !stopping
                val stop = if (turn) L.chat.commands.stopTurn else L.components.agentToolCallCard.stopCommand
                Text(
                    command.command, style = ChatType.answer.code, color = colors.onSurface,
                    maxLines = if (confirm) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 34.dp)) {
                    val mode = when {
                        stopping -> L.chat.commands.stopping
                        command.isBackground -> L.chat.commands.background
                        else -> L.chat.commands.foreground
                    }
                    val duration = formatDuration((now - command.startedAtMs).coerceAtLeast(1_000L))
                    val elapsed = if (command.startTimeEstimated) "≈$duration" else duration
                    Column(Modifier.weight(1f)) {
                        Text(
                            "$mode · $elapsed",
                            style = ChatType.effort,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            "Tap to view live output in Terminal",
                            style = ChatType.subtitle,
                            color = colors.primary
                        )
                    }
                    if (!stopping && !confirm && pending == null && command.killScope != RunningCommandKillScope.NONE) {
                        CommandAction(stop, colors.onSurface) {
                            confirming = command
                        }
                    }
                }
                if (confirm) {
                    Text(
                        if (turn) L.chat.commands.confirmTurn else L.chat.commands.confirmCommand,
                        style = ChatType.section, color = colors.onSurface
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        CommandAction(L.common.cancel, colors.onSurfaceVariant) { confirming = null }
                        CommandAction(stop, colors.error) {
                            confirming = null
                            stopCommand(command)
                        }
                    }
                }
                if (failed == command && !confirm) {
                    Text(L.chat.commands.failed, style = ChatType.subtitle, color = colors.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
    }
}

private fun openCommandInTerminal(context: Context, command: RunningCommand, onOpenTerminal: () -> Unit) {
    val label = command.command.lineSequence().firstOrNull()?.trim()?.take(24).orEmpty().ifBlank { "cmd" }
    val sessionTitle = "Live: $label"
    // Reuse an already-open live tab for the same command instead of creating duplicate tabs.
    val existing = LocalTerminalManager.sessions.value.firstOrNull { it.title.value == sessionTitle }
    if (existing != null) {
        LocalTerminalManager.selectSession(existing.id, context)
        onOpenTerminal()
        return
    }

    val home = LocalEnvironmentManager.getHomeDir(context).absolutePath
    val rawPath = command.logUri
        ?.let { HostFileUri.toPath(it) }
        ?.takeIf { it.isNotBlank() }
        ?.let { HostFileUri.remapLegacyPath(it, context.packageName, home) }

    fun sq(s: String) = "'" + s.replace("'", "'\\''") + "'"
    val initCmd = if (rawPath != null) {
        val qp = sq(rawPath)
        val qc = sq(command.command.take(200))
        "clear; echo \"=== AgentX Live Command ===\"; echo \"CMD: \" $qc; echo \"LOG: \" $qp; echo; " +
            "trap 'echo; echo \"=== Command viewer stopped ===\"' INT; " +
            "if [ -f $qp ]; then tail -n 200 -f $qp; " +
            "else echo \"Waiting for output log file...\"; " +
            "while [ ! -f $qp ]; do sleep 1; done; tail -n 200 -f $qp; fi; " +
            "echo; echo \"=== Command finished ===\""
    } else {
        val qc = sq(command.command.take(200))
        val qid = sq(command.id)
        val buffered = command.bufferedOutput?.takeIf { it.isNotBlank() }
        if (buffered != null) {
            val qb = sq(buffered)
            "clear; echo \"=== AgentX Live Command (Buffered) ===\"; echo \"ID:  \" $qid; echo \"CMD: \" $qc; echo; " +
                "printf '%s\\n' $qb; echo; " +
                "echo \"--- Matching processes ---\"; ps -ef 2>/dev/null | grep -F -- $qc | grep -v grep || echo \"(none found — command may have finished)\""
        } else {
            "clear; echo \"=== AgentX Command Inspector ===\"; echo \"ID:  \" $qid; echo \"CMD: \" $qc; echo; " +
                "echo \"No live log file or buffered output reported by agy yet.\"; echo; " +
                "echo \"Matching processes:\"; ps -ef 2>/dev/null | grep -F -- $qc | grep -v grep || echo \"(none found — command may have finished)\""
        }
    }
    LocalTerminalManager.createNewSession(
        context = context,
        workingDir = home,
        initialCommand = initCmd,
        sessionTitle = sessionTitle
    )
    onOpenTerminal()
}

@Composable
private fun CommandAction(label: String, color: Color, action: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClick = action
        ).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = color, style = ChatType.section)
    }
}
