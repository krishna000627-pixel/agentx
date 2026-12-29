package dev.agentx.ui.settings.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.agentx.i18n.L
import dev.agentx.ui.components.LocalTalkBackOn
import dev.agentx.ui.components.NavigationIcon
import dev.agentx.ui.components.moveTalkBackFocus
import dev.agentx.ui.components.talkBackFocusMark
import dev.agentx.ui.settings.LocalSettingsPresented
import dev.agentx.ui.settings.components.*

internal data class OrderItem(
    val title: String,
    val icon: ImageVector,
    val modifier: Modifier,
    val image: String? = null,
    val editIcon: (() -> Unit)? = null
)

/**
 * Clean Eta grouped reorder list with reliable one-tap up/down controls, drag handle,
 * and plain add/remove buttons instead of cramped checkbox rows.
 */
@Composable
internal fun OrderGroups(
    shown: List<String>,
    all: List<String>,
    minShown: Int,
    save: (List<String>) -> Unit,
    item: @Composable (String) -> OrderItem
) {
    val canRemovePage = shown.count { it in all } > minShown
    val bounds = remember { mutableMapOf<String, Rect>() }
    val commit by rememberUpdatedState(save)
    val talkBack = LocalTalkBackOn.current
    val view = LocalView.current
    val presented = LocalSettingsPresented.current
    var focus by remember { mutableStateOf<Pair<String, Int>?>(null) }

    listOf(shown, all - shown.toSet()).forEachIndexed { group, ids ->
        if (ids.isEmpty()) return@forEachIndexed
        val active = group == 0
        if (!active && shown.isNotEmpty()) Spacer(Modifier.height(SettingsGap))
        SettingsGroupLabel(if (active) L.settings.alpha.shown else L.settings.alpha.available)
        SettingsCardRow {
            Column(Modifier.semantics { collectionInfo = CollectionInfo(ids.size, 1) }) {
                ids.forEachIndexed { index, id ->
                    key(id) {
                        val row = item(id)
                        val canToggle = !active || id !in all || canRemovePage
                        val movable = active && shown.size > 1
                        val requester = remember { FocusRequester() }
                        val reveal = remember { BringIntoViewRequester() }
                        val mark = "settings-order:$id"
                        var delta by remember(shown) { mutableFloatStateOf(0f) }

                        fun move(to: Int, restoreFocus: Boolean = true): Boolean {
                            if (!active || to == index || to !in shown.indices) return false
                            focus = if (restoreFocus) id to to else null
                            commit(shown.toMutableList().apply { removeAt(index); add(to, id) })
                            return true
                        }

                        LaunchedEffect(focus, shown, presented) {
                            if (presented && focus == (id to index) && movable) {
                                withFrameNanos { }
                                reveal.bringIntoView()
                                if (talkBack) {
                                    withFrameNanos { }
                                    if (!moveTalkBackFocus(view, mark)) requester.requestFocus()
                                } else requester.requestFocus()
                                focus = null
                            }
                        }

                        val up = L.settings.dialog.moveUp
                        val down = L.settings.dialog.moveDown
                        val position = L.settings.alpha.itemPosition(index + 1, ids.size)
                        val actions = buildList {
                            if (active && index > 0) add(CustomAccessibilityAction(up) { move(index - 1) })
                            if (active && index < shown.lastIndex) add(CustomAccessibilityAction(down) { move(index + 1) })
                        }

                        Column(
                            Modifier
                                .zIndex(if (delta != 0f) 1f else 0f)
                                .onGloballyPositioned {
                                    bounds[id] = Rect(
                                        it.positionInRoot(),
                                        Size(it.size.width.toFloat(), it.size.height.toFloat())
                                    )
                                }
                        ) {
                            if (index > 0) SettingsRule(start = 52.dp)
                            Row(
                                row.modifier
                                    .fillMaxWidth()
                                    .graphicsLayer { translationY = delta }
                                    .background(settingsCardColor())
                                    .heightIn(min = 54.dp)
                                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (row.editIcon != null) {
                                    IconButton(onClick = row.editIcon, modifier = Modifier.size(36.dp)) {
                                        NavigationIcon(
                                            row.icon,
                                            row.image,
                                            L.settings.bottomNav.changeIcon + " · " + row.title,
                                            Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    Icon(
                                        row.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = if (active) MaterialTheme.colorScheme.onSurface
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(14.dp))
                                }

                                Text(
                                    row.title,
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) },
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 15.5.sp,
                                    lineHeight = 20.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (active) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (movable) {
                                    IconButton(
                                        onClick = { move(index - 1) },
                                        enabled = index > 0,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Outlined.KeyboardArrowUp, up, Modifier.size(20.dp))
                                    }
                                    IconButton(
                                        onClick = { move(index + 1) },
                                        enabled = index < shown.lastIndex,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Outlined.KeyboardArrowDown, down, Modifier.size(20.dp))
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        if (canToggle) commit(if (active) shown - id else shown + id)
                                    },
                                    enabled = canToggle,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .toggleable(active, enabled = canToggle, role = Role.Switch) { checked ->
                                            commit(if (checked) shown + id else shown - id)
                                        }
                                ) {
                                    Icon(
                                        imageVector = if (active) Icons.Outlined.RemoveCircleOutline
                                            else Icons.Outlined.AddCircleOutline,
                                        contentDescription = row.title,
                                        modifier = Modifier.size(21.dp),
                                        tint = when {
                                            !canToggle -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
                                            active -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }

                                if (movable) {
                                    Icon(
                                        Icons.Outlined.DragHandle,
                                        contentDescription = L.settings.personal.move + " · " + row.title,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .size(38.dp)
                                            .focusRequester(requester)
                                            .bringIntoViewRequester(reveal)
                                            .talkBackFocusMark(mark)
                                            .settingsFocusRing()
                                            .onKeyEvent {
                                                if (it.type != KeyEventType.KeyDown) false else when (it.key) {
                                                    Key.DirectionUp -> move(index - 1)
                                                    Key.DirectionDown -> move(index + 1)
                                                    else -> false
                                                }
                                            }
                                            .semantics {
                                                customActions = actions
                                                stateDescription = position
                                            }
                                            .focusable()
                                            .pointerInput(shown, id) {
                                                detectDragGestures(
                                                    onDragCancel = { delta = 0f },
                                                    onDragEnd = {
                                                        val center = bounds[id]?.center?.y
                                                        if (center != null) {
                                                            move(shown.count { other ->
                                                                other != id && (bounds[other]?.center?.y ?: Float.MAX_VALUE) < center + delta
                                                            }, restoreFocus = false)
                                                        }
                                                        delta = 0f
                                                    }
                                                ) { change, drag ->
                                                    change.consume()
                                                    val here = bounds[id] ?: return@detectDragGestures
                                                    val first = bounds[shown.first()]?.center?.y ?: here.center.y
                                                    val last = bounds[shown.last()]?.center?.y ?: here.center.y
                                                    delta = (delta + drag.y).coerceIn(
                                                        minOf(0f, first - here.center.y - 1f),
                                                        maxOf(0f, last - here.center.y + 1f)
                                                    )
                                                }
                                            }
                                            .padding(8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
