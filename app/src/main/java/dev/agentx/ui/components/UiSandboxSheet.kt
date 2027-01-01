package dev.agentx.ui.components

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.github.GitHubActionsPushWatcher.JobInfo
import dev.agentx.data.github.GitHubActionsPushWatcher.Phase
import dev.agentx.data.github.GitHubActionsPushWatcher.PushCiState
import dev.agentx.data.github.GitHubActionsPushWatcher.StepInfo

/**
 * Local-only interactive UI Sandbox overlay for previewing CI card/phase sheet states,
 * Live Plan states, and agentx:// intent links with zero GitHub calls or cache side effects.
 * Open anytime via `[UI Sandbox](agentx://sandbox)`.
 */
@Composable
internal fun BoxScope.UiSandboxGlassSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenRoute: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedPhase by remember { mutableStateOf(Phase.FAILED) }
    var previewFullCiSheet by remember { mutableStateOf(false) }
    var planMode by remember { mutableStateOf("Paused") }
    var planExpanded by remember { mutableStateOf(true) }

    if (visible) {
        BackHandler {
            if (previewFullCiSheet) previewFullCiSheet = false else onDismiss()
        }
    }

    val mockNow = remember(visible, selectedPhase) { System.currentTimeMillis() }
    val mockCiState = remember(selectedPhase, mockNow) { buildMockCiState(selectedPhase, mockNow) }
    val mockPlanState = remember(planMode) { buildMockPlanState(planMode) }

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
                    onClick = { if (previewFullCiSheet) previewFullCiSheet = false else onDismiss() }
                )
        )
    }

    AnimatedVisibility(
        visible = visible && !previewFullCiSheet,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
    ) {
        val colors = MaterialTheme.colorScheme
        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .shadow(14.dp, sheetShape)
                .chatGlass(sheetShape, ChatSurface.FLOATING, opacity = 0.94f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 18.dp)
                .padding(top = 10.dp, bottom = 16.dp)
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .width(36.dp).height(4.dp)
                    .clip(CircleShape)
                    .background(colors.onSurfaceVariant.copy(alpha = 0.4f))
            )
            Spacer(Modifier.height(12.dp))
            Text("UI Sandbox", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
            Text(
                "Mock CI, failure log, Live Plan & links (zero API calls)",
                fontSize = 11.5.sp,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1) CI Simulator
                Text("CI Tracker Preview", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                val ciOptions = listOf(
                    Phase.CHECKING to "Starting",
                    Phase.QUEUED to "Queued",
                    Phase.IN_PROGRESS to "Running",
                    Phase.PASSED to "Passed",
                    Phase.FAILED to "Failed",
                    Phase.INACTIVE_WORKFLOW to "Inactive",
                    Phase.CANCELLED to "Cancelled"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ciOptions.forEach { (phase, label) ->
                        FilterChip(
                            selected = selectedPhase == phase,
                            onClick = { selectedPhase = phase },
                            label = { Text(label, fontSize = 11.5.sp) }
                        )
                    }
                }
                PushActionsCardView(
                    state = mockCiState,
                    key = "sandbox_${selectedPhase.name}",
                    onClick = { previewFullCiSheet = true }
                )
                Text(
                    "Tap the CI card above to preview its frosted glass phases sheet" +
                        if (selectedPhase == Phase.FAILED) " + sample failure log." else ".",
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant
                )

                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))

                // 2) Live Plan Simulator
                Text("Live Plan Preview", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Running", "Paused", "Stopped", "Done").forEach { mode ->
                        FilterChip(
                            selected = planMode == mode,
                            onClick = { planMode = mode },
                            label = { Text(mode, fontSize = 11.5.sp) }
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.Start) {
                    FloatingLivePlanCard(
                        visible = planExpanded,
                        plan = mockPlanState,
                        isAgentRunning = planMode == "Running",
                        isErrored = planMode == "Stopped",
                        onCollapse = { planExpanded = false }
                    )
                    LivePlanPill(
                        plan = mockPlanState,
                        expanded = planExpanded,
                        isAgentRunning = planMode == "Running",
                        isErrored = planMode == "Stopped",
                        onClick = { planExpanded = !planExpanded }
                    )
                }

                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))

                // 3) Bucket List & Ideas Previews (tap opens the real native AgentX interactive sheet offline)
                Text("Bucket List & Ideas Preview", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                BucketListBox(
                    rawJson = """{"title":"Bucket List","groups":[{"name":"Core","items":[{"id":"auto_plan","title":"Per-chat Plan Mode","note":"Keep Plan Mode separate for each chat","selected":true},{"id":"ci_pill","title":"Reliable CI runner pill","note":"Track active CI runs per chat","selected":true}]},{"name":"Polish","items":[{"id":"oauth","title":"MCP OAuth sign-in","note":"Complete or disconnect OAuth MCPs in Settings","selected":false}]}]}""",
                    kind = dev.agentx.data.agent.PlanBucketKind.BUCKET,
                    isMock = true,
                    ignoreMockToggle = true
                )
                BucketListBox(
                    rawJson = """{"title":"Ideas","groups":[{"name":"MVP Ideas","items":[{"id":"idea_1","title":"Dark glass theme preset","note":"Match card contrast cleanly","selected":true},{"id":"idea_2","title":"Offline notes sync","note":"Keep quick notes available without internet","selected":true}]}]}""",
                    kind = dev.agentx.data.agent.PlanBucketKind.IDEAS,
                    isMock = true,
                    ignoreMockToggle = true
                )

                // 4) New Feature Mock Previews (Fake Termux circle, Enter Plan Mode & /btw side question)
                var showMockSideQuestion by remember { mutableStateOf(false) }
                val fakeCmd by dev.agentx.data.agent.PlanBucketStore.mockCmdCircle.collectAsState()
                Text("Command Circle, Enter Plan Mode & /btw", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = fakeCmd != null,
                        onClick = {
                            dev.agentx.data.agent.PlanBucketStore.setMockCmdCircle(
                                if (fakeCmd == null) "npm run dev (mock)" else null
                            )
                        },
                        label = { Text(if (fakeCmd == null) "Fake cmd circle" else "Stop cmd circle", fontSize = 11.5.sp) }
                    )
                    AssistChip(
                        onClick = { showMockSideQuestion = true },
                        label = { Text("Preview /btw sheet", fontSize = 11.5.sp) }
                    )
                }
                EnterPlanModeCard(raw = "reason: Preview of the card shown when the AI suggests switching into read-only Plan Mode.")
                if (showMockSideQuestion) {
                    SideQuestionSheet(
                        state = SideQuestionState(
                            question = "What changed in the latest AgentX beta?",
                            answer = "**Preview:** `/btw` answers quick read-only questions with **Markdown formatting** and zero `<!-- tool_call -->` markers.",
                            isLoading = false
                        ),
                        onDismiss = { showMockSideQuestion = false }
                    )
                }

                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))

                // 5) Intent Links Tester
                Text("In-App Intent Links", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Pets" to "agentx://settings/pets",
                        "Themes" to "agentx://settings/themes",
                        "Floating controls" to "agentx://settings/CHAT_JUMP",
                        "Settings" to "agentx://settings/MAIN"
                    ).forEach { (label, uri) ->
                        AssistChip(
                            onClick = {
                                onDismiss()
                                onOpenRoute(uri)
                            },
                            label = { Text(label, fontSize = 11.5.sp) }
                        )
                    }
                }

                // Close sits at the very end of the scrollable list
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = colors.onSurface)
                    }
                }
            }
        }
    }

    // Full mock Runner Phases Sheet (uses the exact same real-blur composable!)
    AnimatedVisibility(
        visible = visible && previewFullCiSheet,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
    ) {
        RunnerPhasesSheetFrame(
            state = mockCiState,
            key = "sandbox_sheet_${selectedPhase.name}",
            onDismiss = { previewFullCiSheet = false },
            onCancel = {
                selectedPhase = Phase.CANCELLED
                Toast.makeText(context, "Sandbox: simulated cancel", Toast.LENGTH_SHORT).show()
            },
            onRerun = {
                selectedPhase = Phase.IN_PROGRESS
                Toast.makeText(context, "Sandbox: simulated re-run", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

private fun buildMockCiState(phase: Phase, nowMs: Long): PushCiState {
    val startMs = nowMs - 142_000L
    val sampleSteps = when (phase) {
        Phase.CHECKING, Phase.QUEUED, Phase.INACTIVE_WORKFLOW -> emptyList()
        Phase.IN_PROGRESS -> listOf(
            StepInfo("Set up job", "completed", "success"),
            StepInfo("Checkout Code", "completed", "success"),
            StepInfo("Set up Java 21", "completed", "success"),
            StepInfo("Build release APKs", "in_progress", ""),
            StepInfo("Publish GitHub Release", "pending", ""),
            StepInfo("Update feed", "pending", "")
        )
        Phase.PASSED -> listOf(
            StepInfo("Set up job", "completed", "success"),
            StepInfo("Checkout Code", "completed", "success"),
            StepInfo("Set up Java 21", "completed", "success"),
            StepInfo("Build release APKs", "completed", "success"),
            StepInfo("Publish GitHub Release", "completed", "success")
        )
        Phase.FAILED -> listOf(
            StepInfo("Set up job", "completed", "success"),
            StepInfo("Checkout Code", "completed", "success"),
            StepInfo("Set up Java 21", "completed", "success"),
            StepInfo("Build release APKs", "completed", "failure"),
            StepInfo("Publish GitHub Release", "completed", "skipped")
        )
        Phase.CANCELLED -> listOf(
            StepInfo("Set up job", "completed", "success"),
            StepInfo("Checkout Code", "completed", "success"),
            StepInfo("Build release APKs", "completed", "cancelled")
        )
        else -> emptyList()
    }
    return PushCiState(
        phase = phase,
        repo = "krishna000627-pixel/agentx",
        branch = "main",
        runId = 999999999L,
        workflowName = "Build & Publish Release (Demo)",
        headSha = "demo44f",
        createdAtMs = startMs,
        updatedAtMs = nowMs,
        jobs = if (sampleSteps.isEmpty()) emptyList() else listOf(
            JobInfo(
                name = "build-and-release",
                status = if (phase == Phase.IN_PROGRESS) "in_progress" else "completed",
                conclusion = when (phase) {
                    Phase.PASSED -> "success"
                    Phase.FAILED -> "failure"
                    Phase.CANCELLED -> "cancelled"
                    else -> ""
                },
                durationSec = 142L,
                activeStep = if (phase == Phase.IN_PROGRESS) "Build release APKs" else null,
                failedStep = if (phase == Phase.FAILED) "Build release APKs" else null,
                steps = sampleSteps
            )
        ),
        activeStepName = if (phase == Phase.IN_PROGRESS) "Build release APKs" else null,
        failedStepName = if (phase == Phase.FAILED) "Build release APKs" else null,
        failureLog = if (phase == Phase.FAILED) {
            "> Task :app:compileReleaseKotlin FAILED\n" +
                "e: PushActionsRow.kt:108:54 Smart cast to 'String' is impossible\n" +
                "FAILURE: Build failed with an exception.\n" +
                "* What went wrong:\n" +
                "Execution failed for task ':app:compileReleaseKotlin'.\n" +
                "BUILD FAILED in 2m 22s"
        } else null
    )
}

private fun buildMockPlanState(mode: String): LivePlanState {
    val steps = when (mode) {
        "Done" -> listOf(
            LivePlanStep("Inspect layout", LivePlanStepStatus.DONE),
            LivePlanStep("Apply frosted glass blur", LivePlanStepStatus.DONE),
            LivePlanStep("Verify on device", LivePlanStepStatus.DONE)
        )
        else -> listOf(
            LivePlanStep("Inspect layout", LivePlanStepStatus.DONE),
            LivePlanStep("Apply frosted glass blur", LivePlanStepStatus.IN_PROGRESS),
            LivePlanStep("Verify on device", LivePlanStepStatus.PENDING)
        )
    }
    return LivePlanState(
        title = "Demo Plan ($mode)",
        sourceLabel = "Sandbox",
        steps = steps
    )
}
