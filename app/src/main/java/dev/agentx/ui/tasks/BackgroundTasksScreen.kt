package dev.agentx.ui.tasks

import dev.agentx.data.agent.BackgroundTasksTracker
import dev.agentx.data.local.LocalTerminalManager
import dev.agentx.data.power.NetworkKeepAlive
import dev.agentx.data.power.WorkPower
import dev.agentx.data.run.RunManager
import dev.agentx.data.run.RunStatus
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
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

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var unrestricted by remember { mutableStateOf(NetworkKeepAlive.isBatteryUnrestricted(context)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
            unrestricted = NetworkKeepAlive.isBatteryUnrestricted(context)
        }
    }

    val schedules = remember(tasks) { tasks.filter { it.isSchedule } }
    val otherTasks = remember(tasks) { tasks.filterNot { it.isSchedule } }
    val runningCmds = remember(runs) { runs.filter { it.status == RunStatus.RUNNING } }
    val activeMode by dev.agentx.data.modes.AgentXModes.active.collectAsState()
    var expandedSessionId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { dev.agentx.data.modes.AgentXModes.init(context) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Tasks", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        val activeCount = tasks.size + runningCmds.size
                        Text(
                            if (activeCount == 0) "Idle · ${sessions.size} terminal(s)"
                            else "$activeCount active · ${sessions.size} terminal(s)",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        dev.agentx.data.modes.AgentXMode.entries.forEach { m ->
                            FilterChip(
                                selected = activeMode == m,
                                onClick = { dev.agentx.data.modes.AgentXModes.select(context, m) },
                                label = { Text(m.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(
                        activeMode.summary,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }
            item {
                PowerStatusCard(
                    power = power,
                    online = online,
                    transport = transport,
                    unrestricted = unrestricted,
                    onToggleWakeLock = { WorkPower.setManual(!power.manual) },
                    onEnableUnkillable = {
                        WorkPower.setManual(true)
                        NetworkKeepAlive.set(context, true)
                        if (!unrestricted) NetworkKeepAlive.requestIgnoreBatteryOptimizations(context)
                    },
                    onRequestUnrestricted = {
                        NetworkKeepAlive.requestIgnoreBatteryOptimizations(context)
                    }
                )
            }

            if (schedules.isNotEmpty()) {
                item {
                    SectionHeader(Icons.Outlined.Schedule, "Scheduled Wakeups (${schedules.size})")
                }
                items(schedules, key = { "sched:${it.chatId}:${it.id}" }) { item ->
                    TaskCard(item = item, nowMs = nowMs, isSchedule = true)
                }
            }

            if (otherTasks.isNotEmpty()) {
                item {
                    SectionHeader(Icons.Outlined.Bolt, "Agent Background Tasks (${otherTasks.size})")
                }
                items(otherTasks, key = { "task:${it.chatId}:${it.id}" }) { item ->
                    TaskCard(item = item, nowMs = nowMs, isSchedule = false)
                }
            }

            if (runningCmds.isNotEmpty()) {
                item {
                    SectionHeader(Icons.Outlined.PlayCircle, "IDE Run Commands (${runningCmds.size})")
                }
                items(runningCmds, key = { "run:${it.id}" }) { run ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Terminal, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(run.name.ifBlank { run.command }, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(run.command, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                BackgroundTasksTracker.formatDuration((nowMs - run.startedAt).coerceAtLeast(0L)),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = { RunManager.stop(run.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Outlined.StopCircle, "Stop", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            if (sessions.isNotEmpty()) {
                item {
                    SectionHeader(Icons.Outlined.Terminal, "Terminal Sessions (${sessions.size}) · Tap to inspect")
                }
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sessions.forEachIndexed { idx, s ->
                                val title by s.title.collectAsState()
                                val exited by s.isExited.collectAsState()
                                val isExpanded = expandedSessionId == s.id
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { expandedSessionId = if (isExpanded) null else s.id }
                                        .padding(vertical = 4.dp, horizontal = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            Modifier.size(8.dp).clip(CircleShape)
                                                .background(if (exited) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF22C55E))
                                        )
                                        Text(
                                            title.ifBlank { "Terminal ${idx + 1}" },
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(
                                            if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                            null,
                                            Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isExpanded) {
                                        val tail = remember(s.id, nowMs) {
                                            runCatching {
                                                s.terminalSession.emulator?.screen?.getTranscriptText()
                                                    ?.lines()
                                                    ?.filter { it.isNotBlank() }
                                                    ?.takeLast(12)
                                                    ?.joinToString("\n")
                                                    .orEmpty()
                                            }.getOrDefault("")
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    "cwd: ${s.workingDirectory}",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!s.initialCommand.isNullOrBlank()) {
                                                    Text(
                                                        "$ ${s.initialCommand}",
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                                if (tail.isNotBlank()) {
                                                    Text(
                                                        tail,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 10.5.sp,
                                                        lineHeight = 14.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                } else {
                                                    Text(
                                                        if (exited) "(session exited)" else "(no output yet)",
                                                        fontFamily = FontFamily.Monospace,
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (tasks.isEmpty() && runningCmds.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.TaskAlt, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                            Text("No background tasks running", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(
                                "Scheduled wake timers, background commands, and subagent runs will appear here with live elapsed time.",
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
private fun PowerStatusCard(
    power: WorkPower.Status,
    online: Boolean,
    transport: String,
    unrestricted: Boolean,
    onToggleWakeLock: () -> Unit,
    onEnableUnkillable: () -> Unit,
    onRequestUnrestricted: () -> Unit
) {
    val active = power.manual || power.automatic
    val unkillable = power.manual && power.wifiHeld && unrestricted
    val accent = when {
        unkillable -> Color(0xFF22C55E)
        active -> Color(0xFF38BDF8)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            power.manual -> "WakeLock Held (CPU + Wi-Fi)"
                            power.automatic -> "Auto WakeLock Active"
                            else -> "WakeLock Off"
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                    val rem = maxOf(power.manualRemainingMs, power.autoRemainingMs)
                    val sub = buildString {
                        append(if (online) "$transport online" else "Offline")
                        if (power.wifiHeld) append(" · Wi-Fi locked")
                        if (rem > 0L) append(" · ${BackgroundTasksTracker.formatDuration(rem)} left")
                    }
                    Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!unkillable) {
                        FilledTonalButton(onClick = onEnableUnkillable) {
                            Text("Unkillable", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(onClick = onToggleWakeLock) {
                        Text(if (power.manual) "Release" else "Hold", fontSize = 12.sp)
                    }
                }
            }
            if (!unrestricted) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.BatteryAlert, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                        Text(
                            "Battery optimization may kill WakeLock & internet in background.",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onRequestUnrestricted) {
                            Text("Allow")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun TaskCard(
    item: BackgroundTasksTracker.TrackedTask,
    nowMs: Long,
    isSchedule: Boolean
) {
    val elapsed = item.elapsedMs(nowMs)
    val remaining = item.remainingMs(nowMs)
    val progress = item.progress(nowMs)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    if (isSchedule) Icons.Outlined.Alarm else Icons.Outlined.Bolt,
                    null,
                    tint = if (isSchedule) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(item.title.ifBlank { item.toolName }, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        item.toolName,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        BackgroundTasksTracker.formatDuration(elapsed),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = if (isSchedule) Color(0xFF38BDF8) else MaterialTheme.colorScheme.primary
                    )
                    if (remaining != null) {
                        Text(
                            "−${BackgroundTasksTracker.formatDuration(remaining)}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("elapsed", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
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
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                )
            }
        }
    }
}
