package ai.antigem.ui.tasks

import ai.antigem.data.plans.AgentPlan
import ai.antigem.data.plans.PlanStatus
import ai.antigem.data.plans.PlanStore
import ai.antigem.data.plans.StepStatus
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun PlansTabContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { PlanStore.init(context) }
    val allPlans by PlanStore.plans.collectAsState()
    var filter by remember { mutableStateOf("active") }
    var showCreate by remember { mutableStateOf(false) }

    val filtered = remember(allPlans, filter) {
        when (filter) {
            "completed" -> allPlans.filter { it.status == PlanStatus.COMPLETED }
            "archived" -> allPlans.filter { it.status == PlanStatus.ARCHIVED }
            else -> allPlans.filter { it.status != PlanStatus.COMPLETED && it.status != PlanStatus.ARCHIVED }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("active" to "Active", "completed" to "Done", "archived" to "Archived").forEach { (key, label) ->
                        FilterChip(
                            selected = filter == key,
                            onClick = { filter = key },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }
                FilledTonalButton(onClick = { showCreate = true }) {
                    Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New")
                }
            }
        }

        if (filtered.isEmpty()) {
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
                        Icon(Icons.Outlined.Checklist, null, Modifier.size(38.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        Text("No $filter plans", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "Create a plan here or ask an agent to use plan_create — steps sync live as Markdown in .agentx/plans/.",
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { plan ->
                PlanCard(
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

    if (showCreate) {
        CreatePlanDialog(
            onDismiss = { showCreate = false },
            onCreate = { title, goal, steps ->
                PlanStore.create(context, title, goal, steps)
                showCreate = false
            }
        )
    }
}

@Composable
private fun PlanCard(
    plan: AgentPlan,
    onCycleStep: (ai.antigem.data.plans.PlanStep) -> Unit,
    onAddStep: (String) -> Unit,
    onApprove: () -> Unit,
    onComplete: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit
) {
    var expanded by remember { mutableStateOf(plan.status != PlanStatus.COMPLETED && plan.status != PlanStatus.ARCHIVED) }
    var newStepText by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    when (plan.status) {
                        PlanStatus.COMPLETED -> Icons.Outlined.CheckCircle
                        PlanStatus.APPROVED -> Icons.Outlined.ThumbUp
                        PlanStatus.IN_PROGRESS -> Icons.Outlined.Bolt
                        else -> Icons.Outlined.EditNote
                    },
                    null,
                    tint = when (plan.status) {
                        PlanStatus.COMPLETED -> Color(0xFF22C55E)
                        PlanStatus.IN_PROGRESS -> Color(0xFF38BDF8)
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
                Column(Modifier.weight(1f)) {
                    Text(plan.title, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${plan.doneCount}/${plan.steps.size} done · ${plan.status.key}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LinearProgressIndicator(
                progress = { plan.progress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
            )
            if (expanded) {
                if (plan.goal.isNotBlank()) {
                    Text(plan.goal, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                plan.steps.forEach { step ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onCycleStep(step) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                StepStatus.DONE -> Color(0xFF22C55E)
                                StepStatus.IN_PROGRESS -> Color(0xFF38BDF8)
                                StepStatus.BLOCKED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                step.title,
                                fontSize = 13.sp,
                                textDecoration = if (step.status == StepStatus.DONE || step.status == StepStatus.SKIPPED) TextDecoration.LineThrough else TextDecoration.None
                            )
                            if (step.note.isNotBlank()) {
                                Text(step.note, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        placeholder = { Text("Add step…", fontSize = 12.sp) },
                        singleLine = true,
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (plan.status == PlanStatus.DRAFT) {
                        TextButton(onClick = onApprove) { Text("Approve") }
                    }
                    if (plan.status != PlanStatus.COMPLETED) {
                        TextButton(onClick = onComplete) { Text("Complete") }
                    }
                    TextButton(onClick = onShare) { Text("Share") }
                    if (plan.status != PlanStatus.ARCHIVED) {
                        TextButton(onClick = onArchive) { Text("Archive") }
                    }
                    TextButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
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
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
