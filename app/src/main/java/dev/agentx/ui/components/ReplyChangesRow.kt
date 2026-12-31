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

private val diffCountLineRe = Regex("""\+(\d+)\s*/?\s*[-−](\d+)""")
private val filePathInCmdRe = Regex("""(?:Path|path|file|File)['"]?\s*[:=]\s*['"]?([^\s'",}]+)""")

internal fun extractReplyChanges(message: ChatMessage): ReplyChangesSummary? {
    val byPath = LinkedHashMap<String, ChangedFileItem>()
    for (tc in message.toolCalls) {
        val lowName = tc.name.lowercase()
        val isEdit = tc.toolType == ToolType.EDIT_FILE ||
            lowName.contains("edit_file") || lowName.contains("write_file") ||
            lowName.contains("create_file") || lowName.contains("replace_file")
        if (!isEdit) continue
        if (tc.status.equals("RUNNING", true) || tc.status.equals("FAILED", true) || tc.status.equals("TERMINATED", true)) continue
        val path = filePathInCmdRe.find(tc.command)?.groupValues?.getOrNull(1)
            ?: tc.command.trim().lineSequence().firstOrNull { it.contains('/') || it.contains('.') }
                ?.trim()?.take(120)
            ?: tc.name
        val out = tc.output
        var added = 0
        var removed = 0
        val countMatch = diffCountLineRe.find(out)
        if (countMatch != null) {
            added = countMatch.groupValues[1].toIntOrNull() ?: 0
            removed = countMatch.groupValues[2].toIntOrNull() ?: 0
        } else {
            for (line in out.lines()) {
                if (line.startsWith("+") && !line.startsWith("+++")) added++
                else if (line.startsWith("-") && !line.startsWith("---")) removed++
            }
        }
        val prev = byPath[path]
        val combinedDiff = listOfNotNull(prev?.diffText?.takeIf { it.isNotBlank() }, out.trim().take(3500).takeIf { it.isNotBlank() })
            .joinToString("\n")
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

/** In-window real-blur frosted glass Changes diff sheet (inside ChatScreen's LocalChatPage!). */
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Changes", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${current.files.size} ${if (current.files.size == 1) "file" else "files"}",
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariant
                        )
                        if (current.totalAdded > 0) {
                            Text("+${current.totalAdded}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = QuotaGreen)
                        }
                        if (current.totalRemoved > 0) {
                            Text("−${current.totalRemoved}", fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, color = AppColors.danger)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.35f))
            Spacer(Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                current.files.forEach { file ->
                    val open = expandedPaths[file.path] ?: (current.files.size == 1)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceContainerLow.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            .border(BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.3f)), RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedPaths[file.path] = !open }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                file.fileName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (file.created) {
                                Text(
                                    "new",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = QuotaGreen,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(QuotaGreen.copy(alpha = 0.14f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            if (file.added > 0) {
                                Text("+${file.added}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = QuotaGreen)
                            }
                            if (file.removed > 0) {
                                Text("−${file.removed}", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = AppColors.danger)
                            }
                            Icon(
                                if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = colors.onSurfaceVariant
                            )
                        }
                        if (open) {
                            Column(
                                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (file.diffText.isNotBlank()) {
                                    Column(
                                        Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.Black.copy(alpha = 0.25f))
                                            .horizontalScroll(rememberScrollState())
                                            .padding(8.dp)
                                    ) {
                                        file.diffText.lines().take(60).forEach { line ->
                                            val col = when {
                                                line.startsWith("+") && !line.startsWith("+++") -> QuotaGreen
                                                line.startsWith("-") && !line.startsWith("---") -> AppColors.danger
                                                line.startsWith("@@") -> colors.primary
                                                else -> colors.onSurfaceVariant
                                            }
                                            Text(
                                                line,
                                                fontSize = 10.5.sp,
                                                lineHeight = 14.sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = col
                                            )
                                        }
                                    }
                                }
                                if (file.path.startsWith("/") || file.path.contains(".")) {
                                    Text(
                                        "Open file",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.primary,
                                        modifier = Modifier.clickable {
                                            onDismiss()
                                            onOpenFile(file.path)
                                        }.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp),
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
