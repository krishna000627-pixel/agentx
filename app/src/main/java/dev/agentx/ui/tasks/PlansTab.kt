package dev.agentx.ui.tasks

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import dev.agentx.data.plans.AgentPlan
import dev.agentx.data.plans.PlanStatus
import dev.agentx.data.plans.PlanStore
import dev.agentx.data.plans.StepStatus
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.*

@Composable
internal fun PlansTabContent(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    showCreateExternal: Boolean = false,
    onDismissCreate: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PlanStore.init(context) }
    val allPlans by PlanStore.plans.collectAsState()
    var filter by remember { mutableStateOf("active") }

    val filtered = remember(allPlans, filter) {
        when (filter) {
            "completed" -> allPlans.filter { it.status == PlanStatus.COMPLETED }
            "archived" -> allPlans.filter { it.status == PlanStatus.ARCHIVED }
            else -> allPlans.filter { it.status != PlanStatus.COMPLETED && it.status != PlanStatus.ARCHIVED }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(SettingsGap)
    ) {
        item {
            SettingsCardRow {
                SettingsChoice(
                    title = "Show",
                    value = filter,
                    options = listOf("active" to "Active", "completed" to "Completed", "archived" to "Archived"),
                    onChoose = { filter = it }
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                SettingsCardRow {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("No $filter plans", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "Tap + above, use plan_mcp, or emit a ```plan block inside any chat.",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item { SettingsGroupLabel("Plans (${filtered.size})") }
            itemsIndexed(filtered, key = { _, it -> it.id }) { idx, plan ->
                SettingsCardRow(index = idx, count = filtered.size) {
                    EtaPlanRow(
                        plan = plan,
                        onCycleStep = { step ->
                            val next = when (step.status) {
                                StepStatus.TODO -> StepStatus.IN_PROGRESS
                                StepStatus.IN_PROGRESS -> StepStatus.DONE
                                StepStatus.DONE -> StepStatus.TODO
                                StepStatus.BLOCKED -> StepStatus.IN_PROGRESS
                                StepStatus.SKIPPED -> StepStatus.TODO
                            }
                            PlanStore.updateStep(context, plan.id, step.id, next)
                        },
                        onAddStep = { title -> PlanStore.addStep(context, plan.id, title) },
                        onApprove = { PlanStore.setStatus(context, plan.id, PlanStatus.APPROVED) },
                        onComplete = { PlanStore.setStatus(context, plan.id, PlanStatus.COMPLETED) },
                        onArchive = { PlanStore.setStatus(context, plan.id, PlanStatus.ARCHIVED) },
                        onDelete = { PlanStore.delete(context, plan.id) },
                        onShare = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, plan.title)
                                putExtra(Intent.EXTRA_TEXT, PlanStore.toMarkdown(plan))
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, "Share Plan")) }
                        }
                    )
                }
            }
        }
    }

    if (showCreateExternal) {
        CreatePlanDialog(
            onDismiss = onDismissCreate,
            onCreate = { title, goal, steps ->
                PlanStore.create(context, title, goal, steps)
                onDismissCreate()
            }
        )
    }
}

@Composable
private fun EtaPlanRow(
    plan: AgentPlan,
    onCycleStep: (dev.agentx.data.plans.PlanStep) -> Unit,
    onAddStep: (String) -> Unit,
    onApprove: () -> Unit,
    onComplete: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    var expanded by remember { mutableStateOf(plan.status != PlanStatus.COMPLETED && plan.status != PlanStatus.ARCHIVED) }
    var newStepText by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                when (plan.status) {
                    PlanStatus.COMPLETED -> Icons.Outlined.CheckCircle
                    PlanStatus.APPROVED -> Icons.Outlined.ThumbUp
                    PlanStatus.IN_PROGRESS -> Icons.Outlined.Bolt
                    else -> Icons.Outlined.EditNote
                },
                null,
                Modifier.size(22.dp),
                tint = when (plan.status) {
                    PlanStatus.COMPLETED -> AppColors.success
                    PlanStatus.IN_PROGRESS -> AppColors.info
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Column(Modifier.weight(1f)) {
                Text(plan.title, fontWeight = FontWeight.Medium, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${plan.doneCount}/${plan.steps.size} done · ${plan.status.key}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ChevronRight,
                null,
                Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { plan.progress },
            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = if (plan.status == PlanStatus.COMPLETED) AppColors.success else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        )
        if (expanded) {
            if (plan.goal.isNotBlank()) {
                Text(plan.goal, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            plan.steps.forEach { step ->
                Row(
                    Modifier.fillMaxWidth().clickable { onCycleStep(step) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        when (step.status) {
                            StepStatus.DONE -> Icons.Outlined.CheckCircle
                            StepStatus.IN_PROGRESS -> Icons.Outlined.Pending
                            StepStatus.BLOCKED -> Icons.Outlined.ErrorOutline
                            StepStatus.SKIPPED -> Icons.Outlined.RemoveCircleOutline
                            StepStatus.TODO -> Icons.Outlined.RadioButtonUnchecked
                        },
                        null,
                        Modifier.size(18.dp),
                        tint = when (step.status) {
                            StepStatus.DONE -> AppColors.success
                            StepStatus.IN_PROGRESS -> AppColors.info
                            StepStatus.BLOCKED -> AppColors.danger
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            step.title,
                            fontSize = 13.5.sp,
                            textDecoration = if (step.status == StepStatus.DONE || step.status == StepStatus.SKIPPED) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (step.note.isNotBlank()) {
                            Text(step.note, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = newStepText,
                    onValueChange = { newStepText = it },
                    placeholder = { Text("Add step…", fontSize = 12.5.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = newStepText.isNotBlank(),
                    onClick = {
                        onAddStep(newStepText)
                        newStepText = ""
                    }
                ) { Icon(Icons.Outlined.AddCircleOutline, "Add step") }
            }
            SettingsActions(Modifier.fillMaxWidth(), Arrangement.End) {
                if (plan.status == PlanStatus.DRAFT) TextButton(onClick = onApprove) { Text("Approve") }
                if (plan.status != PlanStatus.COMPLETED) TextButton(onClick = onComplete) { Text("Complete") }
                TextButton(onClick = onShare) { Text("Share") }
                if (plan.status != PlanStatus.ARCHIVED) TextButton(onClick = onArchive) { Text("Archive") }
                TextButton(onClick = onDelete) { Text("Delete", color = AppColors.danger) }
            }
        }
    }
}

@Composable
private fun CreatePlanDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf("") }
    var stepsText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Plan") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Goal (optional)") })
                OutlinedTextField(
                    value = stepsText,
                    onValueChange = { stepsText = it },
                    label = { Text("Steps (one per line)") },
                    minLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val steps = stepsText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    onCreate(title, goal, steps)
                }
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
