package dev.agentx.data.agent

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import dev.agentx.domain.model.AgentKind
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class PlanBucketItem(
    val id: String,
    val title: String,
    val note: String = "",
    val group: String = "Features",
    val defaultSelected: Boolean = true
)

@Immutable
data class PlanBucket(
    val title: String = "Bucket List",
    val items: List<PlanBucketItem> = emptyList()
) {
    val grouped: List<Pair<String, List<PlanBucketItem>>>
        get() = items.groupBy { it.group.ifBlank { "Features" } }.entries.map { it.key to it.value }
}

/**
 * Shared Plan Mode Bucket List store & parser used by both Antigravity and OpenCode.
 * Keeps per-chat checked selections and the latest saved bucket so tapping "Bucket List"
 * always reopens the user's exact picks (even across restarts).
 */
object PlanBucketStore {
    private const val PREFS = "agentx_plan_bucket"
    private const val KEY_CHECKED_PREFIX = "checked:"
    private const val KEY_BUCKET_PREFIX = "bucket:"
    private const val KEY_BUILT_PREFIX = "built:"
    private const val KEY_BUILT_IDS_PREFIX = "built_ids:"

    const val PLAN_BUCKET_NOTE =
        "Plan Mode Bucket List: After inspecting what is needed, emit a single ```agentx-bucket JSON block listing all features/tasks grouped clearly so the user can check or uncheck what to build:\n" +
            "{\"title\":\"Bucket List\",\"groups\":[{\"name\":\"Core\",\"items\":[{\"id\":\"short_id\",\"title\":\"Short title\",\"note\":\"Plain English summary\",\"selected\":true}]}]}\n" +
            "Wait for the user to pick from the Bucket List and exit Plan Mode before making any edits."

    private var sp: SharedPreferences? = null

    private val _checkedByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val checkedByKey: StateFlow<Map<String, Set<String>>> = _checkedByKey.asStateFlow()

    private val _bucketsByKey = MutableStateFlow<Map<String, PlanBucket>>(emptyMap())
    val bucketsByKey: StateFlow<Map<String, PlanBucket>> = _bucketsByKey.asStateFlow()

    private val _builtByKey = MutableStateFlow<Map<String, Int>>(emptyMap())
    val builtByKey: StateFlow<Map<String, Int>> = _builtByKey.asStateFlow()

    private val _builtIdsByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val builtIdsByKey: StateFlow<Map<String, Set<String>>> = _builtIdsByKey.asStateFlow()

    private val _openRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val openRequests: SharedFlow<String> = _openRequests.asSharedFlow()

