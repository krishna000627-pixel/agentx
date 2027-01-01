package dev.agentx.ui.components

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
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.preferences.GlassSurfacesSetting
import dev.agentx.domain.model.ChatMessage
import dev.agentx.domain.model.ToolCall
import dev.agentx.domain.model.ToolDetailRequests
import dev.agentx.domain.model.ToolType
import dev.agentx.theme.AppColors
import dev.agentx.theme.QuotaGreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class ChangedFileItem(
    val path: String,
    val created: Boolean,
    val added: Int,
    val removed: Int,
    val diffText: String,
    val pendingToolCalls: List<ToolCall> = emptyList()
) {
    val fileName: String get() = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
    val isAbsolutePath: Boolean get() = path.startsWith("/")
    val hasPendingDetail: Boolean get() = pendingToolCalls.isNotEmpty()
}

internal data class ReplyChangesSummary(
    val key: String,
    val files: List<ChangedFileItem>,
    val messageId: String? = null
) {
    val totalAdded: Int get() = files.sumOf { it.added }
    val totalRemoved: Int get() = files.sumOf { it.removed }
}

/** Shared state so ChatScreen renders the real-blur Review Changes sheet inside LocalChatPage. */
internal object ReplyChangesSheetController {
    private val _active = MutableStateFlow<ReplyChangesSummary?>(null)
    val active: StateFlow<ReplyChangesSummary?> = _active.asStateFlow()

    fun open(summary: ReplyChangesSummary) {
        _active.value = summary
    }

    fun close() {
        _active.value = null
    }
}

private val diffCountLineRe = Regex("""(?<!\S)\+(\d+)\s*(?:/|,|\s+)\s*[-−](\d+)(?!\S)""")
private val filePathInCmdRe = Regex("""(?:Path|path|TargetFile|targetFile|file|File)['"]?\s*[:=]\s*['"]?(/[^\s'",}]+)""")
private val hunkHeaderRe = Regex("""^@@\s*-(\d+)(?:,\d+)?\s*\+(\d+)(?:,\d+)?\s*@@""")

private val exactEditToolNames = setOf(
    "edit_file",
    "write_file",
    "create_file",
    "replace_file",
    "write_to_file",
    "replace_file_content",
    "multi_replace_file_content",
    "str_replace_editor",
    "patch_file"
)

private fun normalizeFilePath(raw: String?): String? =
    raw?.trim()?.removePrefix("file://")?.trim('"', '\'')?.takeIf { it.isNotBlank() }

private fun shortenPath(path: String, maxLen: Int = 46): String {
    if (path.length <= maxLen) return path
    val tail = path.substringAfterLast('/')
    val parent = path.substringBeforeLast('/', "")
    if (parent.isBlank()) return "…" + path.takeLast(maxLen - 1)
    val budget = (maxLen - tail.length - 5).coerceAtLeast(8)
    val head = parent.take(budget / 2 + 6)
    val endParent = parent.takeLast((budget - head.length).coerceAtLeast(4))
    return if (head.length + endParent.length + 1 >= parent.length) path else "$head…/$endParent/$tail"
}

private enum class ChangesDiffLineKind { HUNK, ADD, REMOVE, CONTEXT }

private data class ParsedDiffLine(
    val kind: ChangesDiffLineKind,
    val lineNumber: String,
    val sign: String,
    val text: String
)

private data class RawDiffRow(
    val kind: ChangesDiffLineKind,
    val oldNum: Int?,
    val newNum: Int?,
    val text: String
)

/**
 * Compacts any diff (either unified `@@` hunks OR Antigravity whole-file diffs with no headers)
 * into clean `@@ -old,n +new,m @@` hunks with [context] unchanged lines around every edit,
 * counting every single `+`/`-` across the whole file before slicing.
 */
