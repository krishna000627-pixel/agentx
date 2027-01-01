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

enum class PlanBucketKind { BUCKET, IDEAS }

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
    val items: List<PlanBucketItem> = emptyList(),
    val kind: PlanBucketKind = PlanBucketKind.BUCKET,
    val clear: Boolean = false,
    val replace: Boolean = false
) {
    val grouped: List<Pair<String, List<PlanBucketItem>>>
        get() = items.groupBy { it.group.ifBlank { "Features" } }.entries.map { it.key to it.value }
}

/**
 * Shared Plan Mode Bucket List & Ideas store/parser used by both Antigravity and OpenCode.
 * - Unifies items across replies into one Bucket List per chat (preserving existing picks & Sent items).
 * - Initializes brand-new item IDs from their `defaultSelected` flag (never wiping them to 0 selected).
 * - Keeps Ideas (brainstorming) separate from concrete Bucket List build checklists.
 */
object PlanBucketStore {
    private const val PREFS = "agentx_plan_bucket"
    private const val KEY_CHECKED_PREFIX = "checked:"
    private const val KEY_KNOWN_PREFIX = "known_ids:"
    private const val KEY_BUCKET_PREFIX = "bucket:"
    private const val KEY_BUILT_PREFIX = "built:"
    private const val KEY_BUILT_IDS_PREFIX = "built_ids:"
    private const val KEY_DISMISSED_HASHES_PREFIX = "dismissed_hashes:"
    private const val KEY_APPLIED_REPLACE_PREFIX = "applied_replace:"

    const val PLAN_BUCKET_NOTE =
        "Plan Mode Bucket List: After inspecting what is needed, emit ONLY a single ```agentx-bucket JSON block listing concrete tasks/fixes grouped clearly so the user can check or uncheck what to build:\n" +
            "{\"title\":\"Bucket List\",\"replace\":true,\"groups\":[{\"name\":\"Core\",\"items\":[{\"id\":\"short_id\",\"title\":\"Short title\",\"note\":\"Plain English summary\",\"selected\":true}]}]}\n" +
            "Use \"replace\":true whenever starting a fresh Bucket List for a new topic/request (so old items do not pile up). Emit {\"clear\":true} inside ```agentx-bucket when all previous items are done or the user asks to clear the bucket.\n" +
            "Do NOT emit a duplicate ```plan block and do NOT emit ```agentx-ideas in active project Plan Mode — switch to ```plan only after the user taps Start building and exits Plan Mode.\n" +
            "Wait for the user to pick from the Bucket List and exit Plan Mode before making any edits."

    private var sp: SharedPreferences? = null

    private val _checkedByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val checkedByKey: StateFlow<Map<String, Set<String>>> = _checkedByKey.asStateFlow()

    private val _knownIdsByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    private val _bucketsByKey = MutableStateFlow<Map<String, PlanBucket>>(emptyMap())
    val bucketsByKey: StateFlow<Map<String, PlanBucket>> = _bucketsByKey.asStateFlow()

    private val _builtByKey = MutableStateFlow<Map<String, Int>>(emptyMap())
    val builtByKey: StateFlow<Map<String, Int>> = _builtByKey.asStateFlow()

    private val _builtIdsByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val builtIdsByKey: StateFlow<Map<String, Set<String>>> = _builtIdsByKey.asStateFlow()

    private val _dismissedHashesByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val dismissedHashesByKey: StateFlow<Map<String, Set<String>>> = _dismissedHashesByKey.asStateFlow()
    private val _appliedReplaceHashesByKey = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    private val _openRequests = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val openRequests: SharedFlow<String> = _openRequests.asSharedFlow()

    /** Fake running Termux command/timer circle preview inside UI Playground (zero real commands). */
    private val _mockCmdCircle = MutableStateFlow<String?>(null)
    val mockCmdCircle: StateFlow<String?> = _mockCmdCircle.asStateFlow()

