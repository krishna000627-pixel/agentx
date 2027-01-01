package dev.agentx.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.domain.model.ChatMessage
import dev.agentx.theme.AppColors
import dev.agentx.ui.chat.ChatFeedItem
import org.json.JSONArray
import org.json.JSONObject

internal enum class LivePlanStepStatus { PENDING, IN_PROGRESS, DONE, SKIPPED, FAILED }

internal data class LivePlanStep(
    val title: String,
    val status: LivePlanStepStatus
)

internal data class LivePlanState(
    val title: String,
    val focus: String? = null,
    val sourceLabel: String = "Agent",
    val steps: List<LivePlanStep> = emptyList(),
    val feedIndex: Int? = null,
    val awaitingApproval: Boolean = false
) {
    val doneCount: Int get() = steps.count { it.status == LivePlanStepStatus.DONE }
    val activeCount: Int get() = steps.count { it.status == LivePlanStepStatus.IN_PROGRESS }
    val failedCount: Int get() = steps.count { it.status == LivePlanStepStatus.FAILED }
    val totalCount: Int get() = steps.size
    val allDone: Boolean get() = totalCount > 0 && doneCount + steps.count { it.status == LivePlanStepStatus.SKIPPED } == totalCount
    val progress: Float
        get() = if (totalCount == 0) 0f else ((doneCount + activeCount * 0.35f) / totalCount).coerceIn(0f, 1f)
    val activeStepTitle: String?
        get() = steps.firstOrNull { it.status == LivePlanStepStatus.IN_PROGRESS }?.title
}

/**
 * Extracts a single unified live plan from:
 * 1. Antigravity native `update_steps` / `update_focus` tool calls
 * 2. Claude Code `TodoWrite` / `ExitPlanMode` tool calls
 * 3. Fallback inline fenced Markdown plan blocks from any agent (including resumed/backed-up chats)
 */
