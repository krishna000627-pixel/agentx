package dev.agentx.data.remote.services

import android.util.Log
import dev.agentx.data.agent.agy.AgyProvider
import dev.agentx.i18n.L
import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.data.remote.AgyHubClient.AgyMediaItem
import dev.agentx.data.remote.AgyHubClient.Companion.resolveModelEnum

import dev.agentx.data.remote.dto.AgyStreamFrameDto
import dev.agentx.data.remote.dto.AskQuestionInteractionDto
import dev.agentx.data.remote.dto.AskQuestionResponseItemDto
import dev.agentx.data.remote.dto.CancelCascadeStepsRequestDto
import dev.agentx.data.remote.dto.CascadeInteractionPayloadDto
import dev.agentx.data.remote.dto.HandleCascadeUserInteractionRequestDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

import exa.language_server_pb.ApprovalInteraction
import exa.language_server_pb.AskQuestionEntry
import exa.language_server_pb.AskQuestionInteraction
import exa.language_server_pb.AskQuestionOption
import exa.language_server_pb.AutoCommandConfig
import exa.language_server_pb.BuiltinAgentConfig
import exa.language_server_pb.CancelCascadeInvocationRequest
import exa.language_server_pb.CancelCascadeStepsRequest
import exa.language_server_pb.CascadeBrowserActionInteraction
import exa.language_server_pb.CascadeCommandsAutoExecution
import exa.language_server_pb.CascadeConfig
import exa.language_server_pb.CascadeConversationalPlannerConfig
import exa.language_server_pb.CascadeExecutorConfig
import exa.language_server_pb.CascadeMcpInteraction
import exa.language_server_pb.CascadePlannerConfig
import exa.language_server_pb.CascadeReadUrlContentInteraction
import exa.language_server_pb.CascadeToolConfig
import exa.language_server_pb.CascadeUserInteraction
import exa.language_server_pb.CodeToolConfig
import exa.language_server_pb.ConversationHistoryConfig
import exa.language_server_pb.ConversationalPlannerMode
import exa.language_server_pb.CortexTrajectorySource
import exa.language_server_pb.CustomAgentSpec
import exa.language_server_pb.DefaultAgentConfig
import exa.language_server_pb.DeleteAgentMessageRequest
import exa.language_server_pb.HandleCascadeUserInteractionRequest
import exa.language_server_pb.Media
import exa.language_server_pb.MessageDeliveryStrategy
import exa.language_server_pb.Model
import exa.language_server_pb.ModelOrAlias
import exa.language_server_pb.NotifyUserConfig
import exa.language_server_pb.PermissionInteraction
import exa.language_server_pb.PermissionScope
import exa.language_server_pb.ProjectEnvironmentConfig
import exa.language_server_pb.RunCommandToolConfig
import exa.language_server_pb.SendUserCascadeMessageRequest
import exa.language_server_pb.StartCascadeRequest
import exa.language_server_pb.TextOrScopeItem
import exa.language_server_pb.WriteToFileToolConfig
import okio.ByteString
import okio.ByteString.Companion.decodeBase64

/**
 * Dedicated RPC service for chat sessions: starting cascades, sending prompts, streaming state frames,
 * canceling invocations/steps, handling interactive approvals, and resolving blocking steps.
 */
