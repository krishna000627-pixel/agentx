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
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Balanced daily Mission Hall mix:
 * - 35% Earning & Research (reward: Earning Research Prompt)
 * - 25% New App Ideas & Fun/Creative (reward: New App Blueprint)
 * - 25% Automation & AgentX Upgrades (reward: Automation Blueprint)
 * - 15% Life & Daily Utility (reward: Time-Saver Pack)
 */
enum class MissionCategory(
    val label: String,
    val sharePercent: Int,
    val rewardKind: String
) {
    EARNING("Earning", 35, "Earning Research Prompt"),
    NEW_APP("New Apps & Fun", 25, "New App Blueprint"),
    AUTOMATION("Automation", 25, "Automation Blueprint"),
    UTILITY("Life Utility", 15, "Time-Saver Pack")
}

@Immutable
data class MissionItem(
    val id: String,
    val title: String,
    val pitch: String,
    val category: MissionCategory,
    val payoff: String,
    val estimate: String,
    val xpReward: Int,
    val acceptPrompt: String,
    val rewardTitle: String,
    val rewardPrompt: String,
    val bookmarked: Boolean = false,
    val dismissed: Boolean = false,
    val accepted: Boolean = false,
    val completed: Boolean = false,
    val deliverable: String = "",
    val completedDate: String = ""
)

@Immutable
data class MissionProgress(
    val xp: Int = 0,
    val streakDays: Int = 0,
    val streakFreezeUsedDate: String = "",
    val lastActiveDate: String = "",
    val lastCatalogDate: String = ""
) {
    val level: Int get() = (xp / 200) + 1
    val xpInLevel: Int get() = xp % 200
    val xpForNext: Int get() = 200
}

object MissionHallStore {
    private const val PREFS = "agentx_mission_hall"
    private const val KEY_MISSIONS = "missions_json"
    private const val KEY_PROGRESS = "progress_json"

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