private fun compactToUnifiedHunks(
    rawText: String,
    isCreatedFile: Boolean,
    context: Int = 3
): Triple<Int, Int, String> {
    val lines = rawText.replace("\r\n", "\n").lines()
    val hasExplicitDiffMarkers = lines.any { l ->
        hunkHeaderRe.containsMatchIn(l) ||
            (l.startsWith("+") && !l.startsWith("+++")) ||
            (l.startsWith("-") && !l.startsWith("---"))
    }

    if (!hasExplicitDiffMarkers) {
        val meaningful = lines.filterNot {
            it.isBlank() && lines.size <= 3 ||
                it.startsWith("Created file", true) ||
                it.startsWith("Successfully ", true) ||
                it.startsWith("Wrote ", true)
        }
        if (isCreatedFile && meaningful.isNotEmpty()) {
            val shown = meaningful.take(80)
            val sb = StringBuilder()
            sb.append("@@ -0,0 +1,").append(meaningful.size).append(" @@\n")
            shown.forEachIndexed { idx, line ->
                if (idx > 0) sb.append('\n')
                sb.append('+').append(line)
            }
            return Triple(meaningful.size, 0, sb.toString())
        }
        return Triple(0, 0, "")
    }

    val rows = ArrayList<RawDiffRow>(lines.size)
    var oldLine = 1
    var newLine = 1
    var added = 0
    var removed = 0
    for (line in lines) {
        if (line.startsWith("+++") || line.startsWith("---") ||
            line.startsWith("diff --git") || line.startsWith("index ") ||
            line.startsWith("\\ No newline")
        ) continue
        val hunk = hunkHeaderRe.find(line)
        if (hunk != null) {
            oldLine = hunk.groupValues[1].toIntOrNull() ?: 1
            newLine = hunk.groupValues[2].toIntOrNull() ?: 1
            rows.add(RawDiffRow(ChangesDiffLineKind.HUNK, null, null, line))
            continue
        }
        when {
            line.startsWith("+") -> {
                added++
                rows.add(RawDiffRow(ChangesDiffLineKind.ADD, null, newLine++, line.drop(1)))
            }
            line.startsWith("-") -> {
                removed++
                rows.add(RawDiffRow(ChangesDiffLineKind.REMOVE, oldLine++, null, line.drop(1)))
            }
            else -> {
                rows.add(RawDiffRow(ChangesDiffLineKind.CONTEXT, oldLine++, newLine++, line.removePrefix(" ")))
            }
        }
    }

    val changeIndices = rows.indices.filter {
        rows[it].kind == ChangesDiffLineKind.ADD || rows[it].kind == ChangesDiffLineKind.REMOVE
    }
    if (changeIndices.isEmpty()) return Triple(added, removed, "")

    val keep = BooleanArray(rows.size)
    for (idx in changeIndices) {
        val lo = maxOf(0, idx - context)
        val hi = minOf(rows.lastIndex, idx + context)
        for (k in lo..hi) {
            if (rows[k].kind != ChangesDiffLineKind.HUNK) keep[k] = true
        }
    }

    val sb = StringBuilder()
    var i = 0
    var hunkCount = 0
    while (i < rows.size) {
        if (!keep[i]) { i++; continue }
        var j = i
        while (j < rows.size && keep[j]) j++
        val slice = rows.subList(i, j)
        val oldStart = slice.firstOrNull { it.oldNum != null }?.oldNum ?: 1
        val newStart = slice.firstOrNull { it.newNum != null }?.newNum ?: 1
        val oldLen = slice.count { it.kind != ChangesDiffLineKind.ADD }
        val newLen = slice.count { it.kind != ChangesDiffLineKind.REMOVE }
        if (hunkCount > 0) sb.append('\n')
        // Reuse an explicit hunk header if one immediately preceded this slice
        val prevHunk = if (i > 0 && rows[i - 1].kind == ChangesDiffLineKind.HUNK) rows[i - 1].text else null
        sb.append(prevHunk ?: "@@ -$oldStart,$oldLen +$newStart,$newLen @@")
        for (r in slice) {
            sb.append('\n')
            when (r.kind) {
                ChangesDiffLineKind.ADD -> sb.append('+').append(r.text)
                ChangesDiffLineKind.REMOVE -> sb.append('-').append(r.text)
                else -> sb.append(' ').append(r.text)
            }
        }
        hunkCount++
        i = j
        if (sb.length > 16_000) break
    }
    return Triple(added, removed, sb.toString())
}

