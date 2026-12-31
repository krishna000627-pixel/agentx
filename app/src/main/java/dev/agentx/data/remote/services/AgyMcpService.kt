package dev.agentx.data.remote.services

import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.domain.model.McpServerSpec
import dev.agentx.domain.model.McpServerState
import dev.agentx.domain.model.McpToolInfo
import exa.language_server_pb.CompleteMcpOAuthRequest
import exa.language_server_pb.DisconnectMcpOAuthRequest
import exa.language_server_pb.GetMcpServerStatesRequest
import exa.language_server_pb.RefreshMcpServersRequest
import exa.language_server_pb.SubscribeToMcpServerStatesRequest
import exa.language_server_pb.ToggleMcpServerRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Dedicated RPC service for Model Context Protocol (MCP) server states, refreshing, toggling,
 * live state streaming, and OAuth sign-in / sign-out.
 * Uses typed Square Wire AgyLanguageService gRPC client.
 */
class AgyMcpService {
    companion object {
        private const val TAG = "AgyMcpService"
        val instance by lazy { AgyMcpService() }
    }

    private fun exa.language_server_pb.McpServerState.toDomain(): McpServerState {
        val spec = this.spec
        val name = spec?.server_name?.takeIf { it.isNotBlank() } ?: "mcp_server"
        val envMap = spec?.env ?: emptyMap()
        val headersMap = spec?.headers ?: emptyMap()
        val disabled = spec?.disabled ?: false

        val domainSpec = McpServerSpec(
            serverName = name,
            command = spec?.command ?: "",
            args = spec?.args ?: emptyList(),
            env = envMap,
            serverUrl = spec?.server_url ?: "",
            headers = headersMap,
            disabled = disabled,
            cwd = spec?.cwd ?: ""
        )

        val toolsList = this.tools.map { t ->
            McpToolInfo(
                name = t.name,
                description = t.description,
                inputSchema = t.json_schema_string
            )
        }

        return McpServerState(
            name = name,
            spec = domainSpec,
            status = this.status.name,
            error = this.error.takeIf { it.isNotBlank() },
            tools = toolsList,
            instructions = this.instructions.takeIf { it.isNotBlank() },
            isEnabled = !disabled
        )
    }

    suspend fun getMcpServerStates(hubUrl: String = AuthPreferences.currentHubUrl): Result<List<McpServerState>> = withContext(Dispatchers.IO) {
        val req = GetMcpServerStatesRequest()
        settingsClient(hubUrl).GetMcpServerStates().executeSafely(req).map { res ->
            res.states.map { it.toDomain() }
        }
    }

    /** Streams live MCP server state updates (loading/ready/error/tools) from Antigravity. */
    fun subscribeToMcpServerStates(hubUrl: String = AuthPreferences.currentHubUrl): Flow<Pair<List<McpServerState>, Boolean>> =
        settingsClient(hubUrl).SubscribeToMcpServerStates()
            .asFlowSafely(SubscribeToMcpServerStatesRequest())
            .map { res -> res.states.map { it.toDomain() } to res.is_loading }

    /** Completes an MCP server's OAuth sign-in using the authorization code. */
    suspend fun completeMcpOAuth(
        serverName: String,
        authorizationCode: String,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        settingsClient(hubUrl).CompleteMcpOAuth().executeSafely(
            CompleteMcpOAuthRequest(
                server_name = serverName,
                authorization_code = authorizationCode.trim()
            )
        ).map { }
    }

    /** Disconnects an OAuth account from an MCP server. */
    suspend fun disconnectMcpOAuth(
        serverName: String,
        account: String = "",
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        settingsClient(hubUrl).DisconnectMcpOAuth().executeSafely(
            DisconnectMcpOAuthRequest(
                server_name = serverName,
                account = account.trim()
            )
        ).map { }
    }

    suspend fun refreshMcpServers(hubUrl: String = AuthPreferences.currentHubUrl): Result<Unit> = withContext(Dispatchers.IO) {
        val req = RefreshMcpServersRequest()
        settingsClient(hubUrl).RefreshMcpServers().executeSafely(req).map { }
    }

    suspend fun toggleMcpServer(serverName: String, enabled: Boolean, hubUrl: String = AuthPreferences.currentHubUrl): Result<Unit> = withContext(Dispatchers.IO) {
        val req = ToggleMcpServerRequest(
            server_name = serverName,
            enabled = enabled
        )
        settingsClient(hubUrl).ToggleMcpServer().executeSafely(req).map { }
    }
}
