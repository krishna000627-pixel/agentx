package dev.agentx.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.agent.PlanBucket
import dev.agentx.data.agent.PlanBucketKind
import dev.agentx.data.agent.PlanBucketParser
import dev.agentx.data.agent.PlanBucketStore
import dev.agentx.domain.model.AgentKind
import dev.agentx.theme.AppColors

/** Host actions supplied by ChatScreen so markdown blocks can open the unified Bucket List / Ideas sheet. */
data class PlanBucketHost(
    val agent: AgentKind = AgentKind.AGY,
    val chatId: String? = null,
    val planModeActive: Boolean = false,
    val userMessageTexts: List<String> = emptyList(),
    /** Raw code hash of the latest ```agentx-bucket block so older inline boxes stay hidden. */
    val latestBucketCodeHash: Int? = null,
    val onEnterPlanMode: () -> Unit = {},
    val onStartBuilding: (String) -> Unit = {}
)

val LocalPlanBucketHost = staticCompositionLocalOf { PlanBucketHost() }

/**
 * Compact normal box shown inside chat for ```agentx-bucket / ```agentx-ideas (and mock variants).
 * Displays ONLY the title ("Bucket List" or "Ideas") — tapping opens the unified native AgentX sheet.
 * For real ```agentx-bucket blocks, only the latest box in the chat is shown.
 */
@Composable
fun BucketListBox(
    rawJson: String,
    modifier: Modifier = Modifier,
    kind: PlanBucketKind = PlanBucketKind.BUCKET,
    isMock: Boolean = false,
    ignoreMockToggle: Boolean = false
) {
    if (isMock && !ignoreMockToggle) {
        val sandboxConfig by dev.agentx.data.preferences.UiSandboxSetting.config.collectAsState()
        if (!sandboxConfig.aiMockBlocks) return
    }
    val host = LocalPlanBucketHost.current
    val bucket = remember(rawJson, kind) { PlanBucketParser.parseBucket(rawJson, kind) } ?: return
    val key = remember(host.agent, host.chatId, isMock, bucket.kind) {
        when {
            isMock -> "mock:${bucket.kind.name}:${rawJson.hashCode()}"
            bucket.kind == PlanBucketKind.IDEAS -> "ideas:${PlanBucketStore.chatKey(host.agent, host.chatId)}"
            else -> PlanBucketStore.chatKey(host.agent, host.chatId)
        }
    }

    // Hide older inline Bucket List boxes BEFORE LaunchedEffect so old replies never re-add items.
    val isLatestRealBucket = isMock || bucket.kind != PlanBucketKind.BUCKET ||
        host.latestBucketCodeHash == null || host.latestBucketCodeHash == rawJson.hashCode()
    if (!isLatestRealBucket) return

    LaunchedEffect(key, rawJson, bucket, isMock) {
        if (!isMock) PlanBucketStore.saveBucket(key, rawJson, bucket)
    }

    // Hide clear-only blocks and any inline box the user manually cleared.
    val dismissedMap by PlanBucketStore.dismissedHashesByKey.collectAsState()
    if (bucket.clear) return
    if (!isMock && rawJson.hashCode().toString() in dismissedMap[key].orEmpty()) return

    var mockSheetOpen by remember { mutableStateOf(false) }
    val checkedMap by PlanBucketStore.checkedByKey.collectAsState()
    val builtIdsMap by PlanBucketStore.builtIdsByKey.collectAsState()
    val checkedIds = checkedMap[key] ?: remember(key, bucket) {
        PlanBucketStore.checkedIdsFor(key, bucket)
    }
    val builtIds = builtIdsMap[key] ?: remember(key) { PlanBucketStore.builtIdsFor(key) }

    val shape = RoundedCornerShape(14.dp)
    val isIdeas = bucket.kind == PlanBucketKind.IDEAS
    val titleText = if (isIdeas) "Ideas" else "Bucket List"
    val accent = if (isIdeas) AppColors.warning else MaterialTheme.colorScheme.primary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .clickable {
                if (isMock || isIdeas) mockSheetOpen = true
                else PlanBucketStore.requestOpen(key)
            },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isIdeas) Icons.Outlined.Lightbulb else Icons.Outlined.Checklist,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = titleText,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open $titleText",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    if (mockSheetOpen) {
        PlanBucketSheet(
            bucket = bucket,
            checkedIds = checkedIds,
            builtIds = builtIds,
            planModeActive = host.planModeActive || isMock,
            isMock = isMock,
            onToggleItem = { id -> PlanBucketStore.toggleItem(key, bucket, id) },
            onToggleGroup = { groupName -> PlanBucketStore.toggleGroup(key, bucket, groupName) },
            onAddItem = if (!isIdeas && !isMock) { { title, note -> PlanBucketStore.addCustomItem(key, title, note) } } else null,
            onClear = if (!isIdeas && !isMock) {
                {
                    mockSheetOpen = false
                    PlanBucketStore.clearBucket(key, rawJson.hashCode())
                }
            } else null,
            onStartBuilding = {
                val chosen = PlanBucketStore.checkedIdsFor(key, bucket) - builtIds
                if (chosen.isEmpty()) return@PlanBucketSheet
                mockSheetOpen = false
                if (isMock) {
                    PlanBucketStore.markBuilt(key, chosen.size, chosen)
                    AppToastHelper.showToast(
                        "Preview: marked ${chosen.size} item(s) as sent",
                        ChatToastType.INFO
                    )
                } else {
                    PlanBucketStore.markBuilt(key, chosen.size, chosen)
                    if (!isIdeas) dev.agentx.data.missions.MissionHallStore.awardXp(chosen.size * 5)
                    host.onStartBuilding(PlanBucketParser.buildStartPrompt(bucket, chosen))
                }
            },
            onDismiss = { mockSheetOpen = false }
        )
    }
}

