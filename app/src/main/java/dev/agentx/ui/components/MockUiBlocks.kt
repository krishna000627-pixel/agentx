package dev.agentx.ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.agentx.data.github.GitHubActionsPushWatcher
import dev.agentx.data.github.GitHubActionsPushWatcher.JobInfo
import dev.agentx.data.github.GitHubActionsPushWatcher.Phase
import dev.agentx.data.github.GitHubActionsPushWatcher.PushCiState
import dev.agentx.data.github.GitHubActionsPushWatcher.StepInfo
import dev.agentx.data.preferences.UiSandboxSetting
import org.json.JSONObject

/**
 * Renders AI-authored mock preview blocks when Settings → Appearance → UI Sandbox →
 * "AI mock preview blocks" is enabled. Zero GitHub calls, never touches real CI cache.
 *
 * Supported fences:
 * - ```agentx-mock-ci  (JSON: runId, repo, branch, status, workflow, failureLog, steps[])
 * - ```agentx-mock-diff (JSON: files[{path, created, added, removed, diff}])
 */
@Composable
internal fun MockCiBlockView(rawJson: String, modifier: Modifier = Modifier) {
    val cfg by UiSandboxSetting.config.collectAsState()
    if (!cfg.aiMockBlocks) return
    val mockState = remember(rawJson) { parseMockCi(rawJson) } ?: return
    val key = remember(rawJson) { "mock_ci_${rawJson.hashCode()}" }
    var showSheet by remember(key) { mutableStateOf(false) }

    PushActionsCardView(
        state = mockState,
        key = key,
        onClick = { GitHubActionsPushWatcher.openMockSheet(key, mockState) },
        modifier = modifier
    )
}

@Composable
internal fun MockDiffBlockView(rawJson: String, modifier: Modifier = Modifier) {
    val cfg by UiSandboxSetting.config.collectAsState()
    if (!cfg.aiMockBlocks) return
    val summary = remember(rawJson) { parseMockDiff(rawJson) } ?: return
    ReplyChangesPill(summary = summary, modifier = modifier)
}

private fun parseMockCi(raw: String): PushCiState? = runCatching {
    val o = JSONObject(raw.trim())
    val status = o.optString("status", "running").lowercase()
    val phase = when (status) {
        "starting", "checking" -> Phase.CHECKING
        "queued" -> Phase.QUEUED
        "running", "in_progress" -> Phase.IN_PROGRESS
        "passed", "success" -> Phase.PASSED
        "failed", "failure" -> Phase.FAILED
        "inactive", "disabled" -> Phase.INACTIVE_WORKFLOW
        "cancelled", "canceled" -> Phase.CANCELLED
        else -> Phase.IN_PROGRESS
    }
    val stepList = mutableListOf<StepInfo>()
    val arr = o.optJSONArray("steps")
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            stepList.add(
                StepInfo(
                    name = s.optString("name", "Step ${i + 1}"),
                    status = s.optString("status", "completed"),
                    conclusion = s.optString("conclusion", "success")
                )
            )
        }
    }
    val now = System.currentTimeMillis()
    val activeStep = stepList.firstOrNull { it.status.equals("in_progress", true) }?.name
    val failedStep = stepList.firstOrNull {
        it.status.equals("completed", true) && it.conclusion.equals("failure", true)
    }?.name
    PushCiState(
        phase = phase,
        repo = o.optString("repo", "demo/agentx"),
        branch = o.optString("branch", "main"),
        runId = o.optLong("runId", 123456L),
        workflowName = o.optString("workflow", "Build & Release (Mock)"),
        headSha = o.optString("sha", "mock123"),
        createdAtMs = now - 95_000L,
        updatedAtMs = now,
        jobs = if (stepList.isEmpty()) emptyList() else listOf(
            JobInfo("mock-job", if (phase == Phase.IN_PROGRESS) "in_progress" else "completed", status, 95L, activeStep, failedStep, stepList)
        ),
        activeStepName = activeStep,
        failedStepName = failedStep,
        failureLog = o.optString("failureLog").ifBlank { null }
    )
}.getOrNull()

private fun parseMockDiff(raw: String): ReplyChangesSummary? = runCatching {
    val o = JSONObject(raw.trim())
    val arr = o.optJSONArray("files") ?: return null
    val list = mutableListOf<ChangedFileItem>()
    for (i in 0 until arr.length()) {
        val f = arr.optJSONObject(i) ?: continue
        list.add(
            ChangedFileItem(
                path = f.optString("path", "file_$i.kt"),
                created = f.optBoolean("created", false),
                added = f.optInt("added", 0),
                removed = f.optInt("removed", 0),
                diffText = f.optString("diff", "")
            )
        )
    }
    if (list.isEmpty()) null else ReplyChangesSummary(key = "mock_diff_${raw.hashCode()}", files = list)
}.getOrNull()