    private fun todayStr(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun yesterdayStr(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun twoDaysAgoStr(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -2)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun init(context: Context) {
        if (sp != null) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp = prefs
        val savedProgress = prefs.getString(KEY_PROGRESS, null)?.let(::decodeProgress) ?: MissionProgress()
        _progress.value = savedProgress
        val savedMissions = prefs.getString(KEY_MISSIONS, null)?.let(::decodeMissions).orEmpty()
        if (savedMissions.isNotEmpty()) {
            _missions.value = savedMissions
        } else {
            _missions.value = fallbackDailyMissions(todayStr())
            persistMissions()
        }
    }

    /** Ensures today's catalog is loaded (at most 1 automatic API call per calendar day). */
    fun ensureDailyCatalog(modelId: String = "") {
        val today = todayStr()
        if (_progress.value.lastCatalogDate == today || _isRefreshing.value) return
        refreshDaily(modelId = modelId, force = false)
    }

    /** Refreshes the daily board using 1 read-only suppressed Antigravity call (with curated offline fallback). */
    fun refreshDaily(modelId: String = "", force: Boolean = true) {
        val today = todayStr()
        if (!force && _progress.value.lastCatalogDate == today) return
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        _error.value = null
        scope.launch {
            val fresh = fetchDailyViaAgy(modelId, today)
            val kept = _missions.value.filter { it.bookmarked || it.accepted || it.completed }
            val keptIds = kept.map { it.id }.toSet()
            val generated = (fresh ?: fallbackDailyMissions(today)).filter { it.id !in keptIds }
            _missions.value = kept + generated
            persistMissions()
            _progress.value = _progress.value.copy(lastCatalogDate = today)
            persistProgress()
            if (fresh == null && force) {
                _error.value = "Loaded curated offline missions (server unavailable)."
            }
            _isRefreshing.value = false
        }
    }

    private suspend fun fetchDailyViaAgy(modelId: String, date: String): List<MissionItem>? {
        val sideId = UUID.randomUUID().toString()
        AttentionHub.suppress(sideId)
        return try {
            val modelEnum = AgyHubClient.resolveModelEnum(modelId)
            val start = AgyChatService.instance.startCascade(
                cascadeId = sideId,
                modelEnum = modelEnum,
                planMode = true,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF"
            )
            if (start.isFailure) return null
            val prompt = """
Generate 6 fresh daily missions for $date as strict JSON ONLY (no markdown, no explanation):
Mix: 2 EARNING (35% — practical zero-investment online earning research/products), 2 NEW_APP (25% — fun creative brand-new app ideas), 1 AUTOMATION (25% — phone/Termux/AgentX automation tool), 1 UTILITY (15% — everyday time-saving tool).
Schema:
{"missions":[{"title":"...","pitch":"1 line plain English","category":"EARNING|NEW_APP|AUTOMATION|UTILITY","payoff":"e.g. Zero-cost product / Saves 2h/wk","estimate":"e.g. 45 min","xp":60,"acceptPrompt":"Detailed starter prompt for a new chat","rewardTitle":"Short reward name","rewardPrompt":"Actionable ready-to-run prompt reward (for EARNING: deep research on $0 online earning like reel bundles, templates, micro-tools; for NEW_APP: full MVP blueprint; for AUTOMATION: script/MCP spec; for UTILITY: workflow pack)"}]}
""".trimIndent()
            val sent = AgyChatService.instance.sendUserPrompt(
                cascadeId = sideId,
                text = prompt,
                modelEnum = modelEnum,
                autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF",
                deliveryStrategy = exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                planMode = true
            )
            if (sent.isFailure) return null
            val engine = TrajectoryEngine()
            engine.reset(sideId, force = true)
            var result: List<MissionItem>? = null
            runCatching {
                AgyChatService.instance.streamAgentStateUpdates(sideId).collect { frame ->
                    val update = frame.update ?: return@collect
                    engine.ingestAgentStateUpdate(update, initialPage = false)
                    val reply = engine.toChatMessages(sideId)
                        .lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
                    val idle = update.fully_idle || update.status == exa.language_server_pb.CascadeRunStatus.CASCADE_RUN_STATUS_IDLE
                    if (idle && !engine.isRunning && reply.isNotBlank()) {
                        result = parseGeneratedJson(reply, date)
                        throw kotlinx.coroutines.CancellationException("done")
                    }
                }
            }
            result?.takeIf { it.isNotEmpty() }
        } finally {
            runCatching { AgyChatService.instance.cancelCascadeInvocation(sideId) }
            runCatching { AgyConversationService.instance.deleteCascadeTrajectory(sideId) }
            AttentionHub.unsuppress(sideId)
        }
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
                    val title = o.optString("title").trim()
                    if (title.isEmpty()) continue
                    val cat = runCatching {
                        MissionCategory.valueOf(o.optString("category", "EARNING").trim().uppercase())
                    }.getOrDefault(MissionCategory.EARNING)
                    add(
                        MissionItem(
                            id = "m_${date}_$i",
                            title = title,
                            pitch = o.optString("pitch").trim(),
                            category = cat,
                            payoff = o.optString("payoff").trim().ifBlank { cat.rewardKind },
                            estimate = o.optString("estimate").trim().ifBlank { "1 hr" },
                            xpReward = o.optInt("xp", 50).coerceIn(20, 200),
                            acceptPrompt = o.optString("acceptPrompt").trim().ifBlank { "Let's build: $title" },
                            rewardTitle = o.optString("rewardTitle").trim().ifBlank { cat.rewardKind },
                            rewardPrompt = o.optString("rewardPrompt").trim().ifBlank { "Research and outline actionable next steps for: $title" }
                        )
                    )
                }
            }
        }.getOrNull()
    }

    fun toggleBookmark(id: String) {
        _missions.value = _missions.value.map { if (it.id == id) it.copy(bookmarked = !it.bookmarked) else it }
        persistMissions()
    }

    fun dismiss(id: String) {
        _missions.value = _missions.value.map { if (it.id == id) it.copy(dismissed = true) else it }
        persistMissions()
    }

    fun accept(id: String): MissionItem? {
        var found: MissionItem? = null
        _missions.value = _missions.value.map {
            if (it.id == id) {
                val updated = it.copy(accepted = true, dismissed = false)
                found = updated
                updated
            } else it
        }
        persistMissions()
        awardXp(15)
        return found
    }

    fun complete(id: String, deliverable: String = "") {
        var xpGain = 0
        val today = todayStr()
        _missions.value = _missions.value.map {
            if (it.id == id && !it.completed) {
                xpGain = it.xpReward
                it.copy(
                    accepted = true,
                    completed = true,
                    deliverable = deliverable.trim().ifBlank { it.payoff },
                    completedDate = today
                )
            } else it
        }
        persistMissions()
        if (xpGain > 0) awardXp(xpGain)
    }

    /** Awards XP and updates the daily streak (with 1 forgiving streak freeze if a single day was missed). */
    fun awardXp(amount: Int) {
        if (amount <= 0) return
        val cur = _progress.value
        val today = todayStr()
        val yest = yesterdayStr()
        val twoAgo = twoDaysAgoStr()
        val nextStreak = when (cur.lastActiveDate) {
            today -> cur.streakDays.coerceAtLeast(1)
            yest -> cur.streakDays + 1
            twoAgo -> if (cur.streakFreezeUsedDate != yest) cur.streakDays + 1 else 1
            else -> 1
        }
        val usedFreeze = if (cur.lastActiveDate == twoAgo && cur.streakFreezeUsedDate != yest) yest else cur.streakFreezeUsedDate
        _progress.value = cur.copy(
            xp = cur.xp + amount,
            streakDays = nextStreak,
            lastActiveDate = today,
            streakFreezeUsedDate = usedFreeze
        )
        persistProgress()
    }

    private fun persistMissions() {
        val arr = JSONArray()
        _missions.value.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("title", m.title)
                    .put("pitch", m.pitch)
                    .put("category", m.category.name)
                    .put("payoff", m.payoff)
                    .put("estimate", m.estimate)
                    .put("xpReward", m.xpReward)
                    .put("acceptPrompt", m.acceptPrompt)
                    .put("rewardTitle", m.rewardTitle)
                    .put("rewardPrompt", m.rewardPrompt)
                    .put("bookmarked", m.bookmarked)
                    .put("dismissed", m.dismissed)
                    .put("accepted", m.accepted)
                    .put("completed", m.completed)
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
                add(
                    MissionItem(
                        id = o.optString("id"),
                        title = o.optString("title"),
                        pitch = o.optString("pitch"),
                        category = cat,
                        payoff = o.optString("payoff"),
                        estimate = o.optString("estimate"),
                        xpReward = o.optInt("xpReward", 50),
                        acceptPrompt = o.optString("acceptPrompt"),
                        rewardTitle = o.optString("rewardTitle"),
                        rewardPrompt = o.optString("rewardPrompt"),
                        bookmarked = o.optBoolean("bookmarked", false),
                        dismissed = o.optBoolean("dismissed", false),
                        accepted = o.optBoolean("accepted", false),
                        completed = o.optBoolean("completed", false),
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
            .put("streakFreezeUsedDate", p.streakFreezeUsedDate)
            .put("lastActiveDate", p.lastActiveDate)
            .put("lastCatalogDate", p.lastCatalogDate)
        sp?.edit()?.putString(KEY_PROGRESS, obj.toString())?.apply()
    }

    private fun decodeProgress(raw: String): MissionProgress = runCatching {
        val o = JSONObject(raw)
        MissionProgress(
            xp = o.optInt("xp", 0),
            streakDays = o.optInt("streakDays", 0),
            streakFreezeUsedDate = o.optString("streakFreezeUsedDate"),
            lastActiveDate = o.optString("lastActiveDate"),
            lastCatalogDate = o.optString("lastCatalogDate")
        )
    }.getOrDefault(MissionProgress())

    private fun fallbackDailyMissions(date: String): List<MissionItem> = listOf(
        MissionItem(
            id = "seed_${date}_1",
            title = "Free Reel Bundle Niche Finder",
            pitch = "Research high-demand short-form reel bundle niches you can package and distribute with zero upfront cost.",
            category = MissionCategory.EARNING,
            payoff = "Zero-cost earning roadmap",
            estimate = "40 min",
            xpReward = 70,
            acceptPrompt = "/plan Research 5 practical zero-investment digital product niches around free reel bundles, Notion/Canva templates, or micro-packs. Show demand, free tools to create them, and where to share/sell them.",
            rewardTitle = "Zero-Investment Earning Prompt Pack",
            rewardPrompt = "Act as a lean online product researcher. Find 5 realistic digital products I can create and distribute with zero upfront investment (e.g. reel bundles, study packs, UI kits, automation templates). Give exact creation steps using free tools and a 7-day launch checklist."
        ),
        MissionItem(
            id = "seed_${date}_2",
            title = "Micro-Tool Landing Page",
            pitch = "Design a single-page showcase for one useful free tool that can convert visitors into downloads or tips.",
            category = MissionCategory.EARNING,
            payoff = "Portfolio + sellable asset",
            estimate = "1 hr",
            xpReward = 65,
            acceptPrompt = "/plan Design and build a clean one-page micro-tool landing page (HTML/CSS/JS) with a working free utility inside and a simple link section for tips or pro packs.",
            rewardTitle = "Monetization Research Prompt",
            rewardPrompt = "Research 5 simple browser-based micro-tools (converters, calculators, formatters) people search for daily that can be built in a weekend and monetized with zero investment."
        ),
        MissionItem(
            id = "seed_${date}_3",
            title = "Pocket Habit Boss (New App)",
            pitch = "Brainstorm and sketch a playful minimalist app where completing real daily habits defeats a tiny boss.",
            category = MissionCategory.NEW_APP,
            payoff = "Fun brand-new app concept",
            estimate = "1.5 hr",
            xpReward = 60,
            acceptPrompt = "/plan Sketch the MVP screens, core loop, and first working prototype of a fun minimalist habit app where daily tasks deal damage to a weekly boss.",
            rewardTitle = "New App MVP Blueprint",
            rewardPrompt = "Design a complete lightweight Android/web MVP blueprint for a creative micro-app: 3 core screens, 1 unique hook, local-only storage, and a 3-day build plan."
        ),
        MissionItem(
            id = "seed_${date}_4",
            title = "Ambient Focus Room",
            pitch = "Build a cozy single-screen focus timer with animated sky, rainfall visuals, and session streaks.",
            category = MissionCategory.NEW_APP,
            payoff = "Creative shareable app",
            estimate = "1 hr",
            xpReward = 55,
            acceptPrompt = "/plan Build a cozy web/mini-app focus timer with gentle animated night-sky visuals, soft sound toggles, and a clean local session log.",
            rewardTitle = "Creative Widget Blueprint",
            rewardPrompt = "Propose 3 cozy, visually memorable micro-apps or mini-games that can run offline as single-file HTML apps inside AgentX."
        ),
        MissionItem(
            id = "seed_${date}_5",
            title = "Termux Daily Backup Script",
            pitch = "Create a safe one-command backup script that zips your active projects into phone storage cleanly.",
            category = MissionCategory.AUTOMATION,
            payoff = "Saves time & protects work",
            estimate = "30 min",
            xpReward = 60,
            acceptPrompt = "/plan Build a safe Termux backup script that compresses selected project folders from \$HOME/projects into a timestamped archive with clear dry-run preview.",
            rewardTitle = "Automation Tool Blueprint",
            rewardPrompt = "List 5 genuinely useful Termux / AgentX automation scripts or custom MCP tools that save repetitive work every week, with exact inputs and outputs."
        ),
        MissionItem(
            id = "seed_${date}_6",
            title = "Quick Expense Snap Tracker",
            pitch = "Make a dead-simple local tracker for daily spending, category totals, and monthly limits.",
            category = MissionCategory.UTILITY,
            payoff = "Saves money every month",
            estimate = "45 min",
            xpReward = 50,
            acceptPrompt = "/plan Build a lightweight offline expense tracker (local storage only) with 1-tap amount entry, category chips, and a clean monthly summary card.",
            rewardTitle = "Time-Saver Workflow Pack",
            rewardPrompt = "Design a zero-friction daily personal workflow covering quick expense tracking, study/work blocks, and a 5-minute evening review using free local tools."
        )
    )
}
