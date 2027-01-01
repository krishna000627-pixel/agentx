package dev.agentx.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.clipboard.SafeClipboard
import dev.agentx.data.github.GitHubActionsPushWatcher
import dev.agentx.data.github.GitHubActionsPushWatcher.CiTarget
import dev.agentx.data.github.GitHubActionsPushWatcher.Phase
import dev.agentx.data.github.GitHubActionsPushWatcher.PushCiState
import dev.agentx.data.github.GitHubActionsPushWatcher.StepInfo
import dev.agentx.data.remote.HostFileUri
import dev.agentx.theme.AppColors
import dev.agentx.theme.QuotaGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks which inline PushActionsRow cards are currently on screen so the floating mini pill never duplicates them. */
internal object VisibleInlineCiTracker {
    private val _keys = MutableStateFlow<Set<String>>(emptySet())
    val keys: StateFlow<Set<String>> = _keys.asStateFlow()

    fun add(key: String) {
        _keys.value = _keys.value + key
    }

    fun remove(key: String) {
        _keys.value = _keys.value - key
    }
}

/**
 * Slim frosted-glass end-of-reply GitHub Actions CI card.
 * Tapping opens [RunnerPhasesGlassSheet] inside ChatScreen's LocalChatPage so it gets
 * the exact same real backdrop blur and specular rim as the Live Plan card.
 */
@Composable
internal fun PushActionsRow(
    target: CiTarget,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    remember(context) { GitHubActionsPushWatcher.init(context) }
    val workspaceUri = LocalChatWorkspace.current
    val workspacePath = remember(workspaceUri) {
        workspaceUri?.let { HostFileUri.toPath(it) }?.takeIf { it.startsWith("/") }
    }
    LaunchedEffect(target.key, target.watchOutput, target.output) {
        GitHubActionsPushWatcher.ensureWatchingTarget(target, workspacePath)
    }

    val state by remember(target.key) { GitHubActionsPushWatcher.stateFlow(target.key) }.collectAsState()
    if (!GitHubActionsPushWatcher.shouldDisplayForMessage(state, target.messageId)) return

    DisposableEffect(target.key) {
        GitHubActionsPushWatcher.markSeen(target.key)
        VisibleInlineCiTracker.add(target.key)
        onDispose { VisibleInlineCiTracker.remove(target.key) }
    }

    PushActionsCardView(
        state = state,
        key = target.key,
        onClick = { GitHubActionsPushWatcher.openSheet(target) },
        modifier = modifier
    )
}