    fun init(context: Context) {
        if (sp != null) return
        sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun chatKey(agent: AgentKind, chatId: String?): String =
        "${agent.name}:${chatId.orEmpty().ifBlank { "default" }}"

    fun requestOpen(key: String) {
        _openRequests.tryEmit(key)
    }

    fun saveBucket(key: String, rawJson: String, bucket: PlanBucket) {
        if (bucket.items.isEmpty()) return
        val existing = _bucketsByKey.value[key]
        if (existing == bucket) return
        _bucketsByKey.value = _bucketsByKey.value + (key to bucket)
        sp?.edit()?.putString(KEY_BUCKET_PREFIX + key, rawJson)?.apply()
        // Initialize defaults only if user hasn't picked for this chat yet
        if (key !in _checkedByKey.value) {
            val saved = sp?.getStringSet(KEY_CHECKED_PREFIX + key, null)
            val initial = saved?.toSet()
                ?: bucket.items.filter { it.defaultSelected }.map { it.id }.toSet()
            _checkedByKey.value = _checkedByKey.value + (key to initial)
        }
    }

    fun bucketFor(key: String): PlanBucket? {
        _bucketsByKey.value[key]?.let { return it }
        val raw = sp?.getString(KEY_BUCKET_PREFIX + key, null)?.takeIf { it.isNotBlank() } ?: return null
        val parsed = PlanBucketParser.parseBucket(raw) ?: return null
        _bucketsByKey.value = _bucketsByKey.value + (key to parsed)
        return parsed
    }

    fun checkedIdsFor(key: String, bucket: PlanBucket): Set<String> {
        val current = _checkedByKey.value[key]
        if (current != null) return current
        val saved = sp?.getStringSet(KEY_CHECKED_PREFIX + key, null)
        val validIds = bucket.items.map { it.id }.toSet()
        val resolved = if (saved != null) {
            saved.intersect(validIds)
        } else {
            bucket.items.filter { it.defaultSelected }.map { it.id }.toSet()
        }
        _checkedByKey.value = _checkedByKey.value + (key to resolved)
        return resolved
    }

    fun setChecked(key: String, next: Set<String>) {
        _checkedByKey.value = _checkedByKey.value + (key to next)
        sp?.edit()?.putStringSet(KEY_CHECKED_PREFIX + key, HashSet(next))?.apply()
    }

    fun toggleItem(key: String, bucket: PlanBucket, itemId: String) {
        val current = checkedIdsFor(key, bucket)
        val next = if (itemId in current) current - itemId else current + itemId
        setChecked(key, next)
    }

    fun toggleGroup(key: String, bucket: PlanBucket, groupName: String) {
        val current = checkedIdsFor(key, bucket)
        val groupIds = bucket.items.filter { it.group.ifBlank { "Features" } == groupName }.map { it.id }.toSet()
        val allChecked = groupIds.isNotEmpty() && groupIds.all { it in current }
        val next = if (allChecked) current - groupIds else current + groupIds
        setChecked(key, next)
    }

    fun markBuilt(key: String, count: Int, itemIds: Set<String> = emptySet()) {
        _builtByKey.value = _builtByKey.value + (key to count)
        val merged = (builtIdsFor(key) + itemIds)
        _builtIdsByKey.value = _builtIdsByKey.value + (key to merged)
        sp?.edit()
            ?.putInt(KEY_BUILT_PREFIX + key, count)
            ?.putStringSet(KEY_BUILT_IDS_PREFIX + key, HashSet(merged))
            ?.apply()
    }

    fun builtIdsFor(key: String): Set<String> {
        _builtIdsByKey.value[key]?.let { return it }
        val saved = sp?.getStringSet(KEY_BUILT_IDS_PREFIX + key, emptySet()).orEmpty().toSet()
        _builtIdsByKey.value = _builtIdsByKey.value + (key to saved)
        return saved
    }

    /** Auto-detects items from any "Start building only the selected items..." user message in the chat. */
    fun detectBuiltItemIdsFromMessages(bucket: PlanBucket, userMessageTexts: List<String>): Set<String> {
        val header = "Start building only the selected items from the Bucket List:"
        val sentTitles = mutableSetOf<String>()
        userMessageTexts.forEach { text ->
            val idx = text.indexOf(header)
            if (idx < 0) return@forEach
            val body = text.substring(idx + header.length)
            for (line in body.lines()) {
                val t = line.trim()
                if (t.startsWith("Skip these unchecked", ignoreCase = true)) break
                if (t.startsWith("- ")) {
                    val itemTitle = t.removePrefix("- ").substringBefore(" — ").trim().lowercase()
                    if (itemTitle.isNotEmpty()) sentTitles += itemTitle
                }
            }
        }
        if (sentTitles.isEmpty()) return emptySet()
        return bucket.items.filter { it.title.trim().lowercase() in sentTitles }.map { it.id }.toSet()
    }

    fun builtCount(key: String): Int =
        _builtByKey.value[key] ?: (sp?.getInt(KEY_BUILT_PREFIX + key, 0) ?: 0)
}

object PlanBucketParser {
    private val FENCE_BUCKET = Regex("(?s)```agentx-(?:mock-)?bucket\\s*(.*?)```")
    private val PLAN_CHECK_ITEM = Regex("^\\s*[-*]\\s*\\[([ xX/])\\]\\s*(.+)$")

    fun parseBucket(raw: String): PlanBucket? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val title = obj.optString("title").trim().ifBlank { "Bucket List" }
            val items = mutableListOf<PlanBucketItem>()
            var idx = 0

