package dev.agentx.ui.tasks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.BackgroundTasksTracker
import dev.agentx.data.local.LocalTerminalManager
import dev.agentx.data.modes.AgentXMode
import dev.agentx.data.modes.AgentXModes
import dev.agentx.data.power.NetworkKeepAlive
import dev.agentx.data.power.WorkPower
import dev.agentx.data.run.RunManager
import dev.agentx.data.run.RunStatus
import dev.agentx.theme.AppColors
import dev.agentx.ui.components.EtaPageHeader
import dev.agentx.ui.settings.components.*
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState

@Composable
internal fun BackgroundTasksScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tasks by BackgroundTasksTracker.tasks.collectAsState()
    val runs by RunManager.runs.collectAsState()
    val sessions by LocalTerminalManager.sessions.collectAsState()
    val power by WorkPower.status.collectAsState()
    val online by NetworkKeepAlive.online.collectAsState()
    val transport by NetworkKeepAlive.transport.collectAsState()
    val activeMode by AgentXModes.active.collectAsState()

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var unrestricted by remember { mutableStateOf(NetworkKeepAlive.isBatteryUnrestricted(context)) }
    var expandedSessionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        AgentXModes.init(context)
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            unrestricted = NetworkKeepAlive.isBatteryUnrestricted(context)
        }
    }

    val schedules = remember(tasks) { tasks.filter { it.isSchedule } }
    val otherTasks = remember(tasks) { tasks.filterNot { it.isSchedule } }
    val runningCmds = remember(runs) { runs.filter { it.status == RunStatus.RUNNING } }

    val topState = rememberTopAppBarState()
    val behavior = MiuixScrollBehavior(topState)
    val surface = MaterialTheme.colorScheme.surface

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = surface,
        topBar = {
            EtaPageHeader(
                title = "Tasks",
                scrollBehavior = behavior,
                isScrolled = topState.contentOffset < -1f,
                onBack = onClose
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(SettingsGap)
        ) {
            // Mode selector (grouped Eta card with dropdown choice)
            item {
                SettingsCardRow(index = 0, count = 2) {
                    SettingsChoice(
                        title = "AgentX Mode",
                        value = activeMode,
                        options = AgentXMode.entries.map { it to it.label },
                        onChoose = { AgentXModes.select(context, it) }
                    )
                }
                SettingsCardRow(index = 1, count = 2) {
                    Text(
                        activeMode.summary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }

            // Power & Unkillable Mode (grouped Eta card)
            item {
                val active = power.manual || power.automatic
                val unkillable = power.manual && power.wifiHeld && unrestricted
                val statusColor = when {
                    unkillable -> AppColors.success
                    active -> AppColors.info
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column {
                    SettingsGroupLabel("Power & Network")
                    SettingsCardRow(index = 0, count = if (!unrestricted) 3 else 2) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(statusColor))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    when {
                                        unkillable -> "Unkillable active"
                                        power.manual -> "WakeLock held"
                                        power.automatic -> "Auto WakeLock"
                                        else -> "Idle"
                                    },
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val rem = maxOf(power.manualRemainingMs, power.autoRemainingMs)
                                val sub = buildString {
                                    append(if (online) "$transport online" else "Offline")
                                    if (power.wifiHeld) append(" · Wi-Fi locked")
                                    if (rem > 0L) append(" · ${BackgroundTasksTracker.formatDuration(rem)} left")
                                }
                                Text(sub, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    SettingsCardRow(index = 1, count = if (!unrestricted) 3 else 2) {
                        SettingsSwitch(
                            title = "Keep awake (CPU + Wi-Fi)",
                            checked = power.manual,
                            onChange = { WorkPower.setManual(it) }
                        )
                    }
                    if (!unrestricted) {
                        SettingsCardRow(index = 2, count = 3) {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable { NetworkKeepAlive.requestIgnoreBatteryOptimizations(context) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Outlined.BatteryAlert, null, Modifier.size(22.dp), tint = AppColors.warning)
                                Column(Modifier.weight(1f)) {
                                    Text("Allow unrestricted battery", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text("Prevents Android from killing internet in background", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Scheduled wakeups
            if (schedules.isNotEmpty()) {
                item { SettingsGroupLabel("Scheduled wakeups") }
                itemsIndexed(schedules, key = { _, it -> "sched:${it.chatId}:${it.id}" }) { idx, item ->
                    SettingsCardRow(index = idx, count = schedules.size) {
                        EtaTaskRow(item = item, nowMs = nowMs, isSchedule = true)
                    }
                }
            }

            // Agent background tasks
            if (otherTasks.isNotEmpty()) {
                item { SettingsGroupLabel("Agent tasks") }
                itemsIndexed(otherTasks, key = { _, it -> "task:${it.chatId}:${it.id}" }) { idx, item ->
                    SettingsCardRow(index = idx, count = otherTasks.size) {
                        EtaTaskRow(item = item, nowMs = nowMs, isSchedule = false)
                    }
                }
            }

            // Running IDE commands
            if (runningCmds.isNotEmpty()) {
                item { SettingsGroupLabel("Running commands") }
                itemsIndexed(runningCmds, key = { _, it -> "run:${it.id}" }) { idx, run ->
                    SettingsCardRow(index = idx, count = runningCmds.size) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Terminal, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(run.name.ifBlank { run.command }, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(run.command, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                BackgroundTasksTracker.formatDuration((nowMs - run.startedAt).coerceAtLeast(0L)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(onClick = { RunManager.stop(run.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Outlined.StopCircle, "Stop", Modifier.size(20.dp), tint = AppColors.danger)
                            }
                        }
                    }
                }
            }

            // Terminal sessions (tap to expand live cwd/command/output)
            if (sessions.isNotEmpty()) {
                item { SettingsGroupLabel("Terminal sessions") }
                itemsIndexed(sessions, key = { _, it -> "term:${it.id}" }) { idx, s ->
                    val title by s.title.collectAsState()
                    val exited by s.isExited.collectAsState()
                    val isExpanded = expandedSessionId == s.id
                    SettingsCardRow(index = idx, count = sessions.size) {
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable { expandedSessionId = if (isExpanded) null else s.id }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    Modifier.size(8.dp).clip(CircleShape)
                                        .background(if (exited) MaterialTheme.colorScheme.onSurfaceVariant else AppColors.success)
                                )
                                Text(
                                    title.ifBlank { "Terminal ${idx + 1}" },
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight,
                                    null,
                                    Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isExpanded) {
                                val tail = remember(s.id, nowMs) {
                                    runCatching {
                                        s.terminalSession.emulator?.screen?.getTranscriptText()
                                            ?.lines()?.filter { it.isNotBlank() }?.takeLast(12)?.joinToString("\n").orEmpty()
                                    }.getOrDefault("")
                                }
                                Column(
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AppColors.codeBg)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        s.workingDirectory,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!s.initialCommand.isNullOrBlank()) {
                                        Text("$ ${s.initialCommand}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(
                                        tail.ifBlank { if (exited) "(session exited)" else "(no output yet)" },
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.5.sp,
                                        lineHeight = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tasks.isEmpty() && runningCmds.isEmpty()) {
                item {
                    SettingsCardRow {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Nothing running right now", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            Text(
                                "Scheduled wakeups, background commands, and subagents appear here with live elapsed time.",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EtaTaskRow(
    item: BackgroundTasksTracker.TrackedTask,
    nowMs: Long,
    isSchedule: Boolean
) {
    val elapsed = item.elapsedMs(nowMs)
    val remaining = item.remainingMs(nowMs)
    val progress = item.progress(nowMs)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                if (isSchedule) Icons.Outlined.Schedule else Icons.Outlined.Bolt,
                null,
                Modifier.size(22.dp),
                tint = if (isSchedule) AppColors.info else MaterialTheme.colorScheme.primary
            )
            Column(Modifier.weight(1f)) {
                Text(item.title.ifBlank { item.toolName }, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.toolName, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    BackgroundTasksTracker.formatDuration(elapsed),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = if (isSchedule) AppColors.info else MaterialTheme.colorScheme.primary
                )
                Text(
                    if (remaining != null) "−${BackgroundTasksTracker.formatDuration(remaining)}" else "elapsed",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (item.description.isNotBlank() && item.description != item.title) {
            Text(
                item.description,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                color = if (isSchedule) AppColors.info else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
        }
    }
}
