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
    val diffText: String
) {
    val fileName: String get() = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
    val isAbsolutePath: Boolean get() = path.startsWith("/")
}

internal data class ReplyChangesSummary(
    val key: String,
    val files: List<ChangedFileItem>
) {
    val totalAdded: Int get() = files.sumOf { it.added }
    val totalRemoved: Int get() = files.sumOf { it.removed }
}

/** Shared state so ChatScreen renders the real-blur Changes sheet inside LocalChatPage. */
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

private fun normalizeFilePath(raw: String?): String? {
    val cleaned = raw?.trim()
        ?.removePrefix("file://")
        ?.trim('"', '\'')
        ?.takeIf { it.isNotBlank() }
        ?: return null
    return cleaned
}

private fun shortenPath(path: String, maxLen: Int = 48): String {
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

private fun parseUnifiedDiff(diffText: String): List<ParsedDiffLine> {
    val out = ArrayList<ParsedDiffLine>()
    var oldLine = 1
    var newLine = 1
    var sawHunk = false
    for (raw in diffText.lines().take(120)) {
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

        val out = tc.output.trim()
        val looksLikeDiff = out.contains("@@") ||
            out.lines().any { l ->
                (l.startsWith("+") && !l.startsWith("+++")) ||
                    (l.startsWith("-") && !l.startsWith("---"))
            }

        var added = 0
        var removed = 0
        val countMatch = diffCountLineRe.find(out)
        if (countMatch != null) {
            added = countMatch.groupValues[1].toIntOrNull() ?: 0
            removed = countMatch.groupValues[2].toIntOrNull() ?: 0
        } else if (looksLikeDiff) {
            for (line in out.lines()) {
                if (line.startsWith("+") && !line.startsWith("+++")) added++
                else if (line.startsWith("-") && !line.startsWith("---")) removed++
            }
        }

        val diffSnippet = if (looksLikeDiff) out.take(4000) else ""
        val prev = byPath[path]
        val combinedDiff = when {
            prev == null -> diffSnippet
            diffSnippet.isBlank() -> prev.diffText
            prev.diffText.isBlank() -> diffSnippet
            prev.diffText.contains(diffSnippet) -> prev.diffText
            else -> (prev.diffText + "\n" + diffSnippet).take(5000)
        }
        byPath[path] = ChangedFileItem(
            path = path,
            created = tc.createdFile || prev?.created == true || lowName.contains("create") || out.contains("Created file", true),
            added = (prev?.added ?: 0) + added,
            removed = (prev?.removed ?: 0) + removed,
            diffText = combinedDiff
        )
    }
    if (byPath.isEmpty()) return null
    return ReplyChangesSummary(key = "changes_${message.id}", files = byPath.values.toList())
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
        Modifier.chatGlass(shape, ChatSurface.FLOATING, opacity = 0.92f)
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
            Text("+${summary.totalAdded}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = QuotaGreen)
        }
        if (summary.totalRemoved > 0) {
            Text("−${summary.totalRemoved}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, color = AppColors.danger)
        }
    }
}

/** In-window real-blur frosted glass Review Changes diff sheet (inside ChatScreen's LocalChatPage!). */
@Composable
internal fun BoxScope.ReplyChangesGlassSheet(
    summary: ReplyChangesSummary?,
    onDismiss: () -> Unit,
    onOpenFile: (String) -> Unit
) {
    val visible = summary != null
    val kept = remember { mutableStateOf(summary) }
    if (summary != null) kept.value = summary
    val active = kept.value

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

            // Top summary bar matching Review Changes design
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
                            color = QuotaGreen
                        )
                    }
                    if (current.totalRemoved > 0) {
                        Text(
                            "−${current.totalRemoved}",
                            fontSize = 12.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.danger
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
                                        color = QuotaGreen
                                    )
                                }
                                if (file.removed > 0) {
                                    Text(
                                        "−${file.removed}",
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AppColors.danger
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
                                if (file.diffText.isNotBlank()) parseUnifiedDiff(file.diffText) else emptyList()
                            }
                            if (parsedLines.isNotEmpty()) {
                                HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.25f))
                                Box(
                                    Modifier.fillMaxWidth()
                                        .background(Color.Black.copy(alpha = 0.28f))
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Column(Modifier.widthIn(min = 320.dp)) {
                                        parsedLines.forEach { line ->
                                            when (line.kind) {
                                                ChangesDiffLineKind.HUNK -> {
                                                    Text(
                                                        line.text,
                                                        fontSize = 10.5.sp,
                                                        lineHeight = 16.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        color = colors.primary.copy(alpha = 0.85f),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .background(colors.primary.copy(alpha = 0.11f))
                                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                                else -> {
                                                    val rowBg = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> QuotaGreen.copy(alpha = 0.16f)
                                                        ChangesDiffLineKind.REMOVE -> AppColors.danger.copy(alpha = 0.16f)
                                                        else -> Color.Transparent
                                                    }
                                                    val signColor = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> QuotaGreen
                                                        ChangesDiffLineKind.REMOVE -> AppColors.danger
                                                        else -> colors.onSurfaceVariant.copy(alpha = 0.55f)
                                                    }
                                                    val textColor = when (line.kind) {
                                                        ChangesDiffLineKind.ADD -> colors.onSurface
                                                        ChangesDiffLineKind.REMOVE -> colors.onSurface.copy(alpha = 0.92f)
                                                        else -> colors.onSurface.copy(alpha = 0.80f)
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
                                                            color = colors.onSurfaceVariant.copy(alpha = 0.55f),
                                                            textAlign = TextAlign.End,
                                                            modifier = Modifier.width(30.dp).padding(end = 6.dp)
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
                            } else {
                                Text(
                                    "No inline diff recorded for this edit.",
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