private fun parseCompactedDiff(diffText: String): List<ParsedDiffLine> {
    val out = ArrayList<ParsedDiffLine>()
    var oldLine = 1
    var newLine = 1
    var sawHunk = false
    for (raw in diffText.lines().take(220)) {
        if (raw.startsWith("+++") || raw.startsWith("---") || raw.startsWith("diff --git") || raw.startsWith("index ")) continue
        val hunk = hunkHeaderRe.find(raw)
        if (hunk != null) {
            sawHunk = true
            oldLine = hunk.groupValues[1].toIntOrNull() ?: 1
            newLine = hunk.groupValues[2].toIntOrNull() ?: 1
            out.add(ParsedDiffLine(ChangesDiffLineKind.HUNK, "", "", raw))
            continue
        }
        when {
            raw.startsWith("+") -> {
                val num = if (sawHunk) newLine.toString() else ""
                newLine++
                out.add(ParsedDiffLine(ChangesDiffLineKind.ADD, num, "+", raw.drop(1)))
            }
            raw.startsWith("-") -> {
                val num = if (sawHunk) oldLine.toString() else ""
                oldLine++
                out.add(ParsedDiffLine(ChangesDiffLineKind.REMOVE, num, "-", raw.drop(1)))
            }
            else -> {
                val num = if (sawHunk) newLine.toString() else ""
                oldLine++
                newLine++
                out.add(ParsedDiffLine(ChangesDiffLineKind.CONTEXT, num, "", raw.removePrefix(" ")))
            }
        }
    }
    return out
}

internal fun extractReplyChanges(message: ChatMessage): ReplyChangesSummary? {
    val byPath = LinkedHashMap<String, ChangedFileItem>()
    for (tc in message.toolCalls) {
        val lowName = tc.name.lowercase()
        val isEdit = tc.toolType == ToolType.EDIT_FILE ||
            lowName in exactEditToolNames ||
            lowName.endsWith("_edit_file") ||
            lowName.endsWith("_write_file")
        if (!isEdit) continue
        if (tc.status.equals("RUNNING", true) || tc.status.equals("FAILED", true) || tc.status.equals("TERMINATED", true)) continue

        val path = normalizeFilePath(tc.filePath)
            ?: normalizeFilePath(filePathInCmdRe.find(tc.command)?.groupValues?.getOrNull(1))
            ?: normalizeFilePath(tc.command.trim().lineSequence().firstOrNull { it.startsWith("/") })
            ?: continue

        val isCreated = tc.createdFile || lowName.contains("create") || tc.output.contains("Created file", true)
        val (hunkAdded, hunkRemoved, compactedDiff) = compactToUnifiedHunks(tc.output, isCreated)
        val countMatch = diffCountLineRe.find(tc.output)
        val added = if (hunkAdded > 0 || hunkRemoved > 0) hunkAdded else (countMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0)
        val removed = if (hunkAdded > 0 || hunkRemoved > 0) hunkRemoved else (countMatch?.groupValues?.get(2)?.toIntOrNull() ?: 0)

        val prev = byPath[path]
        val pendingCalls = (prev?.pendingToolCalls.orEmpty() + if (tc.detailPending) listOf(tc) else emptyList())
        // Skip edits that have already loaded completely yet carry no diff lines and no +/- counts,
        // so the sheet never shows empty "No inline diff recorded for this edit." entries.
        if (!tc.detailPending && compactedDiff.isBlank() && added == 0 && removed == 0) {
            if (prev == null) continue
        }
        val combinedDiff = when {
            prev == null -> compactedDiff
            compactedDiff.isBlank() -> prev.diffText
            prev.diffText.isBlank() -> compactedDiff
            prev.diffText.contains(compactedDiff) -> prev.diffText
            else -> (prev.diffText + "\n" + compactedDiff).take(20_000)
        }
        byPath[path] = ChangedFileItem(
            path = path,
            created = isCreated || prev?.created == true,
            added = (prev?.added ?: 0) + added,
            removed = (prev?.removed ?: 0) + removed,
            diffText = combinedDiff,
            pendingToolCalls = pendingCalls
        )
    }
    if (byPath.isEmpty()) return null
    return ReplyChangesSummary(key = "changes_${message.id}", files = byPath.values.toList(), messageId = message.id)
}

