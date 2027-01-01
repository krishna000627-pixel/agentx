package dev.agentx.data.missions

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import dev.agentx.data.attention.AttentionHub
import dev.agentx.data.remote.AgyHubClient
import dev.agentx.data.remote.services.AgyChatService
import dev.agentx.data.remote.services.AgyConversationService
import dev.agentx.domain.chat.TrajectoryEngine
import dev.agentx.domain.model.MessageRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Balanced daily Mission Hall mix:
 * 10 Core missions (4 Earning · 2 New Apps & Fun · 2 Automation · 2 Life Utility)
 * + 2 optional Surprise wildcard missions (12 total when enabled, 10 when disabled).
 */
enum class MissionCategory(
    val label: String,
    val sharePercent: Int,
    val rewardKind: String
) {
    EARNING("Earning", 35, "Launch Playbook"),
    NEW_APP("New Apps", 25, "MVP Blueprint"),
    AUTOMATION("Automation", 25, "Script Pack"),
    UTILITY("Utility", 15, "Workflow Kit"),
    SURPRISE("Surprise", 0, "Wildcard Perk")
}

/** Real in-app completion signal checked by auto-detection. */
enum class WorkCheckType(val label: String) {
    CI_GREEN("Green CI build"),
    BUCKET_BUILT("Bucket List batch"),
    PLAN_COMPLETE("Finished live plan"),
    PROJECT_FILE("New file or folder"),
    MANUAL("Manual check-off")
}

/** Distinct reward unlocked ONLY after the mission's Work is completed. */
enum class MissionRewardType(val label: String) {
    PLAYBOOK("Playbook"),
    BLUEPRINT("Blueprint"),
    SCRIPT_PACK("Script Pack"),
    BONUS_FREEZE("Streak Freeze"),
    BONUS_XP("Bonus XP"),
    FEATURE_UNLOCK("Hidden Feature")
}

enum class MissionStatus {
    DAILY,
    ACTIVE,
    READY_TO_CLAIM,
    CLAIMED
}

/** Registry entry for a hidden unlockable AgentX feature (stays hidden until earned, toggleable off anytime). */
@Immutable
data class HiddenFeatureEntry(
    val id: String,
    val title: String,
    val summary: String
)

@Immutable
data class BadgeEntry(
    val id: String,
    val title: String,
    val requirement: String
)

@Immutable
data class MissionItem(
    val id: String,
    val title: String,
    val pitch: String,
    val category: MissionCategory,
    val estimate: String,
    val xpReward: Int,
    // Work side (concrete task the user actually does)
    val workPrompt: String,
    val workGoal: String,
    val checkType: WorkCheckType = WorkCheckType.PLAN_COMPLETE,
    val checkHint: String = "Completes automatically when your linked chat finishes.",
    // Reward side (locked until Work is verified — genuinely distinct from Work)
    val rewardTitle: String,
    val rewardSummary: String,
    val rewardType: MissionRewardType = MissionRewardType.PLAYBOOK,
    val rewardPrompt: String = "",
    val bonusXp: Int = 0,
    val grantsFreeze: Boolean = false,
    val unlocksFeatureId: String? = null,
    // State & tracking
    val status: MissionStatus = MissionStatus.DAILY,
    val linkedChatId: String? = null,
    val acceptedAtMs: Long = 0L,
    val autoDetectedReason: String? = null,
    val bookmarked: Boolean = false,
    val dismissed: Boolean = false,
    val deliverable: String = "",
    val completedDate: String = ""
) {
    val isActive: Boolean get() = status == MissionStatus.ACTIVE || status == MissionStatus.READY_TO_CLAIM
    val isReadyToClaim: Boolean get() = status == MissionStatus.READY_TO_CLAIM
    val isClaimed: Boolean get() = status == MissionStatus.CLAIMED
    val totalXpOnClaim: Int get() = xpReward + bonusXp
}

@Immutable
data class MissionProgress(
    val xp: Int = 0,
    val streakDays: Int = 0,
    val streakFreezes: Int = 1,
    val streakFreezeUsedDate: String = "",
    val lastActiveDate: String = "",
    val lastCatalogDate: String = "",
    val activityDates: Set<String> = emptySet(),
    val showSurprise: Boolean = true,
    val unlockedFeatureIds: Set<String> = emptySet(),
    val disabledFeatureIds: Set<String> = emptySet(),
    val unlockedBadgeIds: Set<String> = emptySet(),
    val bucketItemsShipped: Int = 0
) {
    val level: Int get() = (xp / 250) + 1
    val xpInLevel: Int get() = xp % 250
    val xpForNext: Int get() = 250
    fun isFeatureUnlocked(id: String): Boolean = id in unlockedFeatureIds
    fun isFeatureEnabled(id: String): Boolean = id in unlockedFeatureIds && id !in disabledFeatureIds
    fun isBadgeUnlocked(id: String): Boolean = id in unlockedBadgeIds
}

object MissionHallStore {
    private const val PREFS = "agentx_mission_hall"
    private const val KEY_MISSIONS = "missions_json_v2"
    private const val KEY_PROGRESS = "progress_json_v2"
    private const val LEGACY_MISSIONS = "missions_json"
    private const val LEGACY_PROGRESS = "progress_json"

    /** Extensible registry of hidden unlockable perks (each has a clean On/Off toggle once unlocked). */
    val hiddenFeatureRegistry: List<HiddenFeatureEntry> = listOf(
        HiddenFeatureEntry(
            id = "surprise_wildcard_slots",
            title = "Wildcard Bonus Missions",
            summary = "Extra unexpected challenges with bonus XP and freeze refills."
        ),
        HiddenFeatureEntry(
            id = "surprise_custom_pitch",
            title = "Surprise Feature Pitch",
            summary = "Generates open-ended wild ideas for any app or AgentX upgrade."
        )
    )

    val badgeRegistry: List<BadgeEntry> = listOf(
        BadgeEntry("first_mission", "First Mission", "Accept your first mission"),
        BadgeEntry("first_reward", "First Reward", "Claim your first unlocked reward"),
        BadgeEntry("first_new_app", "App Starter", "Start a New Apps mission"),
        BadgeEntry("bucket_10", "10 Shipped", "Send 10 Bucket List items"),
        BadgeEntry("first_green_ci", "First Green CI", "Pass a GitHub CI build")
    )

