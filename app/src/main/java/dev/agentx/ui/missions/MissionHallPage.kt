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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.EmojiEvents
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import dev.agentx.theme.isAppInDarkTheme
import dev.agentx.ui.settings.components.settingsCardColor
import java.io.File

/**
 * Dribbble-inspired Dark Bento × Liquid Glass Mission Hall.
 * Features ambient radial glow, 2-column Bento hero grid, 7-day heatmap strip,
 * glowing Surprise spotlight, 20 dp liquid-glass mission cards, floating bottom pill tabs,
 * unlockable Badges, and a visual Work -> Reward connector on the Detail page.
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

    BackHandler {
        if (openMissionId != null) openMissionId = null else onClose()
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
            val dark = isAppInDarkTheme()
            val glowPrimary = colors.primary.copy(alpha = if (dark) 0.16f else 0.10f)
            val glowSecondary = AppColors.accentAlt.copy(alpha = if (dark) 0.11f else 0.06f)

            Box(modifier = Modifier.fillMaxSize().background(colors.surface)) {
                // Soft ambient radial glow (Dribbble dark-mode glass backdrop)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowPrimary, Color.Transparent),
                            center = Offset(size.width * 0.22f, size.height * 0.14f),
                            radius = size.width * 0.9f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowSecondary, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.30f),
                            radius = size.width * 0.75f
                        )
                    )
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
                                        Icon(Icons.Outlined.MoreVert, contentDescription = "Options")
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
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // 2-column Bento Hero Grid
                            BentoHeroGrid(
                                progress = progress,
                                doneToday = doneTodayCount,
                                targetToday = dailyTarget,
                                readyCount = readyToClaim.size,
                                onTapReady = {
                                    readyToClaim.firstOrNull()?.let { openMissionId = it.id } ?: run { selectedTab = 1 }
                                }
                            )

                            // 7-day consistency heatmap strip
                            SevenDayHeatmapStrip(progress = progress)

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
                                            text = "Filtered: ${categoryFilter!!.label} (tap to clear)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.primary,
                                            modifier = Modifier
                                                .padding(horizontal = 4.dp)
                                                .clickable { categoryFilter = null }
                                        )
                                    }

                                    // Glowing Surprise spotlight card
                                    if (progress.showSurprise) {
                                        SurpriseSpotlightCard(
                                            onPickRandom = {
                                                MissionHallStore.pickSurpriseMission()?.let {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    openMissionId = it.id
                                                }
                                            },
                                            onPitchNew = {
                                                MissionHallStore.pitchNewSurpriseFeature(modelId) { created ->
                                                    openMissionId = created.id
                                                }
                                            }
                                        )
                                    }

                                    val dailyItems = visibleBoard.filter {
                                        it.status == MissionStatus.DAILY && (categoryFilter == null || it.category == categoryFilter)
                                    }
                                    val coreItems = dailyItems.filter { it.category != MissionCategory.SURPRISE }
                                    val surpriseItems = dailyItems.filter { it.category == MissionCategory.SURPRISE }

                                    if (coreItems.isNotEmpty()) {
                                        SectionLabel("Core missions")
                                        coreItems.forEach { m ->
                                            LiquidMissionCard(m) { openMissionId = m.id }
                                        }
                                    }
                                    if (surpriseItems.isNotEmpty() && progress.showSurprise) {
                                        SectionLabel("Wildcard surprises")
                                        surpriseItems.forEach { m ->
                                            LiquidMissionCard(m) { openMissionId = m.id }
                                        }
                                    }
                                    if (dailyItems.isEmpty()) {
                                        EmptyNote("All caught up for today — tap Refresh for a fresh board.")
                                    }
                                }

                                1 -> {
                                    val ready = visibleBoard.filter { it.isReadyToClaim }
                                    val inProgress = visibleBoard.filter { it.status == MissionStatus.ACTIVE }
                                    if (ready.isNotEmpty()) {
                                        SectionLabel("Ready to claim")
                                        ready.forEach { m -> LiquidMissionCard(m) { openMissionId = m.id } }
                                    }
                                    if (inProgress.isNotEmpty()) {
                                        SectionLabel("In progress")
                                        inProgress.forEach { m -> LiquidMissionCard(m) { openMissionId = m.id } }
                                    }
                                    if (ready.isEmpty() && inProgress.isEmpty()) {
                                        EmptyNote("No active missions yet. Pick one from Daily and tap Start.")
                                    }
                                }

                                else -> {
                                    // Unlockable Badges section
                                    SectionLabel("Badges")
                                    BadgesCard(progress = progress)

                                    // Unlocked hidden-feature toggle registry
                                    val unlockedEntries = MissionHallStore.hiddenFeatureRegistry.filter {
                                        progress.isFeatureUnlocked(it.id)
                                    }
                                    if (unlockedEntries.isNotEmpty()) {
                                        SectionLabel("Unlocked perks")
                                        GlassSurfaceCard(cornerDp = 20) {
                                            Column(Modifier.fillMaxWidth()) {
                                                unlockedEntries.forEachIndexed { idx, entry ->
                                                    if (idx > 0) HorizontalDivider(
                                                        Modifier.padding(horizontal = 16.dp),
                                                        thickness = 0.5.dp,
                                                        color = colors.onSurface.copy(alpha = 0.14f)
                                                    )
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
                                                            Text(entry.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                                                            Text(entry.summary, fontSize = 12.5.sp, color = colors.onSurfaceVariant)
                                                        }
                                                        Switch(checked = enabled, onCheckedChange = { MissionHallStore.setFeatureEnabled(entry.id, it) })
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val claimed = visibleBoard.filter { it.isClaimed }
                                    if (claimed.isNotEmpty()) {
                                        SectionLabel("Claimed rewards")
                                        claimed.forEach { m -> LiquidMissionCard(m) { openMissionId = m.id } }
                                    } else {
                                        EmptyNote("Finish a mission's work to unlock its reward here.")
                                    }
                                }
                            }

                            Spacer(Modifier.height(if (readyToClaim.isNotEmpty()) 142.dp else 92.dp))
                        }

                        // Floating Claim Pill (only when auto-detection marks a mission ready)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AnimatedVisibility(
                                visible = readyToClaim.isNotEmpty(),
                                enter = slideInVertically(initialOffsetY = { it }, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) + fadeIn(),
                                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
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
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Outlined.CardGiftcard, null, tint = colors.onPrimary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (readyToClaim.size == 1) "1 reward ready · Claim" else "${readyToClaim.size} rewards ready · Claim",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.onPrimary
                                        )
                                    }
                                }
                            }

                            // Dribbble-style floating frosted bottom pill tabs
                            FloatingTabPill(
                                selectedTab = selectedTab,
                                activeCount = visibleBoard.count { it.isActive },
                                rewardsCount = visibleBoard.count { it.isClaimed },
                                onSelect = { selectedTab = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoHeroGrid(
    progress: MissionProgress,
    doneToday: Int,
    targetToday: Int,
    readyCount: Int,
    onTapReady: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val ringTarget = if (targetToday > 0) (doneToday.toFloat() / targetToday.toFloat()).coerceIn(0f, 1f) else 0f
    val animatedRing by animateFloatAsState(
        targetValue = ringTarget,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "BentoRing"
    )
    val trackColor = colors.onSurface.copy(alpha = 0.12f)
    val arcColor = colors.primary

    Row(
        modifier = Modifier.fillMaxWidth().height(152.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left tall tile: glowing progress ring + streak flame
        GlassSurfaceCard(modifier = Modifier.weight(1f).fillMaxHeight(), cornerDp = 22) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Today", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(
                            Icons.Outlined.LocalFireDepartment, null,
                            tint = if (progress.streakDays > 0) AppColors.warning else colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text("${progress.streakDays}d", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                    }
                }
                Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(color = trackColor, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
                        if (animatedRing > 0f) {
                            drawArc(color = arcColor, startAngle = -90f, sweepAngle = 360f * animatedRing, useCenter = false, style = stroke)
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$doneToday/$targetToday", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                        Text("done", fontSize = 10.5.sp, color = colors.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }

        // Right stacked mini-cards: Level/XP + Ready/Freezes
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassSurfaceCard(modifier = Modifier.fillMaxWidth().weight(1f), cornerDp = 20) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Level ${progress.level}", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface, modifier = Modifier.weight(1f))
                        Text("${progress.xp} XP", fontSize = 11.5.sp, color = colors.primary, fontWeight = FontWeight.SemiBold)
                    }
                    LinearProgressIndicator(
                        progress = { (progress.xpInLevel.toFloat() / progress.xpForNext.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(999.dp))
                    )
                }
            }
            GlassSurfaceCard(
                modifier = Modifier.fillMaxWidth().weight(1f).clickable(onClick = onTapReady),
                cornerDp = 20
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (readyCount > 0) "$readyCount ready" else "${progress.unlockedBadgeIds.size}/${MissionHallStore.badgeRegistry.size} badges",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (readyCount > 0) colors.primary else colors.onSurface
                        )
                        Text(if (readyCount > 0) "Tap to claim" else "Milestones", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Icon(Icons.Outlined.AcUnit, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                        Text("${progress.streakFreezes}", fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun SevenDayHeatmapStrip(progress: MissionProgress) {
    val colors = MaterialTheme.colorScheme
    val last7 = remember(progress.activityDates, progress.lastActiveDate) {
        MissionHallStore.last7DaysActivity(progress)
    }
    GlassSurfaceCard(cornerDp = 18) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            last7.forEach { (label, active) ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 28.dp, height = 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) colors.primary else colors.onSurface.copy(alpha = 0.12f))
                    )
                    Text(label, fontSize = 10.5.sp, color = if (active) colors.onSurface else colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SurpriseSpotlightCard(onPickRandom: () -> Unit, onPitchNew: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = AppColors.accentPink
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.22f),
                        colors.primary.copy(alpha = 0.16f)
                    )
                )
            )
            .border(
                0.75.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), accent.copy(alpha = 0.12f))),
                shape
            )
            .clickable(role = Role.Button, onClick = onPickRandom)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Shuffle, null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Surprise me", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Text("Jump into a random mission or wildcard", fontSize = 12.5.sp, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onPitchNew) {
                Text("Pitch", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LiquidMissionCard(mission: MissionItem, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val catColor = categoryAccent(mission.category)
    val pillText = when (mission.status) {
        MissionStatus.DAILY -> "+${mission.totalXpOnClaim} XP"
        MissionStatus.ACTIVE -> "In chat"
        MissionStatus.READY_TO_CLAIM -> "Claim"
        MissionStatus.CLAIMED -> "Unlocked"
    }
    val pillColor = when (mission.status) {
        MissionStatus.READY_TO_CLAIM -> colors.primary
        MissionStatus.CLAIMED -> AppColors.success
        else -> catColor
    }

    GlassSurfaceCard(modifier = Modifier.clickable(role = Role.Button, onClick = onClick), cornerDp = 20) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(catColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(categoryIcon(mission.category), null, tint = catColor, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = mission.title,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (mission.status) {
                        MissionStatus.READY_TO_CLAIM -> mission.autoDetectedReason ?: "Ready to claim"
                        MissionStatus.ACTIVE -> "${mission.checkType.label} · ${mission.estimate}"
                        MissionStatus.CLAIMED -> "${mission.rewardType.label} · ${mission.completedDate}"
                        MissionStatus.DAILY -> "${mission.category.label} · ${mission.estimate}"
                    },
                    fontSize = 12.5.sp,
                    color = if (mission.isReadyToClaim) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = pillColor.copy(alpha = 0.15f)
            ) {
                Text(
                    text = pillText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pillColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun FloatingTabPill(
    selectedTab: Int,
    activeCount: Int,
    rewardsCount: Int,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = isAppInDarkTheme()
    val shape = RoundedCornerShape(999.dp)
    val tabs = listOf("Daily", if (activeCount > 0) "Active $activeCount" else "Active", if (rewardsCount > 0) "Rewards $rewardsCount" else "Rewards")

    Surface(
        shape = shape,
        color = settingsCardColor().copy(alpha = if (dark) 0.90f else 0.94f),
        shadowElevation = 6.dp,
        modifier = Modifier.border(
            0.75.dp,
            Brush.verticalGradient(
                listOf(
                    (if (dark) Color.White else Color.Black).copy(alpha = if (dark) 0.28f else 0.10f),
                    (if (dark) Color.White else Color.Black).copy(alpha = 0.08f)
                )
            ),
            shape
        )
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Box(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) colors.primary.copy(alpha = 0.18f) else Color.Transparent)
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.primary else colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgesCard(progress: MissionProgress) {
    val colors = MaterialTheme.colorScheme
    GlassSurfaceCard(cornerDp = 20) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            MissionHallStore.badgeRegistry.forEachIndexed { idx, badge ->
                val unlocked = progress.isBadgeUnlocked(badge.id)
                if (idx > 0) HorizontalDivider(
                    Modifier.padding(start = 52.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = colors.onSurface.copy(alpha = 0.14f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (unlocked) Icons.Outlined.EmojiEvents else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = if (unlocked) AppColors.warning else colors.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(badge.title, fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = if (unlocked) colors.onSurface else colors.onSurfaceVariant)
                        Text(badge.requirement, fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                    if (unlocked) {
                        Text("Earned", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = AppColors.success)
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
    val catColor = categoryAccent(mission.category)
    var showDeliverableDialog by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(colors.surface)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(catColor.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.width * 0.9f
                )
            )
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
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
                Column(
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (mission.status) {
                        MissionStatus.DAILY -> Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                            Text("Start mission", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        MissionStatus.ACTIVE -> {
                            Button(
                                onClick = { val cid = mission.linkedChatId; if (cid != null) onOpenChat(cid) else onStart() },
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Text(if (mission.linkedChatId != null) "Open linked chat" else "Start in chat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            TextButton(onClick = { showDeliverableDialog = true }, modifier = Modifier.fillMaxWidth()) {
                                Text("Mark done manually")
                            }
                        }
                        MissionStatus.READY_TO_CLAIM -> Button(
                            onClick = { onClaim(mission.deliverable) },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Outlined.CardGiftcard, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Claim reward (+${mission.totalXpOnClaim} XP)", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        MissionStatus.CLAIMED -> if (mission.rewardPrompt.isNotBlank()) {
                            Button(onClick = onUseReward, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                                Text("Use reward", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(16.dp)) {
                                Text("Done", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Tinted category hero header
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(catColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(categoryIcon(mission.category), null, tint = catColor, modifier = Modifier.size(24.dp))
                    }
                    Text("${mission.estimate} · +${mission.totalXpOnClaim} XP", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = catColor)
                    Text(mission.title, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Text(mission.pitch, fontSize = 14.5.sp, lineHeight = 21.sp, color = colors.onSurfaceVariant)
                }

                Spacer(Modifier.height(18.dp))

                // Frosted WORK card
                GlassSurfaceCard(cornerDp = 22) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("STEP 1 · WORK", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, color = catColor)
                        Text(mission.workGoal, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text("${mission.checkType.label} — ${mission.checkHint}", fontSize = 13.sp, lineHeight = 19.sp, color = colors.onSurfaceVariant)
                        if (mission.autoDetectedReason != null || mission.deliverable.isNotBlank()) {
                            Text(
                                text = "Detected: ${mission.autoDetectedReason ?: mission.deliverable}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppColors.success
                            )
                        }
                    }
                }

                // Vertical Lock / Unlock connector
                val connectorColor = when (mission.status) {
                    MissionStatus.CLAIMED -> AppColors.success
                    MissionStatus.READY_TO_CLAIM -> colors.primary
                    else -> colors.onSurface.copy(alpha = 0.22f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
                    Box(Modifier.width(2.dp).height(14.dp).background(connectorColor))
                    Box(
                        modifier = Modifier.size(30.dp).clip(CircleShape).background(connectorColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (mission.status) {
                                MissionStatus.CLAIMED -> Icons.Outlined.CheckCircle
                                MissionStatus.READY_TO_CLAIM -> Icons.Outlined.LockOpen
                                else -> Icons.Outlined.Lock
                            },
                            contentDescription = null,
                            tint = connectorColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(Modifier.width(2.dp).height(14.dp).background(connectorColor))
                }

                // Glowing REWARD card
                GlassSurfaceCard(cornerDp = 22, accentTint = if (mission.isReadyToClaim || mission.isClaimed) connectorColor else null) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = when (mission.status) {
                                MissionStatus.CLAIMED -> "STEP 2 · REWARD UNLOCKED"
                                MissionStatus.READY_TO_CLAIM -> "STEP 2 · READY TO CLAIM"
                                else -> "STEP 2 · REWARD (LOCKED)"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = if (mission.isClaimed) AppColors.success else if (mission.isReadyToClaim) colors.primary else colors.onSurfaceVariant
                        )
                        Text(mission.rewardTitle, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text(mission.rewardSummary, fontSize = 13.5.sp, lineHeight = 20.sp, color = colors.onSurfaceVariant)
                        if (mission.grantsFreeze || mission.bonusXp > 0) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (mission.grantsFreeze) {
                                    Text("+1 streak freeze", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                                }
                                if (mission.bonusXp > 0) {
                                    Text("+${mission.bonusXp} bonus XP", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showDeliverableDialog) {
        var note by remember { mutableStateOf(mission.deliverable.ifBlank { mission.workGoal }) }
        AlertDialog(
            onDismissRequest = { showDeliverableDialog = false },
            title = { Text("Mark done", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("What did you finish?") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(onClick = { showDeliverableDialog = false; onMarkReady(note) }) { Text("Unlock reward") }
            },
            dismissButton = {
                TextButton(onClick = { showDeliverableDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GlassSurfaceCard(
    modifier: Modifier = Modifier,
    cornerDp: Int = 20,
    accentTint: Color? = null,
    content: @Composable () -> Unit
) {
    val dark = isAppInDarkTheme()
    val shape = RoundedCornerShape(cornerDp.dp)
    val base = settingsCardColor().copy(alpha = if (dark) 0.78f else 0.92f)
    val rimEdge = accentTint ?: (if (dark) Color.White else Color.Black)
    val rimBrush = Brush.verticalGradient(
        0f to rimEdge.copy(alpha = if (accentTint != null) 0.45f else if (dark) 0.22f else 0.08f),
        0.5f to rimEdge.copy(alpha = if (accentTint != null) 0.16f else if (dark) 0.06f else 0.04f),
        1f to rimEdge.copy(alpha = if (accentTint != null) 0.28f else if (dark) 0.12f else 0.06f)
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(base)
            .border(0.75.dp, rimBrush, shape)
    ) {
        content()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.7.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun EmptyNote(text: String) {
    Text(text = text, fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp))
}

private fun categoryIcon(category: MissionCategory): ImageVector = when (category) {
    MissionCategory.EARNING -> Icons.Outlined.TrendingUp
    MissionCategory.NEW_APP -> Icons.Outlined.AutoAwesome
    MissionCategory.AUTOMATION -> Icons.Outlined.Terminal
    MissionCategory.UTILITY -> Icons.Outlined.Schedule
    MissionCategory.SURPRISE -> Icons.Outlined.CardGiftcard
}

@Composable
private fun categoryAccent(category: MissionCategory): Color = when (category) {
    MissionCategory.EARNING -> AppColors.warning
    MissionCategory.NEW_APP -> AppColors.accentIndigo
    MissionCategory.AUTOMATION -> AppColors.accentTeal
    MissionCategory.UTILITY -> AppColors.info
    MissionCategory.SURPRISE -> AppColors.accentPink
}
