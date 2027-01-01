package dev.agentx.data.github

import android.content.Context
import android.content.SharedPreferences
import dev.agentx.domain.model.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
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
 * Watches GitHub Actions runs linked to an assistant reply:
 * 1) `gh run watch <id>` tool calls (parses live stdout directly + polls exact run ID)
 * 2) `github.com/<owner>/<repo>/actions/runs/<id>` URLs in reply text or tool output
 * 3) `git push` tool calls (SHA-matched fallback)
 * Rendered right above AssistantMessageFooter so it never gets buried in collapsed tool groups.
 */
object GitHubActionsPushWatcher {

    enum class Phase { IDLE, CHECKING, QUEUED, IN_PROGRESS, PASSED, FAILED, CANCELLED, NO_RUN, INACTIVE_WORKFLOW, UNAVAILABLE }

    data class StepInfo(
        val name: String,
        val status: String,
        val conclusion: String
    )

    data class JobInfo(
        val name: String,
        val status: String,
        val conclusion: String,
        val durationSec: Long?,
        val activeStep: String? = null,
        val failedStep: String? = null,
        val steps: List<StepInfo> = emptyList()
    )

    data class CiTarget(
        val key: String,
        val runId: Long? = null,
        val repo: String? = null,
        val command: String = "",
        val output: String = "",
        val watchOutput: String? = null,
        val messageCreatedAtMs: Long = 0L,
        val messageId: String = ""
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
        val ownerMsgId: String? = null,
        val failureLog: String? = null,
        val failureLogLoading: Boolean = false,
        val rerunning: Boolean = false,
        val cancelling: Boolean = false,
        val message: String? = null
    ) {
        val isActive: Boolean
            get() = phase == Phase.CHECKING || phase == Phase.QUEUED || phase == Phase.IN_PROGRESS
        val isTerminal: Boolean
            get() = phase == Phase.PASSED || phase == Phase.FAILED || phase == Phase.CANCELLED ||
                phase == Phase.NO_RUN || phase == Phase.INACTIVE_WORKFLOW || phase == Phase.UNAVAILABLE
        val allSteps: List<StepInfo>
            get() = jobs.flatMap { it.steps }
        val completedStepCount: Int
            get() = allSteps.count { it.status.equals("completed", ignoreCase = true) }
        val stepProgress: Float
            get() = if (allSteps.isEmpty()) 0f else (completedStepCount.toFloat() / allSteps.size.toFloat()).coerceIn(0f, 1f)
    }

    private const val PREFS_NAME = "agentx_ci_cache"
    private const val MAX_CACHED_RUNS = 120
    private const val STALE_REPLY_MS = 60L * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val states = ConcurrentHashMap<String, MutableStateFlow<PushCiState>>()
    private val lastOwnerMsgId = ConcurrentHashMap<String, String>()
    private val jobs = ConcurrentHashMap<String, Job>()
    private val _sheetOpen = MutableStateFlow(false)
    val sheetOpen: StateFlow<Boolean> = _sheetOpen.asStateFlow()
    private val _activeSheetTarget = MutableStateFlow<CiTarget?>(null)
    val activeSheetTarget: StateFlow<CiTarget?> = _activeSheetTarget.asStateFlow()
    private val _activeRunningTarget = MutableStateFlow<CiTarget?>(null)
    val activeRunningTarget: StateFlow<CiTarget?> = _activeRunningTarget.asStateFlow()
    private val activeRunningMap = ConcurrentHashMap<String, CiTarget>()
    private val _activeRunningTargets = MutableStateFlow<List<CiTarget>>(emptyList())
    /** All currently active CI targets across chats so one run never wipes another chat's pill. */
    val activeRunningTargets: StateFlow<List<CiTarget>> = _activeRunningTargets.asStateFlow()
    private val _recentFinishedTargets = MutableStateFlow<Map<String, CiTarget>>(emptyMap())
    /** Recently finished runs that haven't been seen inline or opened yet (cleared on tap/display). */
    val recentFinishedTargets: StateFlow<Map<String, CiTarget>> = _recentFinishedTargets.asStateFlow()

    fun markSeen(key: String) {
        if (key in _recentFinishedTargets.value) {
            _recentFinishedTargets.value = _recentFinishedTargets.value - key
        }
    }
    @Volatile private var prefs: SharedPreferences? = null