/** Native AgentX-styled interactive Bucket List / Ideas sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanBucketSheet(
    bucket: PlanBucket,
    checkedIds: Set<String>,
    builtIds: Set<String> = emptySet(),
    planModeActive: Boolean,
    isMock: Boolean = false,
    onToggleItem: (String) -> Unit,
    onToggleGroup: (String) -> Unit,
    onToggleAll: () -> Unit = {},
    onAddItem: ((String, String) -> Unit)? = null,
    onClear: (() -> Unit)? = null,
    onStartBuilding: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Auto-hide already completed (Sent) items so only remaining tasks show.
    val visibleItems = remember(bucket, builtIds) { bucket.items.filter { it.id !in builtIds } }
    val hiddenCompletedCount = (bucket.items.size - visibleItems.size).coerceAtLeast(0)
    val groups = remember(visibleItems) {
        visibleItems.groupBy { it.group.ifBlank { "Features" } }.entries.map { it.key to it.value }
    }
    val selectedCount = visibleItems.count { it.id in checkedIds }
    val totalCount = visibleItems.size
    val isIdeas = bucket.kind == PlanBucketKind.IDEAS
    val accent = if (isIdeas) AppColors.warning else MaterialTheme.colorScheme.primary
    val titleText = if (isIdeas) "Ideas" else "Bucket List"
    var showAddDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Clean, balanced header: Title + status badge + master Select all / Clear toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isIdeas) Icons.Outlined.Lightbulb else Icons.Outlined.Checklist,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (planModeActive || isMock) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.warning.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, AppColors.warning.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = if (isMock) "Preview" else "Plan Mode",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.warning,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (onClear != null && (visibleItems.isNotEmpty() || hiddenCompletedCount > 0)) {
                    Text(
                        text = "Clear",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showClearDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (onAddItem != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showAddDialog = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(text = "Add item", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = accent)
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (visibleItems.isEmpty() && hiddenCompletedCount > 0) {
                    Text(
                        text = "All $hiddenCompletedCount item(s) are already done and hidden. Tap Add item to add more.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
                    )
                }
                groups.forEach { (groupName, groupItems) ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = groupName.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Column {
                                groupItems.forEachIndexed { idx, item ->
                                    val checked = item.id in checkedIds
                                    val alreadyBuilt = item.id in builtIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (alreadyBuilt) 0.52f else 1f)
                                            .clickable { onToggleItem(item.id) }
                                            .padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(20.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    when {
                                                        alreadyBuilt -> MaterialTheme.colorScheme.outlineVariant
                                                        checked -> accent
                                                        else -> MaterialTheme.colorScheme.surfaceContainer
                                                    }
                                                )
                                                .border(
                                                    width = 1.5.dp,
                                                    color = when {
                                                        alreadyBuilt -> MaterialTheme.colorScheme.outlineVariant
                                                        checked -> accent
                                                        else -> MaterialTheme.colorScheme.outline
                                                    },
                                                    shape = RoundedCornerShape(6.dp)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (checked || alreadyBuilt) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    tint = if (alreadyBuilt) MaterialTheme.colorScheme.onSurfaceVariant
                                                    else MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (checked && !alreadyBuilt) MaterialTheme.colorScheme.onSurface
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (alreadyBuilt) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                                    ) {
                                                        Text(
                                                            text = "Sent",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (item.note.isNotBlank()) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = item.note,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    if (idx < groupItems.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 46.dp, end = 14.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (hiddenCompletedCount > 0) "$selectedCount of $totalCount · $hiddenCompletedCount done hidden"
                    else "$selectedCount of $totalCount selected",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onStartBuilding,
                    enabled = selectedCount > 0,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = if (isIdeas) "Use selected ($selectedCount)" else "Start building ($selectedCount)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showAddDialog && onAddItem != null) {
        var newTitle by remember { mutableStateOf("") }
        var newNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add to Bucket List", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        singleLine = true,
                        label = { Text("Task title") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newNote,
                        onValueChange = { newNote = it },
                        label = { Text("Short note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newTitle.isNotBlank(),
                    onClick = {
                        onAddItem(newTitle, newNote)
                        showAddDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearDialog && onClear != null) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear $titleText?", fontWeight = FontWeight.Bold) },
            text = { Text("Remove all items from this chat's $titleText?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClear()
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Compact card rendered in place of ```agentx-enter-plan blocks.
 */
