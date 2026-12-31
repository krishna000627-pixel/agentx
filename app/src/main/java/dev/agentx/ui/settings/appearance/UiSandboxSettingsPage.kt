package dev.agentx.ui.settings.appearance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.agentx.data.preferences.UiSandboxSetting
import dev.agentx.i18n.L
import dev.agentx.ui.settings.SettingsSection
import dev.agentx.ui.settings.components.*
import dev.agentx.ui.settings.search.SearchableSetting

/**
 * Dedicated Settings page for AgentX's UI Sandbox (Settings → Appearance → UI Sandbox).
 */
@Composable
internal fun UiSandboxSettingsPage(
    onOpenSandbox: () -> Unit,
    onOpenOfflinePreview: () -> Unit
) {
    val cfg by UiSandboxSetting.config.collectAsState()
    SettingsForm {
        part("sandbox_toggles", "switch", "settings.uiSandbox.drawerRow", "settings.uiSandbox.aiMocks") {
            SettingsCardRow {
                SearchableSetting(
                    SettingsSection.UI_SANDBOX,
                    L.settings.uiSandbox.drawerRow,
                    hint = L.settings.uiSandbox.drawerRowHint,
                    keywords = "sandbox today drawer test demo"
                ) {
                    SettingsSwitch(
                        L.settings.uiSandbox.drawerRow,
                        cfg.showInDrawer,
                        { UiSandboxSetting.update(cfg.copy(showInDrawer = it)) },
                        hint = L.settings.uiSandbox.drawerRowHint
                    )
                }
                SettingsRule()
                SearchableSetting(
                    SettingsSection.UI_SANDBOX,
                    L.settings.uiSandbox.aiMocks,
                    hint = L.settings.uiSandbox.aiMocksHint,
                    keywords = "mock ci diff plan preview ai sandbox"
                ) {
                    SettingsSwitch(
                        L.settings.uiSandbox.aiMocks,
                        cfg.aiMockBlocks,
                        { UiSandboxSetting.update(cfg.copy(aiMockBlocks = it)) },
                        hint = L.settings.uiSandbox.aiMocksHint
                    )
                }
            }
        }
        part("sandbox_open", "action", "settings.uiSandbox.openNow", "settings.uiSandbox.offlinePreview") {
            SettingsCardRow {
                SearchableSetting(
                    SettingsSection.UI_SANDBOX,
                    L.settings.uiSandbox.openNow,
                    hint = L.settings.uiSandbox.openNowHint,
                    keywords = "open chat sandbox ai test preview ci failure log"
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(onClick = onOpenSandbox)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            L.settings.uiSandbox.openNow,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            L.settings.uiSandbox.openNowHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SettingsRule()
                SearchableSetting(
                    SettingsSection.UI_SANDBOX,
                    L.settings.uiSandbox.offlinePreview,
                    hint = L.settings.uiSandbox.offlinePreviewHint,
                    keywords = "offline sheet mock ci plan preview"
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(onClick = onOpenOfflinePreview)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            L.settings.uiSandbox.offlinePreview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            L.settings.uiSandbox.offlinePreviewHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        part("sandbox_help", "note") {
            SettingsCardRow {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Try asking inside UI Playground (core read/write/command locked, auto-deletes after 3 days):",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "• \"Make a failed CI run #42000 with a Gradle error\"\n• \"Show a mock 3-file diff for testing\"\n• \"Create a 4-step demo plan\"\n• Or tap agentx://sandbox anytime",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