    fun setSheetOpen(open: Boolean) {
        _sheetOpen.value = open
        if (!open) _activeSheetTarget.value = null
    }

    fun openSheet(target: CiTarget) {
        markSeen(target.key)
        _activeSheetTarget.value = target
        _sheetOpen.value = true
    }

    /** Opens the real-blur in-window phases sheet for an AI-generated mock CI run (never cached to disk). */
    fun openMockSheet(key: String, mockState: PushCiState) {
        val flow = states.getOrPut(key) { MutableStateFlow(mockState) }
        flow.value = mockState
        val target = CiTarget(key = key, runId = mockState.runId, repo = mockState.repo)
        _activeSheetTarget.value = target
        _sheetOpen.value = true
    }

    fun closeSheet() {
        _activeSheetTarget.value = null
        _sheetOpen.value = false
    }

    private fun updateRunningTracker(target: CiTarget, state: PushCiState) {
        if (state.isActive) {
            activeRunningMap[target.key] = target
            _activeRunningTargets.value = activeRunningMap.values.toList()
            _activeRunningTarget.value = target
            markSeen(target.key)
        } else {
            val wasActive = activeRunningMap.remove(target.key) != null
            _activeRunningTargets.value = activeRunningMap.values.toList()
            if (_activeRunningTarget.value?.key == target.key) {
                _activeRunningTarget.value = activeRunningMap.values.lastOrNull()
            }
            if (wasActive && (state.phase == Phase.PASSED || state.phase == Phase.FAILED || state.phase == Phase.CANCELLED)) {
                _recentFinishedTargets.value = _recentFinishedTargets.value + (target.key to target)
                if (state.phase == Phase.PASSED) {
                    dev.agentx.data.missions.MissionHallStore.onCiPassed(target.repo ?: target.key)
                }
            }
        }
    }