@Composable
fun EnterPlanModeCard(
    raw: String,
    modifier: Modifier = Modifier
) {
    val host = LocalPlanBucketHost.current
    val reason = remember(raw) { PlanBucketParser.parseEnterPlanReason(raw) }
    var dismissed by remember(raw) { mutableStateOf(false) }

    if (dismissed) return

    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, AppColors.warning.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = null,
                    tint = AppColors.warning,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (host.planModeActive) "Plan Mode is active" else "Switch to Plan Mode?",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!host.planModeActive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { dismissed = true }) {
                        Text("Not now")
                    }
                    Spacer(Modifier.width(6.dp))
                    Button(
                        onClick = { host.onEnterPlanMode() },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text("Enter Plan Mode", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** UI Playground block that toggles a fake running Termux command/timer circle in the dock (no real command run). */
@Composable
fun MockCmdBlockView(
    raw: String,
    modifier: Modifier = Modifier
) {
    val sandboxConfig by dev.agentx.data.preferences.UiSandboxSetting.config.collectAsState()
    if (!sandboxConfig.aiMockBlocks) return
    val label = raw.trim().ifBlank { "npm run dev (mock)" }
    val active by PlanBucketStore.mockCmdCircle.collectAsState()
    val running = active == label
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { PlanBucketStore.setMockCmdCircle(if (running) null else label) },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (running) "Stop fake command circle" else "Show fake command circle",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (running) "ON" else "OFF",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
