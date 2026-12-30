package dev.agentx.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.settingsCardColor

/**
 * AI-owned inline Markdown Plan card shown inside chat.
 * Status is driven strictly by the AI's Markdown markers:
 * - `[ ]` pending
 * - `[/]` in progress
 * - `[x]` / `[X]` completed
 * Users cannot toggle steps manually so the card always reflects real AI progress.
 */
@Composable
internal fun InlinePlanCard(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val parsed = remember(markdown) { parseInlinePlan(markdown) }
    var expanded by remember { mutableStateOf(true) }

    val doneCount = parsed.steps.count { it.status == InlineStepStatus.DONE }
    val activeCount = parsed.steps.count { it.status == InlineStepStatus.IN_PROGRESS }
    val totalCount = parsed.steps.size
    val allDone = totalCount > 0 && doneCount == totalCount
    val progress = if (totalCount == 0) 0f else (doneCount + activeCount * 0.35f) / totalCount
    val shape = RoundedCornerShape(16.dp)

    val subtitle = when {
        totalCount == 0 -> "Plan"
        allDone -> "$doneCount/$totalCount done"
        activeCount > 0 -> "$doneCount/$totalCount done · $activeCount active"
        else -> "$doneCount/$totalCount done"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(settingsCardColor())
            .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), shape)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = when {
                    allDone -> Icons.Outlined.CheckCircle
                    activeCount > 0 -> Icons.Outlined.Autorenew
                    else -> Icons.Outlined.Checklist
                },
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = when {
                    allDone -> AppColors.success
                    activeCount > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Column(Modifier.weight(1f)) {
                Text(
                    parsed.title.ifBlank { "Plan" },
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    fontSize = 11.5.sp,
                    color = if (allDone) AppColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (totalCount > 0) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = if (allDone) AppColors.success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            )
        }
        if (expanded && (parsed.goal.isNotBlank() || parsed.steps.isNotEmpty())) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (parsed.goal.isNotBlank()) {
                    Text(
                        parsed.goal,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                parsed.steps.forEach { step ->
                    val (icon, tint) = when (step.status) {
                        InlineStepStatus.DONE -> Icons.Outlined.CheckCircle to AppColors.success
                        InlineStepStatus.IN_PROGRESS -> Icons.Outlined.Pending to MaterialTheme.colorScheme.primary
                        InlineStepStatus.TODO -> Icons.Outlined.RadioButtonUnchecked to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 1.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Icon(
                            icon,
                            contentDescription = when (step.status) {
                                InlineStepStatus.DONE -> "Done"
                                InlineStepStatus.IN_PROGRESS -> "In progress"
                                InlineStepStatus.TODO -> "Pending"
                            },
                            modifier = Modifier.padding(top = 1.dp).size(17.dp),
                            tint = tint
                        )
                        Text(
                            step.text,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = when (step.status) {
                                InlineStepStatus.DONE -> MaterialTheme.colorScheme.onSurfaceVariant
                                InlineStepStatus.IN_PROGRESS -> MaterialTheme.colorScheme.onSurface
                                InlineStepStatus.TODO -> MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (step.status == InlineStepStatus.IN_PROGRESS) FontWeight.Medium else FontWeight.Normal,
                            textDecoration = if (step.status == InlineStepStatus.DONE) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                }
            }
        }
    }
}

internal enum class InlineStepStatus { TODO, IN_PROGRESS, DONE }

internal data class ParsedInlineStep(
    val status: InlineStepStatus,
    val text: String
)

internal data class ParsedInlinePlan(
    val title: String,
    val goal: String,
    val steps: List<ParsedInlineStep>
)

internal data class LivePlanSummary(
    val feedIndex: Int,
    val key: String,
    val title: String,
    val done: Int,
    val active: Int,
    val total: Int
)

/** Summarize an inline ```plan block for the compact live progress chip in chat. */
internal fun summarizeInlinePlan(feedIndex: Int, key: String, raw: String): LivePlanSummary {
    val parsed = parseInlinePlan(raw)
    return LivePlanSummary(
        feedIndex = feedIndex,
        key = key,
        title = parsed.title.ifBlank { "Plan" },
        done = parsed.steps.count { it.status == InlineStepStatus.DONE },
        active = parsed.steps.count { it.status == InlineStepStatus.IN_PROGRESS },
        total = parsed.steps.size
    )
}

/** Normalized key used by chat to show only the latest live card for each plan title. */
internal fun inlinePlanTitleKey(raw: String): String {
    for (line in raw.lines()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (t.startsWith("#")) {
            val h = t.trimStart('#').trim().lowercase().replace(Regex("""\s+"""), " ")
            if (h.isNotEmpty()) return h
        }
        break
    }
    return "__default__"
}

internal fun parseInlinePlan(raw: String): ParsedInlinePlan {
    var title = ""
    val goalLines = mutableListOf<String>()
    val stepMap = LinkedHashMap<String, ParsedInlineStep>()
    val checkRe = Regex("""^\s*(?:[-*]|\d+\.)\s+\[([ xX/~-])\]\s+(.+)$""")
    val bulletRe = Regex("""^\s*(?:[-*]|\d+\.)\s+(.+)$""")
    for (line in raw.lines()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (t.startsWith("#")) {
            val h = t.trimStart('#').trim()
            if (h.isNotEmpty() && stepMap.isNotEmpty()) {
                // A repeated heading after steps indicates a restarted/retried streamed block: keep only the latest plan.
                title = h
                goalLines.clear()
                stepMap.clear()
            } else if (title.isEmpty()) {
                title = h
            } else {
                goalLines += h
            }
            continue
        }
        val mCheck = checkRe.matchEntire(line)
        if (mCheck != null) {
            val status = when (mCheck.groupValues[1]) {
                "x", "X" -> InlineStepStatus.DONE
                "/", "~", "-" -> InlineStepStatus.IN_PROGRESS
                else -> InlineStepStatus.TODO
            }
            val text = mCheck.groupValues[2].trim()
            val normKey = text.lowercase().replace(Regex("""\s+"""), " ")
            // Deduplicate identical steps while keeping the latest status.
            stepMap[normKey] = ParsedInlineStep(status, text)
            continue
        }
        val mBullet = bulletRe.matchEntire(line)
        if (mBullet != null) {
            val text = mBullet.groupValues[1].trim()
            val normKey = text.lowercase().replace(Regex("""\s+"""), " ")
            stepMap.putIfAbsent(normKey, ParsedInlineStep(InlineStepStatus.TODO, text))
            continue
        }
        goalLines += t
    }
    return ParsedInlinePlan(title, goalLines.joinToString("\n"), stepMap.values.toList())
}
