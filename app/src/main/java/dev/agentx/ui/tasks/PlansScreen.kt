package dev.agentx.ui.tasks

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import dev.agentx.ui.components.EtaHeaderIconButton
import dev.agentx.ui.components.EtaPageHeader
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState

/**
 * Dedicated standalone Plans page styled with AgentX's native Eta UI.
 */
@Composable
internal fun PlansScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topState = rememberTopAppBarState()
    val behavior = MiuixScrollBehavior(topState)
    var showCreate by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            EtaPageHeader(
                title = "Plans",
                scrollBehavior = behavior,
                isScrolled = topState.contentOffset < -1f,
                onBack = onClose,
                actions = {
                    EtaHeaderIconButton(Icons.Outlined.Add, "New plan") { showCreate = true }
                }
            )
        }
    ) { padding ->
        PlansTabContent(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 28.dp
            ),
            showCreateExternal = showCreate,
            onDismissCreate = { showCreate = false }
        )
    }
}