/** Slim pill at the end of a reply showing edited/created file count & +/− totals. */
@Composable
internal fun ReplyChangesPill(
    summary: ReplyChangesSummary,
    modifier: Modifier = Modifier
) {
    val surfaces by GlassSurfacesSetting.config.collectAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(999.dp)
    val label = "${summary.files.size} ${if (summary.files.size == 1) "file" else "files"}"

    val bgMod = if (surfaces.diff) {
        Modifier.chatGlass(shape, ChatSurface.FLOATING, opacity = 0.78f, allowLiveBackdrop = false)
    } else {
        Modifier.clip(shape).background(colors.surfaceContainerHigh, shape)
            .border(BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.35f)), shape)
    }

    Row(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .then(bgMod)
            .clickable { ReplyChangesSheetController.open(summary) }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(Icons.Outlined.Description, null, Modifier.size(13.5.dp), tint = colors.primary)
        Text(
            label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface
        )
        if (summary.totalAdded > 0) {
            Text("+${summary.totalAdded}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = AppColors.editorAddedText)
        }
        if (summary.totalRemoved > 0) {
            Text("−${summary.totalRemoved}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = AppColors.editorRemovedText)
        }
    }
}

/** In-window real-blur frosted glass Review Changes diff sheet (matches AgentX Review Changes UI). */
@Composable
internal fun BoxScope.ReplyChangesGlassSheet(
    summary: ReplyChangesSummary?,
    onDismiss: () -> Unit,
    onOpenFile: (String) -> Unit,
    allMessages: List<ChatMessage> = emptyList(),
    useServerDiffs: Boolean = false
) {
    // Re-extract live when tool details finish loading from the backend while the sheet is open.
    val stepSummary = remember(summary, allMessages) {
        val msgId = summary?.messageId
        if (msgId == null) summary
        else allMessages.firstOrNull { it.id == msgId }?.let(::extractReplyChanges) ?: summary
    }
    // Optional full diffs fetched directly from Antigravity's GetTrajectoryFileDiffs RPC (fallback to step diffs).
    val convId = remember(summary, allMessages) {
        val msgId = summary?.messageId
        allMessages.firstOrNull { it.id == msgId }?.conversationId
            ?: allMessages.lastOrNull()?.conversationId
    }
    var serverFiles by remember(summary?.key, convId) { mutableStateOf<List<ChangedFileItem>?>(null) }
    LaunchedEffect(summary?.key, convId, useServerDiffs) {
        serverFiles = null
        if (!useServerDiffs) return@LaunchedEffect
        val cid = convId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val hostAgent = allMessages.lastOrNull()?.conversationId
        if (hostAgent != cid && summary?.messageId == null) return@LaunchedEffect
        val res = runCatching {
            dev.agentx.data.remote.services.AgyConversationService.instance.getTrajectoryFileDiffs(cid)
        }.getOrNull()
        val diffs = res?.getOrNull()?.diffs?.filter { !it.is_noop && it.uri.isNotBlank() }.orEmpty()
        if (diffs.isNotEmpty()) {
            val wantedPaths = stepSummary?.files?.map { it.path.trimEnd('/') }?.toSet().orEmpty()
            val mapped = diffs.mapNotNull { d ->
                val cleanPath = dev.agentx.data.remote.HostFileUri.toPath(d.uri)
                if (wantedPaths.isNotEmpty() && wantedPaths.none { cleanPath.endsWith(it) || it.endsWith(cleanPath) }) {
                    return@mapNotNull null
                }
                val origLines = if (d.original_content.isEmpty()) emptyList() else d.original_content.lines()
                val modLines = if (d.modified_content.isEmpty()) emptyList() else d.modified_content.lines()
                if (origLines == modLines) return@mapNotNull null
                val unified = buildSimpleUnifiedDiff(origLines, modLines)
                ChangedFileItem(
                    path = cleanPath,
                    created = d.original_content.isEmpty(),
                    added = unified.added,
                    removed = unified.removed,
                    diffText = unified.text
                )
            }
            if (mapped.isNotEmpty()) serverFiles = mapped
        }
    }
    val liveSummary = remember(stepSummary, serverFiles) {
        val base = stepSummary ?: return@remember null
        val remote = serverFiles ?: return@remember base
        val merged = base.files.map { local ->
            remote.firstOrNull { it.path == local.path || it.path.endsWith(local.path) || local.path.endsWith(it.path) }
                ?: local
        } + remote.filter { r ->
            base.files.none { r.path == it.path || r.path.endsWith(it.path) || it.path.endsWith(r.path) }
        }
        base.copy(files = merged)
    }
    val visible = liveSummary != null
    val kept = remember { mutableStateOf(liveSummary) }
    if (liveSummary != null) kept.value = liveSummary
    val active = kept.value

    // Automatically request full step details (diffs) for any pending edit tool calls when opened.
    LaunchedEffect(liveSummary?.key, liveSummary?.files?.flatMap { it.pendingToolCalls }?.map { it.id }) {
        liveSummary?.files?.forEach { file ->
            file.pendingToolCalls.forEach { tc ->
                ToolDetailRequests.request(tc)
            }
        }
    }

    if (visible) BackHandler(onBack = onDismiss)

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
        val surfaces by GlassSurfacesSetting.config.collectAsState()
        val colors = MaterialTheme.colorScheme
        val sheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        val expandedPaths = remember(current.key) { mutableStateMapOf<String, Boolean>() }

        val surfaceMod = if (surfaces.diff) {
            Modifier.chatGlass(sheetShape, ChatSurface.FLOATING, opacity = 0.94f)
        } else {
            Modifier.clip(sheetShape).background(colors.surfaceContainerHigh, sheetShape)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .shadow(14.dp, sheetShape)
                .then(surfaceMod)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 14.dp)
        ) {
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .width(36.dp).height(4.dp)
                    .clip(CircleShape)
                    .background(colors.onSurfaceVariant.copy(alpha = 0.4f))
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "Review Changes",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            Spacer(Modifier.height(10.dp))

            // Top summary bar matching Review Changes screenshot
            val summaryShape = RoundedCornerShape(12.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(summaryShape)
                    .background(colors.surfaceContainerLow.copy(alpha = 0.65f), summaryShape)
                    .border(BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.30f)), summaryShape)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${current.files.size} ${if (current.files.size == 1) "file" else "files"} changed",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (current.totalAdded > 0) {
                        Text(
                            "+${current.totalAdded}",
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.editorAddedText
                        )
                    }
                    if (current.totalRemoved > 0) {
                        Text(
                            "−${current.totalRemoved}",
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.editorRemovedText
                        )
                    }
                    if (current.totalAdded == 0 && current.totalRemoved == 0) {
                        Text("0", fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                current.files.forEach { file ->
                    val open = expandedPaths[file.path] ?: (current.files.size == 1)
                    val cardShape = RoundedCornerShape(14.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(colors.surfaceContainerLow.copy(alpha = 0.58f), cardShape)
                            .border(BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.32f)), cardShape)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedPaths[file.path] = !open }
                                .padding(horizontal = 13.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        file.fileName,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val badgeText = if (file.created) "NEW" else "MODIFIED"
                                    val badgeColor = if (file.created) QuotaGreen else colors.onSurfaceVariant
                                    val badgeBg = if (file.created) QuotaGreen.copy(alpha = 0.16f)
                                    else colors.onSurfaceVariant.copy(alpha = 0.14f)
                                    Text(
                                        badgeText,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        color = badgeColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(badgeBg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    shortenPath(file.path),
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (file.added > 0) {
                                    Text(
                                        "+${file.added}",
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppColors.editorAddedText
                                    )
                                }
                                if (file.removed > 0) {
                                    Text(
                                        "−${file.removed}",
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppColors.editorRemovedText
                                    )
                                }
                                Icon(
                                    if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = colors.onSurfaceVariant
                                )
                            }
                        }

                        if (open) {
                            val parsedLines = remember(file.diffText) {
                                if (file.diffText.isNotBlank()) parseCompactedDiff(file.diffText) else emptyList()
                            }
                            if (parsedLines.isNotEmpty()) {
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))
                                Box(
                                    Modifier.fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.30f))
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Column(Modifier.widthIn(min = 340.dp)) {
                                        parsedLines.forEach { line ->
                                            when (line.kind) {
                                                ChangesDiffLineKind.HUNK -> {
                                                    Text(
                                                        line.text,
                                                        fontSize = 10.5.sp,
                                                        lineHeight = 16.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = AppColors.editorInfoText,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(AppColors.editorInfoBg.copy(alpha = 0.65f))
                                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                                else -> {
                                                    val rowBg = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> AppColors.editorAddedBg
                                                        ChangesDiffLineKind.REMOVE -> AppColors.editorRemovedBg
                                                        else -> Color.Transparent
                                                    }
                                                    val signColor = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> AppColors.editorAddedText
                                                        ChangesDiffLineKind.REMOVE -> AppColors.editorRemovedText
                                                        else -> colors.onSurfaceVariant.copy(alpha = 0.55f)
                                                    }
                                                    val textColor = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> AppColors.editorAddedText
                                                        ChangesDiffLineKind.REMOVE -> AppColors.editorRemovedText
                                                        else -> colors.onSurface.copy(alpha = 0.85f)
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(rowBg)
                                                            .padding(horizontal = 8.dp, vertical = 1.5.dp),
                                                        verticalAlignment = Alignment.Top
                                                    ) {
                                                        Text(
                                                            line.lineNumber,
                                                            fontSize = 10.5.sp,
                                                            lineHeight = 15.5.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = colors.onSurfaceVariant.copy(alpha = 0.60f),
                                                            textAlign = TextAlign.End,
                                                            modifier = Modifier.width(34.dp).padding(end = 6.dp)
                                                        )
                                                        Text(
                                                            line.sign,
                                                            fontSize = 10.5.sp,
                                                            lineHeight = 15.5.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            fontWeight = FontWeight.Bold,
                                                            color = signColor,
                                                            modifier = Modifier.width(12.dp)
                                                        )
                                                        Text(
                                                            line.text,
                                                            fontSize = 10.5.sp,
                                                            lineHeight = 15.5.sp,
                                                            fontFamily = FontFamily.Monospace,
                                                            color = textColor,
                                                            modifier = Modifier.padding(end = 12.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (file.hasPendingDetail) {
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 1.8.dp, color = colors.primary)
                                    Text("Loading diff…", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                }
                            } else if (file.added > 0 || file.removed > 0) {
                                Text(
                                    "Diff lines unavailable — tap Open file to inspect.",
                                    fontSize = 11.sp,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp)
                                )
                            }
                            if (file.isAbsolutePath) {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    Text(
                                        "Open file",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                onDismiss()
                                                onOpenFile(file.path)
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = colors.onSurface)
                    }
                }
            }
        }
    }
}

