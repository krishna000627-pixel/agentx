package dev.agentx.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.github.GitHubActionsPushWatcher
import dev.agentx.data.github.GitHubActionsPushWatcher.CiTarget
import dev.agentx.data.github.GitHubActionsPushWatcher.Phase
import dev.agentx.data.remote.HostFileUri
import dev.agentx.theme.AppColors
import dev.agentx.theme.QuotaGreen
import kotlinx.coroutines.delay

/**
 * Clean, rounded, expandable GitHub Actions status card placed right above AssistantMessageFooter
 * at the end of a reply — always visible even when tool groups are collapsed.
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
    // For stale old replies without a cached result, stay quiet (don't spam GitHub API on scroll)
    if (state.phase == Phase.IDLE || state.phase == Phase.NO_RUN || state.phase == Phase.UNAVAILABLE) return

    var expanded by rememberSaveable(target.key) { mutableStateOf(false) }
    var nowMs by remember(target.key) { mutableLongStateOf(System.currentTimeMillis()) }
    val isRunning = state.isActive
    LaunchedEffect(isRunning, state.createdAtMs) {
        if (isRunning && state.createdAtMs > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1_000L)
            }
        }
    }

    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)

    val accent = when (state.phase) {
        Phase.PASSED -> QuotaGreen
        Phase.FAILED -> AppColors.danger
        Phase.CANCELLED -> colors.onSurfaceVariant
        else -> colors.primary
    }

    val statusWord = when {
        state.rerunning -> "CI · Re-running"
        state.phase == Phase.CHECKING -> "CI · Checking"
        state.phase == Phase.QUEUED -> "CI · Queued"
        state.phase == Phase.IN_PROGRESS -> "CI · Building"
        state.phase == Phase.PASSED -> "CI · Passed"
        state.phase == Phase.FAILED -> "CI · Failed"
        state.phase == Phase.CANCELLED -> "CI · Cancelled"
        else -> "CI"
    }

    val detailLabel = buildString {
        append(statusWord)
        val tag = when {
            state.phase == Phase.IN_PROGRESS && !state.activeStepName.isNullOrBlank() -> state.activeStepName
            state.phase == Phase.FAILED && !state.failedStepName.isNullOrBlank() -> state.failedStepName
            else -> state.workflowName.ifBlank { state.displayTitle }.ifBlank { state.branch.orEmpty() }
        }
        if (!tag.isNullOrBlank()) append(" · ").append(tag)
        val elapsed = formatRunDuration(state.createdAtMs, state.updatedAtMs, isRunning, nowMs)
        if (elapsed != null) append(" · ").append(elapsed)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .clip(shape)
            .background(colors.surfaceContainerLow, shape)
            .border(BorderStroke(1.dp, accent.copy(alpha = if (state.phase == Phase.FAILED) 0.45f else 0.22f)), shape)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .heightIn(min = 34.dp)
                .clickable { expanded = !expanded }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(18.dp), contentAlignment = Alignment.Center) {
                when (state.phase) {
                    Phase.CHECKING, Phase.IN_PROGRESS -> CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = accent
                    )
                    Phase.QUEUED -> Icon(Icons.Rounded.Schedule, null, Modifier.size(14.dp), tint = accent)
                    Phase.PASSED -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(14.5.dp), tint = accent)
                    Phase.FAILED -> Icon(Icons.Rounded.Close, null, Modifier.size(14.5.dp), tint = accent)
                    else -> Icon(Icons.Rounded.Schedule, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = detailLabel,
                modifier = Modifier.weight(1f).workShimmer(isRunning || state.rerunning),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (state.phase == Phase.FAILED) accent else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            WorkChevron(expanded)
        }

        AnimatedVisibility(visible = expanded, enter = WorkEnter, exit = WorkExit) {
            Column(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!state.repo.isNullOrBlank()) {
                    val sub = buildString {
                        append(state.repo)
                        state.branch?.let { append(" · ").append(it) }
                        if (state.headSha.isNotBlank()) append(" · ").append(state.headSha.take(7))
                    }
                    Text(
                        text = sub,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                for (job in state.jobs) {
                    val jRunning = job.status.equals("in_progress", ignoreCase = true) ||
                        job.status.equals("queued", ignoreCase = true)
                    val jOk = job.conclusion.equals("success", ignoreCase = true)
                    val jFail = job.status.equals("completed", ignoreCase = true) &&
                        !jOk && !job.conclusion.equals("skipped", ignoreCase = true) &&
                        !job.conclusion.equals("neutral", ignoreCase = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(14.dp), contentAlignment = Alignment.Center) {
                            when {
                                jRunning -> CircularProgressIndicator(
                                    Modifier.size(10.dp), strokeWidth = 1.4.dp, color = colors.primary
                                )
                                jOk -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(12.dp), tint = QuotaGreen)
                                jFail -> Icon(Icons.Rounded.Close, null, Modifier.size(12.dp), tint = AppColors.danger)
                                else -> Icon(Icons.Rounded.Schedule, null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        val jobText = buildString {
                            append(job.name)
                            if (jRunning && !job.activeStep.isNullOrBlank()) append(" · ").append(job.activeStep)
                            else if (jFail && !job.failedStep.isNullOrBlank()) append(" · ").append(job.failedStep)
                        }
                        Text(
                            text = jobText,
                            fontSize = 11.sp,
                            color = if (jFail) AppColors.danger else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        job.durationSec?.let { secs ->
                            Spacer(Modifier.width(6.dp))
                            Text(text = formatSecs(secs), fontSize = 10.sp, color = colors.onSurfaceVariant)
                        }
                    }
                }

                state.message?.let { msg ->
                    Text(text = msg, fontSize = 10.5.sp, color = AppColors.danger)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    if (state.url.startsWith("https://")) {
                        Row(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .clickable { runCatching { uriHandler.openUri(state.url) } }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(12.dp), tint = colors.primary)
                            Spacer(Modifier.width(4.dp))
                            Text("Open run", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.primary)
                        }
                    }
                    if (state.phase == Phase.FAILED && state.runId != null && !state.rerunning) {
                        Row(
                            Modifier.clip(RoundedCornerShape(6.dp))
                                .clickable { GitHubActionsPushWatcher.rerunFailedTarget(target, workspacePath) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Replay, null, Modifier.size(12.dp), tint = AppColors.warning)
                            Spacer(Modifier.width(4.dp))
                            Text("Re-run failed", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = AppColors.warning)
                        }
                    }
                    IconButton(
                        onClick = { GitHubActionsPushWatcher.refreshTarget(target, workspacePath) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh CI status", Modifier.size(13.dp), tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun formatRunDuration(createdAtMs: Long, updatedAtMs: Long, isRunning: Boolean, nowMs: Long): String? {
    if (createdAtMs <= 0L) return null
    val end = if (isRunning || updatedAtMs < createdAtMs) nowMs else updatedAtMs
    val secs = ((end - createdAtMs) / 1000L).coerceAtLeast(0L)
    if (secs < 2L) return null
    return formatSecs(secs)
}

private fun formatSecs(secs: Long): String = when {
    secs < 60L -> "${secs}s"
    secs < 3600L -> "${secs / 60L}m ${secs % 60L}s"
    else -> "${secs / 3600L}h ${(secs % 3600L) / 60L}m"
}
