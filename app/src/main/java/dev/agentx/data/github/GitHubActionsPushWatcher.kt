package dev.agentx.data.github

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Watches the GitHub Actions workflow run triggered by a finished `git push` tool call.
 * Zero reliance on the model printing anything: triggered straight from real command cards.
 */
object GitHubActionsPushWatcher {

    enum class Phase { IDLE, CHECKING, QUEUED, IN_PROGRESS, PASSED, FAILED, CANCELLED, NO_RUN, UNAVAILABLE }

    data class JobInfo(
        val name: String,
        val status: String,
        val conclusion: String,
        val durationSec: Long?,
        val activeStep: String? = null,
        val failedStep: String? = null
    )

    data class PushCiState(
        val phase: Phase = Phase.IDLE,
        val repo: String? = null,
        val branch: String? = null,
        val runId: Long? = null,
        val workflowName: String = "",
        val displayTitle: String = "",
        val headSha: String = "",
        val url: String = "",
        val createdAtMs: Long = 0L,
        val updatedAtMs: Long = 0L,
        val jobs: List<JobInfo> = emptyList(),
        val activeStepName: String? = null,
        val failedStepName: String? = null,
        val rerunning: Boolean = false,
        val message: String? = null
    ) {
        val isActive: Boolean
            get() = phase == Phase.CHECKING || phase == Phase.QUEUED || phase == Phase.IN_PROGRESS
        val isTerminal: Boolean
            get() = phase == Phase.PASSED || phase == Phase.FAILED || phase == Phase.CANCELLED ||
                phase == Phase.NO_RUN || phase == Phase.UNAVAILABLE
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val states = ConcurrentHashMap<String, MutableStateFlow<PushCiState>>()
    private val jobs = ConcurrentHashMap<String, Job>()

    private val segmentSplitRe = Regex("""(?:&&|\|\||[;\n])""")
    private val gitPushSegRe = Regex("""^\s*(?:cd\s+[^;&|\n]+&&\s*)?git(?:\s+-C\s+\S+)?\s+push\b(.*)$""")
    private val dryRunOrHelpFlagRe = Regex("""(?:\s|^)(?:--dry-run|-n|--help|-h)(?:\s|$)""")
    private val githubRemoteRe = Regex("""(?:github\.com[:/])([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+?)(?:\.git)?(?:\s|$|['"])""")
    // Supports normal fast-forward (..) and forced updates (...)
    private val pushRefRe = Regex("""\+?([0-9a-f]{7,40})\.{2,3}([0-9a-f]{7,40})\s+\S+\s*->\s*(\S+)""")
    private val pushNewBranchRe = Regex("""\[new branch\]\s+\S+\s*->\s*(\S+)""")
    private val commitShaRe = Regex("""\[[^\s\]]+\s+([0-9a-f]{7,40})\]""")
    private val cdDirRe = Regex("""\bcd\s+(['"]?)([^;&|\n'"]+)\1""")
    private val gitDirRe = Regex("""git\s+-C\s+(['"]?)([^;&|\n'"]+)\1""")
    private val safeRepoRe = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
    private val safeRefRe = Regex("""^[A-Za-z0-9._/\-]+$""")

    /** True when [command] contains a real `git push` segment (ignoring dry-run/help ONLY on that segment). */
    fun isEligiblePush(command: String, output: String, exitCode: Int?): Boolean {
        if (command.isBlank()) return false
        if (exitCode != null && exitCode != 0) return false
        val pushArgs = extractGitPushArgs(command) ?: return false
        if (dryRunOrHelpFlagRe.containsMatchIn(pushArgs)) return false
        val low = output.lowercase()
        if (low.contains("error: failed to push") || low.contains("rejected]")) return false
        return true
    }

    private fun extractGitPushArgs(command: String): String? {
        for (seg in segmentSplitSplit(command)) {
            val m = gitPushSegRe.find(seg)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    private fun segmentSplitSplit(command: String): List<String> =
        command.split(segmentSplitRe)

    fun stateFlow(key: String): StateFlow<PushCiState> =
        states.getOrPut(key) { MutableStateFlow(PushCiState()) }.asStateFlow()

    fun ensureWatching(key: String, command: String, output: String, workspacePath: String?) {
        val flow = states.getOrPut(key) { MutableStateFlow(PushCiState()) }
        if (flow.value.isTerminal && flow.value.phase != Phase.IDLE) return
        if (jobs[key]?.isActive == true) return
        startWatch(key, command, output, workspacePath, force = false)
    }

    fun refresh(key: String, command: String, output: String, workspacePath: String?) {
        jobs.remove(key)?.cancel()
        startWatch(key, command, output, workspacePath, force = true)
    }

    fun rerunFailed(key: String, command: String, output: String, workspacePath: String?) {
        val flow = states.getOrPut(key) { MutableStateFlow(PushCiState()) }
        val cur = flow.value
        val repo = cur.repo ?: return
        val runId = cur.runId ?: return
        if (!safeRepoRe.matches(repo) || cur.rerunning) return
        jobs.remove(key)?.cancel()
        val job = scope.launch {
            flow.value = cur.copy(rerunning = true, message = null)
            val res = runCatching {
                GitHubManager.runGh("gh run rerun $runId --failed --repo '$repo'", timeoutSeconds = 20)
            }.getOrNull()
            if (res == null || res.exitCode != 0) {
                flow.value = cur.copy(
                    rerunning = false,
                    message = "Failed to re-run workflow"
                )
                return@launch
            }
            flow.value = cur.copy(phase = Phase.QUEUED, rerunning = false, message = null)
            delay(2_500L)
            pollLoop(flow, repo, cur.branch, cur.headSha.ifBlank { null })
        }
        jobs[key] = job
    }

    private fun startWatch(
        key: String,
        command: String,
        output: String,
        workspacePath: String?,
        force: Boolean
    ) {
        val flow = states.getOrPut(key) { MutableStateFlow(PushCiState()) }
        val job = scope.launch {
            flow.value = flow.value.copy(phase = Phase.CHECKING, message = null, rerunning = false)

            // Parse branch / sha / repo straight from push output & command
            val pushMatch = pushRefRe.find(output)
            val newBranchMatch = if (pushMatch == null) pushNewBranchRe.find(output) else null
            val targetSha = pushMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                ?: commitShaRe.find(output)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            val targetBranch = (pushMatch?.groupValues?.getOrNull(3)
                ?: newBranchMatch?.groupValues?.getOrNull(1))
                ?.takeIf { safeRefRe.matches(it) }

            val repo = parseRepo(output)
                ?: parseRepo(command)
                ?: resolveRemoteRepo(command, workspacePath)

            if (repo == null || !safeRepoRe.matches(repo)) {
                flow.value = PushCiState(phase = Phase.UNAVAILABLE, message = "Could not detect GitHub repo")
                return@launch
            }

            flow.value = flow.value.copy(repo = repo, branch = targetBranch)

            // Quick initial wait so GitHub Actions registers the workflow run after push
            if (!force) delay(2_500L)

            pollLoop(flow, repo, targetBranch, targetSha)
        }
        jobs[key] = job
    }

    private suspend fun pollLoop(
        flow: MutableStateFlow<PushCiState>,
        repo: String,
        targetBranch: String?,
        targetSha: String?
    ) {
        var missingTries = 0
        val maxMissingTries = if (!targetSha.isNullOrBlank()) 7 else 3
        val deadlineMs = System.currentTimeMillis() + 45L * 60_000L
        while (kotlinx.coroutines.currentCoroutineContext().isActive && System.currentTimeMillis() < deadlineMs) {
            val run = fetchLatestRun(repo, targetBranch, targetSha)
            if (run == null) {
                missingTries++
                if (missingTries >= maxMissingTries) {
                    flow.value = flow.value.copy(
                        phase = Phase.NO_RUN,
                        repo = repo,
                        branch = targetBranch,
                        message = "No GitHub Actions run found"
                    )
                    return
                }
                delay(6_000L)
                continue
            }

            missingTries = 0
            val phase = toPhase(run.status, run.conclusion)
            val jobList = run.runId?.let { fetchRunJobs(repo, it) }.orEmpty()
            val activeStep = jobList.firstNotNullOfOrNull { it.activeStep }
            val failedStep = jobList.firstNotNullOfOrNull { it.failedStep }
            flow.value = PushCiState(
                phase = phase,
                repo = repo,
                branch = run.headBranch.ifBlank { targetBranch ?: "" }.ifBlank { null },
                runId = run.runId,
                workflowName = run.workflowName,
                displayTitle = run.displayTitle,
                headSha = run.headSha,
                url = run.url,
                createdAtMs = run.createdAtMs,
                updatedAtMs = run.updatedAtMs,
                jobs = jobList,
                activeStepName = activeStep,
                failedStepName = failedStep
            )

            if (phase == Phase.PASSED || phase == Phase.FAILED || phase == Phase.CANCELLED) {
                return
            }
            delay(12_000L)
        }
    }

    private fun parseRepo(text: String): String? =
        githubRemoteRe.find(text)?.groupValues?.getOrNull(1)
            ?.removeSuffix(".git")
            ?.takeIf { safeRepoRe.matches(it) }

    private suspend fun resolveRemoteRepo(command: String, workspacePath: String?): String? {
        val dir = gitDirRe.find(command)?.groupValues?.getOrNull(2)?.trim()
            ?: cdDirRe.find(command)?.groupValues?.getOrNull(2)?.trim()
            ?: workspacePath?.trim()
            ?: return null
        if (dir.isBlank() || dir.contains('\'') || dir.contains('\n')) return null
        val res = runCatching {
            GitHubManager.runGh("git -C '$dir' remote get-url origin", timeoutSeconds = 10)
        }.getOrNull() ?: return null
        if (res.exitCode != 0) return null
        return parseRepo(res.output)
    }

    private data class RunSummary(
        val runId: Long?,
        val workflowName: String,
        val displayTitle: String,
        val headBranch: String,
        val headSha: String,
        val status: String,
        val conclusion: String,
        val url: String,
        val createdAtMs: Long,
        val updatedAtMs: Long
    )

    private suspend fun fetchLatestRun(repo: String, branch: String?, sha: String?): RunSummary? {
        val branchFlag = if (!branch.isNullOrBlank() && safeRefRe.matches(branch)) " --branch '$branch'" else ""
        val cmd = "gh run list --repo '$repo'$branchFlag --limit 5 " +
            "--json databaseId,workflowName,displayTitle,headBranch,headSha,status,conclusion,url,createdAt,updatedAt"
        val res = runCatching { GitHubManager.runGh(cmd, timeoutSeconds = 15) }.getOrNull() ?: return null
        if (res.exitCode != 0) return null
        val raw = res.output.trim()
        if (!raw.startsWith("[")) return null
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        if (arr.length() == 0) return null

        // When targetSha is known, strictly wait for that commit's run (never flash an older run's result!)
        val picked: JSONObject? = if (!sha.isNullOrBlank()) {
            (0 until arr.length())
                .asSequence()
                .mapNotNull { arr.optJSONObject(it) }
                .firstOrNull { it.optString("headSha").startsWith(sha, ignoreCase = true) }
        } else {
            arr.optJSONObject(0)
        }
        val obj = picked ?: return null
        return RunSummary(
            runId = obj.optLong("databaseId").takeIf { it > 0L },
            workflowName = obj.optString("workflowName"),
            displayTitle = obj.optString("displayTitle"),
            headBranch = obj.optString("headBranch"),
            headSha = obj.optString("headSha"),
            status = obj.optString("status"),
            conclusion = obj.optString("conclusion"),
            url = obj.optString("url"),
            createdAtMs = parseIsoTime(obj.optString("createdAt")),
            updatedAtMs = parseIsoTime(obj.optString("updatedAt"))
        )
    }

    private suspend fun fetchRunJobs(repo: String, runId: Long): List<JobInfo> {
        val res = runCatching {
            GitHubManager.runGh("gh run view $runId --repo '$repo' --json jobs", timeoutSeconds = 15)
        }.getOrNull() ?: return emptyList()
        if (res.exitCode != 0) return emptyList()
        val raw = res.output.trim()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("jobs") ?: return emptyList()
        val out = ArrayList<JobInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.optJSONObject(i) ?: continue
            val start = parseIsoTime(j.optString("startedAt"))
            val end = parseIsoTime(j.optString("completedAt"))
            val dur = if (start > 0L && end >= start) (end - start) / 1000L else null
            var activeStep: String? = null
            var failedStep: String? = null
            val stepsArr = j.optJSONArray("steps")
            if (stepsArr != null) {
                for (s in 0 until stepsArr.length()) {
                    val st = stepsArr.optJSONObject(s) ?: continue
                    val stName = st.optString("name").trim()
                    if (stName.isEmpty()) continue
                    val stStatus = st.optString("status").lowercase()
                    val stConc = st.optString("conclusion").lowercase()
                    if (activeStep == null && stStatus == "in_progress") {
                        activeStep = stName
                    }
                    if (failedStep == null && stStatus == "completed" &&
                        stConc.isNotEmpty() && stConc != "success" && stConc != "skipped" && stConc != "neutral"
                    ) {
                        failedStep = stName
                    }
                }
            }
            out.add(
                JobInfo(
                    name = j.optString("name").ifBlank { "Job" },
                    status = j.optString("status"),
                    conclusion = j.optString("conclusion"),
                    durationSec = dur,
                    activeStep = activeStep,
                    failedStep = failedStep
                )
            )
        }
        return out
    }

    private fun toPhase(status: String, conclusion: String): Phase = when (status.lowercase()) {
        "queued", "waiting", "pending", "requested" -> Phase.QUEUED
        "in_progress" -> Phase.IN_PROGRESS
        "completed" -> when (conclusion.lowercase()) {
            "success", "neutral", "skipped" -> Phase.PASSED
            "cancelled", "stale" -> Phase.CANCELLED
            else -> Phase.FAILED
        }
        else -> Phase.CHECKING
    }

    private fun parseIsoTime(iso: String): Long {
        if (iso.isBlank()) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(iso.replace(Regex("""\.\d+Z$"""), "Z"))?.time ?: 0L
        }.getOrDefault(0L)
    }
}
