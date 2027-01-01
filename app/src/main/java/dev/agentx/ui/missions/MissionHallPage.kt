package dev.agentx.ui.missions

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.missions.MissionCategory
import dev.agentx.data.missions.MissionHallStore
import dev.agentx.data.missions.MissionItem
import dev.agentx.data.missions.MissionProgress
import dev.agentx.data.missions.MissionStatus
import dev.agentx.theme.AppColors
import dev.agentx.ui.settings.components.settingsCardColor
import java.io.File

/**
 * Full-screen native AgentX Mission Hall (Things 3 × SettingsHome × Apple Fitness ring).
 * Includes dedicated full-screen Mission Detail page with distinct Work vs Reward states.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionHallPage(
    modelId: String = "",
    projectsDir: File? = null,
    onStartMissionInChat: (missionId: String, prompt: String) -> Unit,
    onOpenLinkedChat: (chatId: String) -> Unit,
    onUseRewardPrompt: (prompt: String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        MissionHallStore.init(context)
        MissionHallStore.ensureDailyCatalog(modelId)
        projectsDir?.let { MissionHallStore.scanProjectDeliverables(it) }
    }

    val missions by MissionHallStore.missions.collectAsState()
    val progress by MissionHallStore.progress.collectAsState()
    val refreshing by MissionHallStore.isRefreshing.collectAsState()
    val error by MissionHallStore.error.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Daily, 1=Active, 2=Rewards
    var categoryFilter by remember { mutableStateOf<MissionCategory?>(null) }
    var openMissionId by remember { mutableStateOf<String?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }

    val openMission = remember(missions, openMissionId) {
        openMissionId?.let { id -> missions.find { it.id == id } }
    }

    // Proper Back flow: Detail -> Hall -> Chat
    BackHandler {
        if (openMissionId != null) {
            openMissionId = null
        } else {
            onClose()
        }
    }

    val visibleBoard = remember(missions, progress.showSurprise) {
        missions.filter { !it.dismissed && (progress.showSurprise || it.category != MissionCategory.SURPRISE) }
    }
    val readyToClaim = remember(visibleBoard) { visibleBoard.filter { it.isReadyToClaim } }
    val doneTodayCount = remember(visibleBoard) {
        val today = MissionHallStore.todayStr()
        visibleBoard.count { it.isClaimed && it.completedDate == today }
    }
    val dailyTarget = remember(visibleBoard, progress.showSurprise) {
        visibleBoard.count { !it.isClaimed || it.completedDate == MissionHallStore.todayStr() }
            .coerceAtLeast(if (progress.showSurprise) 12 else 10)
    }

    AnimatedContent(
        targetState = openMission,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "MissionHallNav"
    ) { detail ->
        if (detail != null) {
            MissionDetailPage(
                mission = detail,
                onBack = { openMissionId = null },
                onStart = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    MissionHallStore.accept(detail.id)
                    onClose()
                    onStartMissionInChat(detail.id, detail.workPrompt)
                },
                onOpenChat = { chatId ->
                    onClose()
                    onOpenLinkedChat(chatId)
                },
                onMarkReady = { deliverable ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    MissionHallStore.markReadyToClaim(detail.id, "Marked complete", deliverable)
                },
                onClaim = { deliverable ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    MissionHallStore.claimReward(detail.id, deliverable)
                },
                onUseReward = {
                    if (detail.rewardPrompt.isNotBlank()) {
                        onClose()
                        onUseRewardPrompt(detail.rewardPrompt)
                    }
                }
            )
        } else {
            val colors = MaterialTheme.colorScheme
            val cardColor = settingsCardColor()

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colors.surface,
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                        navigationIcon = {
                            IconButton(onClick = onClose) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        title = {
                            Text(
                                text = "Mission Hall",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        actions = {
                            // Subtle streak counter
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = if (progress.streakDays > 0) AppColors.warning else colors.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${progress.streakDays}d",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface
                                )
                            }
                            if (refreshing) {
                                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                }
                            } else {
                                IconButton(onClick = {
                                    MissionHallStore.refreshDaily(modelId, force = true)
                                    projectsDir?.let { MissionHallStore.scanProjectDeliverables(it) }
                                }) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                                }
                            }
                            Box {
                                IconButton(onClick = { menuExpanded = true }) {
                                    Icon(Icons.Outlined.MoreVert, contentDescription = "Filter & options")
                                }
                                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                    DropdownMenuItem(
                                        text = { Text("All categories") },
                                        trailingIcon = { if (categoryFilter == null) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) },
                                        onClick = { categoryFilter = null; menuExpanded = false }
                                    )
                                    MissionCategory.entries
                                        .filter { progress.showSurprise || it != MissionCategory.SURPRISE }
                                        .forEach { cat ->
                                            val label = if (cat.sharePercent > 0) "${cat.label} (${cat.sharePercent}%)" else cat.label
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                trailingIcon = {
                                                    if (categoryFilter == cat) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp))
                                                },
                                                onClick = { categoryFilter = cat; menuExpanded = false }
                                            )
                                        }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Show Surprise missions") },
                                        trailingIcon = {
                                            Switch(
                                                checked = progress.showSurprise,
                                                onCheckedChange = { on ->
                                                    MissionHallStore.setShowSurprise(on)
                                                    if (!on && categoryFilter == MissionCategory.SURPRISE) categoryFilter = null
                                                }
                                            )
                                        },
                                        onClick = {
                                            val next = !progress.showSurprise
                                            MissionHallStore.setShowSurprise(next)
                                            if (!next && categoryFilter == MissionCategory.SURPRISE) categoryFilter = null
                                        }
                                    )
                                    if (progress.showSurprise) {
                                        DropdownMenuItem(
                                            text = { Text("New surprise pitch") },
                                            leadingIcon = { Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)) },
                                            onClick = {
                                                menuExpanded = false
                                                MissionHallStore.pitchNewSurpriseFeature(modelId) { created ->
                                                    openMissionId = created.id
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        val activeCount = visibleBoard.count { it.isActive }
                        val rewardsCount = visibleBoard.count { it.isClaimed }
                        TabRow(
                            selectedTabIndex = selectedTab,
                            containerColor = colors.surface,
                            divider = { HorizontalDivider(thickness = 0.5.dp, color = colors.onSurface.copy(alpha = 0.12f)) }
                        ) {
                            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Daily", maxLines = 1) })
                            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Active ($activeCount)", maxLines = 1) })
                            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Rewards ($rewardsCount)", maxLines = 1) })
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Apple Fitness × Gentler Streak hero progress card
                            HeroProgressCard(
                                progress = progress,
                                doneToday = doneTodayCount,
                                targetToday = dailyTarget,
                                cardColor = cardColor
                            )

                            error?.let { msg ->
                                Text(
                                    text = msg,
                                    fontSize = 12.5.sp,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }

                            when (selectedTab) {
                                0 -> {
                                    if (categoryFilter != null) {
                                        Text(
                                            text = "Filtered by ${categoryFilter!!.label} · tap menu to clear",
                                            fontSize = 12.sp,
                                            color = colors.primary,
                                            modifier = Modifier
                                                .padding(horizontal = 4.dp)
                                                .clickable { categoryFilter = null }
                                        )
                                    }

                                    // Compact Surprise me picker
                                    GroupedCard(cardColor = cardColor) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(role = Role.Button) {
                                                    MissionHallStore.pickSurpriseMission()?.let {
                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        openMissionId = it.id
                                                    }
                                                }
                                                .heightIn(min = 52.dp)
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            Icon(Icons.Outlined.Shuffle, null, Modifier.size(24.dp), tint = colors.primary)
                                            Column(Modifier.weight(1f)) {
                                                Text("Surprise me", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.onSurface)
                                                Text(
                                                    if (progress.showSurprise) "Pick a random mission or wildcard" else "Pick a random daily mission",
                                                    fontSize = 13.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                                        }
                                    }

                                    val dailyItems = visibleBoard.filter {
                                        it.status == MissionStatus.DAILY && (categoryFilter == null || it.category == categoryFilter)
                                    }
                                    val coreItems = dailyItems.filter { it.category != MissionCategory.SURPRISE }
                                    val surpriseItems = dailyItems.filter { it.category == MissionCategory.SURPRISE }

                                    if (coreItems.isNotEmpty()) {
                                        SectionHeading("Core")
                                        GroupedMissionList(coreItems, cardColor) { openMissionId = it.id }
                                    }
                                    if (surpriseItems.isNotEmpty() && progress.showSurprise) {
                                        SectionHeading("Surprise")
                                        GroupedMissionList(surpriseItems, cardColor) { openMissionId = it.id }
                                    }
                                    if (dailyItems.isEmpty()) {
                                        EmptySectionText("All done for today. Tap Refresh for a fresh board.")
                                    }
                                }

                                1 -> {
                                    val ready = visibleBoard.filter { it.isReadyToClaim }
                                    val inProgress = visibleBoard.filter { it.status == MissionStatus.ACTIVE }
                                    if (ready.isNotEmpty()) {
                                        SectionHeading("Ready to claim")
                                        GroupedMissionList(ready, cardColor) { openMissionId = it.id }
                                    }
                                    if (inProgress.isNotEmpty()) {
                                        SectionHeading("In progress")
                                        GroupedMissionList(inProgress, cardColor) { openMissionId = it.id }
                                    }
                                    if (ready.isEmpty() && inProgress.isEmpty()) {
                                        EmptySectionText("No active missions yet. Open one from Daily and tap Start.")
                                    }
                                }

                                else -> {
                                    // Unlocked hidden-feature toggle registry
                                    val unlockedEntries = MissionHallStore.hiddenFeatureRegistry.filter {
                                        progress.isFeatureUnlocked(it.id)
                                    }
                                    if (unlockedEntries.isNotEmpty()) {
                                        SectionHeading("Unlocked features")
                                        GroupedCard(cardColor = cardColor) {
                                            unlockedEntries.forEachIndexed { idx, entry ->
                                                if (idx > 0) HairlineDivider(start = 16.dp)
                                                val enabled = progress.isFeatureEnabled(entry.id)
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { MissionHallStore.setFeatureEnabled(entry.id, !enabled) }
                                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(entry.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.onSurface)
                                                        Text(entry.summary, fontSize = 13.sp, color = colors.onSurfaceVariant)
                                                    }
                                                    Switch(
                                                        checked = enabled,
                                                        onCheckedChange = { MissionHallStore.setFeatureEnabled(entry.id, it) }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val claimed = visibleBoard.filter { it.isClaimed }
                                    if (claimed.isNotEmpty()) {
                                        SectionHeading("Claimed")
                                        GroupedMissionList(claimed, cardColor) { openMissionId = it.id }
                                    } else if (unlockedEntries.isEmpty()) {
                                        EmptySectionText("Finish a mission's work to unlock its reward here.")
                                    }
                                }
                            }

                            Spacer(Modifier.height(if (readyToClaim.isNotEmpty()) 76.dp else 20.dp))
                        }
                    }

                    // Floating 'Reward Ready' bar — only visible when auto-detection finishes work!
                    AnimatedVisibility(
                        visible = readyToClaim.isNotEmpty(),
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                        ) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .navigationBarsPadding()
                    ) {
                        val first = readyToClaim.first()
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primary,
                            shadowElevation = 6.dp,
                            modifier = Modifier.clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openMissionId = first.id
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.CardGiftcard, null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (readyToClaim.size == 1) "1 reward ready · Claim" else "${readyToClaim.size} rewards ready · Claim",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MissionDetailPage(
    mission: MissionItem,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onOpenChat: (String) -> Unit,
    onMarkReady: (String) -> Unit,
    onClaim: (String) -> Unit,
    onUseReward: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val cardColor = settingsCardColor()
    var showDeliverableDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.surface,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(mission.category.label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
                actions = {
                    if (!mission.isClaimed) {
                        IconButton(onClick = { MissionHallStore.toggleBookmark(mission.id) }) {
                            Icon(
                                if (mission.bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = if (mission.bookmarked) colors.primary else colors.onSurfaceVariant
                            )
                        }
                        if (mission.status == MissionStatus.DAILY) {
                            IconButton(onClick = {
                                MissionHallStore.dismiss(mission.id)
                                onBack()
                            }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Hide")
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(color = colors.surface, tonalElevation = 0.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (mission.status) {
                        MissionStatus.DAILY -> {
                            Button(
                                onClick = onStart,
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text("Start", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        MissionStatus.ACTIVE -> {
                            Button(
                                onClick = {
                                    val chatId = mission.linkedChatId
                                    if (chatId != null) onOpenChat(chatId) else onStart()
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Text(if (mission.linkedChatId != null) "Open chat" else "Start in chat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(
                                onClick = { showDeliverableDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Mark done manually")
                            }
                        }
                        MissionStatus.READY_TO_CLAIM -> {
                            Button(
                                onClick = { onClaim(mission.deliverable) },
                                modifier = Modifier.fillMaxWidth().height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Outlined.CardGiftcard, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Claim (+${mission.totalXpOnClaim} XP)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        MissionStatus.CLAIMED -> {
                            if (mission.rewardPrompt.isNotBlank()) {
                                Button(
                                    onClick = onUseReward,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Use reward", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onBack,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("Done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header info
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "${mission.estimate} · +${mission.totalXpOnClaim} XP",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.primary
                )
                Text(
                    text = mission.title,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Text(
                    text = mission.pitch,
                    fontSize = 14.5.sp,
                    lineHeight = 21.sp,
                    color = colors.onSurfaceVariant
                )
            }

            // Distinct WORK section
            SectionHeading("Work")
            GroupedCard(cardColor = cardColor) {
                DetailRow("Goal", mission.workGoal)
                HairlineDivider(start = 16.dp)
                DetailRow("Detection", "${mission.checkType.label} — ${mission.checkHint}")
                if (mission.autoDetectedReason != null || mission.deliverable.isNotBlank()) {
                    HairlineDivider(start = 16.dp)
                    DetailRow(
                        label = if (mission.isClaimed) "Saved" else "Status",
                        value = mission.autoDetectedReason ?: mission.deliverable,
                        valueColor = AppColors.success
                    )
                }
            }

            // Distinct REWARD section (Locked until Work finishes!)
            SectionHeading("Reward")
            GroupedCard(cardColor = cardColor) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = when (mission.status) {
                            MissionStatus.CLAIMED -> Icons.Outlined.CheckCircle
                            MissionStatus.READY_TO_CLAIM -> Icons.Outlined.LockOpen
                            else -> Icons.Outlined.Lock
                        },
                        contentDescription = null,
                        tint = when (mission.status) {
                            MissionStatus.CLAIMED -> AppColors.success
                            MissionStatus.READY_TO_CLAIM -> colors.primary
                            else -> colors.onSurfaceVariant
                        },
                        modifier = Modifier.size(24.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = mission.rewardTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurface
                        )
                        Text(
                            text = when (mission.status) {
                                MissionStatus.CLAIMED -> "Unlocked · ${mission.rewardType.label}"
                                MissionStatus.READY_TO_CLAIM -> "Ready to claim · ${mission.rewardType.label}"
                                else -> "Locked until work completes · ${mission.rewardType.label}"
                            },
                            fontSize = 13.sp,
                            color = when (mission.status) {
                                MissionStatus.CLAIMED -> AppColors.success
                                MissionStatus.READY_TO_CLAIM -> colors.primary
                                else -> colors.onSurfaceVariant
                            }
                        )
                    }
                }
                HairlineDivider(start = 16.dp)
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(mission.rewardSummary, fontSize = 13.5.sp, lineHeight = 20.sp, color = colors.onSurfaceVariant)
                    if (mission.grantsFreeze) {
                        Text("Includes +1 streak freeze", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                    }
                    if (mission.bonusXp > 0) {
                        Text("Includes +${mission.bonusXp} bonus XP", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDeliverableDialog) {
        var note by remember { mutableStateOf(mission.deliverable.ifBlank { mission.workGoal }) }
        AlertDialog(
            onDismissRequest = { showDeliverableDialog = false },
            title = { Text("Mark done", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("What did you finish?") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    showDeliverableDialog = false
                    onMarkReady(note)
                }) { Text("Unlock reward") }
            },
            dismissButton = {
                TextButton(onClick = { showDeliverableDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HeroProgressCard(
    progress: MissionProgress,
    doneToday: Int,
    targetToday: Int,
    cardColor: Color
) {
    val colors = MaterialTheme.colorScheme
    val ringTarget = if (targetToday > 0) (doneToday.toFloat() / targetToday.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedRing by animateFloatAsState(
        targetValue = ringTarget,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "DailyRing"
    )
    val trackColor = colors.onSurface.copy(alpha = 0.12f)
    val arcColor = colors.primary
    val last7 = remember(progress.activityDates, progress.lastActiveDate) {
        MissionHallStore.last7DaysActivity(progress)
    }

    GroupedCard(cardColor = cardColor) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Apple Fitness-style daily completion ring
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(color = trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
                    if (animatedRing > 0f) {
                        drawArc(
                            color = arcColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedRing,
                            useCenter = false,
                            style = stroke
                        )
                    }
                }
                Text(
                    text = "$doneToday/$targetToday",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
            }

            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Level ${progress.level}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${progress.xpInLevel}/${progress.xpForNext} XP",
                        fontSize = 12.5.sp,
                        color = colors.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { (progress.xpInLevel.toFloat() / progress.xpForNext.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // 7-day consistency dots
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        last7.forEach { (label, active) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (active) colors.primary else colors.onSurface.copy(alpha = 0.16f))
                                )
                                Text(label, fontSize = 9.5.sp, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Outlined.AcUnit, null, Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                        Text("${progress.streakFreezes}", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupedMissionList(
    items: List<MissionItem>,
    cardColor: Color,
    onOpen: (MissionItem) -> Unit
) {
    GroupedCard(cardColor = cardColor) {
        items.forEachIndexed { index, m ->
            if (index > 0) HairlineDivider(start = 56.dp)
            MissionRow(mission = m, onClick = { onOpen(m) })
        }
    }
}

@Composable
private fun MissionRow(mission: MissionItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val subtitle = when (mission.status) {
        MissionStatus.DAILY -> "${mission.estimate} · +${mission.totalXpOnClaim} XP"
        MissionStatus.ACTIVE -> "In progress · ${mission.checkType.label}"
        MissionStatus.READY_TO_CLAIM -> mission.autoDetectedReason ?: "Ready to claim"
        MissionStatus.CLAIMED -> "${mission.rewardType.label} · ${mission.completedDate.ifBlank { "Claimed" }}"
    }
    val subColor = when (mission.status) {
        MissionStatus.READY_TO_CLAIM -> colors.primary
        MissionStatus.CLAIMED -> AppColors.success
        else -> colors.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(
            imageVector = categoryIcon(mission.category),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = when (mission.status) {
                MissionStatus.READY_TO_CLAIM -> colors.primary
                MissionStatus.CLAIMED -> AppColors.success
                else -> colors.onSurfaceVariant
            }
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = mission.title,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.5.sp, lineHeight = 20.sp, color = valueColor)
    }
}

@Composable
private fun GroupedCard(cardColor: Color, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cardColor
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun EmptySectionText(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
    )
}

@Composable
private fun HairlineDivider(start: androidx.compose.ui.unit.Dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = start, end = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
    )
}

private fun categoryIcon(category: MissionCategory): ImageVector = when (category) {
    MissionCategory.EARNING -> Icons.Outlined.TrendingUp
    MissionCategory.NEW_APP -> Icons.Outlined.AutoAwesome
    MissionCategory.AUTOMATION -> Icons.Outlined.Terminal
    MissionCategory.UTILITY -> Icons.Outlined.Schedule
    MissionCategory.SURPRISE -> Icons.Outlined.CardGiftcard
}