            fun addItem(entry: JSONObject, groupFallback: String) {
                val itemTitle = entry.optString("title").ifBlank { entry.optString("name") }.trim()
                if (itemTitle.isEmpty()) return
                val id = entry.optString("id").trim().ifBlank { "item_${++idx}" }
                val note = entry.optString("note").ifBlank { entry.optString("desc") }
                    .ifBlank { entry.optString("description") }.trim()
                val group = entry.optString("group").trim().ifBlank { groupFallback }
                val selected = if (entry.has("selected")) entry.optBoolean("selected", true)
                else entry.optBoolean("checked", true)
                items += PlanBucketItem(
                    id = id,
                    title = itemTitle,
                    note = note,
                    group = group.ifBlank { "Features" },
                    defaultSelected = selected
                )
            }

            val groupsArr: JSONArray? = obj.optJSONArray("groups")
            if (groupsArr != null) {
                for (gi in 0 until groupsArr.length()) {
                    val gObj = groupsArr.optJSONObject(gi) ?: continue
                    val gName = gObj.optString("name").ifBlank { gObj.optString("title") }.trim().ifBlank { "Features" }
                    val gItems = gObj.optJSONArray("items") ?: continue
                    for (ii in 0 until gItems.length()) {
                        val itemObj = gItems.optJSONObject(ii) ?: continue
                        addItem(itemObj, gName)
                    }
                }
            }

            val flatItems: JSONArray? = obj.optJSONArray("items")
            if (flatItems != null) {
                for (ii in 0 until flatItems.length()) {
                    val itemObj = flatItems.optJSONObject(ii) ?: continue
                    addItem(itemObj, "Features")
                }
            }

            if (items.isEmpty()) null else PlanBucket(title = title, items = items)
        }.getOrNull() ?: parsePlainLines(trimmed)
    }

    private fun parsePlainLines(text: String): PlanBucket? {
        val items = mutableListOf<PlanBucketItem>()
        var group = "Features"
        text.lines().forEachIndexed { idx, line ->
            val t = line.trim()
            if (t.startsWith("#")) {
                val g = t.trimStart('#').trim()
                if (g.isNotEmpty()) group = g
            } else {
                val m = PLAN_CHECK_ITEM.find(t)
                if (m != null) {
                    val mark = m.groupValues[1]
                    val title = m.groupValues[2].trim()
                    if (title.isNotEmpty()) {
                        items += PlanBucketItem(
                            id = "line_$idx",
                            title = title,
                            group = group,
                            defaultSelected = mark.equals("x", ignoreCase = true) || mark == " "
                        )
                    }
                }
            }
        }
        return if (items.isEmpty()) null else PlanBucket(title = "Bucket List", items = items)
    }

    /** Extracts a ```agentx-bucket block from a full assistant message, if present. */
    fun extractRawJsonFromText(messageText: String): String? =
        FENCE_BUCKET.find(messageText)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** Parses the reason shown on an ```agentx-enter-plan proposal card. */
    fun parseEnterPlanReason(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "This looks like a bigger change. Plan it first in read-only mode?"
        trimmed.lines().forEach { line ->
            val t = line.trim()
            if (t.startsWith("reason:", ignoreCase = true)) {
                val value = t.substringAfter(':').trim()
                if (value.isNotEmpty()) return value
            }
        }
        return runCatching {
            JSONObject(trimmed).optString("reason").trim().takeIf { it.isNotEmpty() }
        }.getOrNull() ?: trimmed.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            .ifBlank { "This looks like a bigger change. Plan it first in read-only mode?" }
    }

    /** Builds the clean prompt sent after the user taps "Start building (N)". */
    fun buildStartPrompt(bucket: PlanBucket, selectedIds: Set<String>): String {
        val selected = bucket.items.filter { it.id in selectedIds }
        val skipped = bucket.items.filter { it.id !in selectedIds }
        return buildString {
            append("Start building only the selected items from the Bucket List:\n")
            selected.forEach { item ->
                append("- ")
                append(item.title)
                if (item.note.isNotBlank()) append(" — ").append(item.note)
                append("\n")
            }
            if (skipped.isNotEmpty()) {
                append("\nSkip these unchecked items:\n")
                skipped.forEach { item ->
                    append("- ").append(item.title).append("\n")
                }
            }
        }.trim()
    }
}