private data class SimpleDiffResult(val text: String, val added: Int, val removed: Int)

private fun buildSimpleUnifiedDiff(orig: List<String>, mod: List<String>): SimpleDiffResult {
    var prefix = 0
    while (prefix < orig.size && prefix < mod.size && orig[prefix] == mod[prefix]) prefix++
    var suffix = 0
    while (suffix < orig.size - prefix && suffix < mod.size - prefix &&
        orig[orig.size - 1 - suffix] == mod[mod.size - 1 - suffix]
    ) suffix++

    val oldEnd = orig.size - suffix
    val newEnd = mod.size - suffix
    val ctxBefore = (prefix - 2).coerceAtLeast(0)
    val ctxAfter = (suffix).coerceAtMost(2)
    val removedCount = (oldEnd - prefix).coerceAtLeast(0)
    val addedCount = (newEnd - prefix).coerceAtLeast(0)

    val out = StringBuilder()
    out.append("@@ -${ctxBefore + 1},${removedCount + (prefix - ctxBefore) + ctxAfter} +${ctxBefore + 1},${addedCount + (prefix - ctxBefore) + ctxAfter} @@\n")
    for (i in ctxBefore until prefix) out.append(' ').append(orig[i]).append('\n')
    for (i in prefix until oldEnd) out.append('-').append(orig[i]).append('\n')
    for (i in prefix until newEnd) out.append('+').append(mod[i]).append('\n')
    for (i in 0 until ctxAfter) out.append(' ').append(orig[oldEnd + i]).append('\n')
    return SimpleDiffResult(out.toString().trimEnd(), addedCount, removedCount)
}