    private fun unlockBadge(id: String) {
        val cur = _progress.value
        if (id in cur.unlockedBadgeIds) return
        _progress.value = cur.copy(unlockedBadgeIds = cur.unlockedBadgeIds + id)
        persistProgress()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var sp: SharedPreferences? = null

    private val _missions = MutableStateFlow<List<MissionItem>>(emptyList())
    val missions: StateFlow<List<MissionItem>> = _missions.asStateFlow()

    private val _progress = MutableStateFlow(MissionProgress())
    val progress: StateFlow<MissionProgress> = _progress.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _pendingLinkMissionId = MutableStateFlow<String?>(null)
    val pendingLinkMissionId: StateFlow<String?> = _pendingLinkMissionId.asStateFlow()

    private fun dateFormat() = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun todayStr(): String = dateFormat().format(Date())

    private fun daysAgoStr(days: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -days)
        return dateFormat().format(cal.time)
    }

    /** Returns the last 7 calendar days (oldest -> today) with activity flags for the consistency dot row. */
    fun last7DaysActivity(progress: MissionProgress = _progress.value): List<Pair<String, Boolean>> {
        val dayLabel = SimpleDateFormat("EEEEE", Locale.US)
        return (6 downTo 0).map { offset ->
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -offset)
            val key = dateFormat().format(cal.time)
            dayLabel.format(cal.time) to (key in progress.activityDates || key == progress.lastActiveDate)
        }
    }

    fun init(context: Context) {
        if (sp != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp = prefs
        val savedProgress = (prefs.getString(KEY_PROGRESS, null) ?: prefs.getString(LEGACY_PROGRESS, null))
            ?.let(::decodeProgress) ?: MissionProgress()
        _progress.value = savedProgress

        val savedMissions = (prefs.getString(KEY_MISSIONS, null) ?: prefs.getString(LEGACY_MISSIONS, null))
            ?.let(::decodeMissions).orEmpty()
        if (savedMissions.size >= 8) {
            _missions.value = savedMissions
        } else {
            val kept = savedMissions.filter { it.isActive || it.isClaimed || it.bookmarked }
            val keptIds = kept.map { it.id }.toSet()
            _missions.value = kept + fallbackDailyMissions(todayStr()).filter { it.id !in keptIds }
            persistMissions()
        }
    }

    fun ensureDailyCatalog(modelId: String = "") {
        val today = todayStr()
        if (_progress.value.lastCatalogDate == today || _isRefreshing.value) return
        refreshDaily(modelId = modelId, force = false)
    }

    /** Refreshes daily missions (10 core + 2 optional Surprise = 12 total) via 1 read-only call, with offline fallback. */
    fun refreshDaily(modelId: String = "", force: Boolean = true) {
        val today = todayStr()
        if (!force && _progress.value.lastCatalogDate == today) return
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        _error.value = null
        val includeSurprise = _progress.value.showSurprise
        scope.launch {
            val fresh = fetchDailyViaAgy(modelId, today, includeSurprise)
            val kept = _missions.value.filter { it.bookmarked || it.isActive || it.isClaimed }
            val keptIds = kept.map { it.id }.toSet()
            val generated = (fresh ?: fallbackDailyMissions(today))
                .filter { includeSurprise || it.category != MissionCategory.SURPRISE }
                .filter { it.id !in keptIds }
            _missions.value = kept + generated
            persistMissions()
            _progress.value = _progress.value.copy(lastCatalogDate = today)
            persistProgress()
            if (fresh == null && force) {
                _error.value = "Loaded curated offline missions."
            }
            _isRefreshing.value = false
        }
    }

    /** Generates one fresh open-ended "anything goes" Surprise mission on demand. */
    fun pitchNewSurpriseFeature(modelId: String = "", onReady: (MissionItem) -> Unit = {}) {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        _error.value = null
        scope.launch {
            val today = todayStr()
            val pitched = fetchSingleSurpriseViaAgy(modelId, today) ?: fallbackSurpriseMission(today)
            _missions.value = listOf(pitched) + _missions.value
            persistMissions()
            _isRefreshing.value = false
            withContext(Dispatchers.Main) { onReady(pitched) }
        }
    }

    private suspend fun fetchSingleSurpriseViaAgy(modelId: String, date: String): MissionItem? {
        val sideId = UUID.randomUUID().toString()
        AttentionHub.suppress(sideId)
        return try {
            val modelEnum = AgyHubClient.resolveModelEnum(modelId)
            val start = AgyChatService.instance.startCascade(
                cascadeId = sideId, modelEnum = modelEnum, planMode = true,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF"
            )
            if (start.isFailure) return null
            val prompt = """
Pitch 1 wild, creative, genuinely useful Surprise mission for a solo Android/Termux builder — literally ANYTHING unexpected (a fun AgentX feature, tiny offline mini-app, clever automation hack, UI toy, or creative side project).
Work and Reward MUST be completely different: Work = concrete thing to build/do; Reward = a different follow-up blueprint, launch playbook, or bonus perk.
Return strict JSON ONLY:
{"title":"...","pitch":"1 crisp sentence","estimate":"30 min","xp":75,"workGoal":"Concrete deliverable","workPrompt":"Detailed /plan starter prompt","checkType":"PLAN_COMPLETE|PROJECT_FILE|BUCKET_BUILT|CI_GREEN","rewardTitle":"Distinct reward title","rewardSummary":"1 short line explaining why it's different from the work","rewardType":"PLAYBOOK|BLUEPRINT|SCRIPT_PACK|BONUS_FREEZE|BONUS_XP|FEATURE_UNLOCK","rewardPrompt":"Different follow-up prompt unlocked after finishing"}
""".trimIndent()
            val sent = AgyChatService.instance.sendUserPrompt(
                cascadeId = sideId, text = prompt, modelEnum = modelEnum,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF",
                deliveryStrategy = exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                planMode = true
            )
            if (sent.isFailure) return null
            val reply = collectSideReply(sideId) ?: return null
            parseSingleMission(reply, "surp_${date}_${System.currentTimeMillis() % 10000}", MissionCategory.SURPRISE)
        } finally {
            cleanupSideCascade(sideId)
        }
    }

    private suspend fun fetchDailyViaAgy(modelId: String, date: String, includeSurprise: Boolean): List<MissionItem>? {
        val sideId = UUID.randomUUID().toString()
        AttentionHub.suppress(sideId)
        return try {
            val modelEnum = AgyHubClient.resolveModelEnum(modelId)
            val start = AgyChatService.instance.startCascade(
                cascadeId = sideId, modelEnum = modelEnum, planMode = true,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF"
            )
            if (start.isFailure) return null
            val totalLine = if (includeSurprise) {
                "Mix (12 total): 4 EARNING, 2 NEW_APP, 2 AUTOMATION, 2 UTILITY, 2 SURPRISE (wild unexpected creative/feature ideas — anything goes)."
            } else {
                "Mix (10 total): 4 EARNING, 2 NEW_APP, 2 AUTOMATION, 2 UTILITY."
            }
            val prompt = """
Generate fresh daily missions for $date as strict JSON ONLY (no markdown, no explanation).
$totalLine
CRITICAL: Work and Reward MUST be completely different!
- Work = concrete build/research action the user actually finishes (e.g. build a 1-page micro-tool, write a Termux script, prototype an app screen, ship a green CI build).
- Reward = a DIFFERENT unlocked follow-up asset (e.g. distribution/monetization playbook, reusable template, script pack, bonus XP, or streak freeze refill) — NEVER repeat the work prompt!
Schema:
{"missions":[{"title":"Short punchy title","pitch":"1 crisp sentence","category":"EARNING|NEW_APP|AUTOMATION|UTILITY|SURPRISE","estimate":"40 min","xp":65,"workGoal":"Concrete deliverable","workPrompt":"/plan starter prompt","checkType":"PLAN_COMPLETE|BUCKET_BUILT|PROJECT_FILE|CI_GREEN","rewardTitle":"Short reward name","rewardSummary":"1 short line","rewardType":"PLAYBOOK|BLUEPRINT|SCRIPT_PACK|BONUS_FREEZE|BONUS_XP","rewardPrompt":"Distinct follow-up prompt","bonusXp":0,"grantsFreeze":false}]}
""".trimIndent()
            val sent = AgyChatService.instance.sendUserPrompt(
                cascadeId = sideId, text = prompt, modelEnum = modelEnum,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF",
                deliveryStrategy = exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                planMode = true
            )
            if (sent.isFailure) return null
            val reply = collectSideReply(sideId) ?: return null
            parseGeneratedJson(reply, date)
        } finally {
            cleanupSideCascade(sideId)
        }
    }

    private suspend fun collectSideReply(sideId: String): String? {
        val engine = TrajectoryEngine()
        engine.reset(sideId, force = true)
        var result: String? = null
        runCatching {
            AgyChatService.instance.streamAgentStateUpdates(sideId).collect { frame ->
                val update = frame.update ?: return@collect
                engine.ingestAgentStateUpdate(update, initialPage = false)
                val reply = engine.toChatMessages(sideId)
                    .lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
                val idle = update.fully_idle || update.status == exa.language_server_pb.CascadeRunStatus.CASCADE_RUN_STATUS_IDLE
                if (idle && !engine.isRunning && reply.isNotBlank()) {
                    result = reply
                    throw kotlinx.coroutines.CancellationException("done")
                }
            }
        }
        return result
    }

    private suspend fun cleanupSideCascade(sideId: String) {
        runCatching { AgyChatService.instance.cancelCascadeInvocation(sideId) }
        runCatching { AgyConversationService.instance.deleteCascadeTrajectory(sideId) }
        AttentionHub.unsuppress(sideId)
    }

    private fun parseSingleMission(raw: String, id: String, fallbackCat: MissionCategory): MissionItem? {
        val cleaned = raw.replace(Regex("(?s)<!--.*?-->"), "").trim()
        val s = cleaned.indexOf('{')
        val e = cleaned.lastIndexOf('}')
        if (s < 0 || e <= s) return null
        return runCatching { decodeMissionJsonObj(JSONObject(cleaned.substring(s, e + 1)), id, fallbackCat) }.getOrNull()
    }

    private fun parseGeneratedJson(raw: String, date: String): List<MissionItem>? {
        val cleaned = raw.replace(Regex("(?s)<!--.*?-->"), "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching {
            val arr = JSONObject(cleaned.substring(start, end + 1)).optJSONArray("missions") ?: return null
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val item = decodeMissionJsonObj(o, "m_${date}_$i", MissionCategory.EARNING) ?: continue
                    add(item)
                }
            }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    private fun decodeMissionJsonObj(o: JSONObject, fallbackId: String, fallbackCat: MissionCategory): MissionItem? {
        val title = o.optString("title").trim()
        if (title.isEmpty()) return null
        val cat = runCatching { MissionCategory.valueOf(o.optString("category", fallbackCat.name).trim().uppercase()) }
            .getOrDefault(fallbackCat)
        val checkType = runCatching { WorkCheckType.valueOf(o.optString("checkType", "PLAN_COMPLETE").trim().uppercase()) }
            .getOrDefault(WorkCheckType.PLAN_COMPLETE)
        val rewardType = runCatching {
            MissionRewardType.valueOf(o.optString("rewardType", "PLAYBOOK").trim().uppercase())
        }.getOrDefault(
            when (cat) {
                MissionCategory.EARNING -> MissionRewardType.PLAYBOOK
                MissionCategory.NEW_APP -> MissionRewardType.BLUEPRINT
                MissionCategory.AUTOMATION -> MissionRewardType.SCRIPT_PACK
                MissionCategory.UTILITY -> MissionRewardType.BONUS_XP
                MissionCategory.SURPRISE -> MissionRewardType.BONUS_FREEZE
            }
        )
        val grantsFreeze = o.optBoolean("grantsFreeze", rewardType == MissionRewardType.BONUS_FREEZE)
        val bonusXp = o.optInt("bonusXp", if (rewardType == MissionRewardType.BONUS_XP || cat == MissionCategory.SURPRISE) 35 else 0)
            .coerceIn(0, 150)
        val workPrompt = o.optString("workPrompt", o.optString("acceptPrompt")).trim()
            .ifBlank { "/plan Build: $title" }
        val workGoal = o.optString("workGoal", o.optString("payoff")).trim()
            .ifBlank { "Complete and save your result" }
        val rewardTitle = o.optString("rewardTitle").trim().ifBlank { "${cat.rewardKind}" }
        val rewardSummary = o.optString("rewardSummary").trim()
            .ifBlank { "Unlocked after finishing the work above." }
        return MissionItem(
            id = o.optString("id").ifBlank { fallbackId },
            title = title,
            pitch = o.optString("pitch").trim(),
            category = cat,
            estimate = o.optString("estimate").trim().ifBlank { "40 min" },
            xpReward = o.optInt("xp", o.optInt("xpReward", 60)).coerceIn(20, 200),
            workPrompt = workPrompt,
            workGoal = workGoal,
            checkType = checkType,
            checkHint = defaultHintFor(checkType),
            rewardTitle = rewardTitle,
            rewardSummary = rewardSummary,
            rewardType = rewardType,
            rewardPrompt = o.optString("rewardPrompt").trim(),
            bonusXp = bonusXp,
            grantsFreeze = grantsFreeze,
            unlocksFeatureId = o.optString("unlocksFeatureId").takeIf { it.isNotBlank() }
        )
    }

    private fun defaultHintFor(checkType: WorkCheckType): String = when (checkType) {
        WorkCheckType.CI_GREEN -> "Auto-detects when a GitHub CI build passes."
        WorkCheckType.BUCKET_BUILT -> "Auto-detects when you start a Bucket List batch in chat."
        WorkCheckType.PLAN_COMPLETE -> "Auto-detects when all steps in your linked chat's live plan finish."
        WorkCheckType.PROJECT_FILE -> "Auto-detects new folders or files created inside \$HOME/projects."
        WorkCheckType.MANUAL -> "Tap Mark done when you finish."
    }

    // ---- Actions ----

    fun toggleBookmark(id: String) {
        _missions.value = _missions.value.map { if (it.id == id) it.copy(bookmarked = !it.bookmarked) else it }
        persistMissions()
    }

    fun dismiss(id: String) {
        _missions.value = _missions.value.map { if (it.id == id) it.copy(dismissed = true) else it }
        persistMissions()
    }

    fun setShowSurprise(show: Boolean) {
        _progress.value = _progress.value.copy(showSurprise = show)
        persistProgress()
    }

    fun setFeatureEnabled(featureId: String, enabled: Boolean) {
        val cur = _progress.value
        if (featureId !in cur.unlockedFeatureIds) return
        val disabled = if (enabled) cur.disabledFeatureIds - featureId else cur.disabledFeatureIds + featureId
        _progress.value = cur.copy(disabledFeatureIds = disabled)
        persistProgress()
    }

    fun pickSurpriseMission(): MissionItem? {
        val includeSurprise = _progress.value.showSurprise
        val pool = _missions.value.filter {
            !it.dismissed && !it.isClaimed && (includeSurprise || it.category != MissionCategory.SURPRISE)
        }
        val surprisePool = pool.filter { it.category == MissionCategory.SURPRISE }
        return (if (includeSurprise && surprisePool.isNotEmpty()) surprisePool else pool).randomOrNull()
    }

    fun accept(id: String, linkedChatId: String? = null): MissionItem? {
        var found: MissionItem? = null
        _missions.value = _missions.value.map {
            if (it.id == id) {
                val updated = it.copy(
                    status = if (it.isClaimed) MissionStatus.CLAIMED else MissionStatus.ACTIVE,
                    dismissed = false,
                    linkedChatId = linkedChatId ?: it.linkedChatId,
                    acceptedAtMs = if (it.acceptedAtMs == 0L) System.currentTimeMillis() else it.acceptedAtMs
                )
                found = updated
                updated
            } else it
        }
        if (linkedChatId == null) _pendingLinkMissionId.value = id
        persistMissions()
        unlockBadge("first_mission")
        if (found?.category == MissionCategory.NEW_APP) unlockBadge("first_new_app")
        awardXp(10)
        return found
    }

    /** Binds the newly created chat ID to the most recently accepted mission. */
    fun bindPendingChat(chatId: String?) {
        val pendingId = _pendingLinkMissionId.value ?: return
        if (chatId.isNullOrBlank()) return
        _pendingLinkMissionId.value = null
        _missions.value = _missions.value.map {
            if (it.id == pendingId) it.copy(linkedChatId = chatId) else it
        }
        persistMissions()
    }

    /** Marks a mission Ready to claim (manual finish trigger or auto-detection). */
    fun markReadyToClaim(id: String, reason: String, deliverable: String = "") {
        var changed = false
        _missions.value = _missions.value.map {
            if (it.id == id && it.status == MissionStatus.ACTIVE) {
                changed = true
                it.copy(
                    status = MissionStatus.READY_TO_CLAIM,
                    autoDetectedReason = reason,
                    deliverable = deliverable.ifBlank { it.deliverable }
                )
            } else it
        }
        if (changed) persistMissions()
    }

    /** Claims a mission's reward, unlocking any perks/freezes/features and awarding XP. */
    fun claimReward(id: String, deliverable: String = "") {
        var xpGain = 0
        var addFreeze = false
        var unlockFeature: String? = null
        val today = todayStr()
        _missions.value = _missions.value.map {
            if (it.id == id && it.status != MissionStatus.CLAIMED) {
                xpGain = it.totalXpOnClaim
                addFreeze = it.grantsFreeze
                unlockFeature = it.unlocksFeatureId
                it.copy(
                    status = MissionStatus.CLAIMED,
                    deliverable = deliverable.trim().ifBlank { it.deliverable.ifBlank { it.workGoal } },
                    completedDate = today
                )
            } else it
        }
        if (xpGain > 0 || addFreeze || unlockFeature != null) {
            persistMissions()
            val cur = _progress.value
            _progress.value = cur.copy(
                streakFreezes = if (addFreeze) (cur.streakFreezes + 1).coerceAtMost(3) else cur.streakFreezes,
                unlockedFeatureIds = if (unlockFeature != null) cur.unlockedFeatureIds + unlockFeature!! else cur.unlockedFeatureIds
            )
            persistProgress()
            unlockBadge("first_reward")
            if (xpGain > 0) awardXp(xpGain)
        }
    }

    // ---- Automatic Work Detection Hooks ----

    /** Called by GitHubActionsPushWatcher when an active CI build passes. */
    fun onCiPassed(repoOrKey: String) {
        unlockBadge("first_green_ci")
        awardXp(25)
        var changed = false
        _missions.value = _missions.value.map {
            if (it.status == MissionStatus.ACTIVE &&
                (it.checkType == WorkCheckType.CI_GREEN || it.category == MissionCategory.AUTOMATION || it.category == MissionCategory.NEW_APP)
            ) {
                changed = true
                it.copy(
                    status = MissionStatus.READY_TO_CLAIM,
                    autoDetectedReason = "CI build passed ($repoOrKey)",
                    deliverable = it.deliverable.ifBlank { "Green CI · $repoOrKey" }
                )
            } else it
        }
        if (changed) persistMissions()
    }

    /** Called when a chat's live ```plan block reaches allDone == true. */
    fun onPlanFinished(chatId: String?, planTitle: String = "") {
        if (chatId.isNullOrBlank()) return
        var changed = false
        _missions.value = _missions.value.map {
            if (it.status == MissionStatus.ACTIVE && it.linkedChatId == chatId) {
                changed = true
                it.copy(
                    status = MissionStatus.READY_TO_CLAIM,
                    autoDetectedReason = "Live plan finished${if (planTitle.isNotBlank()) ": $planTitle" else ""}",
                    deliverable = it.deliverable.ifBlank { planTitle.ifBlank { "Plan completed" } }
                )
            } else it
        }
        if (changed) persistMissions()
    }

    /** Called when PlanBucketStore.markBuilt runs for a chat. */
    fun onBucketActivity(chatKey: String, count: Int) {
        if (count <= 0) return
        val cur = _progress.value
        val nextCount = cur.bucketItemsShipped + count
        _progress.value = cur.copy(bucketItemsShipped = nextCount)
        persistProgress()
        if (nextCount >= 10) unlockBadge("bucket_10")
        var changed = false
        _missions.value = _missions.value.map {
            val linkedId = it.linkedChatId
            val linkedMatch = linkedId != null && chatKey.contains(linkedId)
            if (it.status == MissionStatus.ACTIVE && (linkedMatch || it.checkType == WorkCheckType.BUCKET_BUILT)) {
                changed = true
                it.copy(
                    status = MissionStatus.READY_TO_CLAIM,
                    autoDetectedReason = "Bucket List batch sent ($count items)",
                    deliverable = it.deliverable.ifBlank { "$count Bucket List items" }
                )
            } else it
        }
        if (changed) persistMissions()
    }

    /** Scans \$HOME/projects for folders created or updated after an active mission was accepted. */
    fun scanProjectDeliverables(projectsDir: File) {
        if (!projectsDir.exists() || !projectsDir.isDirectory) return
        val entries = projectsDir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }.orEmpty()
        if (entries.isEmpty()) return
        var changed = false
        _missions.value = _missions.value.map { m ->
            if (m.status == MissionStatus.ACTIVE && m.checkType == WorkCheckType.PROJECT_FILE && m.acceptedAtMs > 0L) {
                val recent = entries.filter { it.lastModified() > m.acceptedAtMs }.maxByOrNull { it.lastModified() }
                if (recent != null) {
                    changed = true
                    m.copy(
                        status = MissionStatus.READY_TO_CLAIM,
                        autoDetectedReason = "Detected project folder: ${recent.name}",
                        deliverable = m.deliverable.ifBlank { "${recent.name}/" }
                    )
                } else m
            } else m
        }
        if (changed) persistMissions()
    }

    /** Awards XP and updates the daily streak (auto-consumes a streak freeze if 1 day was missed). */
    fun awardXp(amount: Int) {
        if (amount <= 0) return
        val cur = _progress.value
        val today = todayStr()
        val yest = daysAgoStr(1)
        val twoAgo = daysAgoStr(2)
        var nextFreezes = cur.streakFreezes
        var usedFreeze = cur.streakFreezeUsedDate
        val nextStreak = when (cur.lastActiveDate) {
            today -> cur.streakDays.coerceAtLeast(1)
            yest -> cur.streakDays + 1
            twoAgo -> if (cur.streakFreezes > 0 && cur.streakFreezeUsedDate != yest) {
                nextFreezes = (cur.streakFreezes - 1).coerceAtLeast(0)
                usedFreeze = yest
                cur.streakDays + 1
            } else 1
            else -> 1
        }
        val dates = (cur.activityDates + today).toList().sorted().takeLast(30).toSet()
        _progress.value = cur.copy(
            xp = cur.xp + amount,
            streakDays = nextStreak,
            streakFreezes = nextFreezes,
            lastActiveDate = today,
            streakFreezeUsedDate = usedFreeze,
            activityDates = dates
        )
        persistProgress()
    }

    // ---- Persistence ----

    private fun persistMissions() {
        val arr = JSONArray()
        _missions.value.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("title", m.title)
                    .put("pitch", m.pitch)
                    .put("category", m.category.name)
                    .put("estimate", m.estimate)
                    .put("xpReward", m.xpReward)
                    .put("workPrompt", m.workPrompt)
                    .put("workGoal", m.workGoal)
                    .put("checkType", m.checkType.name)
                    .put("checkHint", m.checkHint)
                    .put("rewardTitle", m.rewardTitle)
                    .put("rewardSummary", m.rewardSummary)
                    .put("rewardType", m.rewardType.name)
                    .put("rewardPrompt", m.rewardPrompt)
                    .put("bonusXp", m.bonusXp)
                    .put("grantsFreeze", m.grantsFreeze)
                    .put("unlocksFeatureId", m.unlocksFeatureId ?: "")
                    .put("status", m.status.name)
                    .put("linkedChatId", m.linkedChatId ?: "")
                    .put("acceptedAtMs", m.acceptedAtMs)
                    .put("autoDetectedReason", m.autoDetectedReason ?: "")
                    .put("bookmarked", m.bookmarked)
                    .put("dismissed", m.dismissed)
                    .put("deliverable", m.deliverable)
                    .put("completedDate", m.completedDate)
            )
        }
        sp?.edit()?.putString(KEY_MISSIONS, arr.toString())?.apply()
    }

    private fun decodeMissions(raw: String): List<MissionItem> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cat = runCatching { MissionCategory.valueOf(o.optString("category", "EARNING")) }
                    .getOrDefault(MissionCategory.EARNING)
                val checkType = runCatching { WorkCheckType.valueOf(o.optString("checkType", "PLAN_COMPLETE")) }
                    .getOrDefault(WorkCheckType.PLAN_COMPLETE)
                val rewardType = runCatching { MissionRewardType.valueOf(o.optString("rewardType", "PLAYBOOK")) }
                    .getOrDefault(MissionRewardType.PLAYBOOK)
                val legacyCompleted = o.optBoolean("completed", false)
                val legacyAccepted = o.optBoolean("accepted", false)
                val status = runCatching {
                    MissionStatus.valueOf(
                        o.optString(
                            "status",
                            when {
                                legacyCompleted -> MissionStatus.CLAIMED.name
                                legacyAccepted -> MissionStatus.ACTIVE.name
                                else -> MissionStatus.DAILY.name
                            }
                        )
                    )
                }.getOrDefault(MissionStatus.DAILY)
                add(
                    MissionItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        pitch = o.optString("pitch"),
                        category = cat,
                        estimate = o.optString("estimate", "40 min"),
                        xpReward = o.optInt("xpReward", 60),
                        workPrompt = o.optString("workPrompt", o.optString("acceptPrompt")),
                        workGoal = o.optString("workGoal", o.optString("payoff")),
                        checkType = checkType,
                        checkHint = o.optString("checkHint").ifBlank { defaultHintFor(checkType) },
                        rewardTitle = o.optString("rewardTitle"),
                        rewardSummary = o.optString("rewardSummary").ifBlank { "Unlocked after finishing the work above." },
                        rewardType = rewardType,
                        rewardPrompt = o.optString("rewardPrompt"),
                        bonusXp = o.optInt("bonusXp", 0),
                        grantsFreeze = o.optBoolean("grantsFreeze", false),
                        unlocksFeatureId = o.optString("unlocksFeatureId").takeIf { it.isNotBlank() },
                        status = status,
                        linkedChatId = o.optString("linkedChatId").takeIf { it.isNotBlank() },
                        acceptedAtMs = o.optLong("acceptedAtMs", 0L),
                        autoDetectedReason = o.optString("autoDetectedReason").takeIf { it.isNotBlank() },
                        bookmarked = o.optBoolean("bookmarked", false),
                        dismissed = o.optBoolean("dismissed", false),
                        deliverable = o.optString("deliverable"),
                        completedDate = o.optString("completedDate")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun persistProgress() {
        val p = _progress.value
        val obj = JSONObject()
            .put("xp", p.xp)
            .put("streakDays", p.streakDays)
            .put("streakFreezes", p.streakFreezes)
            .put("streakFreezeUsedDate", p.streakFreezeUsedDate)
            .put("lastActiveDate", p.lastActiveDate)
            .put("lastCatalogDate", p.lastCatalogDate)
            .put("showSurprise", p.showSurprise)
            .put("activityDates", JSONArray(p.activityDates.toList()))
            .put("unlockedFeatureIds", JSONArray(p.unlockedFeatureIds.toList()))
            .put("disabledFeatureIds", JSONArray(p.disabledFeatureIds.toList()))
            .put("unlockedBadgeIds", JSONArray(p.unlockedBadgeIds.toList()))
            .put("bucketItemsShipped", p.bucketItemsShipped)
        sp?.edit()?.putString(KEY_PROGRESS, obj.toString())?.apply()
    }

    private fun decodeProgress(raw: String): MissionProgress = runCatching {
        val o = JSONObject(raw)
        fun strSet(key: String): Set<String> {
            val a = o.optJSONArray(key) ?: return emptySet()
            return buildSet { for (i in 0 until a.length()) add(a.optString(i)) }
        }
        MissionProgress(
            xp = o.optInt("xp", 0),
            streakDays = o.optInt("streakDays", 0),
            streakFreezes = o.optInt("streakFreezes", 1),
            streakFreezeUsedDate = o.optString("streakFreezeUsedDate"),
            lastActiveDate = o.optString("lastActiveDate"),
            lastCatalogDate = o.optString("lastCatalogDate"),
            activityDates = strSet("activityDates"),
            showSurprise = o.optBoolean("showSurprise", true),
            unlockedFeatureIds = strSet("unlockedFeatureIds"),
            disabledFeatureIds = strSet("disabledFeatureIds"),
            unlockedBadgeIds = strSet("unlockedBadgeIds"),
            bucketItemsShipped = o.optInt("bucketItemsShipped", 0)
        )
    }.getOrDefault(MissionProgress())

    // ---- 12 Curated Offline Missions (10 Core + 2 Surprise) with DISTINCT Work vs Reward ----

    private fun fallbackSurpriseMission(date: String) = MissionItem(
        id = "surp_${date}_extra_${System.currentTimeMillis() % 1000}",
        title = "One-File Fun Toy",
        pitch = "Build a tiny playful single-file HTML toy or visual gadget you can open right inside chat.",
        category = MissionCategory.SURPRISE,
        estimate = "30 min",
        xpReward = 75,
        workPrompt = "/plan Build a single-file interactive HTML/Canvas mini-toy (e.g. physics bounce box, neon synth pad, or pixel pet sandbox) that runs cleanly offline in AgentX.",
        workGoal = "Working single-file HTML toy saved in \$HOME/projects",
        checkType = WorkCheckType.PROJECT_FILE,
        checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
        rewardTitle = "Wildcard Perk + Freeze Refill",
        rewardSummary = "Refills 1 streak freeze, adds +35 bonus XP, and unlocks the Surprise Feature Pitch slot.",
        rewardType = MissionRewardType.FEATURE_UNLOCK,
        rewardPrompt = "Pitch 5 weird, playful, shareable mini-app ideas I can turn into viral free demos or portfolio highlights.",
        bonusXp = 35,
        grantsFreeze = true,
        unlocksFeatureId = "surprise_custom_pitch"
    )

    private fun fallbackDailyMissions(date: String): List<MissionItem> = listOf(
        // 4 Earning (35%)
        MissionItem(
            id = "core_${date}_1",
            title = "Free Reel Bundle Sample Pack",
            pitch = "Assemble a clean starter pack outline of 10 short-form reel templates using zero-cost tools.",
            category = MissionCategory.EARNING,
            estimate = "45 min",
            xpReward = 70,
            workPrompt = "/plan Outline and organize a 10-template free reel bundle folder inside \$HOME/projects with captions, hooks, and free asset links.",
            workGoal = "10-template reel bundle outline in \$HOME/projects",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "Zero-Cost Distribution Playbook",
            rewardSummary = "Unlocks a complete step-by-step promotion & Gumroad/Telegram distribution strategy — separate from making the pack.",
            rewardType = MissionRewardType.PLAYBOOK,
            rewardPrompt = "Give me a zero-investment 7-day distribution playbook to turn a free reel bundle into traffic, email signups, and paid upsells without running ads."
        ),
        MissionItem(
            id = "core_${date}_2",
            title = "Micro-Tool Landing Page",
            pitch = "Build one clean static page hosting a genuinely useful free calculator or formatter.",
            category = MissionCategory.EARNING,
            estimate = "50 min",
            xpReward = 70,
            workPrompt = "/plan Build a clean one-page HTML/CSS/JS utility tool (like a JSON formatter, word counter, or invoice total calculator) inside \$HOME/projects.",
            workGoal = "Working single-page web tool",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "SEO & Monetization Teardown",
            rewardSummary = "Unlocks a keyword + tip-jar/freemium upgrade roadmap once your tool exists.",
            rewardType = MissionRewardType.PLAYBOOK,
            rewardPrompt = "Audit how simple free browser micro-tools rank on search and convert visitors into tips or pro templates with $0 marketing spend."
        ),
        MissionItem(
            id = "core_${date}_3",
            title = "Digital Template Niche Audit",
            pitch = "Compare 3 digital template niches and pick one concrete winner to prototype.",
            category = MissionCategory.EARNING,
            estimate = "35 min",
            xpReward = 60,
            workPrompt = "/plan Finish a short comparison table of 3 zero-investment digital template niches (study trackers, resume kits, creator dashboards) and pick the best starter niche.",
            workGoal = "Finished live plan with 1 chosen niche",
            checkType = WorkCheckType.PLAN_COMPLETE,
            checkHint = defaultHintFor(WorkCheckType.PLAN_COMPLETE),
            rewardTitle = "Product Pricing & Hook Swipe File",
            rewardSummary = "Unlocks 12 high-converting product titles, pricing tiers, and freebie-to-paid hooks.",
            rewardType = MissionRewardType.PLAYBOOK,
            rewardPrompt = "Write 12 punchy product titles, 3-tier pricing ladders ($0 / $5 / $15), and short launch hooks for digital template packs."
        ),
        MissionItem(
            id = "core_${date}_4",
            title = "Ship a Ready-to-Share Repo",
            pitch = "Tidy up a project README and push a clean buildable commit.",
            category = MissionCategory.EARNING,
            estimate = "40 min",
            xpReward = 75,
            workPrompt = "/plan Clean up a project's README with screenshots, install steps, and clear value bullets, then prepare a release-ready commit.",
            workGoal = "Passing CI build on your repo",
            checkType = WorkCheckType.CI_GREEN,
            checkHint = defaultHintFor(WorkCheckType.CI_GREEN),
            rewardTitle = "Launch Post Kit + Bonus XP",
            rewardSummary = "Unlocks ready-to-paste Reddit/X/GitHub launch copy plus +30 bonus XP.",
            rewardType = MissionRewardType.PLAYBOOK,
            rewardPrompt = "Write crisp, non-spammy launch posts for Reddit, X, and GitHub Releases announcing an open-source solo-built tool.",
            bonusXp = 30
        ),
        // 2 New Apps & Fun (25%)
        MissionItem(
            id = "core_${date}_5",
            title = "Pocket Habit Boss Prototype",
            pitch = "Draft the core screen and boss-damage loop for a tiny minimalist habit app.",
            category = MissionCategory.NEW_APP,
            estimate = "1 hr",
            xpReward = 65,
            workPrompt = "/plan Create a Bucket List and prototype the core screen of a minimalist habit app where completed tasks damage a weekly boss.",
            workGoal = "Prototype Bucket List started or built",
            checkType = WorkCheckType.BUCKET_BUILT,
            checkHint = defaultHintFor(WorkCheckType.BUCKET_BUILT),
            rewardTitle = "3-Day Shipping Blueprint",
            rewardSummary = "Unlocks a complete data schema, screen map, and offline-first release checklist.",
            rewardType = MissionRewardType.BLUEPRINT,
            rewardPrompt = "Create a concise 3-day offline-first MVP architecture blueprint: local storage schema, 3 screen states, and release checklist."
        ),
        MissionItem(
            id = "core_${date}_6",
            title = "Ambient Night-Sky Timer",
            pitch = "Build a cozy offline focus timer with animated stars and soft visual pacing.",
            category = MissionCategory.NEW_APP,
            estimate = "45 min",
            xpReward = 60,
            workPrompt = "/plan Build a single-file offline night-sky focus timer inside \$HOME/projects with 25/5 presets and subtle animations.",
            workGoal = "Saved HTML timer file in \$HOME/projects",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "3 Micro-App Spin-Off Ideas",
            rewardSummary = "Unlocks 3 next-level app concepts you can build on top of the same engine.",
            rewardType = MissionRewardType.BLUEPRINT,
            rewardPrompt = "Suggest 3 polished companion micro-apps (soundscapes, breathing pacer, reading log) that reuse a cozy canvas timer UI."
        ),
        // 2 Automation (25%)
        MissionItem(
            id = "core_${date}_7",
            title = "Safe Termux Project Backup",
            pitch = "Write a one-command backup script with a dry-run preview before zipping.",
            category = MissionCategory.AUTOMATION,
            estimate = "30 min",
            xpReward = 60,
            workPrompt = "/plan Write a safe Termux backup script that lists folders in \$HOME/projects and creates a dated archive only after confirmation.",
            workGoal = "Backup script saved and plan checked off",
            checkType = WorkCheckType.PLAN_COMPLETE,
            checkHint = defaultHintFor(WorkCheckType.PLAN_COMPLETE),
            rewardTitle = "5 Weekly Time-Saver Scripts",
            rewardSummary = "Unlocks a curated pack of 5 practical Termux helper script specs.",
            rewardType = MissionRewardType.SCRIPT_PACK,
            rewardPrompt = "Give me 5 clean, safe Termux shell script specs that automate cleanup, git status sweeps, media resizing, and quick backups."
        ),
        MissionItem(
            id = "core_${date}_8",
            title = "Zero-Click Repo Health Check",
            pitch = "Set up a quick command that scans active projects for uncommitted changes.",
            category = MissionCategory.AUTOMATION,
            estimate = "25 min",
            xpReward = 55,
            workPrompt = "/plan Create a quick Termux script that prints branch, dirty files, and last commit for every git repo inside \$HOME/projects.",
            workGoal = "Repo health script saved in \$HOME/projects",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "Custom MCP Tool Spec Pack",
            rewardSummary = "Unlocks blueprints for 3 tiny local MCP tools you can plug into AgentX.",
            rewardType = MissionRewardType.SCRIPT_PACK,
            rewardPrompt = "Design 3 lightweight local MCP tool specifications (inputs, outputs, safety limits) for managing projects and notes inside AgentX."
        ),
        // 2 Life Utility (15%)
        MissionItem(
            id = "core_${date}_9",
            title = "One-Tap Daily Expense Log",
            pitch = "Build a dead-simple local tracker for quick daily spending entries.",
            category = MissionCategory.UTILITY,
            estimate = "40 min",
            xpReward = 55,
            workPrompt = "/plan Build a lightweight offline expense tracker with 1-tap amount entry, category tags, and a monthly total card.",
            workGoal = "Finished live plan with tracker ready",
            checkType = WorkCheckType.PLAN_COMPLETE,
            checkHint = defaultHintFor(WorkCheckType.PLAN_COMPLETE),
            rewardTitle = "Weekly 5-Minute Review Kit",
            rewardSummary = "Unlocks a calm Sunday money + energy review template plus +20 bonus XP.",
            rewardType = MissionRewardType.BONUS_XP,
            rewardPrompt = "Give me a crisp 5-minute weekly review checklist covering spending leaks, top wins, and one simple goal for next week.",
            bonusXp = 20
        ),
        MissionItem(
            id = "core_${date}_10",
            title = "Quick Study Flashcard Runner",
            pitch = "Build a fast offline flashcard viewer you can load with any topic notes.",
            category = MissionCategory.UTILITY,
            estimate = "40 min",
            xpReward = 55,
            workPrompt = "/plan Create a minimal offline flashcard HTML app supporting tap-to-flip, 'Got it' / 'Again' buttons, and local JSON import.",
            workGoal = "Flashcard app saved in \$HOME/projects",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "Fast Learning Prompt Template",
            rewardSummary = "Unlocks a reusable prompt that turns any messy note into clean flashcards.",
            rewardType = MissionRewardType.BLUEPRINT,
            rewardPrompt = "Create a reusable prompt template that converts any raw textbook chapter or article into 20 crisp spaced-repetition flashcards (JSON format)."
        ),
        // 2 Optional Surprise Wildcard Missions (toggleable OFF anytime!)
        MissionItem(
            id = "surp_${date}_1",
            title = "Wild UI Micro-Experiment",
            pitch = "Try one unexpected playful visual idea — anything goes (glowing card, physics button, mini-game widget).",
            category = MissionCategory.SURPRISE,
            estimate = "30 min",
            xpReward = 80,
            workPrompt = "/plan Prototype one unexpected, fun UI micro-experiment (interactive canvas toy, spring-physics card, or quirky mini-app) inside \$HOME/projects.",
            workGoal = "Fun experiment saved in \$HOME/projects",
            checkType = WorkCheckType.PROJECT_FILE,
            checkHint = defaultHintFor(WorkCheckType.PROJECT_FILE),
            rewardTitle = "Streak Freeze Refill + Wildcard Perk",
            rewardSummary = "Refills 1 streak freeze and unlocks the Wildcard Bonus Missions registry entry.",
            rewardType = MissionRewardType.BONUS_FREEZE,
            rewardPrompt = "Give me 5 creative, unforgettable mobile UI micro-interactions that feel surprisingly delightful without adding clutter.",
            bonusXp = 30,
            grantsFreeze = true,
            unlocksFeatureId = "surprise_wildcard_slots"
        ),
        MissionItem(
            id = "surp_${date}_2",
            title = "Anything-Goes Feature Sprint",
            pitch = "Pick one spontaneous itch in your own workflow and ship the tiniest working fix today.",
            category = MissionCategory.SURPRISE,
            estimate = "35 min",
            xpReward = 85,
            workPrompt = "/plan Ask me what small annoyance bugs me most right now, turn the smallest fix into a Bucket List, and start building.",
            workGoal = "Bucket List started for your spontaneous fix",
            checkType = WorkCheckType.BUCKET_BUILT,
            checkHint = defaultHintFor(WorkCheckType.BUCKET_BUILT),
            rewardTitle = "Surprise Feature Pitch + Bonus XP",
            rewardSummary = "Adds +40 bonus XP and unlocks the on-demand Surprise Feature Pitch tool.",
            rewardType = MissionRewardType.FEATURE_UNLOCK,
            rewardPrompt = "Act as a creative product inventor. Pitch 5 wild, totally unrelated app or AgentX feature ideas that could become weekend hits.",
            bonusXp = 40,
            unlocksFeatureId = "surprise_custom_pitch"
        )
    )
}