class AgyChatService {
    companion object {
        private const val TAG = "AgyChatService"
        val instance by lazy { AgyChatService() }

        /** The tag a sent message carries in its user-input step / queued entry (same format as the hub web UI). */
        fun clientMsgTag(clientMessageId: String) = "client_msg:$clientMessageId"

        private val jsonParser = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            explicitNulls = false
        }
    }

    // Also covers direct callers outside the visible chat (e.g. a queued turn or Jarvis).
    private suspend fun providerError(cloud: Boolean): Exception? {
        if (AgyProvider.blocked()) return IllegalStateException(L.agyProvider.failed)
        if (!AgyProvider.enabled()) return null
        if (cloud) return IllegalStateException(L.agyProvider.cloud)
        if (!AgyAuthService.instance.matchesProvider(true) || AgyProvider.blocked() || !AgyProvider.enabled()) {
            return IllegalStateException(L.agyProvider.failed)
        }
        return null
    }

    private fun toModelProto(name: String?): Model? {
        if (name.isNullOrBlank()) return null
        return try {
            Model.valueOf(name)
        } catch (_: Exception) {
            null
        }
    }

    private fun buildToolConfig(
        autoPolicyVal: CascadeCommandsAutoExecution,
        planMode: Boolean,
        sandboxLocked: Boolean
    ): CascadeToolConfig {
        val lockWrites = planMode || sandboxLocked
        val denyList = when {
            sandboxLocked -> listOf("command(*)", "read_file(*)", "write_file(*)", "mcp(*)")
            planMode -> listOf("command(*)", "write_file(*)")
            else -> emptyList()
        }
        // Always send explicit permission_config (even empty grants in Default mode) so toggling
        // Plan -> Default overrides the previous Plan Mode deny rules immediately on the daemon
        // without needing to switch models first.
        val grants = exa.language_server_pb.PermissionGrantsConfig(
            allow = emptyList(),
            deny = denyList,
            ask = emptyList()
        )
        val permissionCfg = exa.language_server_pb.PermissionConfig(
            permissions_v2 = true,
            effective_permission_preset = if (denyList.isNotEmpty()) {
                exa.language_server_pb.AgentPermissionPreset.AGENT_PERMISSION_PRESET_REQUEST_REVIEW
            } else {
                exa.language_server_pb.AgentPermissionPreset.AGENT_PERMISSION_PRESET_DEFAULT
            },
            effective_grants = grants,
            default_grants = grants
        )

        return CascadeToolConfig(
            code = CodeToolConfig(force_disable = lockWrites, apply_edits = !lockWrites),
            write_to_file = WriteToFileToolConfig(force_disable = lockWrites),
            notebook_edit = exa.language_server_pb.NotebookEditToolConfig(enabled = !lockWrites),
            generate_image = exa.language_server_pb.GenerateImageToolConfig(force_disable = lockWrites),
            schedule = exa.language_server_pb.ScheduleToolConfig(enabled = !lockWrites, enable_daemon = false),
            command_status = exa.language_server_pb.CommandStatusToolConfig(force_disable = lockWrites),
            run_command = RunCommandToolConfig(
                force_disable = lockWrites,
                read_only_sandbox = lockWrites,
                disable_sandbox_bypass = lockWrites,
                auto_command_config = AutoCommandConfig(
                    auto_execution_policy = if (lockWrites) {
                        CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_OFF
                    } else autoPolicyVal
                )
            ),
            // Full isolation in UI Playground (no read, search, web, MCP, or subagent tools);
            // explicitly re-enabled in Plan / Default modes so switching back takes effect immediately.
            view_file = exa.language_server_pb.ViewFileToolConfig(force_disable = sandboxLocked),
            view_code_item = exa.language_server_pb.ViewCodeItemToolConfig(force_disable = sandboxLocked),
            grep = exa.language_server_pb.GrepToolConfig(force_disable = sandboxLocked, disable_fallback_to_local_execution = sandboxLocked),
            find = exa.language_server_pb.FindToolConfig(force_disable = sandboxLocked, disable_fallback_to_local_execution = sandboxLocked),
            list_dir = exa.language_server_pb.ListDirToolConfig(force_disable = sandboxLocked),
            code_search = exa.language_server_pb.CodeSearchToolConfig(force_disable = sandboxLocked),
            internal_search = exa.language_server_pb.InternalSearchToolConfig(force_disable = sandboxLocked),
            mcp = exa.language_server_pb.McpToolConfig(force_disable = sandboxLocked),
            search_web = exa.language_server_pb.SearchWebToolConfig(force_disable = sandboxLocked),
            read_url_content = exa.language_server_pb.ReadUrlContentToolConfig(force_disable = sandboxLocked),
            invoke_subagent = exa.language_server_pb.InvokeSubagentToolConfig(enabled = !sandboxLocked),
            disable_simple_research_tools = sandboxLocked,
            force_disable_tool_calling = sandboxLocked,
            auto_interaction_behavior = if (sandboxLocked) {
                exa.language_server_pb.AutoInteractionBehavior.AUTO_INTERACTION_BEHAVIOR_DENY_ALL
            } else exa.language_server_pb.AutoInteractionBehavior.AUTO_INTERACTION_BEHAVIOR_UNSPECIFIED,
            permission_config = permissionCfg,
            notify_user = NotifyUserConfig()
        )
    }

    private fun buildCascadeConfig(
        modelProto: Model?,
        cloud: Boolean,
        autoPolicyVal: CascadeCommandsAutoExecution,
        planMode: Boolean,
        sandboxLocked: Boolean
    ): CascadeConfig = CascadeConfig(
        planner_config = CascadePlannerConfig(
            conversational = CascadeConversationalPlannerConfig(
                planner_mode = if (planMode || sandboxLocked) ConversationalPlannerMode.CONVERSATIONAL_PLANNER_MODE_READ_ONLY
                else ConversationalPlannerMode.CONVERSATIONAL_PLANNER_MODE_DEFAULT
            ),
            tool_config = buildToolConfig(autoPolicyVal, planMode, sandboxLocked),
            requested_model = if (modelProto != null) ModelOrAlias(model = modelProto) else null,
            plan_model = if (cloud && modelProto != null) modelProto else Model.MODEL_UNSPECIFIED,
            use_ai_credits = false,
            supports_latex_rendering = true
        ),
        executor_config = CascadeExecutorConfig(use_core_direct = true, research_only = planMode || sandboxLocked),
        conversation_history_config = ConversationHistoryConfig()
    )

    private fun buildCustomAgentSpec(
        modelProto: Model?,
        cascadeConfig: CascadeConfig,
        planMode: Boolean,
        sandboxLocked: Boolean
    ): CustomAgentSpec {
        val lockWrites = planMode || sandboxLocked
        return CustomAgentSpec(
            builtin_agent = BuiltinAgentConfig(
                default_agent = DefaultAgentConfig(
                    is_google = false,
                    is_interactive = true,
                    plan_execute = planMode && !sandboxLocked
                ),
                model = modelProto ?: Model.MODEL_UNSPECIFIED,
                cascade_config = cascadeConfig
            )
        )
    }

    private fun parseAutoExecutionPolicy(policy: String): CascadeCommandsAutoExecution = when (policy) {
        "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER" -> CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_EAGER
        "CASCADE_COMMANDS_AUTO_EXECUTION_AUTO" -> CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_AUTO
        "CASCADE_COMMANDS_AUTO_EXECUTION_OFF" -> CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_OFF
        "CASCADE_COMMANDS_AUTO_EXECUTION_PROCEED_IN_SANDBOX" -> CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_PROCEED_IN_SANDBOX
        else -> CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_EAGER
    }

    /**
     * Starts a new conversation session on the daemon via typed AgyLanguageService.
     */
    suspend fun startCascade(
        cascadeId: String = UUID.randomUUID().toString(),
        modelEnum: String = "",
        workspaceUri: String = "",
        hubUrl: String = AuthPreferences.currentHubUrl,
        /** Start it as an Antigravity cloud chat (Remote Agents) in this cloud project; null = on the hub's machine. */
        cloudProjectId: String? = null,
        planMode: Boolean = false,
        sandboxLocked: Boolean = false,
        autoExecutionPolicy: String = "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER"
    ): Result<String> = withContext(Dispatchers.IO) {
        providerError(cloudProjectId != null)?.let { return@withContext Result.failure(it) }
        val cid = cascadeId
        val resolvedModelStr = resolveModelEnum(modelEnum)
        val modelProto = toModelProto(resolvedModelStr)
        val normalizedUri = if (workspaceUri.isNotBlank() && cloudProjectId == null) {
            dev.agentx.data.remote.HostFileUri.of(workspaceUri)
        } else ""
        val autoPolicyVal = if (planMode || sandboxLocked) {
            CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_OFF
        } else {
            parseAutoExecutionPolicy(autoExecutionPolicy)
        }
        // Always send explicit custom_agent_spec + permission_config for local cascades so a new
        // or restarted cascade in Default (Write) mode explicitly clears any stale deny rules
        // instead of inheriting cached Plan Mode state. Keep cloud chats unchanged unless locked.
        val lockSpec = if (cloudProjectId == null || planMode || sandboxLocked) {
            val cfg = buildCascadeConfig(
                modelProto = modelProto,
                cloud = cloudProjectId != null,
                autoPolicyVal = autoPolicyVal,
                planMode = planMode,
                sandboxLocked = sandboxLocked
            )
            buildCustomAgentSpec(modelProto, cfg, planMode, sandboxLocked)
        } else null

        val req = StartCascadeRequest(
            cascade_id = cid,
            source = CortexTrajectorySource.CORTEX_TRAJECTORY_SOURCE_CASCADE_CLIENT,
            requested_model = modelProto ?: Model.MODEL_UNSPECIFIED,
            workspace_uris = if (normalizedUri.isNotBlank()) listOf(normalizedUri) else emptyList(),
            override_workspace_uris = if (normalizedUri.isNotBlank()) listOf(normalizedUri) else emptyList(),
            custom_agent_spec = lockSpec,
            // a cloud chat: the hub runs it in a Google VM with the project's repos (as the Antigravity app does)
            backend = if (cloudProjectId != null) exa.language_server_pb.BackendType.BACKEND_TYPE_REMOTE_AICODE else exa.language_server_pb.BackendType.BACKEND_TYPE_UNSPECIFIED,
            project_env_config = cloudProjectId?.let {
                exa.language_server_pb.ProjectEnvironmentConfig(
                    project_id = it,
                    default_project_environment = exa.language_server_pb.DefaultProjectEnvironment()
                )
            }
        )

        AgyLanguageService.StartCascade().executeSafely(req).map { cid }
    }

    /**
     * Constructs and sends the full prompt message payload via typed AgyLanguageService.
     */
    suspend fun sendUserPrompt(
        cascadeId: String,
        text: String,
        modelEnum: String = "",
        thinkingBudget: Int = 8192,
        autoExecutionPolicy: String = "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER",
        media: List<AgyMediaItem> = emptyList(),
        hubUrl: String = AuthPreferences.currentHubUrl,
        // NEXT_INVOCATION runs it now (idle chat, or "Send now"); WHEN_IDLE queues it after the current work
        deliveryStrategy: MessageDeliveryStrategy = MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_WHEN_IDLE,
        // tagged `client_msg:<id>` (as the hub web UI does), so the echoed step / queued entry can be recognised
        clientMessageId: String? = null,
        // media already in daemon form (a queued message sent again with "Send now")
        rawMedia: List<Media> = emptyList(),
        // a cloud chat (Remote Agents) ignores requested_model after its start; it switches models by plan_model
        cloud: Boolean = false,
        // Antigravity slash commands (`/compact`, `/goal` …) as scope items: the hub runs a command only when its item
        // comes first, before any text (plain "/compact" text is just a prompt)
        leadingItems: List<TextOrScopeItem> = emptyList(),
        // Native Antigravity Plan mode (read-only conversational planner + plan_execute)
        planMode: Boolean = false,
        // Isolated UI Playground chat: disables ALL read/write/command/MCP tool calling at core level
        sandboxLocked: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        providerError(cloud)?.let { return@withContext Result.failure(it) }
        val resolvedModelStr = resolveModelEnum(modelEnum)
        val modelProto = toModelProto(resolvedModelStr)
        val promptText = if (text.isNotBlank()) text else if (media.isNotEmpty()) (media.firstOrNull()?.description ?: "Voice note") else ""

        val autoPolicyVal = parseAutoExecutionPolicy(autoExecutionPolicy)

        val mediaItems = media.map { m ->
            val isImageOrAudio = m.mimeType.startsWith("image/") || m.mimeType.startsWith("audio/")
            val rawBytes = if (isImageOrAudio && m.base64.isNotBlank()) {
                m.base64.decodeBase64() ?: ByteString.EMPTY
            } else ByteString.EMPTY

            Media(
                mime_type = m.mimeType,
                inline_data = rawBytes,
                duration_seconds = if (m.durationSeconds > 0) m.durationSeconds.toFloat() else 0f,
                description = m.description,
                uri = m.uri ?: "",
                display_name = m.displayName
            )
        }

        val cascadeCfg = buildCascadeConfig(modelProto, cloud, autoPolicyVal, planMode, sandboxLocked)
        val agentSpec = buildCustomAgentSpec(modelProto, cascadeCfg, planMode, sandboxLocked)
        val req = SendUserCascadeMessageRequest(
            cascade_id = cascadeId,
            // a bare command goes alone: any text after it is a message the agent answers once the command ran
            items = leadingItems + (if (promptText.isNotEmpty() || leadingItems.isEmpty()) listOf(TextOrScopeItem(text = promptText)) else emptyList()),
            media = mediaItems + rawMedia,
            cascade_config = cascadeCfg,
            custom_agent_spec = agentSpec,
            delivery_strategy = deliveryStrategy,
            tags = if (clientMessageId.isNullOrBlank()) emptyList() else listOf(clientMsgTag(clientMessageId)),
            client_message_id = clientMessageId.orEmpty()
        )

        AgyLanguageService.SendUserCascadeMessage().executeSafely(req).map { }
    }

    /**
     * Antigravity's "/" commands for a chat: its system commands (`/goal`, `/compact` …) and skills, as the agy CLI
     * lists them. [cascadeId]: the chat when the hub already has it (blank for a new chat; the model is enough then).
     */
    suspend fun getSlashCommands(
        cascadeId: String,
        workspaceUri: String,
        modelEnum: String
    ): Result<List<exa.language_server_pb.SlashCommandDefinition>> = withContext(Dispatchers.IO) {
        val modelProto = toModelProto(resolveModelEnum(modelEnum))
        val uri = workspaceUri.takeIf { it.isNotBlank() }?.let { dev.agentx.data.remote.HostFileUri.of(it) }
        val req = exa.language_server_pb.GetSlashCommandsRequest(
            cascade_id = cascadeId,
            // without a chat the hub needs the model ("plan model not specified" otherwise)
            cascade_config = CascadeConfig(
                planner_config = CascadePlannerConfig(requested_model = modelProto?.let { ModelOrAlias(model = it) })
            ),
            workspace_uris = listOfNotNull(uri),
            // the agent the app's messages run as, so the list matches what a sent command reaches
            custom_agent_spec = CustomAgentSpec(
                builtin_agent = BuiltinAgentConfig(default_agent = DefaultAgentConfig(is_google = false, is_interactive = true))
            )
        )
        AgyLanguageService.GetSlashCommands().executeSafely(req).map { it.commands }
    }

    /**
     * Direct typed passthrough for SendUserCascadeMessage
     */
    suspend fun sendUserCascadeMessage(
        request: SendUserCascadeMessageRequest,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        providerError(false)?.let { return@withContext Result.failure(it) }
        AgyLanguageService.SendUserCascadeMessage().executeSafely(request).map { }
    }

    /**
     * Streams real-time updates for an active conversation via StreamAgentStateUpdates using typed AgyLanguageService.
     */
    fun streamAgentStateUpdates(
        cascadeId: String,
        hubUrl: String = AuthPreferences.currentHubUrl,
        stepsPage: exa.language_server_pb.Slice? = null,
        disableRehydration: Boolean = false,
        executorPage: exa.language_server_pb.Slice? = null,
        subscriberId: String = UUID.randomUUID().toString()
    ): Flow<exa.language_server_pb.StreamAgentStateUpdatesResponse> {
        val req = exa.language_server_pb.StreamAgentStateUpdatesRequest(
            conversation_id = cascadeId,
            subscriber_id = subscriberId,
            trajectory_verbosity = exa.language_server_pb.ClientTrajectoryVerbosity.CLIENTTRAJECTORYVERBOSITY_CLIENT_TRAJECTORY_VERBOSITY_PROD_UI,
            initial_steps_page_bounds = stepsPage,
            // The engine reads only the last executor, never historical generator records.
            initial_generator_metadatas_page_bounds = executorPage?.let { exa.language_server_pb.Slice(0, 1) },
            initial_executor_metadatas_page_bounds = executorPage,
            disable_rehydration = disableRehydration
        )
        return AgyLanguageService.StreamAgentStateUpdates().asFlowSafely(req)
    }

    suspend fun updateAgentStatePage(request: exa.language_server_pb.AgentStatePageUpdateRequest) =
        AgyLanguageService.RequestAgentStatePageUpdate().executeSafely(request)


    /**
     * Cancels / aborts running generation or commands via typed AgyLanguageService
     */
    /** Removes a queued (pending) message from a conversation's queue (the hub web UI's "Delete"). */
    suspend fun deleteAgentMessage(
        cascadeId: String,
        messageId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        AgyLanguageService.DeleteAgentMessage().executeSafely(
            DeleteAgentMessageRequest(message_id = messageId, recipient = cascadeId)
        ).map { }
    }

    /** Delivers all queued messages for [cascadeId] immediately via SendAllQueuedMessages RPC. */
    suspend fun sendAllQueuedMessages(
        cascadeId: String,
        modelEnum: String = "",
        autoExecutionPolicy: String = "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER",
        cloud: Boolean = false,
        planMode: Boolean = false,
        sandboxLocked: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        providerError(cloud)?.let { return@withContext Result.failure(it) }
        val modelProto = toModelProto(resolveModelEnum(modelEnum))
        val autoPolicyVal = if (planMode || sandboxLocked) {
            CascadeCommandsAutoExecution.CASCADE_COMMANDS_AUTO_EXECUTION_OFF
        } else {
            parseAutoExecutionPolicy(autoExecutionPolicy)
        }
        val cfg = buildCascadeConfig(modelProto, cloud, autoPolicyVal, planMode, sandboxLocked)
        AgyLanguageService.SendAllQueuedMessages().executeSafely(
            exa.language_server_pb.SendAllQueuedMessagesRequest(
                cascade_id = cascadeId,
                cascade_config = cfg
            )
        ).map { }
    }

    /** Fetches Antigravity Remote Control status & companion URL via GetRemoteControlInfo RPC. */
    suspend fun getRemoteControlInfo(): Result<exa.language_server_pb.GetRemoteControlInfoResponse> =
        withContext(Dispatchers.IO) {
            AgyLanguageService.GetRemoteControlInfo().executeSafely(
                exa.language_server_pb.GetRemoteControlInfoRequest()
            )
        }

    /** The hub lists tasks for every chat. Keep other chats out of the selected chat's state. */
    suspend fun listBackgroundTasks(id: String): Result<List<exa.language_server_pb.TaskSnapshot>> =
        withContext(Dispatchers.IO) {
            providerError(false)?.let { return@withContext Result.failure(it) }
            AgyLanguageService.ListBackgroundTasks().executeSafely(exa.language_server_pb.ListBackgroundTasksRequest())
                .map { response -> response.tasks.mapNotNull { if (it.conversation_id == id) it.task else null } }
        }

    suspend fun cancelCascadeInvocation(
        cascadeId: String,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        AgyLanguageService.CancelCascadeInvocation().executeSafely(
            CancelCascadeInvocationRequest(
                cascade_id = cascadeId,
                kill_background_tasks = true
            )
        ).map { }
    }

    /**
     * Selectively cancels specific step indices without aborting the entire cascade session.
     */
    suspend fun cancelCascadeSteps(
        cascadeId: String,
        stepIndices: List<Int>,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        AgyLanguageService.CancelCascadeSteps().executeSafely(
            CancelCascadeStepsRequest(
                cascade_id = cascadeId,
                step_indices = stepIndices
            )
        ).map { }
    }

    /**
     * Handles interactive user approval or denial for cascade permission steps.
     */
    suspend fun handleCascadeUserInteraction(
        cascadeId: String,
        stepIndex: Int,
        trajectoryId: String = "",
        allow: Boolean = true,
        scope: String = "PERMISSION_SCOPE_ONCE",
        userDenyInstruction: String = "",
        interactionType: String = "permission",
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val permScope = when (scope.uppercase()) {
            "PERMISSION_SCOPE_CONVERSATION", "CONVERSATION" -> PermissionScope.PERMISSION_SCOPE_CONVERSATION
            "PERMISSION_SCOPE_WORKSPACE", "WORKSPACE", "PERMISSION_SCOPE_PROJECT", "PROJECT" -> PermissionScope.PERMISSION_SCOPE_PROJECT
            "PERMISSION_SCOPE_GLOBAL", "GLOBAL", "PERMISSION_SCOPE_PERMANENT" -> PermissionScope.PERMISSION_SCOPE_GLOBAL
            else -> PermissionScope.PERMISSION_SCOPE_ONCE
        }

        val interaction = when (interactionType.lowercase()) {
            "mcp" -> CascadeUserInteraction(
                trajectory_id = trajectoryId,
                step_index = stepIndex,
                mcp = CascadeMcpInteraction(confirm = allow)
            )
            "approvalinteraction", "approval_interaction" -> CascadeUserInteraction(
                trajectory_id = trajectoryId,
                step_index = stepIndex,
                approval_interaction = ApprovalInteraction(confirm = allow)
            )
            "readurlcontent", "read_url_content" -> CascadeUserInteraction(
                trajectory_id = trajectoryId,
                step_index = stepIndex,
                read_url_content = CascadeReadUrlContentInteraction(confirm = allow)
            )
            "browseraction", "browser_action" -> CascadeUserInteraction(
                trajectory_id = trajectoryId,
                step_index = stepIndex,
                browser_action = CascadeBrowserActionInteraction(confirm = allow)
            )
            else -> CascadeUserInteraction(
                trajectory_id = trajectoryId,
                step_index = stepIndex,
                permission = PermissionInteraction(
                    allow = allow,
                    scope = if (allow) permScope else PermissionScope.PERMISSION_SCOPE_ONCE,
                    user_deny_instruction = if (!allow) userDenyInstruction.ifBlank { "User rejected this command." } else ""
                )
            )
        }

        val req = HandleCascadeUserInteractionRequest(
            cascade_id = cascadeId,
            interaction = interaction
        )

        val result = AgyLanguageService.HandleCascadeUserInteraction().executeSafely(req).map { }
        if (result.isSuccess) {
            Log.d(TAG, "handleCascadeUserInteraction succeeded via typed AgyLanguageService (type=$interactionType)")
            return@withContext result
        }

        result
    }

    /**
     * Handles interactive ask_question tool submissions and skips with structured responses.
     */
    suspend fun handleAskQuestionInteraction(
        cascadeId: String,
        stepIndex: Int,
        trajectoryId: String = "",
        responses: List<AskQuestionResponseItemDto>,
        hubUrl: String = AuthPreferences.currentHubUrl
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val entries = responses.map { item ->
            AskQuestionEntry(
                question = item.question,
                options = item.options.map { opt ->
                    AskQuestionOption(
                        id = opt.id,
                        text = opt.text.ifBlank { opt.label }
                    )
                },
                is_multi_select = item.isMultiSelect ?: false,
                selected_option_ids = item.selectedOptionIds ?: emptyList(),
                write_in_response = item.writeInResponse ?: "",
                skipped = item.skipped ?: false
            )
        }

        val allSkipped = responses.isNotEmpty() && responses.all { it.skipped == true }
        val interaction = CascadeUserInteraction(
            trajectory_id = trajectoryId,
            step_index = stepIndex,
            ask_question = AskQuestionInteraction(
                responses = entries,
                cancelled = allSkipped
            )
        )

        val req = HandleCascadeUserInteractionRequest(
            cascade_id = cascadeId,
            interaction = interaction
        )

        AgyLanguageService.HandleCascadeUserInteraction().executeSafely(req).map { }
    }
}