    fun setMockCmdCircle(label: String?) {
        _mockCmdCircle.value = label?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun init(context: Context) {
        if (sp != null) return
        sp = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    fun chatKey(agent: AgentKind, chatId: String?): String =
        "${agent.name}:${chatId.orEmpty().ifBlank { "default" }}"

    fun requestOpen(key: String) {
        _openRequests.tryEmit(key)
    }

    private fun knownIdsFor(key: String): Set<String> {
        _knownIdsByKey.value[key]?.let { return it }
        val saved = sp?.getStringSet(KEY_KNOWN_PREFIX + key, emptySet()).orEmpty().toSet()
        _knownIdsByKey.value = _knownIdsByKey.value + (key to saved)
        return saved
    }

    private fun dismissedHashesFor(key: String): Set<String> {
        _dismissedHashesByKey.value[key]?.let { return it }
        val saved = sp?.getStringSet(KEY_DISMISSED_HASHES_PREFIX + key, emptySet()).orEmpty().toSet()
        _dismissedHashesByKey.value = _dismissedHashesByKey.value + (key to saved)
        return saved
    }

    private fun appliedReplaceHashesFor(key: String): Set<String> {
        _appliedReplaceHashesByKey.value[key]?.let { return it }
        val saved = sp?.getStringSet(KEY_APPLIED_REPLACE_PREFIX + key, emptySet()).orEmpty().toSet()
        _appliedReplaceHashesByKey.value = _appliedReplaceHashesByKey.value + (key to saved)
        return saved
    }

    /** Clears the chat's Bucket List and optionally records [recordHash] so that block won't re-populate it. */
    fun clearBucket(key: String, recordHash: Int? = null) {
        val nextDismissed = if (recordHash != null) {
            dismissedHashesFor(key) + recordHash.toString()
        } else {
            dismissedHashesFor(key)
        }
        _bucketsByKey.value = _bucketsByKey.value - key
        _checkedByKey.value = _checkedByKey.value - key
        _knownIdsByKey.value = _knownIdsByKey.value - key
        _builtByKey.value = _builtByKey.value - key
        _builtIdsByKey.value = _builtIdsByKey.value - key
        _dismissedHashesByKey.value = _dismissedHashesByKey.value + (key to nextDismissed)
        sp?.edit()
            ?.remove(KEY_BUCKET_PREFIX + key)
            ?.remove(KEY_CHECKED_PREFIX + key)
            ?.remove(KEY_KNOWN_PREFIX + key)
            ?.remove(KEY_BUILT_PREFIX + key)
            ?.remove(KEY_BUILT_IDS_PREFIX + key)
            ?.putStringSet(KEY_DISMISSED_HASHES_PREFIX + key, HashSet(nextDismissed))
            ?.apply()
    }

    /** Merges or replaces [incoming] in the chat's unified Bucket List, honoring clear/replace flags. */
    fun saveBucket(key: String, rawJson: String, incoming: PlanBucket) {
        val hash = rawJson.hashCode().toString()
        if (hash in dismissedHashesFor(key)) return
        if (incoming.clear) {
            clearBucket(key, rawJson.hashCode())
            return
        }
        if (incoming.items.isEmpty()) return

        if (incoming.replace) {
            val applied = appliedReplaceHashesFor(key)
            if (hash in applied) return
            val fresh = incoming.copy(clear = false, replace = false)
            val nextKnown = fresh.items.map { it.id }.toSet()
            val nextChecked = fresh.items.filter { it.defaultSelected }.map { it.id }.toSet()
            val nextApplied = applied + hash
            _bucketsByKey.value = _bucketsByKey.value + (key to fresh)
            _knownIdsByKey.value = _knownIdsByKey.value + (key to nextKnown)
            _checkedByKey.value = _checkedByKey.value + (key to nextChecked)
            _builtByKey.value = _builtByKey.value - key
            _builtIdsByKey.value = _builtIdsByKey.value + (key to emptySet())
            _appliedReplaceHashesByKey.value = _appliedReplaceHashesByKey.value + (key to nextApplied)
            sp?.edit()
                ?.putString(KEY_BUCKET_PREFIX + key, encodeBucket(fresh))
                ?.putStringSet(KEY_KNOWN_PREFIX + key, HashSet(nextKnown))
                ?.putStringSet(KEY_CHECKED_PREFIX + key, HashSet(nextChecked))
                ?.remove(KEY_BUILT_PREFIX + key)
                ?.remove(KEY_BUILT_IDS_PREFIX + key)
                ?.putStringSet(KEY_APPLIED_REPLACE_PREFIX + key, HashSet(nextApplied))
                ?.apply()
            return
        }

        val existing = _bucketsByKey.value[key] ?: loadBucketFromPrefs(key)
        val mergedItems = if (existing != null && existing.kind == incoming.kind) {
            val map = LinkedHashMap<String, PlanBucketItem>()
            existing.items.forEach { map[it.id] = it }
            incoming.items.forEach { map[it.id] = it }
            map.values.toList()
        } else {
            incoming.items
        }
        val unified = incoming.copy(items = mergedItems, clear = false, replace = false)
        if (existing != unified) {
            _bucketsByKey.value = _bucketsByKey.value + (key to unified)
            sp?.edit()?.putString(KEY_BUCKET_PREFIX + key, encodeBucket(unified))?.apply()
        }

        // Apply defaultSelected to any brand-new IDs never seen before (fixes 0-of-N bug!).
        val known = knownIdsFor(key)
        val currentChecked = _checkedByKey.value[key]
            ?: sp?.getStringSet(KEY_CHECKED_PREFIX + key, null)?.toSet()
            ?: emptySet()
        val built = builtIdsFor(key)
        val newItems = incoming.items.filter { it.id !in known }
        if (newItems.isNotEmpty() || key !in _checkedByKey.value) {
            val newDefaults = newItems.filter { it.defaultSelected && it.id !in built }.map { it.id }.toSet()
            val validIds = unified.items.map { it.id }.toSet()
            val nextChecked = (currentChecked.intersect(validIds) + newDefaults)
            val nextKnown = known + unified.items.map { it.id }
            _knownIdsByKey.value = _knownIdsByKey.value + (key to nextKnown)
            _checkedByKey.value = _checkedByKey.value + (key to nextChecked)
            sp?.edit()
                ?.putStringSet(KEY_KNOWN_PREFIX + key, HashSet(nextKnown))
                ?.putStringSet(KEY_CHECKED_PREFIX + key, HashSet(nextChecked))
                ?.apply()
        }
    }

    private fun loadBucketFromPrefs(key: String): PlanBucket? {
        val raw = sp?.getString(KEY_BUCKET_PREFIX + key, null)?.takeIf { it.isNotBlank() } ?: return null
        return PlanBucketParser.parseBucket(raw)
    }

    fun bucketFor(key: String): PlanBucket? {
        _bucketsByKey.value[key]?.let { return it }
        val parsed = loadBucketFromPrefs(key) ?: return null
        _bucketsByKey.value = _bucketsByKey.value + (key to parsed)
        return parsed
    }

    fun checkedIdsFor(key: String, bucket: PlanBucket): Set<String> {
        val current = _checkedByKey.value[key]
        val known = knownIdsFor(key)
        val validIds = bucket.items.map { it.id }.toSet()
        if (current != null && validIds.all { it in known }) return current.intersect(validIds)
        val saved = current ?: sp?.getStringSet(KEY_CHECKED_PREFIX + key, null)?.toSet() ?: emptySet()
        val built = builtIdsFor(key)
        val unseenDefaults = bucket.items
            .filter { it.id !in known && it.defaultSelected && it.id !in built }
            .map { it.id }
            .toSet()
        val resolved = saved.intersect(validIds) + unseenDefaults
        val nextKnown = known + validIds
        _knownIdsByKey.value = _knownIdsByKey.value + (key to nextKnown)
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

    fun toggleAll(key: String, bucket: PlanBucket) {
        val current = checkedIdsFor(key, bucket)
        val built = builtIdsFor(key)
        val pendingIds = bucket.items.filter { it.id !in built }.map { it.id }.toSet()
        val pool = pendingIds.ifEmpty { bucket.items.map { it.id }.toSet() }
        val allChecked = pool.isNotEmpty() && pool.all { it in current }
        val next = if (allChecked) current - pool else current + pool
        setChecked(key, next)
    }

    fun addCustomItem(key: String, title: String, note: String = "", group: String = "Added by you") {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val existing = _bucketsByKey.value[key] ?: loadBucketFromPrefs(key) ?: PlanBucket(title = "Bucket List", items = emptyList())
        val id = "custom_${System.currentTimeMillis()}"
        val item = PlanBucketItem(
            id = id,
            title = cleanTitle,
            note = note.trim(),
            group = group.ifBlank { "Added by you" },
            defaultSelected = true
        )
        val updated = existing.copy(items = existing.items + item)
        _bucketsByKey.value = _bucketsByKey.value + (key to updated)
        val nextChecked = (_checkedByKey.value[key] ?: checkedIdsFor(key, existing)) + id
        val nextKnown = knownIdsFor(key) + id
        _knownIdsByKey.value = _knownIdsByKey.value + (key to nextKnown)
        _checkedByKey.value = _checkedByKey.value + (key to nextChecked)
        sp?.edit()
            ?.putString(KEY_BUCKET_PREFIX + key, encodeBucket(updated))
            ?.putStringSet(KEY_KNOWN_PREFIX + key, HashSet(nextKnown))
            ?.putStringSet(KEY_CHECKED_PREFIX + key, HashSet(nextChecked))
            ?.apply()
    }

    fun markBuilt(key: String, count: Int, itemIds: Set<String> = emptySet()) {
        _builtByKey.value = _builtByKey.value + (key to count)
        val merged = builtIdsFor(key) + itemIds
        _builtIdsByKey.value = _builtIdsByKey.value + (key to merged)
        // Automatically uncheck newly built items so the user can focus on remaining items
        val remaining = (_checkedByKey.value[key].orEmpty()) - itemIds
        _checkedByKey.value = _checkedByKey.value + (key to remaining)
        sp?.edit()
            ?.putInt(KEY_BUILT_PREFIX + key, count)
            ?.putStringSet(KEY_BUILT_IDS_PREFIX + key, HashSet(merged))
            ?.putStringSet(KEY_CHECKED_PREFIX + key, HashSet(remaining))
            ?.apply()
        if (itemIds.isNotEmpty()) {
            dev.agentx.data.missions.MissionHallStore.onBucketActivity(key, itemIds.size)
        }
    }

    fun builtIdsFor(key: String): Set<String> {
        _builtIdsByKey.value[key]?.let { return it }
        val saved = sp?.getStringSet(KEY_BUILT_IDS_PREFIX + key, emptySet()).orEmpty().toSet()
        _builtIdsByKey.value = _builtIdsByKey.value + (key to saved)
        return saved
    }

    fun builtCount(key: String): Int =
        _builtByKey.value[key] ?: (sp?.getInt(KEY_BUILT_PREFIX + key, 0) ?: 0)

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

    private fun encodeBucket(bucket: PlanBucket): String {
        val groupsArr = JSONArray()
        bucket.grouped.forEach { (gName, gItems) ->
            val itemsArr = JSONArray()
            gItems.forEach { it ->
                itemsArr.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("title", it.title)
                        .put("note", it.note)
                        .put("selected", it.defaultSelected)
                )
            }
            groupsArr.put(JSONObject().put("name", gName).put("items", itemsArr))
        }
        return JSONObject()
            .put("title", bucket.title)
            .put("kind", bucket.kind.name)
            .put("groups", groupsArr)
            .toString()
    }
}

object PlanBucketParser {
    private val FENCE_BUCKET = Regex("(?s)```agentx-(?:mock-)?(?:bucket|ideas)\\s*(.*?)```")
    private val PLAN_CHECK_ITEM = Regex("^\\s*[-*]\\s*\\[([ xX/])\\]\\s*(.+)$")

    fun parseBucket(raw: String, kindFallback: PlanBucketKind = PlanBucketKind.BUCKET): PlanBucket? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return runCatching {
            val obj = JSONObject(trimmed)
            val kindStr = obj.optString("kind").trim()
            val kind = runCatching {
                if (kindStr.isNotEmpty()) PlanBucketKind.valueOf(kindStr.uppercase()) else kindFallback
            }.getOrDefault(kindFallback)
            val defaultTitle = if (kind == PlanBucketKind.IDEAS) "Ideas" else "Bucket List"
            val title = obj.optString("title").trim().ifBlank { defaultTitle }
            val clear = obj.optBoolean("clear", false)
            val replace = obj.optBoolean("replace", false)
            if (clear) {
                return@runCatching PlanBucket(title = title, items = emptyList(), kind = kind, clear = true, replace = true)
            }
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

            if (items.isEmpty()) null else PlanBucket(title = title, items = items, kind = kind, clear = false, replace = replace)
        }.getOrNull() ?: parsePlainLines(trimmed, kindFallback)
    }

    private fun parsePlainLines(text: String, kind: PlanBucketKind): PlanBucket? {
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
        val title = if (kind == PlanBucketKind.IDEAS) "Ideas" else "Bucket List"
        return if (items.isEmpty()) null else PlanBucket(title = title, items = items, kind = kind)
    }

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
        val header = if (bucket.kind == PlanBucketKind.IDEAS) {
            "Move forward with only these selected Ideas (draft a plan first or start building as requested):"
        } else {
            "Start building only the selected items from the Bucket List:"
        }
        return buildString {
            append(header).append("\n")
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