internal fun extractLivePlan(
    messages: List<ChatMessage>,
    feedItems: List<ChatFeedItem>,
    latestPlanKeyByTitle: Map<String, String>
): LivePlanState? {
    var latestFocus: String? = null
    var toolPlanSteps: List<LivePlanStep>? = null
    var toolPlanSource = "Agent"
    var toolPlanTitle = "Live Plan"
    var toolPlanOrder = -1
    var awaitingApproval = false

    var seq = 0
    for (msg in messages) {
        for (tc in msg.toolCalls) {
            seq++
            val name = tc.name.trim()
            when {
                name.equals("update_focus", ignoreCase = true) || name.endsWith(".update_focus", ignoreCase = true) -> {
                    parseFocusText(tc.command)?.let { latestFocus = it }
                        ?: parseFocusText(tc.output)?.let { latestFocus = it }
                }
                name.equals("update_steps", ignoreCase = true) || name.endsWith(".update_steps", ignoreCase = true) -> {
                    val steps = parseUpdateStepsJson(tc.command) ?: parseUpdateStepsJson(tc.output)
                    if (!steps.isNullOrEmpty()) {
                        toolPlanSteps = steps
                        toolPlanSource = "Antigravity"
                        toolPlanTitle = "Execution Plan"
                        toolPlanOrder = seq
                        awaitingApproval = false
                    }
                }
                name.equals("TodoWrite", ignoreCase = true) || name.equals("todowrite", ignoreCase = true) -> {
                    val steps = parseTodoWrite(tc.command) ?: parseTodoWrite(tc.output)
                    if (!steps.isNullOrEmpty()) {
                        toolPlanSteps = steps
                        toolPlanSource = "Claude"
                        toolPlanTitle = "Task List"
                        toolPlanOrder = seq
                        awaitingApproval = false
                    }
                }
                name.equals("update_plan", ignoreCase = true) ||
                    name.endsWith(".update_plan", ignoreCase = true) ||
                    name.equals("mcp__agentx_plan__update_plan", ignoreCase = true) ||
                    name.equals("agentx_plan_update_plan", ignoreCase = true) -> {
                    // AgentX's own plan tool (bridge planmcp): full JSON input, else the checklist the
                    // transcript appended (☑/◐/☐ lines per step, parsed like todowrite's output).
                    val steps = parseUpdateStepsJson(tc.command) ?: parseUpdateStepsJson(tc.output) ?: parseTodoWrite(tc.output)
                    if (!steps.isNullOrEmpty()) {
                        toolPlanSteps = steps
                        toolPlanSource = "AgentX"
                        toolPlanTitle = parseAgentxPlanTitle(tc.command) ?: parseAgentxPlanTitle(tc.output) ?: "Execution Plan"
                        toolPlanOrder = seq
                        awaitingApproval = false
                    }
                }
                name.equals("ExitPlanMode", ignoreCase = true) -> {
                    awaitingApproval = true
                }
            }
        }
    }

    // Latest non-superseded inline ```plan block
    var inlinePlan: LivePlanState? = null
    for (i in feedItems.indices) {
        val item = feedItems[i]
        if (item is ChatFeedItem.AssistantBlock) {
            val b = item.block as? MarkdownBlock.Code ?: continue
            if (!b.language.trim().equals("plan", ignoreCase = true)) continue
            val key = inlinePlanTitleKey(b.code)
            if (latestPlanKeyByTitle[key] != item.key) continue
            val parsed = parseInlinePlan(b.code)
            if (parsed.steps.isNotEmpty()) {
                inlinePlan = LivePlanState(
                    title = parsed.title.ifBlank { "Plan" },
                    focus = latestFocus,
                    sourceLabel = "Plan",
                    steps = parsed.steps.map { s ->
                        LivePlanStep(
                            title = s.text,
                            status = when (s.status) {
                                InlineStepStatus.DONE -> LivePlanStepStatus.DONE
                                InlineStepStatus.IN_PROGRESS -> LivePlanStepStatus.IN_PROGRESS
                                InlineStepStatus.TODO -> LivePlanStepStatus.PENDING
                            }
                        )
                    },
                    feedIndex = i,
                    awaitingApproval = awaitingApproval
                )
            }
        }
    }

    val toolState = toolPlanSteps?.let { steps ->
        LivePlanState(
            title = inlinePlan?.title ?: toolPlanTitle,
            focus = latestFocus,
            sourceLabel = toolPlanSource,
            steps = steps,
            feedIndex = inlinePlan?.feedIndex,
            awaitingApproval = awaitingApproval
        )
    }

    return when {
        // Prefer unfinished native tool plan; fall back to inline plan if newer/unfinished
        toolState != null && (!toolState.allDone || inlinePlan == null || inlinePlan.allDone) -> toolState
        inlinePlan != null -> inlinePlan.copy(focus = latestFocus ?: inlinePlan.focus)
        awaitingApproval -> LivePlanState(
            title = "Plan Ready for Review",
            focus = latestFocus,
            sourceLabel = "Plan Mode",
            steps = emptyList(),
            awaitingApproval = true
        )
        toolPlanOrder >= 0 -> toolState
        else -> null
    }
}

private fun parseFocusText(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) {
        runCatching {
            val obj = JSONObject(trimmed)
            val f = obj.optString("focus").trim()
            if (f.isNotEmpty()) return f
        }
    }
    val single = trimmed.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
    return single.takeIf { it.length in 3..90 && !it.startsWith("{") }
}

private fun parseUpdateStepsJson(raw: String?): List<LivePlanStep>? {
    if (raw.isNullOrBlank()) return null
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return runCatching {
        val obj = JSONObject(raw.substring(start, end + 1))
        val arr = obj.optJSONArray("steps") ?: return@runCatching null
        parseStepArray(arr)
    }.getOrNull()
}

/** The title of an AgentX update_plan call, when it sent one. */
private fun parseAgentxPlanTitle(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return runCatching {
        JSONObject(raw.substring(start, end + 1)).optString("title").trim().takeIf { it.isNotEmpty() }
    }.getOrNull()
}