    /** Loads cached completed CI run results so old chats never re-hit GitHub after an app restart. */
    fun init(context: Context) {
        GitHubManager.init(context)
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = p
            p.all.forEach { (k, v) ->
                val raw = v as? String ?: return@forEach
                decodeState(raw)?.let { saved ->
                    states.putIfAbsent(k, MutableStateFlow(saved))
                }
            }
        }
    }

    private fun saveIfTerminal(key: String, state: PushCiState) {
        if (state.phase != Phase.PASSED && state.phase != Phase.FAILED && state.phase != Phase.CANCELLED) return
        val sealed = if (state.ownerMsgId.isNullOrBlank()) {
            state.copy(ownerMsgId = lastOwnerMsgId[key])
        } else state
        val p = prefs ?: return
        runCatching {
            val encoded = encodeState(sealed)
            val editor = p.edit().putString(key, encoded)
            // Keep cache bounded
            if (p.all.size > MAX_CACHED_RUNS) {
                p.all.keys.take(p.all.size - MAX_CACHED_RUNS).forEach { editor.remove(it) }
            }
            editor.apply()
        }
    }

    /** True when this reply should display the CI card (any reply while active; only the sealed last reply once done). */
    fun shouldDisplayForMessage(state: PushCiState, messageId: String): Boolean {
        if (state.phase == Phase.IDLE || state.phase == Phase.NO_RUN || state.phase == Phase.UNAVAILABLE) return false
        if (state.isTerminal && !state.ownerMsgId.isNullOrBlank() && messageId.isNotBlank() && state.ownerMsgId != messageId) {
            return false
        }
        return true
    }

    private fun encodeState(s: PushCiState): String {
        val jobsArr = JSONArray()
        for (j in s.jobs) {
            val stepsArr = JSONArray()
            for (st in j.steps) {
                stepsArr.put(
                    JSONObject()
                        .put("name", st.name)
                        .put("status", st.status)
                        .put("conclusion", st.conclusion)
                )
            }
            jobsArr.put(
                JSONObject()
                    .put("name", j.name)
                    .put("status", j.status)
                    .put("conclusion", j.conclusion)
                    .put("durationSec", j.durationSec ?: -1L)
                    .put("activeStep", j.activeStep ?: "")
                    .put("failedStep", j.failedStep ?: "")
                    .put("steps", stepsArr)
            )
        }
        return JSONObject()
            .put("phase", s.phase.name)
            .put("repo", s.repo ?: "")
            .put("branch", s.branch ?: "")
            .put("runId", s.runId ?: -1L)
            .put("workflowName", s.workflowName)
            .put("displayTitle", s.displayTitle)
            .put("headSha", s.headSha)
            .put("url", s.url)
            .put("createdAtMs", s.createdAtMs)
            .put("updatedAtMs", s.updatedAtMs)
            .put("failedStepName", s.failedStepName ?: "")
            .put("ownerMsgId", s.ownerMsgId ?: "")
            .put("jobs", jobsArr)
            .toString()
    }

    private fun decodeState(raw: String): PushCiState? = runCatching {
        val o = JSONObject(raw)
        val phase = Phase.valueOf(o.optString("phase", Phase.IDLE.name))
        val jobsList = mutableListOf<JobInfo>()
        val ja = o.optJSONArray("jobs")
        if (ja != null) {
            for (i in 0 until ja.length()) {
                val jo = ja.optJSONObject(i) ?: continue
                val stepList = mutableListOf<StepInfo>()
                val sa = jo.optJSONArray("steps")
                if (sa != null) {
                    for (si in 0 until sa.length()) {
                        val so = sa.optJSONObject(si) ?: continue
                        val sName = so.optString("name").trim()
                        if (sName.isNotEmpty()) {
                            stepList.add(
                                StepInfo(
                                    name = sName,
                                    status = so.optString("status"),
                                    conclusion = so.optString("conclusion")
                                )
                            )
                        }
                    }
                }
                jobsList.add(
                    JobInfo(
                        name = jo.optString("name"),
                        status = jo.optString("status"),
                        conclusion = jo.optString("conclusion"),
                        durationSec = jo.optLong("durationSec", -1L).takeIf { it >= 0L },
                        activeStep = jo.optString("activeStep").ifBlank { null },
                        failedStep = jo.optString("failedStep").ifBlank { null },
                        steps = stepList
                    )
                )
            }
        }
        PushCiState(
            phase = phase,
            repo = o.optString("repo").ifBlank { null },
            branch = o.optString("branch").ifBlank { null },
            runId = o.optLong("runId", -1L).takeIf { it > 0L },
            workflowName = o.optString("workflowName"),
            displayTitle = o.optString("displayTitle"),
            headSha = o.optString("headSha"),
            url = o.optString("url"),
            createdAtMs = o.optLong("createdAtMs", 0L),
            updatedAtMs = o.optLong("updatedAtMs", 0L),
            failedStepName = o.optString("failedStepName").ifBlank { null },
            ownerMsgId = o.optString("ownerMsgId").ifBlank { null },
            jobs = jobsList
        )
    }.getOrNull()

    private val segmentSplitRe = Regex("""(?:&&|\|\||[;\n])""")
    private val gitPushSegRe = Regex("""^\s*(?:cd\s+[^;&|\n]+&&\s*)?git(?:\s+-C\s+\S+)?\s+push\b(.*)$""")
    private val dryRunOrHelpFlagRe = Regex("""(?:\s|^)(?:--dry-run|-n|--help|-h)(?:\s|$)""")
    private val ghWatchRe = Regex("""\bgh\s+run\s+watch\s+(\d+)\b""")
    private val ghRepoFlagRe = Regex("""(?:-R|--repo)(?:=|\s+)['"]?([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)['"]?""")
    private val actionsUrlRe = Regex("""https?://github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)/actions/runs/(\d+)""")
    private val githubRemoteRe = Regex("""(?:github\.com[:/])([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+?)(?:\.git)?(?:\s|$|['"])""")
    private val pushRefRe = Regex("""\+?([0-9a-f]{7,40})\.{2,3}([0-9a-f]{7,40})\s+\S+\s*->\s*(\S+)""")
    private val pushNewBranchRe = Regex("""\[new branch\]\s+\S+\s*->\s*(\S+)""")
    private val commitShaRe = Regex("""\[[^\s\]]+\s+([0-9a-f]{7,40})\]""")
    private val cdDirRe = Regex("""\bcd\s+(['"]?)([^;&|\n'"]+)\1""")
    private val gitDirRe = Regex("""git\s+-C\s+(['"]?)([^;&|\n'"]+)\1""")
    private val safeRepoRe = Regex("""^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$""")
    private val safeRefRe = Regex("""^[A-Za-z0-9._/\-]+$""")

    private val watchCompletedRe = Regex("""completed with '([a-zA-Z_]+)'""", RegexOption.IGNORE_CASE)
    private val watchJobDoneRe = Regex("""^\s*([✓X×])\s+(.+?)\s+in\s+([0-9hms ]+?)(?:\s+\(ID\s+\d+\))?\s*$""")
    private val watchActiveStepRe = Regex("""^\s*\*\s+(.+?)\s*$""")

    /** Extracts the best CI tracking target from an assistant reply (priority: gh watch -> URL -> git push). */
    fun extractFromReply(message: ChatMessage): CiTarget? {
        val calls = message.toolCalls

        // 1) Prefer explicit `gh run watch <id>` tool call (most accurate: live stdout + exact run ID)
        for (tc in calls.asReversed()) {
            val m = ghWatchRe.find(tc.command) ?: continue
            val runId = m.groupValues[1].toLongOrNull() ?: continue
            val repo = ghRepoFlagRe.find(tc.command)?.groupValues?.getOrNull(1)
                ?: actionsUrlRe.find(tc.output)?.groupValues?.getOrNull(1)
                ?: actionsUrlRe.find(message.content)?.groupValues?.getOrNull(1)
                ?: parseRepo(tc.output)
            return CiTarget(
                key = "run_${repo ?: "auto"}_$runId",
                runId = runId,
                repo = repo,
                command = tc.command,
                output = tc.output,
                watchOutput = tc.output.takeIf { it.isNotBlank() },
                messageCreatedAtMs = message.createdAt,
                messageId = message.id
            )
        }

        // 2) Next: GitHub Actions run URL in reply text or any tool output
        val urlMatch = actionsUrlRe.findAll(message.content).lastOrNull()
            ?: calls.asReversed().firstNotNullOfOrNull { actionsUrlRe.findAll(it.output).lastOrNull() }
        if (urlMatch != null) {
            val repo = urlMatch.groupValues[1].takeIf { safeRepoRe.matches(it) }
            val runId = urlMatch.groupValues[2].toLongOrNull()
            if (repo != null && runId != null) {
                return CiTarget(
                    key = "run_${repo}_$runId",
                    runId = runId,
                    repo = repo,
                    messageCreatedAtMs = message.createdAt,
                    messageId = message.id
                )
            }
        }

        // 3) Fallback: finished successful `git push` tool call
        for (tc in calls.asReversed()) {
            if (tc.output.isNotBlank() && isEligiblePush(tc.command, tc.output, tc.exitCode)) {
                return CiTarget(
                    key = "push_${tc.id.ifBlank { "${message.id}_${tc.stepIndex ?: 0}" }}",
                    command = tc.command,
                    output = tc.output,
                    messageCreatedAtMs = message.createdAt,
                    messageId = message.id
                )
            }
        }
        return null
    }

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
        for (seg in command.split(segmentSplitRe)) {
            val m = gitPushSegRe.find(seg)
            if (m != null) return m.groupValues[1]
        }
        return null
    }

    fun stateFlow(key: String): StateFlow<PushCiState> =
        states.getOrPut(key) { MutableStateFlow(PushCiState()) }.asStateFlow()

    /** Parses `gh run watch` stdout lines into an immediate UI snapshot. */
    fun parseGhWatchOutput(watchOutput: String, runId: Long, repo: String?): PushCiState? {
        if (watchOutput.isBlank()) return null
        val completed = watchCompletedRe.find(watchOutput)?.groupValues?.getOrNull(1)?.lowercase()
        val phase = when (completed) {
            "success", "neutral", "skipped" -> Phase.PASSED
            "cancelled", "stale" -> Phase.CANCELLED
            null -> if (watchOutput.contains("Refreshing run status", ignoreCase = true) || watchOutput.contains("JOBS")) {
                Phase.IN_PROGRESS
            } else null
            else -> Phase.FAILED
        } ?: return null

        val parsedJobs = mutableListOf<JobInfo>()
        var latestStep: String? = null
        var failedStep: String? = null
        for (line in watchOutput.lines()) {
            watchJobDoneRe.matchEntire(line)?.let { jm ->
                val ok = jm.groupValues[1] == "✓"
                val name = jm.groupValues[2].trim()
                if (parsedJobs.none { it.name == name }) {
                    parsedJobs.add(
                        JobInfo(
                            name = name,
                            status = "completed",
                            conclusion = if (ok) "success" else "failure",
                            durationSec = parseCompactDuration(jm.groupValues[3])
                        )
                    )
                }
            }
            watchActiveStepRe.matchEntire(line)?.let { sm ->
                val s = sm.groupValues[1].trim()
                if (s.isNotEmpty() && !s.startsWith("main ") && !s.contains("·")) {
                    latestStep = s
                }
            }
            if (line.trimStart().startsWith("X ") && failedStep == null && !line.contains(" in ")) {
                failedStep = line.trimStart().removePrefix("X ").trim()
            }
        }
        val url = if (repo != null) "https://github.com/$repo/actions/runs/$runId" else ""
        return PushCiState(
            phase = phase,
            repo = repo,
            runId = runId,
            url = url,
            jobs = parsedJobs,
            activeStepName = if (phase == Phase.IN_PROGRESS) latestStep else null,
            failedStepName = if (phase == Phase.FAILED) failedStep else null
        )
    }

    fun ensureWatchingTarget(target: CiTarget, workspacePath: String?) {
        val flow = states.getOrPut(target.key) { MutableStateFlow(PushCiState()) }

        // Already finished (from disk cache, earlier poll, or completed watch): NEVER re-poll!
        if (flow.value.isTerminal && flow.value.phase != Phase.IDLE) return

        // Track the last reply showing this active run so we can seal completion to it
        if (target.messageId.isNotBlank()) {
            lastOwnerMsgId[target.key] = target.messageId
        }

        // Always update snapshot from `gh run watch` stdout when present
        if (target.runId != null && !target.watchOutput.isNullOrBlank()) {
            parseGhWatchOutput(target.watchOutput, target.runId, target.repo)?.let { snap ->
                val cur = flow.value
                if (!(cur.isTerminal && snap.isActive)) {
                    val owner = if (snap.isTerminal) {
                        cur.ownerMsgId ?: lastOwnerMsgId[target.key] ?: target.messageId.ifBlank { null }
                    } else null
                    val merged = snap.copy(
                        branch = cur.branch ?: snap.branch,
                        headSha = cur.headSha.ifBlank { snap.headSha },
                        workflowName = cur.workflowName.ifBlank { snap.workflowName },
                        createdAtMs = if (cur.createdAtMs > 0L) cur.createdAtMs else snap.createdAtMs,
                        updatedAtMs = if (cur.updatedAtMs > 0L) cur.updatedAtMs else snap.updatedAtMs,
                        url = cur.url.ifBlank { snap.url },
                        jobs = if (cur.jobs.isNotEmpty() && cur.jobs.size >= snap.jobs.size) cur.jobs else snap.jobs,
                        ownerMsgId = owner
                    )
                    flow.value = merged
                    updateRunningTracker(target, merged)
                    saveIfTerminal(target.key, merged)
                }
            }
        }

        // Stop immediately if `gh run watch` already reported a final state (zero API calls!)
        if (flow.value.isTerminal && flow.value.phase != Phase.IDLE) return

        // Do not auto-poll stale old replies (>1 hour old) with no cached result; user can still tap Check/Refresh.
        val isStale = target.messageCreatedAtMs > 0L &&
            (System.currentTimeMillis() - target.messageCreatedAtMs) > STALE_REPLY_MS
        if (isStale) return

        if (jobs[target.key]?.isActive == true) return
        startWatchTarget(target, workspacePath, force = false)
    }

    fun refreshTarget(target: CiTarget, workspacePath: String?) {
        jobs.remove(target.key)?.cancel()
        startWatchTarget(target, workspacePath, force = true)
    }

    fun fetchFailureLog(target: CiTarget) {
        val flow = states.getOrPut(target.key) { MutableStateFlow(PushCiState()) }
        val cur = flow.value
        val repo = cur.repo ?: target.repo ?: return
        val runId = cur.runId ?: target.runId ?: return
        if (!safeRepoRe.matches(repo) || cur.failureLogLoading || !cur.failureLog.isNullOrBlank()) return
        scope.launch {
            flow.value = flow.value.copy(failureLogLoading = true)
            val res = runCatching {
                GitHubManager.runGh("gh run view $runId --repo '$repo' --log-failed", timeoutSeconds = 20)
            }.getOrNull()
            val snippet = if (res != null && res.exitCode == 0 && res.output.isNotBlank()) {
                extractErrorLines(res.output)
            } else {
                res?.output?.trim()?.takeLast(600)?.takeIf { it.isNotBlank() }
                    ?: "Could not load failure log."
            }
            flow.value = flow.value.copy(failureLog = snippet, failureLogLoading = false)
        }
    }

    private fun extractErrorLines(raw: String): String {
        val lines = raw.lines()
            .map { it.substringAfter('\t').substringAfter('\t').trim() }
            .filter { it.isNotBlank() }
            .map { it.replace(Regex("""^\d{4}-\d{2}-\d{2}T[0-9:.]+Z\s*"""), "") }
        val errMatches = lines.filter { l ->
            l.contains("e: ", ignoreCase = false) ||
                l.contains("ERROR", ignoreCase = true) ||
                l.contains("FAILURE:", ignoreCase = true) ||
                l.contains("What went wrong", ignoreCase = true) ||
                l.contains("FAILED", ignoreCase = false) ||
                l.contains("Exception", ignoreCase = false)
        }
        val picked = if (errMatches.isNotEmpty()) errMatches.takeLast(16) else lines.takeLast(18)
        return picked.joinToString("\n").takeLast(1400)
    }

    fun cancelRunTarget(target: CiTarget) {
        val flow = states.getOrPut(target.key) { MutableStateFlow(PushCiState()) }
        val cur = flow.value
        val repo = cur.repo ?: target.repo ?: return
        val runId = cur.runId ?: target.runId ?: return
        if (!safeRepoRe.matches(repo) || cur.cancelling) return
        jobs.remove(target.key)?.cancel()
        val job = scope.launch {
            flow.value = cur.copy(cancelling = true, message = null)
            val res = runCatching {
                GitHubManager.runGh("gh run cancel $runId --repo '$repo'", timeoutSeconds = 20)
            }.onFailure { err ->
                flow.value = cur.copy(cancelling = false, message = "Cancel failed: ${err.message ?: err.javaClass.simpleName}")
                return@launch
            }.getOrNull()
            if (res == null || res.exitCode != 0) {
                val detail = res?.output?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
                flow.value = cur.copy(cancelling = false, message = detail ?: "Could not cancel run")
                return@launch
            }
            val cancelled = cur.copy(phase = Phase.CANCELLED, cancelling = false, message = null)
            flow.value = cancelled
            updateRunningTracker(target, cancelled)
            saveIfTerminal(target.key, cancelled)
        }
        jobs[target.key] = job
    }

    fun rerunFailedTarget(target: CiTarget, workspacePath: String?) {
        val flow = states.getOrPut(target.key) { MutableStateFlow(PushCiState()) }
        val cur = flow.value
        val repo = cur.repo ?: target.repo ?: return
        val runId = cur.runId ?: target.runId ?: return
        if (!safeRepoRe.matches(repo) || cur.rerunning) return
        jobs.remove(target.key)?.cancel()
        val job = scope.launch {
            flow.value = cur.copy(rerunning = true, message = null)
            val res = runCatching {
                GitHubManager.runGh("gh run rerun $runId --failed --repo '$repo'", timeoutSeconds = 20)
            }.getOrNull()
            if (res == null || res.exitCode != 0) {
                flow.value = cur.copy(rerunning = false, message = "Failed to re-run workflow")
                return@launch
            }
            flow.value = cur.copy(phase = Phase.QUEUED, rerunning = false, message = null)
            delay(2_500L)
            pollByRunId(target.key, flow, repo, cur.runId ?: runId)
        }
        jobs[target.key] = job
    }

    private fun startWatchTarget(target: CiTarget, workspacePath: String?, force: Boolean) {
        val flow = states.getOrPut(target.key) { MutableStateFlow(PushCiState()) }
        val job = scope.launch {
            // Fast path: exact runId known (from `gh run watch` or Actions URL)
            if (target.runId != null) {
                val repo = target.repo ?: resolveRemoteRepo(target.command, workspacePath)
                if (repo == null || !safeRepoRe.matches(repo)) {
                    if (flow.value.phase == Phase.IDLE) {
                        flow.value = PushCiState(phase = Phase.UNAVAILABLE, message = "Could not detect GitHub repo")
                    }
                    return@launch
                }
                if (flow.value.phase == Phase.IDLE) {
                    flow.value = PushCiState(
                        phase = Phase.CHECKING,
                        repo = repo,
                        runId = target.runId,
                        url = "https://github.com/$repo/actions/runs/${target.runId}"
                    )
                }
                pollByRunId(target.key, flow, repo, target.runId)
                return@launch
            }

            // Fallback path: watch triggered by `git push`
            flow.value = flow.value.copy(phase = Phase.CHECKING, message = null, rerunning = false)
            val pushMatch = pushRefRe.find(target.output)
            val newBranchMatch = if (pushMatch == null) pushNewBranchRe.find(target.output) else null
            val targetSha = pushMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
                ?: commitShaRe.find(target.output)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            val targetBranch = (pushMatch?.groupValues?.getOrNull(3)
                ?: newBranchMatch?.groupValues?.getOrNull(1))
                ?.takeIf { safeRefRe.matches(it) }

            val repo = parseRepo(target.output)
                ?: parseRepo(target.command)
                ?: resolveRemoteRepo(target.command, workspacePath)

            if (repo == null || !safeRepoRe.matches(repo)) {
                flow.value = PushCiState(phase = Phase.UNAVAILABLE, message = "Could not detect GitHub repo")
                return@launch
            }
            flow.value = flow.value.copy(repo = repo, branch = targetBranch)
            if (!force) delay(2_500L)
            pollByPush(target.key, flow, repo, targetBranch, targetSha)
        }
        jobs[target.key] = job
    }

    private suspend fun pollByRunId(key: String, flow: MutableStateFlow<PushCiState>, repo: String, runId: Long) {
        val deadlineMs = System.currentTimeMillis() + 45L * 60_000L
        while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadlineMs) {
            val res = runCatching {
                GitHubManager.runGh(
                    "gh run view $runId --repo '$repo' --json databaseId,workflowName,displayTitle,headBranch,headSha,status,conclusion,url,createdAt,updatedAt,jobs",
                    timeoutSeconds = 15
                )
            }.onFailure { err ->
                val cur = flow.value
                if (cur.allSteps.isEmpty()) {
                    flow.value = cur.copy(message = "CI poll error: ${err.message ?: err.javaClass.simpleName}")
                }
            }.getOrNull()
            if (res != null && res.exitCode == 0 && res.output.trim().startsWith("{")) {
                val obj = runCatching { JSONObject(res.output.trim()) }.getOrNull()
                if (obj != null) {
                    val phase = toPhase(obj.optString("status"), obj.optString("conclusion"))
                    val jobList = parseJobsArray(obj.optJSONArray("jobs"))
                    val isDone = phase == Phase.PASSED || phase == Phase.FAILED || phase == Phase.CANCELLED
                    val next = PushCiState(
                        phase = phase,
                        repo = repo,
                        branch = obj.optString("headBranch").ifBlank { null },
                        runId = runId,
                        workflowName = obj.optString("workflowName"),
                        displayTitle = obj.optString("displayTitle"),
                        headSha = obj.optString("headSha"),
                        url = obj.optString("url").ifBlank { "https://github.com/$repo/actions/runs/$runId" },
                        createdAtMs = parseIsoTime(obj.optString("createdAt")),
                        updatedAtMs = parseIsoTime(obj.optString("updatedAt")),
                        jobs = jobList,
                        activeStepName = jobList.firstNotNullOfOrNull { it.activeStep },
                        failedStepName = jobList.firstNotNullOfOrNull { it.failedStep },
                        ownerMsgId = if (isDone) flow.value.ownerMsgId ?: lastOwnerMsgId[key] else null
                    )
                    flow.value = next
                    updateRunningTracker(CiTarget(key = key, runId = runId, repo = repo), next)
                    if (isDone) {
                        saveIfTerminal(key, next)
                        return
                    }
                }
            }
            delay(3_000L)
        }
    }

    private suspend fun pollByPush(
        key: String,
        flow: MutableStateFlow<PushCiState>,
        repo: String,
        targetBranch: String?,
        targetSha: String?
    ) {
        var missingTries = 0
        val maxMissingTries = if (!targetSha.isNullOrBlank()) 7 else 3
        val deadlineMs = System.currentTimeMillis() + 45L * 60_000L
        while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadlineMs) {
            val run = fetchLatestRun(repo, targetBranch, targetSha)
            if (run == null) {
                missingTries++
                if (missingTries >= maxMissingTries) {
                    val activeCheck = hasActiveWorkflow(repo)
                    flow.value = flow.value.copy(
                        phase = if (activeCheck == false) Phase.INACTIVE_WORKFLOW else Phase.NO_RUN,
                        repo = repo,
                        branch = targetBranch,
                        message = if (activeCheck == false) "Not active workflow" else "No GitHub Actions run found"
                    )
                    return
                }
                delay(3_000L)
                continue
            }
            if (run.runId != null) {
                pollByRunId(key, flow, repo, run.runId)
                return
            }
            delay(3_000L)
        }
    }

    /** Returns true if the repo has at least one active GitHub Actions workflow, false if none are active, null on error. */
    private suspend fun hasActiveWorkflow(repo: String): Boolean? {
        val res = runCatching {
            GitHubManager.runGh("gh workflow list --repo '$repo' --all --json state", timeoutSeconds = 12)
        }.getOrNull() ?: return null
        if (res.exitCode != 0) return null
        val raw = res.output.trim()
        if (!raw.startsWith("[")) return null
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        if (arr.length() == 0) return false
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optString("state").equals("active", ignoreCase = true)) return true
        }
        return false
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

    private data class RunSummary(val runId: Long?)

    private suspend fun fetchLatestRun(repo: String, branch: String?, sha: String?): RunSummary? {
        val branchFlag = if (!branch.isNullOrBlank() && safeRefRe.matches(branch)) " --branch '$branch'" else ""
        val cmd = "gh run list --repo '$repo'$branchFlag --limit 5 --json databaseId,headSha"
        val res = runCatching { GitHubManager.runGh(cmd, timeoutSeconds = 15) }.getOrNull() ?: return null
        if (res.exitCode != 0) return null
        val raw = res.output.trim()
        if (!raw.startsWith("[")) return null
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
        if (arr.length() == 0) return null
        val picked: JSONObject? = if (!sha.isNullOrBlank()) {
            (0 until arr.length()).asSequence()
                .mapNotNull { arr.optJSONObject(it) }
                .firstOrNull { it.optString("headSha").startsWith(sha, ignoreCase = true) }
        } else arr.optJSONObject(0)
        val obj = picked ?: return null
        return RunSummary(runId = obj.optLong("databaseId").takeIf { it > 0L })
    }

    private fun parseJobsArray(arr: JSONArray?): List<JobInfo> {
        if (arr == null) return emptyList()
        val out = ArrayList<JobInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.optJSONObject(i) ?: continue
            val start = parseIsoTime(j.optString("startedAt"))
            val end = parseIsoTime(j.optString("completedAt"))
            val dur = if (start > 0L && end >= start) (end - start) / 1000L else null
            var activeStep: String? = null
            var failedStep: String? = null
            val stepList = mutableListOf<StepInfo>()
            val stepsArr = j.optJSONArray("steps")
            if (stepsArr != null) {
                for (s in 0 until stepsArr.length()) {
                    val st = stepsArr.optJSONObject(s) ?: continue
                    val stName = st.optString("name").trim()
                    if (stName.isEmpty()) continue
                    val stStatus = st.optString("status").lowercase()
                    val stConc = st.optString("conclusion").lowercase()
                    stepList.add(StepInfo(name = stName, status = stStatus, conclusion = stConc))
                    if (activeStep == null && stStatus == "in_progress") activeStep = stName
                    if (failedStep == null && stStatus == "completed" &&
                        stConc.isNotEmpty() && stConc != "success" && stConc != "skipped" && stConc != "neutral"
                    ) failedStep = stName
                }
            }
            out.add(
                JobInfo(
                    name = j.optString("name").ifBlank { "Job" },
                    status = j.optString("status"),
                    conclusion = j.optString("conclusion"),
                    durationSec = dur,
                    activeStep = activeStep,
                    failedStep = failedStep,
                    steps = stepList
                )
            )
        }
        return out
    }

    private fun parseCompactDuration(raw: String): Long? {
        var total = 0L
        var found = false
        Regex("""(\d+)([hms])""").findAll(raw).forEach { m ->
            val v = m.groupValues[1].toLongOrNull() ?: return@forEach
            found = true
            total += when (m.groupValues[2]) {
                "h" -> v * 3600L
                "m" -> v * 60L
                else -> v
            }
        }
        return if (found) total else null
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
