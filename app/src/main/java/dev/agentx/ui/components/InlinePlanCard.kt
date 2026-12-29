package dev.agentx.ui.components

import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.plans.PlanStore
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.SettingsRule
import dev.agentx.ui.settings.components.settingsCardColor

/**
 * Inline Markdown Plan card styled natively to match AgentX chat cards and Eta grouped rows.
 */
@Composable
internal fun InlinePlanCard(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val parsed = remember(markdown) { parseInlinePlan(markdown) }
    val checkedStates = remember(markdown) {
        mutableStateListOf<Boolean>().apply {
            addAll(parsed.steps.map { it.first })
        }
    }
    var expanded by remember { mutableStateOf(true) }
    var saved by remember { mutableStateOf(false) }

    val doneCount = checkedStates.count { it }
    val allDone = checkedStates.isNotEmpty() && doneCount == checkedStates.size
    val progress = if (checkedStates.isEmpty()) 0f else doneCount.toFloat() / checkedStates.size
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .background(settingsCardColor())
            .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), shape)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                if (allDone) Icons.Outlined.CheckCircle else Icons.Outlined.Checklist,
                null,
                Modifier.size(20.dp),
                tint = if (allDone) AppColors.success else MaterialTheme.colorScheme.onSurfaceVariant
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
                    if (checkedStates.isEmpty()) "Markdown plan" else "$doneCount/${checkedStates.size} steps",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                null,
                Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (checkedStates.isNotEmpty()) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = if (allDone) AppColors.success else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
            )
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (parsed.goal.isNotBlank()) {
                    Text(parsed.goal, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                parsed.steps.forEachIndexed { i, (_, text) ->
                    val checked = checkedStates.getOrElse(i) { false }
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (i < checkedStates.size) checkedStates[i] = !checked
                        }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            null,
                            Modifier.size(17.dp),
                            tint = if (checked) AppColors.success else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text,
                            fontSize = 13.sp,
                            textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None
                        )
                    }
                }
            }
            SettingsRule(start = 14.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(
                    enabled = !saved,
                    onClick = {
                        PlanStore.create(
                            context = context,
                            title = parsed.title.ifBlank { "Chat Plan" },
                            goal = parsed.goal,
                            steps = parsed.steps.map { it.second }
                        )
                        saved = true
                        Toast.makeText(context, "Saved to Plans", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(if (saved) "Saved" else "Save to Plans", fontSize = 12.5.sp)
                }
            }
        }
    }
}

private data class ParsedInlinePlan(
    val title: String,
    val goal: String,
    val steps: List<Pair<Boolean, String>>
)

private fun parseInlinePlan(raw: String): ParsedInlinePlan {
    var title = ""
    val goalLines = mutableListOf<String>()
    val steps = mutableListOf<Pair<Boolean, String>>()
    val checkRe = Regex("""^\s*(?:[-*]|\d+\.)\s+\[([ xX/])\]\s+(.+)$""")
    val bulletRe = Regex("""^\s*(?:[-*]|\d+\.)\s+(.+)$""")
    for (line in raw.lines()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (t.startsWith("#")) {
            val h = t.trimStart('#').trim()
            if (title.isEmpty()) title = h else goalLines += h
            continue
        }
        val mCheck = checkRe.matchEntire(line)
        if (mCheck != null) {
            steps += (mCheck.groupValues[1].equals("x", true)) to mCheck.groupValues[2].trim()
            continue
        }
        val mBullet = bulletRe.matchEntire(line)
        if (mBullet != null) {
            steps += false to mBullet.groupValues[1].trim()
            continue
        }
        goalLines += t
    }
    return ParsedInlinePlan(title, goalLines.joinToString("\n"), steps)
}