private fun parseTodoWrite(raw: String?): List<LivePlanStep>? {
    if (raw.isNullOrBlank()) return null
    // Try JSON first
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start >= 0 && end > start) {
        val fromJson = runCatching {
            val obj = JSONObject(raw.substring(start, end + 1))
            val arr = obj.optJSONArray("todos") ?: return@runCatching null
            parseStepArray(arr)
        }.getOrNull()
        if (!fromJson.isNullOrEmpty()) return fromJson
    }
    // Parse ClaudeTranscript.todoChecklist lines: "☑ ...", "◐ ...", "☐ ..."
    val out = ArrayList<LivePlanStep>()
    for (line in raw.lines()) {
        val t = line.trim()
        when {
            t.startsWith("☑") -> out.add(LivePlanStep(t.removePrefix("☑").trim(), LivePlanStepStatus.DONE))
            t.startsWith("◐") -> out.add(LivePlanStep(t.removePrefix("◐").trim(), LivePlanStepStatus.IN_PROGRESS))
            t.startsWith("☐") -> out.add(LivePlanStep(t.removePrefix("☐").trim(), LivePlanStepStatus.PENDING))
        }
    }
    return out.takeIf { it.isNotEmpty() }
}

private fun parseStepArray(arr: JSONArray): List<LivePlanStep>? {
    val out = ArrayList<LivePlanStep>()
    for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val title = item.optString("title").ifBlank { item.optString("content") }.trim()
        if (title.isEmpty()) continue
        val statusStr = item.optString("status").trim().lowercase()
        val status = when (statusStr) {
            "done", "completed", "complete" -> LivePlanStepStatus.DONE
            "in_progress", "active", "running" -> LivePlanStepStatus.IN_PROGRESS
            "failed", "error" -> LivePlanStepStatus.FAILED
            "skipped", "cancelled", "canceled" -> LivePlanStepStatus.SKIPPED
            else -> LivePlanStepStatus.PENDING
        }
        out.add(LivePlanStep(title, status))
    }
    return out.takeIf { it.isNotEmpty() }
}

/** Crisp red circle with a black cross shown when a plan is unfinished and hit an error or was stopped. */
@Composable
private fun StoppedCrossBadge(size: Dp = 14.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(AppColors.danger, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Rounded.Close,
            contentDescription = "Stopped",
            modifier = Modifier.size(size * 0.72f),
            tint = Color.Black
        )
    }
}

/** Calm yellow/amber circle with a black pause icon shown when a reply ended normally mid-plan. */
@Composable
private fun PausedBadge(size: Dp = 14.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(AppColors.warning, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Rounded.Pause,
            contentDescription = "Paused",
            modifier = Modifier.size(size * 0.68f),
            tint = Color.Black
        )
    }
}

