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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import dev.agentx.data.agent.PlanBucketParser
import dev.agentx.data.agent.PlanBucketStore
import dev.agentx.domain.model.AgentKind
import dev.agentx.theme.AppColors

/** Host actions supplied by ChatScreen so markdown blocks can open the real Bucket List and toggle Plan Mode. */
data class PlanBucketHost(
    val agent: AgentKind = AgentKind.AGY,
    val chatId: String? = null,
    val planModeActive: Boolean = false,
    val userMessageTexts: List<String> = emptyList(),
    val onEnterPlanMode: () -> Unit = {},
    val onStartBuilding: (String) -> Unit = {}
)

val LocalPlanBucketHost = staticCompositionLocalOf { PlanBucketHost() }

/**
 * Compact normal box shown inside chat for ```agentx-bucket (and ```agentx-mock-bucket).
 * Displays ONLY the title "Bucket List" — tapping it opens the full interactive AgentX sheet.
 */
@Composable
fun BucketListBox(
    rawJson: String,
    modifier: Modifier = Modifier,
    isMock: Boolean = false,
    ignoreMockToggle: Boolean = false
) {
    if (isMock && !ignoreMockToggle) {
        val sandboxConfig by dev.agentx.data.preferences.UiSandboxSetting.config.collectAsState()
        if (!sandboxConfig.aiMockBlocks) return
    }
    val host = LocalPlanBucketHost.current
    val bucket = remember(rawJson) { PlanBucketParser.parseBucket(rawJson) } ?: return
    val key = remember(host.agent, host.chatId, isMock) {
        if (isMock) "mock:${rawJson.hashCode()}" else PlanBucketStore.chatKey(host.agent, host.chatId)
    }

    LaunchedEffect(key, rawJson, bucket, isMock) {
        if (!isMock) PlanBucketStore.saveBucket(key, rawJson, bucket)
    }

    val checkedMap by PlanBucketStore.checkedByKey.collectAsState()
    val builtIdsMap by PlanBucketStore.builtIdsByKey.collectAsState()
    val checkedIds = checkedMap[key] ?: remember(key, bucket) {
        PlanBucketStore.checkedIdsFor(key, bucket)
    }
    val autoBuiltIds = remember(bucket, host.userMessageTexts, isMock) {
        if (isMock) emptySet()
        else PlanBucketStore.detectBuiltItemIdsFromMessages(bucket, host.userMessageTexts)
    }
    val builtIds = remember(key, builtIdsMap, autoBuiltIds, isMock) {
        if (isMock) builtIdsMap[key].orEmpty()
        else (builtIdsMap[key] ?: PlanBucketStore.builtIdsFor(key)) + autoBuiltIds
    }
    LaunchedEffect(key, autoBuiltIds, isMock) {
        if (!isMock && autoBuiltIds.isNotEmpty()) {
            val saved = PlanBucketStore.builtIdsFor(key)
            if (!saved.containsAll(autoBuiltIds)) {
                PlanBucketStore.markBuilt(key, (saved + autoBuiltIds).size, saved + autoBuiltIds)
            }
        }
    }

    var sheetOpen by remember { mutableStateOf(false) }

    LaunchedEffect(key, isMock) {
        if (isMock) return@LaunchedEffect
        PlanBucketStore.openRequests.collect { requestedKey ->
            if (requestedKey == key) sheetOpen = true
        }
    }

    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(shape)
            .clickable { sheetOpen = true },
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
                imageVector = Icons.Outlined.Checklist,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Bucket List",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = "Open Bucket List",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }

    if (sheetOpen) {
        PlanBucketSheet(
            bucket = bucket,
            checkedIds = checkedIds,
            builtIds = builtIds,
            planModeActive = host.planModeActive || isMock,
            isMock = isMock,
            onToggleItem = { id -> PlanBucketStore.toggleItem(key, bucket, id) },
            onToggleGroup = { groupName -> PlanBucketStore.toggleGroup(key, bucket, groupName) },
            onStartBuilding = {
                val chosen = PlanBucketStore.checkedIdsFor(key, bucket)
                if (chosen.isEmpty()) return@PlanBucketSheet
                sheetOpen = false
                if (isMock) {
                    PlanBucketStore.markBuilt(key, chosen.size, chosen)
                    AppToastHelper.showToast(
                        "Preview: marked ${chosen.size} item(s) as sent",
                        ChatToastType.INFO
                    )
                } else {
                    PlanBucketStore.markBuilt(key, chosen.size, chosen)
                    host.onStartBuilding(PlanBucketParser.buildStartPrompt(bucket, chosen))
                }
            },
            onDismiss = { sheetOpen = false }
        )
    }
}

/** Native AgentX-styled interactive checklist sheet opened when tapping the compact Bucket List box. */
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
    onStartBuilding: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val groups = remember(bucket) { bucket.grouped }
    val selectedCount = bucket.items.count { it.id in checkedIds }
    val totalCount = bucket.items.size
    val accent = MaterialTheme.colorScheme.primary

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bucket List",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Select what to build before turning Write Mode on",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (planModeActive || isMock) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = AppColors.warning.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, AppColors.warning.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (isMock) "Preview" else "Plan Mode",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.warning,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                groups.forEach { (groupName, groupItems) ->
                    val allChecked = groupItems.isNotEmpty() && groupItems.all { it.id in checkedIds }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = groupName.uppercase(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (allChecked) "Clear" else "Select all",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onToggleGroup(groupName) }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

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
                    text = "$selectedCount of $totalCount selected",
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
                        text = "Start building ($selectedCount)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Compact card rendered in place of ```agentx-enter-plan blocks.
 * Lets the AI suggest switching into read-only Plan Mode without silently locking the user.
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