/** Compact single-line floating pill shown beside LivePlanPill only when an active CI card is scrolled off-screen. */
@Composable
internal fun PushActionsMiniPill(
    state: PushCiState,
    key: String,
    compact: Boolean,
    onClick: () -> Unit,
    embedded: Boolean = false,
    modifier: Modifier = Modifier
) {
    var nowMs by remember(key) { mutableLongStateOf(System.currentTimeMillis()) }
    val isRunning = state.isActive
    LaunchedEffect(isRunning, state.createdAtMs) {
        if (isRunning && state.createdAtMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val surfaces by dev.agentx.data.preferences.GlassSurfacesSetting.config.collectAsState()
    val colors = MaterialTheme.colorScheme
    val pillShape = RoundedCornerShape(999.dp)
    val accent = when (state.phase) {
        Phase.PASSED -> QuotaGreen
        Phase.FAILED -> AppColors.danger
        Phase.IN_PROGRESS -> AppColors.warning
        else -> colors.primary
    }
    val timerText = formatMmSs(state.createdAtMs, state.updatedAtMs, isRunning, nowMs)
    val word = when (state.phase) {
        Phase.CHECKING -> "Starting"
        Phase.QUEUED -> "Queued"
        Phase.IN_PROGRESS -> "Running"
        else -> "CI"
    }
    val label = when {
        timerText != null && compact -> timerText
        timerText != null -> "$timerText · $word"
        else -> word
    }

    val bgMod = if (surfaces.ci) {
        Modifier.chatGlass(pillShape, ChatSurface.FLOATING, opacity = 0.92f)
    } else {
        Modifier.clip(pillShape).background(colors.surfaceContainerHigh, pillShape)
    }

    val outerMod = if (embedded) {
        modifier
            .clip(pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
    } else {
        modifier
            .shadow(2.dp, pillShape)
            .then(bgMod)
            .border(BorderStroke(1.dp, accent.copy(alpha = 0.38f)), pillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    }

    Row(
        modifier = outerMod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(12.dp),
            strokeWidth = 1.8.dp,
            color = accent,
            trackColor = colors.onSurface.copy(alpha = 0.14f)
        )
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = if (timerText != null) FontFamily.Monospace else FontFamily.Default,
            color = colors.onSurface,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Shared slim glassy card view used by both real CI runs and the UI Sandbox simulator. */
@Composable
internal fun PushActionsCardView(
    state: PushCiState,
    key: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMs by remember(key) { mutableLongStateOf(System.currentTimeMillis()) }
    val isRunning = state.isActive
    LaunchedEffect(isRunning, state.createdAtMs) {
        if (isRunning && state.createdAtMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val surfaces by dev.agentx.data.preferences.GlassSurfacesSetting.config.collectAsState()
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(14.dp)

    val accent = when (state.phase) {
        Phase.PASSED -> QuotaGreen
        Phase.FAILED -> AppColors.danger
        Phase.INACTIVE_WORKFLOW -> AppColors.warning
        Phase.CANCELLED -> colors.onSurfaceVariant
        Phase.QUEUED, Phase.CHECKING -> colors.primary
        Phase.IN_PROGRESS -> AppColors.warning
        else -> colors.primary
    }

    val timerText = formatMmSs(state.createdAtMs, state.updatedAtMs, isRunning, nowMs)
    val phaseTitle = when {
        state.cancelling -> "Cancelling run…"
        state.rerunning -> "Re-running failed…"
        state.phase == Phase.CHECKING -> "Waiting for runner"
        state.phase == Phase.QUEUED -> "Queued"
        state.phase == Phase.IN_PROGRESS -> state.activeStepName?.takeIf { it.isNotBlank() } ?: "Running workflow"
        state.phase == Phase.PASSED -> state.workflowName.ifBlank { "Build passed" }
        state.phase == Phase.FAILED -> state.failedStepName?.takeIf { it.isNotBlank() } ?: "Workflow failed"
        state.phase == Phase.INACTIVE_WORKFLOW -> "Not active workflow"
        state.phase == Phase.CANCELLED -> "Run cancelled"
        else -> "CI"
    }

    val subtitleText = buildString {
        if (state.runId != null) append("Run #${state.runId}")
        else state.repo?.takeIf { it.isNotBlank() }?.let { append(it.substringAfterLast('/')) }
        when {
            state.phase == Phase.CHECKING -> {
                if (isNotEmpty()) append(" · ")
                append("Starting")
            }
            state.phase == Phase.QUEUED -> {
                if (isNotEmpty()) append(" · ")
                append("Queued")
            }
            state.phase == Phase.IN_PROGRESS -> {
                if (isNotEmpty()) append(" · ")
                append("Running")
            }
            state.phase == Phase.FAILED -> {
                if (isNotEmpty()) append(" · ")
                append("Failed")
            }
            state.phase == Phase.INACTIVE_WORKFLOW -> {
                if (isNotEmpty()) append(" · ")
                append("Workflow is disabled or missing")
            }
            else -> {
                state.branch?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append(" · ")
                    append(it)
                }
                if (state.headSha.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(state.headSha.take(7))
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(cardShape)
            .then(
                if (surfaces.ci) Modifier.chatGlass(cardShape, ChatSurface.FLOATING, opacity = 0.78f, allowLiveBackdrop = false)
                else Modifier.background(colors.surfaceContainerHigh, cardShape)
            )
            .border(
                BorderStroke(1.dp, accent.copy(alpha = if (state.phase == Phase.FAILED) 0.45f else 0.24f)),
                cardShape
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                when (state.phase) {
                    Phase.CHECKING, Phase.QUEUED, Phase.IN_PROGRESS -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = accent,
                        trackColor = colors.onSurface.copy(alpha = 0.14f)
                    )
                    Phase.PASSED -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(19.dp), tint = QuotaGreen)
                    Phase.FAILED -> Box(
                        Modifier.size(19.dp).background(AppColors.danger, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, null, Modifier.size(13.dp), tint = Color.Black)
                    }
                    else -> Icon(Icons.Rounded.Schedule, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (timerText != null) {
                        Text(
                            text = timerText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            color = accent,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = phaseTitle,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (state.phase == Phase.FAILED) AppColors.danger else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).workShimmer(isRunning || state.rerunning)
                    )
                }
                if (subtitleText.isNotEmpty()) {
                    Text(
                        text = subtitleText,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        val barTrack = colors.onSurface.copy(alpha = 0.10f)
        when {
            isRunning && state.allSteps.isEmpty() -> LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 7.dp)
                    .height(2.5.dp).clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = barTrack
            )
            state.allSteps.isNotEmpty() -> LinearProgressIndicator(
                progress = { if (state.phase == Phase.PASSED) 1f else state.stepProgress },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 7.dp)
                    .height(2.5.dp).clip(RoundedCornerShape(999.dp)),
                color = accent,
                trackColor = barTrack
            )
            else -> Spacer(Modifier.height(1.dp))
        }
    }
}

/**
 * In-window frosted glass slide-up sheet for real CI runs.
 * Rendered inside ChatScreen's LocalChatPage (NOT ModalBottomSheet) so it gets the EXACT same
 * real uiGlassPanel backdrop blur + specular rim as the Floating Live Plan card!
 */
@Composable
internal fun BoxScope.RunnerPhasesGlassSheet(
    target: CiTarget?,
    onDismiss: () -> Unit
) {
    val visible = target != null
    val keptTarget = remember { mutableStateOf(target) }
    if (target != null) keptTarget.value = target
    val active = keptTarget.value

    if (visible) BackHandler(onBack = onDismiss)

    val context = LocalContext.current
    val workspaceUri = LocalChatWorkspace.current
    val workspacePath = remember(workspaceUri) {
        workspaceUri?.let { HostFileUri.toPath(it) }?.takeIf { it.startsWith("/") }
    }

    // Dim scrim behind the in-window sheet
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    AnimatedVisibility(
        visible = visible && active != null,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
    ) {
        val current = active ?: return@AnimatedVisibility
        val state by remember(current.key) { GitHubActionsPushWatcher.stateFlow(current.key) }.collectAsState()
        LaunchedEffect(current.key, state.phase, state.runId) {
            if (state.phase == Phase.FAILED && state.runId != null) {
                GitHubActionsPushWatcher.fetchFailureLog(current)
            }
        }
        RunnerPhasesSheetFrame(
            state = state,
            key = current.key,
            onDismiss = onDismiss,
            onCancel = { GitHubActionsPushWatcher.cancelRunTarget(current) },
            onRerun = { GitHubActionsPushWatcher.rerunFailedTarget(current, workspacePath) }
        )
    }
}

/** Shared frosted glass phases sheet frame used by both real CI runs and the UI Sandbox. */
@Composable
internal fun RunnerPhasesSheetFrame(
    state: PushCiState,
    key: String,
    onDismiss: () -> Unit,
    onCancel: (() -> Unit)? = null,
    onRerun: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    val isRunning = state.isActive
    var nowMs by remember(key) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isRunning, state.createdAtMs) {
        if (isRunning && state.createdAtMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }
    val accent = when (state.phase) {
        Phase.PASSED -> QuotaGreen
        Phase.FAILED -> AppColors.danger
        Phase.INACTIVE_WORKFLOW -> AppColors.warning
        Phase.CANCELLED -> colors.onSurfaceVariant
        Phase.QUEUED, Phase.CHECKING -> colors.primary
        Phase.IN_PROGRESS -> AppColors.warning
        else -> colors.primary
    }
    val timerText = formatMmSs(state.createdAtMs, state.updatedAtMs, isRunning, nowMs)

    val surfaces by dev.agentx.data.preferences.GlassSurfacesSetting.config.collectAsState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 640.dp)
            .shadow(14.dp, sheetShape)
            // Real backdrop blur + specular rim matching LivePlanPill & FloatingLivePlanCard!
            .then(
                if (surfaces.ci) Modifier.chatGlass(sheetShape, ChatSurface.FLOATING, opacity = 0.94f)
                else Modifier.clip(sheetShape).background(colors.surfaceContainerHigh, sheetShape)
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(horizontal = 18.dp)
            .padding(top = 10.dp, bottom = 16.dp)
    ) {
        // Drag handle
        Box(
            Modifier.align(Alignment.CenterHorizontally)
                .width(36.dp).height(4.dp)
                .clip(CircleShape)
                .background(colors.onSurfaceVariant.copy(alpha = 0.4f))
        )
        Spacer(Modifier.height(12.dp))

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Live runner phases",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                val sheetSub = buildString {
                    if (state.runId != null) append("Run #${state.runId}")
                    if (timerText != null) {
                        if (isNotEmpty()) append(" · ")
                        append(timerText)
                    }
                    if (isNotEmpty()) append(" · ")
                    append(
                        when {
                            state.phase == Phase.IN_PROGRESS && !state.activeStepName.isNullOrBlank() -> state.activeStepName.orEmpty()
                            state.phase == Phase.QUEUED || state.phase == Phase.CHECKING -> "Queued"
                            state.phase == Phase.PASSED -> "Passed"
                            state.phase == Phase.FAILED -> "Failed"
                            state.phase == Phase.INACTIVE_WORKFLOW -> "Not active workflow"
                            state.phase == Phase.CANCELLED -> "Cancelled"
                            else -> ""
                        }
                    )
                }
                if (sheetSub.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = sheetSub,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (state.url.startsWith("https://")) {
                IconButton(onClick = { runCatching { uriHandler.openUri(state.url) } }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = "Open run on GitHub",
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
        Spacer(Modifier.height(12.dp))

        val steps = state.allSteps
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (steps.isEmpty()) {
                if (isRunning) {
                    state.activeStepName?.takeIf { it.isNotBlank() }?.let { activeName ->
                        RunnerPhaseRow(StepInfo(name = activeName, status = "in_progress", conclusion = ""))
                    }
                }
                Text(
                    text = state.message ?: if (isRunning) {
                        "Loading full step list…"
                    } else {
                        "No step details recorded for this run."
                    },
                    fontSize = 12.5.sp,
                    color = if (state.message != null) AppColors.danger else colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                steps.forEach { step ->
                    RunnerPhaseRow(step = step)
                }
            }

            if (state.phase == Phase.FAILED) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.danger.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, AppColors.danger.copy(alpha = 0.45f)), RoundedCornerShape(12.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Failure log",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.danger
                        )
                        state.failureLog?.takeIf { it.isNotBlank() }?.let { logText ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        if (SafeClipboard.copy(context, "CI failure log", logText)) {
                                            Toast.makeText(context, "Failure log copied", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(12.dp), tint = AppColors.danger)
                                Text("Copy", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = AppColors.danger)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (state.failureLogLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.6.dp, color = AppColors.danger)
                            Text("Loading error lines…", fontSize = 11.sp, color = colors.onSurfaceVariant)
                        }
                    } else {
                        Text(
                            text = state.failureLog ?: "Tap to inspect the failed step details.",
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 120.dp)
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                        )
                    }
                }
            }

            state.message?.takeIf { steps.isNotEmpty() }?.let { msg ->
                Text(msg, fontSize = 11.5.sp, color = AppColors.danger)
            }

            // Close / Cancel / Re-run only appear cleanly at the very end of the scrollable list!
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Close", color = colors.onSurface)
                }
                if (state.isActive && state.runId != null && onCancel != null) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onCancel,
                        enabled = !state.cancelling,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.danger.copy(alpha = 0.2f),
                            contentColor = AppColors.danger
                        ),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Outlined.Cancel, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.cancelling) "Cancelling…" else "Cancel run", fontWeight = FontWeight.SemiBold)
                    }
                } else if (state.phase == Phase.FAILED && state.runId != null && onRerun != null) {
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onRerun,
                        enabled = !state.rerunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.warning.copy(alpha = 0.22f),
                            contentColor = AppColors.warning
                        ),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.Replay, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.rerunning) "Re-running…" else "Re-run failed", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RunnerPhaseRow(step: StepInfo) {
    val colors = MaterialTheme.colorScheme
    val statusLow = step.status.lowercase()
    val concLow = step.conclusion.lowercase()
    val isActive = statusLow == "in_progress"
    val isDoneOk = statusLow == "completed" && (concLow == "success" || concLow == "skipped" || concLow == "neutral")
    val isFailed = statusLow == "completed" && !isDoneOk

    val borderCol = when {
        isActive -> AppColors.warning.copy(alpha = 0.7f)
        isFailed -> AppColors.danger.copy(alpha = 0.65f)
        else -> colors.outlineVariant.copy(alpha = 0.28f)
    }
    val bgCol = when {
        isActive -> AppColors.warning.copy(alpha = 0.12f)
        isFailed -> AppColors.danger.copy(alpha = 0.12f)
        else -> colors.surfaceContainerLow.copy(alpha = 0.55f)
    }
    val statusLabel = when {
        isActive -> "active"
        isFailed -> concLow.ifBlank { "failed" }
        isDoneOk -> concLow.ifBlank { "success" }
        else -> "pending"
    }
    val statusColor = when {
        isActive -> AppColors.warning
        isFailed -> AppColors.danger
        isDoneOk -> QuotaGreen
        else -> colors.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgCol, RoundedCornerShape(12.dp))
            .border(BorderStroke(1.dp, borderCol), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            when {
                isActive -> CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = AppColors.warning
                )
                isDoneOk -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = colors.primary.copy(alpha = 0.9f))
                isFailed -> Icon(Icons.Rounded.Close, null, Modifier.size(16.dp), tint = AppColors.danger)
                else -> Icon(Icons.Rounded.Schedule, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant.copy(alpha = 0.75f))
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = step.name,
            fontSize = 13.sp,
            fontWeight = if (isActive || isFailed) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                isActive -> AppColors.warning
                isFailed -> AppColors.danger
                isDoneOk -> colors.onSurface
                else -> colors.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = statusLabel,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = statusColor
        )
    }
}

private fun formatMmSs(createdAtMs: Long, updatedAtMs: Long, isRunning: Boolean, nowMs: Long): String? {
    if (createdAtMs <= 0L) return null
    val end = if (isRunning || updatedAtMs < createdAtMs) nowMs else updatedAtMs
    val secs = ((end - createdAtMs) / 1000L).coerceAtLeast(0L)
    val mins = secs / 60L
    val rem = secs % 60L
    return "%02d:%02d".format(mins, rem)
}