/** Compact pill docked low above the input bar opposite the scroll-to-bottom button. */
@Composable
internal fun LivePlanPill(
    plan: LivePlanState,
    expanded: Boolean,
    onClick: () -> Unit,
    isAgentRunning: Boolean = true,
    isErrored: Boolean = false,
    collapsedIdle: Boolean = false,
    embedded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isIdleUnfinished = !isAgentRunning && !plan.allDone && !plan.awaitingApproval
    val isStopped = isIdleUnfinished && (isErrored || plan.failedCount > 0)
    val isPaused = isIdleUnfinished && !isStopped
    val isIdleState = isIdleUnfinished || (plan.allDone && !plan.awaitingApproval)
    val isCollapsed = collapsedIdle && isIdleState && !expanded
    val pillLabel = when {
        isCollapsed && plan.totalCount > 0 -> "${plan.doneCount}/${plan.totalCount}"
        isCollapsed -> "Plan"
        plan.awaitingApproval && plan.totalCount == 0 -> "Plan ready"
        plan.allDone -> "${plan.doneCount}/${plan.totalCount} done"
        isStopped && plan.totalCount > 0 -> "${plan.doneCount}/${plan.totalCount} · Stopped"
        isPaused && plan.totalCount > 0 -> "${plan.doneCount}/${plan.totalCount} · Paused"
        plan.activeStepTitle != null -> "${plan.doneCount}/${plan.totalCount} · ${plan.activeStepTitle}"
        !plan.focus.isNullOrBlank() && plan.totalCount > 0 -> "${plan.doneCount}/${plan.totalCount} · ${plan.focus}"
        plan.totalCount > 0 -> "${plan.doneCount}/${plan.totalCount} plan"
        else -> "Plan"
    }
    val pillShape = RoundedCornerShape(999.dp)

    val surfaces by dev.agentx.data.preferences.GlassSurfacesSetting.config.collectAsState()
    val containerMod = if (embedded) {
        Modifier
            .widthIn(max = if (isCollapsed) 84.dp else 168.dp)
            .clip(pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (isCollapsed) 6.dp else 8.dp, vertical = 6.dp)
    } else {
        Modifier
            .widthIn(max = if (isCollapsed) 96.dp else 195.dp)
            .shadow(2.dp, pillShape)
            .then(
                if (surfaces.plan) Modifier.chatGlass(pillShape, ChatSurface.FLOATING, opacity = 0.92f)
                else Modifier.clip(pillShape).background(MaterialTheme.colorScheme.surfaceContainerHigh, pillShape)
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)), pillShape)
            )
            .then(
                if (isStopped || isPaused) Modifier.border(
                    BorderStroke(
                        1.dp,
                        if (isStopped) AppColors.danger.copy(alpha = 0.6f)
                        else AppColors.warning.copy(alpha = 0.65f)
                    ),
                    pillShape
                ) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (isCollapsed) 9.dp else 11.dp, vertical = 7.dp)
    }
    Box(modifier = modifier.animateContentSize().then(containerMod)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isCollapsed) 5.dp else 7.dp)
        ) {
            when {
                plan.allDone -> Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = AppColors.success
                )
                plan.failedCount > 0 -> Icon(
                    Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = AppColors.danger
                )
                isStopped -> StoppedCrossBadge(size = 14.dp)
                isPaused -> PausedBadge(size = 14.dp)
                plan.activeCount > 0 -> CircularProgressIndicator(
                    progress = { plan.progress },
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                )
                else -> Icon(
                    Icons.Outlined.Checklist,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                pillLabel,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!isCollapsed) {
                Icon(
                    if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Antigravity-style floating glass card anchored directly above the LivePlanPill and input bar. */
@Composable
internal fun FloatingLivePlanCard(
    visible: Boolean,
    plan: LivePlanState,
    onCollapse: () -> Unit,
    isAgentRunning: Boolean = true,
    isErrored: Boolean = false,
    onApprovePlan: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isIdleUnfinished = !isAgentRunning && !plan.allDone && !plan.awaitingApproval
    val isStopped = isIdleUnfinished && (isErrored || plan.failedCount > 0)
    val isPaused = isIdleUnfinished && !isStopped
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = modifier
    ) {
        val shape = RoundedCornerShape(18.dp)
        val density = LocalDensity.current
        val imeOpen = WindowInsets.ime.getBottom(density) > 0
        val maxListHeight = if (imeOpen) 116.dp else 260.dp
        val surfaces by dev.agentx.data.preferences.GlassSurfacesSetting.config.collectAsState()
        Column(
            modifier = Modifier
                .widthIn(min = 240.dp, max = 336.dp)
                .padding(bottom = 8.dp)
                .shadow(10.dp, shape)
                .then(
                    if (surfaces.plan) Modifier.chatGlass(shape, ChatSurface.FLOATING, opacity = 0.94f)
                    else Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh, shape)
                        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)), shape)
                )
                .then(
                    if (isStopped || isPaused) Modifier.border(
                        BorderStroke(
                            1.dp,
                            if (isStopped) AppColors.danger.copy(alpha = 0.55f)
                            else AppColors.warning.copy(alpha = 0.6f)
                        ),
                        shape
                    ) else Modifier
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCollapse)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isStopped -> StoppedCrossBadge(size = 18.dp)
                    isPaused -> PausedBadge(size = 18.dp)
                    else -> Icon(
                        imageVector = when {
                            plan.allDone -> Icons.Outlined.CheckCircle
                            plan.failedCount > 0 -> Icons.Outlined.ErrorOutline
                            else -> Icons.Outlined.Checklist
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = when {
                            plan.allDone -> AppColors.success
                            plan.failedCount > 0 -> AppColors.danger
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        plan.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            isStopped && plan.totalCount > 0 -> "${plan.sourceLabel} · ${plan.doneCount}/${plan.totalCount} done · Stopped"
                            isPaused && plan.totalCount > 0 -> "${plan.sourceLabel} · ${plan.doneCount}/${plan.totalCount} done · Paused"
                            plan.totalCount > 0 -> "${plan.sourceLabel} · ${plan.doneCount}/${plan.totalCount} done"
                            else -> plan.sourceLabel
                        },
                        fontSize = 11.sp,
                        color = when {
                            plan.allDone -> AppColors.success
                            isStopped -> AppColors.danger
                            isPaused -> AppColors.warning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = onCollapse, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Outlined.Close, "Close", modifier = Modifier.size(16.dp))
                }
            }
            if (plan.totalCount > 0) {
                LinearProgressIndicator(
                    progress = { plan.progress },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = when {
                        plan.allDone -> AppColors.success
                        isStopped -> AppColors.danger
                        isPaused -> AppColors.warning
                        else -> MaterialTheme.colorScheme.primary
                    },
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                )
            }
            val stepScroll = rememberScrollState()
            val focusIdx = remember(plan.steps) {
                val active = plan.steps.indexOfFirst { it.status == LivePlanStepStatus.IN_PROGRESS }
                if (active >= 0) active else plan.steps.indexOfFirst { it.status == LivePlanStepStatus.PENDING }.coerceAtLeast(0)
            }
            LaunchedEffect(visible, focusIdx, plan.doneCount, plan.steps.size) {
                if (visible && plan.steps.isNotEmpty() && stepScroll.maxValue > 0) {
                    val ratio = (focusIdx.toFloat() / (plan.steps.size - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
                    val target = (stepScroll.maxValue * ratio).toInt()
                    stepScroll.animateScrollTo(target)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight)
                    .verticalScroll(stepScroll)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!plan.focus.isNullOrBlank()) {
                    Text(
                        plan.focus,
                        fontSize = 11.5.sp,
                        fontStyle = FontStyle.Italic,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
                plan.steps.forEach { step ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (step.status) {
                            LivePlanStepStatus.IN_PROGRESS -> when {
                                isStopped -> StoppedCrossBadge(size = 14.dp, modifier = Modifier.padding(top = 2.dp))
                                isPaused -> PausedBadge(size = 14.dp, modifier = Modifier.padding(top = 2.dp))
                                else -> CircularProgressIndicator(
                                    modifier = Modifier.padding(top = 3.dp).size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LivePlanStepStatus.DONE -> Icon(
                                Icons.Outlined.CheckCircle,
                                "Done",
                                modifier = Modifier.padding(top = 1.dp).size(15.dp),
                                tint = AppColors.success
                            )
                            LivePlanStepStatus.FAILED -> Icon(
                                Icons.Outlined.ErrorOutline,
                                "Failed",
                                modifier = Modifier.padding(top = 1.dp).size(15.dp),
                                tint = AppColors.danger
                            )
                            LivePlanStepStatus.SKIPPED -> Icon(
                                Icons.Outlined.RemoveCircleOutline,
                                "Skipped",
                                modifier = Modifier.padding(top = 1.dp).size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LivePlanStepStatus.PENDING -> Icon(
                                Icons.Outlined.RadioButtonUnchecked,
                                "Pending",
                                modifier = Modifier.padding(top = 1.dp).size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            step.title,
                            fontSize = 12.5.sp,
                            lineHeight = 16.5.sp,
                            fontWeight = if (step.status == LivePlanStepStatus.IN_PROGRESS) FontWeight.SemiBold else FontWeight.Normal,
                            textDecoration = if (step.status == LivePlanStepStatus.DONE) TextDecoration.LineThrough else TextDecoration.None,
                            color = when (step.status) {
                                LivePlanStepStatus.DONE, LivePlanStepStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                                LivePlanStepStatus.FAILED -> AppColors.danger
                                LivePlanStepStatus.IN_PROGRESS, LivePlanStepStatus.PENDING -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
            if (plan.awaitingApproval && onApprovePlan != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = {
                            onApprovePlan()
                            onCollapse()
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Approve & Build", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
