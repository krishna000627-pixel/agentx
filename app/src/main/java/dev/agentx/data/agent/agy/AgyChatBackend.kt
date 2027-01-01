package dev.agentx.data.agent.agy

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.agentx.data.attention.AttentionHub
import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.data.remote.AgyHubClient
import dev.agentx.data.remote.SystemConnectionState
import dev.agentx.data.remote.services.AgyModelService
import dev.agentx.domain.model.AiModel
import dev.agentx.domain.model.ChatMessage
import dev.agentx.domain.model.ChatAttachment
import dev.agentx.domain.model.Conversation
import dev.agentx.domain.model.MessageRole
import dev.agentx.domain.model.ModelQuota
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import android.util.Log
import org.json.JSONObject
import java.util.UUID
import dev.agentx.data.agent.queue.QueueDelivery
import dev.agentx.data.agent.queue.PendingMessage
import dev.agentx.data.agent.queue.QueueTurn
import dev.agentx.data.agent.AgentChatBackend
import dev.agentx.data.agent.RunningCommand
import dev.agentx.data.agent.RunningCommandKillScope
import dev.agentx.data.agent.canStop
import dev.agentx.domain.model.AgentKind
import dev.agentx.data.agent.ChatSessionStore
import dev.agentx.data.agent.ComposerStart
import dev.agentx.ui.chat.PendingToolApproval
import kotlinx.coroutines.CoroutineScope
import dev.agentx.i18n.L

/**
 * Antigravity (agy --hub) chat backend: conversation sync, live trajectory stream, prompts, approvals,
 * auth, models and quotas. Moved out of ChatViewModel unchanged; it writes the on-screen chat state into [store].
 */
class AgyChatBackend(
    private val application: Application,
    private val backendScope: CoroutineScope,
    private val authPrefs: AuthPreferences,
    private val store: ChatSessionStore,
    private val isNetworkConnectedProvider: () -> Boolean,
    private val onHubOnline: () -> Unit,
    /** Long outputs of finished tool steps show as previews, read whole when their card is opened (the chat screen's chats only). */
    toolPreviews: Boolean = false
) : AgentChatBackend {

    override val kind = AgentKind.AGY
    private val liveCommands = AgyCommands()
    override val runningCommands = liveCommands.commands

    override suspend fun killRunningCommand(command: RunningCommand): Boolean {
        val index = command.stepIndex ?: return false
        if (!canStop(command, RunningCommandKillScope.COMMAND) ||
            activeStreamConversationId != command.conversationId) return false
        return agyHubClient.cancelCascadeSteps(command.conversationId, listOf(index)).isSuccess
    }

    private val _conversations = store.conversations
    override val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _currentConversation = store.currentConversation
    override val currentConversation: StateFlow<Conversation?> = _currentConversation.asStateFlow()

    private val _messages = store.messages
    override val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _conversationError = store.conversationError
    override val conversationError: StateFlow<String?> = _conversationError.asStateFlow()

    private val _userEmail = store.userEmail
    private val _attachments = store.attachments
    private val _terminatedToolDialog = store.terminatedToolDialog

    private fun isNetworkConnected(): Boolean = isNetworkConnectedProvider()

    val agyBridgeService = dev.agentx.data.remote.AgyBridgeService.instance
    val systemConnectionState: StateFlow<SystemConnectionState> = combine(
        agyBridgeService.systemConnectionState, AgyProvider.state
    ) { conn, provider ->
        if (conn !is SystemConnectionState.Connected || (!provider.pending && !provider.enabled) ||
            !AgyProvider.local()) conn
        else when {
            provider.pending && provider.busy -> conn.copy(hubStatus = "starting", error = null)
            provider.pending || conn.status == dev.agentx.data.remote.SystemStatus.UNAUTHENTICATED ->
                conn.copy(error = L.agyProvider.failed)
            conn.isAuthChecking -> conn.copy(hubStatus = "starting")
            else -> conn
        }
    }.stateIn(backendScope, SharingStarted.Eagerly, agyBridgeService.systemConnectionState.value)
    val hubStatus: StateFlow<dev.agentx.data.remote.AgyHubStatus> = agyBridgeService.hubStatus
    val agyHubClient = dev.agentx.data.remote.AgyHubClient()
    val trajectoryEngine = dev.agentx.domain.chat.TrajectoryEngine(toolPreviews)
    val speechManager = dev.agentx.data.audio.AgyAudioTranscriptionManager(agyHubClient) {
        AuthPreferences.currentHubUrl
    }

    private val _hasReceivedInitialSync = MutableStateFlow(false)
    val hasReceivedInitialSync: StateFlow<Boolean> = _hasReceivedInitialSync.asStateFlow()

    private val _isConversationsLoading = MutableStateFlow(true)
    val isConversationsLoading: StateFlow<Boolean> = _isConversationsLoading.asStateFlow()

    val artifacts: StateFlow<List<dev.agentx.domain.model.ArtifactSnapshot>> = trajectoryEngine.artifacts

    val pendingApprovals: StateFlow<List<PendingToolApproval>> = _messages.map { msgs ->
        msgs.filter { it.role == dev.agentx.domain.model.MessageRole.ASSISTANT }
            .flatMap { msg ->
                msg.toolCalls.filter { it.status == "PENDING_APPROVAL" && it.toolType != dev.agentx.domain.model.ToolType.ASK_CHOICE }
                    .distinctBy { it.stepIndex }
                    .map { PendingToolApproval(it, msg.id) }
            }
    }.stateIn(backendScope, SharingStarted.Eagerly, emptyList())

    private val _isStreaming = MutableStateFlow(false)
    override val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()
    private val _queueTurn = MutableStateFlow<QueueTurn?>(null)
    override val queueTurn: StateFlow<QueueTurn?> = _queueTurn.asStateFlow()

    private val _availableModels = MutableStateFlow<List<AiModel>>(AiModel.DEFAULT_MODELS)
    val availableModels: StateFlow<List<AiModel>> = _availableModels.asStateFlow()

    private val planBlockedSteps = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    // an opened card whose step came without its detail reads that one step (asked through the chat's ViewModel)
    override fun requestToolDetail(toolCall: dev.agentx.domain.model.ToolCall) = loadFullStep(toolCall)

    private val _enabledModelIds = MutableStateFlow<Set<String>?>(null)
    val enabledModelIds: StateFlow<Set<String>?> = _enabledModelIds.asStateFlow()

    private val _enabledModels = MutableStateFlow<List<AiModel>>(AiModel.DEFAULT_MODELS)
    val enabledModels: StateFlow<List<AiModel>> = _enabledModels.asStateFlow()

    private val _isRefreshingModels = MutableStateFlow(false)
    val isRefreshingModels: StateFlow<Boolean> = _isRefreshingModels.asStateFlow()

    private val _selectedModelId = MutableStateFlow("")
    val selectedModelId: StateFlow<String> = _selectedModelId.asStateFlow()

    // Native Antigravity Plan mode (mirrors OpenCode's Build / Plan switcher)
    private val modePrefs by lazy {
        application.getSharedPreferences("agentx_agy_mode", android.content.Context.MODE_PRIVATE)
    }
    /** Per-chat Plan Mode state so toggling Plan Mode in one chat never affects other or new chats. */
    private val planModeChats: MutableSet<String> by lazy {
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply {
            addAll(modePrefs.getStringSet("plan_mode_chats", emptySet()).orEmpty())
        }
    }
    private val _planMode = MutableStateFlow(false)
    val planMode: StateFlow<Boolean> = _planMode.asStateFlow()
    private val _sideQuestion = MutableStateFlow<dev.agentx.ui.components.SideQuestionState?>(null)
    /** Active `/btw` read-only side-question sheet state (isolated from the main chat). */
    val sideQuestion: StateFlow<dev.agentx.ui.components.SideQuestionState?> = _sideQuestion.asStateFlow()
    private var sideQuestionJob: Job? = null
    /** One-shot chat IDs awaiting the hidden "WRITE MODE RE-ENABLED" note after Plan -> Write or hub restart. */
    private val pendingWriteReenabledNotice: MutableSet<String> by lazy {
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply {
            addAll(modePrefs.getStringSet("pending_write_reenabled_chats", emptySet()).orEmpty())
        }
    }
    /** Chats that have run at least one Plan Mode turn since the last hub restart notice. */
    private val planModeUsedChats: MutableSet<String> by lazy {
        java.util.concurrent.ConcurrentHashMap.newKeySet<String>().apply {
            addAll(modePrefs.getStringSet("plan_mode_used_chats", emptySet()).orEmpty())
        }
    }

    private fun persistModeChatSet(key: String, set: Set<String>) {
        modePrefs.edit().putStringSet(key, HashSet(set)).apply()
    }

    fun setPlanMode(enabled: Boolean) {
        val prev = _planMode.value
        _planMode.value = enabled
        planBlockedSteps.clear()
        val activeId = _currentConversation.value?.id
        if (!activeId.isNullOrBlank()) {
            if (enabled) planModeChats.add(activeId) else planModeChats.remove(activeId)
            persistModeChatSet("plan_mode_chats", planModeChats)
        }
        if (prev != enabled) {
            if (enabled) {
                if (!activeId.isNullOrBlank() && pendingWriteReenabledNotice.remove(activeId)) {
                    persistModeChatSet("pending_write_reenabled_chats", pendingWriteReenabledNotice)
                }
                dev.agentx.ui.components.AppToastHelper.showToast(
                    "Plan Mode ON · Read-only",
                    dev.agentx.ui.components.ChatToastType.INFO
                )
            } else {
                if (!activeId.isNullOrBlank() && pendingWriteReenabledNotice.add(activeId)) {
                    persistModeChatSet("pending_write_reenabled_chats", pendingWriteReenabledNotice)
                }
                dev.agentx.ui.components.AppToastHelper.showToast(
                    "Write Mode ON · Edits & commands re-enabled",
                    dev.agentx.ui.components.ChatToastType.SUCCESS
                )
            }
        }
    }

    init {
        // the usage pill under a reply names its model, as the "Switched to …" divider does
        trajectoryEngine.modelDisplayName = { id ->
            _availableModels.value.firstOrNull { it.id == id || it.key == id }?.displayName?.takeIf { it.isNotBlank() } ?: id
        }
        // Auto-reject waiting tool calls immediately in UI Playground (all tools) or Plan Mode (mutating tools).
        backendScope.launch {
            pendingApprovals.collect { approvals ->
                val curConv = _currentConversation.value
                val inSandbox = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(curConv?.id, curConv?.title)
                if (!_planMode.value && !inSandbox) {
                    planBlockedSteps.clear()
                    return@collect
                }
                for (pending in approvals) {
                    val step = pending.toolCall.stepIndex ?: continue
                    val key = "${pending.messageId}:$step"
                    if (inSandbox && planBlockedSteps.add(key)) {
                        _conversationError.value = "Blocked in UI Playground: read, write, and command tools are disabled by core."
                        rejectTerminalTool(
                            pending.toolCall,
                            pending.messageId,
                            reason = "Blocked: UI Playground has zero read/write/command permissions at the core level."
                        )
                    } else if (_planMode.value && isWriteOrMutatingTool(pending.toolCall) && planBlockedSteps.add(key)) {
                        _conversationError.value = "Blocked in Plan Mode: read-only mode prevents writes and mutating commands."
                        rejectTerminalTool(
                            pending.toolCall,
                            pending.messageId,
                            reason = "Blocked: Plan Mode is read-only. Draft the plan first without editing files."
                        )
                    }
                }
            }
        }
    }

    /** The model the user last picked (the saved default); new chats start on it. */
    @Volatile private var pickedModelId = ""

    val preferredModelName: StateFlow<String> = authPrefs.preferredModelName
        .map { it ?: "" }
        .stateIn(backendScope, SharingStarted.Eagerly, "")

    private val _quotas = MutableStateFlow<List<ModelQuota>>(emptyList())
    val quotas: StateFlow<List<ModelQuota>> = _quotas.asStateFlow()

    private val _quotaSummary = MutableStateFlow<dev.agentx.domain.model.QuotaSummaryResponse?>(null)
    val quotaSummary: StateFlow<dev.agentx.domain.model.QuotaSummaryResponse?> = _quotaSummary.asStateFlow()

    init {
        // moving a model to another quota group, or switching the pill between 5h and 7d, updates the pill right away
        dev.agentx.domain.model.ModelGroupPrefs.init(application)
        backendScope.launch {
            combine(
                dev.agentx.domain.model.ModelGroupPrefs.overrides(dev.agentx.domain.model.QuotaAgent.AGY),
                dev.agentx.domain.model.ModelGroupPrefs.pillWindow(dev.agentx.domain.model.QuotaAgent.AGY)
            ) { _, _ -> }.collect { recomputeQuotas() }
        }
    }

    private val _isLoadingConversation = MutableStateFlow(true)
    override val isLoadingConversation: StateFlow<Boolean> = _isLoadingConversation.asStateFlow()

    fun setModelEnabled(modelId: String, isEnabled: Boolean) {
        val currentIds = _enabledModelIds.value?.toMutableSet() ?: _availableModels.value.map { it.id }.toMutableSet()
        if (isEnabled) {
            currentIds.add(modelId)
        } else {
            if (currentIds.size > 1) { // Don't allow disabling all models
                currentIds.remove(modelId)
            }
        }
        backendScope.launch {
            authPrefs.saveEnabledModelIds(currentIds)
        }
    }

    fun enableAllModels() {
        val allIds = _availableModels.value.map { it.id }.toSet()
        backendScope.launch {
            authPrefs.saveEnabledModelIds(allIds)
        }
    }

    private fun recomputeEnabledModels() {
        val all = _availableModels.value
        val enabledSet = _enabledModelIds.value
        val filtered = if (enabledSet.isNullOrEmpty()) {
            all
        } else {
            all.filter { it.id in enabledSet || it.key in enabledSet }
        }
        _enabledModels.value = if (filtered.isNotEmpty()) filtered else all

        // Only switch if user has an explicit filter AND current selection is not in the filtered enabled list
        val currentSelected = _selectedModelId.value
        if (!enabledSet.isNullOrEmpty() && currentSelected.isNotBlank()) {
            val isCurrentEnabled = _enabledModels.value.any { it.id == currentSelected || it.key == currentSelected }
            if (!isCurrentEnabled) {
                _enabledModels.value.firstOrNull()?.let {
                    selectModel(it.id)
                }
            }
        }
    }

    private val _bridgeStatusMessage = MutableStateFlow<String?>(null)
    val bridgeStatusMessage: StateFlow<String?> = _bridgeStatusMessage.asStateFlow()

    private val knownDaemonCascadeIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** The hub's context window reading for a chat (`/context`, the context chip). */
    data class ContextUsage(val conversationId: String, val usage: exa.language_server_pb.ContextWindowUsage)
    private val _contextUsage = MutableStateFlow<ContextUsage?>(null)
    /** The open chat's latest context window reading; null until the hub sent one for it. */
    val contextUsage: StateFlow<ContextUsage?> = combine(_contextUsage, _currentConversation) { u, conv ->
        u?.takeIf { it.conversationId == conv?.id }
    }.stateIn(backendScope, SharingStarted.Eagerly, null)

    // the chat a sent `/compact` runs in, until its checkpoint arrives or the run ends. Only a compaction the user
    // asked for is shown: the hub's context check runs before every reply too, so it can't tell one apart by itself.
    private data class Compacting(val conversationId: String, var sawRunning: Boolean = false)
    private val _compacting = MutableStateFlow<Compacting?>(null)
    /** The open chat is compacting (a `/compact` the user sent is running). */
    val isCompacting: StateFlow<Boolean> = combine(_compacting, _currentConversation) { c, conv ->
        c != null && c.conversationId == conv?.id
    }.stateIn(backendScope, SharingStarted.Eagerly, false)

    init {
        // the "/" menu is read for the chat on screen: the hub's own list for a chat it has, else for the model
        dev.agentx.data.remote.SlashCommandsCache.requestProvider = {
            val conv = _currentConversation.value?.takeIf { it.agent == AgentKind.AGY }
            val known = conv != null && (knownDaemonCascadeIds.contains(conv.id) || _conversations.value.any { it.id == conv.id })
            dev.agentx.data.remote.SlashCommandsCache.Request(
                cascadeId = if (known) conv!!.id else "",
                workspaceUri = conv?.workspaceUri.orEmpty(),
                modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(_selectedModelId.value)
            )
        }
    }

    /**
     * The live stream's frames and the details read later (checkpoints, an opened card's full step) change the engine
     * one at a time, off the main thread ([engineLock]). Each message list made from it gets the next [messagesVersion];
     * the main thread shows a list only when it is newer than the one shown, so a frame made just before a detail
     * arrived never puts the older list back.
     */
    private val engineLock = kotlinx.coroutines.sync.Mutex()
    private val messagesVersion = java.util.concurrent.atomic.AtomicLong()
    private var shownMessagesVersion = 0L

    /** Shows [msgs] unless a newer list is already shown (from any thread). */
    private fun showEngineMessages(msgs: List<ChatMessage>, version: Long) {
        synchronized(engineLock) {
            if (version <= shownMessagesVersion) return
            shownMessagesVersion = version
            _messages.value = msgs
        }
    }

    /**
     * A change the user made (a sent prompt, an approval, an answer, a stop) applied to the engine and shown. The
     * stream's frames change the engine on another thread under [engineLock], and the two must never touch it at the
     * same time. The main thread never waits for a frame: when none holds the lock (nearly always) the change is made
     * and shown at once, as before; when one does, it is made right after that frame, off the main thread. Completes
     * with the list shown.
     */
    private fun updateEngineNow(
        conversationId: String,
        prewarm: Boolean = false,
        change: () -> Unit
    ): kotlinx.coroutines.Deferred<List<ChatMessage>> {
        val generation = attachGen
        fun ownsEngine() = generation == attachGen && isSelectedChat(conversationId) &&
            trajectoryEngine.conversationId == conversationId
        if (engineLock.tryLock()) {
            val made = try {
                if (!ownsEngine()) return kotlinx.coroutines.CompletableDeferred(emptyList())
                change()
                trajectoryEngine.toChatMessages(conversationId) to messagesVersion.incrementAndGet()
            } finally {
                engineLock.unlock()
            }
            showEngineMessages(made.first, made.second)
            if (prewarm) dev.agentx.ui.chat.ChatFeedCache.prewarm(made.first)
            return kotlinx.coroutines.CompletableDeferred(made.first)
        }
        return backendScope.async(Dispatchers.Default) {
            val made = engineLock.withLock {
                if (!ownsEngine()) return@async emptyList()
                change()
                trajectoryEngine.toChatMessages(conversationId) to messagesVersion.incrementAndGet()
            }
            if (prewarm) dev.agentx.ui.chat.ChatFeedCache.prewarm(made.first)
            withContext(Dispatchers.Main) {
                if (ownsEngine()) showEngineMessages(made.first, made.second)
            }
            made.first
        }
    }

    /** Never clear a previous reader's data while it is parsing a frame. If the
     * new reader or send gets the lock first, it will already own the engine. */
    private fun resetEngineNow(id: String) {
        if (engineLock.tryLock()) {
            try {
                trajectoryEngine.reset(id, force = true)
            } finally {
                engineLock.unlock()
            }
            return
        }
        val generation = attachGen
        backendScope.launch(Dispatchers.Default) {
            engineLock.withLock {
                if (generation == attachGen && isSelectedChat(id) && trajectoryEngine.conversationId != id) {
                    trajectoryEngine.reset(id, force = true)
                }
            }
        }
    }

    /** Applies a detail to the engine (under the lock, off the main thread) and shows the result. */
    private suspend fun applyToEngine(conversationId: String, apply: () -> Boolean) {
        val made = engineLock.withLock {
            if (activeStreamConversationId != conversationId || trajectoryEngine.conversationId != conversationId) return@withLock null
            if (!apply()) return@withLock null
            trajectoryEngine.toChatMessages(conversationId) to messagesVersion.incrementAndGet()
        } ?: return
        withContext(Dispatchers.Main) {
            if (activeStreamConversationId == conversationId) showEngineMessages(made.first, made.second)
        }
    }

    /** Reads the checkpoints' summaries and counts (the live stream leaves them out) and shows them in their rows. */
    private fun loadCheckpointDetails(conversationId: String, stepIndices: List<Int>) {
        backendScope.launch(Dispatchers.IO) {
            for (index in stepIndices) {
                val checkpoint = dev.agentx.data.remote.services.AgyConversationService.instance.getCheckpoint(conversationId, index) ?: continue
                applyToEngine(conversationId) { trajectoryEngine.applyCheckpointDetails(index, checkpoint); true }
            }
        }
    }

    /**
     * A card the user opened whose step the live stream sent without its detail (an edit's diff, a read file's text, a
     * picture): reads that one step in full, once, and shows it in the card. Cards never opened cost nothing.
     */
    private fun loadFullStep(toolCall: dev.agentx.domain.model.ToolCall) {
        val conversationId = activeStreamConversationId ?: return
        val index = toolCall.stepIndex ?: toolCall.id.toIntOrNull() ?: return
        if (trajectoryEngine.conversationId != conversationId || !trajectoryEngine.askFullStep(index)) return
        backendScope.launch(Dispatchers.IO) {
            val candidates = dev.agentx.data.remote.services.AgyConversationService.instance.getFullStepCandidates(conversationId, index)
            // not read (offline): opening the card again tries again. Read but not this step: not asked again.
            if (candidates.isEmpty()) {
                trajectoryEngine.forgetFullStepAsk(index)
                return@launch
            }
            applyToEngine(conversationId) { trajectoryEngine.applyFullStep(index, candidates) }
        }
    }

    /** A compaction finished in [conversationId]: the app's context and memory text went with the old history. */
    private fun onCompacted(conversationId: String) {
        if (_compacting.value?.conversationId == conversationId) _compacting.value = null
        dev.agentx.data.context.GlobalContext.forget(conversationId)
        dev.agentx.data.memory.AgentMemory.forget(conversationId)
    }

    @Volatile
    private var hasSeenTurnActivity = false
    @Volatile
    private var hasStartedRunning = false

    private val _isServerOnline = MutableStateFlow<Boolean?>(null)
    // The sidebar can come back while the selected chat still needs a manual retry.
    private val _readFailed = MutableStateFlow(false)
    val readFailed = _readFailed.asStateFlow()
    val isServerOnline: StateFlow<Boolean?> = _isServerOnline.asStateFlow()

    private val recovery = AgyReadRecovery()
    val isReconnecting = recovery.isReconnecting
    internal val refreshingRead = recovery.refreshingRead

    private val _isBridgeOnline = MutableStateFlow<Boolean?>(null)
    val isBridgeOnline: StateFlow<Boolean?> = _isBridgeOnline.asStateFlow()

    fun checkBridgeHealth() {
        backendScope.launch(Dispatchers.IO) {
            val bridgeUrl = authPrefs.agyBridgeHttpUrl.firstOrNull() ?: AuthPreferences.currentBridgeHttpUrl
            val reachable = dev.agentx.data.remote.AgyBridgeService.instance.checkServerHealth(bridgeUrl)
            _isBridgeOnline.value = reachable
        }
    }

    private val _agyAuthInfo = MutableStateFlow(dev.agentx.data.remote.AgyHubClient.AgyAuthInfo(status = dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.CHECKING))
    val agyAuthInfo: StateFlow<dev.agentx.data.remote.AgyHubClient.AgyAuthInfo> = _agyAuthInfo.asStateFlow()

    private val _isAuthBusy = MutableStateFlow(false)
    val isAuthBusy: StateFlow<Boolean> = _isAuthBusy.asStateFlow()

    private val _authFeedbackMessage = MutableSharedFlow<String>(replay = 0, extraBufferCapacity = 1)
    val authFeedbackMessage: SharedFlow<String> = _authFeedbackMessage.asSharedFlow()

    private val _pendingLoginUrl = MutableStateFlow<String?>(null)
    val pendingLoginUrl: StateFlow<String?> = _pendingLoginUrl.asStateFlow()

    fun clearPendingLoginUrl() {
        _pendingLoginUrl.value = null
    }

    /** Why agy refused the account after the Google sign-in; [verificationUrl] only when the account can fix it there. */
    data class AgyLoginIssue(val message: String, val verificationUrl: String? = null)

    private val _agyLoginIssue = MutableStateFlow<AgyLoginIssue?>(null)
    val agyLoginIssue: StateFlow<AgyLoginIssue?> = _agyLoginIssue.asStateFlow()

    fun clearAgyLoginIssue() {
        _agyLoginIssue.value = null
    }

    @Volatile
    private var lastShownVerificationKey: String? = null

    private fun maybeShowLiveVerificationDialog(
        conversationId: String,
        update: exa.language_server_pb.AgentStateUpdate,
        historyChunk: Boolean,
        isLiveActive: Boolean
    ) {
        if (AgyProvider.enabled()) return
        val allowShow = if (historyChunk) _optimisticSend.value?.conversationId == conversationId else isLiveActive
        if (!allowShow && !historyChunk) return
        val err = findLatestValidationError(update) ?: return
        val key = err.error_id.ifBlank { "$conversationId:${err.full_error.hashCode()}" }
        if (!allowShow) {
            lastShownVerificationKey = key
            return
        }
        if (key == lastShownVerificationKey) return
        val issue = parseValidationRequiredIssue(err.full_error) ?: return
        lastShownVerificationKey = key
        _agyLoginIssue.value = issue
    }

    private fun findLatestValidationError(update: exa.language_server_pb.AgentStateUpdate): exa.language_server_pb.CortexErrorDetails? {
        val traj = update.main_trajectory_update ?: return null
        val lastErr = traj.last_step_error
        if (lastErr != null && lastErr.full_error.contains("VALIDATION_REQUIRED")) return lastErr
        val steps = traj.steps_update?.steps ?: return null
        for (i in steps.lastIndex downTo 0) {
            val st = steps[i]
            val err = st.error_message?.error ?: st.error ?: continue
            if (err.full_error.isEmpty()) continue
            return if (err.full_error.contains("VALIDATION_REQUIRED")) err else null
        }
        return null
    }

    private fun parseValidationRequiredIssue(fullError: String): AgyLoginIssue? {
        val valIdx = fullError.indexOf("VALIDATION_REQUIRED")
        if (valIdx < 0) return null
        val errKeyIdx = fullError.lastIndexOf("\"error\"", valIdx)
        if (errKeyIdx < 0) return null
        val jsonStart = fullError.lastIndexOf('{', errKeyIdx)
        if (jsonStart < 0) return null
        return try {
            val root = org.json.JSONTokener(fullError.substring(jsonStart)).nextValue() as? org.json.JSONObject ?: return null
            val errorObj = root.optJSONObject("error") ?: return null
            val details = errorObj.optJSONArray("details") ?: return null
            var validationUrl: String? = null
            var validationMsg: String? = null
            var helpUrl: String? = null
            for (i in 0 until details.length()) {
                val item = details.optJSONObject(i) ?: continue
                if (item.optString("reason") == "VALIDATION_REQUIRED") {
                    val meta = item.optJSONObject("metadata")
                    validationUrl = meta?.optString("validation_url")?.takeIf { it.startsWith("https://") }
                    validationMsg = meta?.optString("validation_error_message")?.takeIf { it.isNotBlank() }
                    if (validationUrl != null) break
                }
                if (helpUrl == null) {
                    val links = item.optJSONArray("links") ?: continue
                    for (j in 0 until links.length()) {
                        val url = links.optJSONObject(j)?.optString("url") ?: continue
                        if (url.startsWith("https://accounts.google.com/")) {
                            helpUrl = url
                            break
                        }
                    }
                }
            }
            val url = validationUrl ?: helpUrl ?: return null
            val msg = validationMsg
                ?: errorObj.optString("message").takeIf { it.isNotBlank() }
                ?: L.agent.agyChatBackend.yourAccountNeedsVerificationBeforeYou
            AgyLoginIssue(message = msg, verificationUrl = url)
        } catch (_: Exception) {
            null
        }
    }

    private var loginJob: Job? = null
    private var loginPollJob: Job? = null
    private var authCheckJob: Job? = null
    private var refreshQuotasJob: Job? = null
    private var lastAuthCheckTimeMs = 0L

    fun onDrawerOpened() {
        val isLoggedIn = _agyAuthInfo.value.isLoggedIn
        val now = System.currentTimeMillis()
        if (!isLoggedIn) {
            // Not authenticated: check every single time user opens sidebar
            checkAgyAuthStatus(userInitiated = false)
        } else {
            // Authenticated: only check after 2 minutes (120,000ms) have passed
            if (now - lastAuthCheckTimeMs >= 120_000L) {
                checkAgyAuthStatus(userInitiated = false)
            }
        }
    }

    private fun stopLoginAttempt() {
        loginJob?.cancel()
        loginJob = null
        loginPollJob?.cancel()
        loginPollJob = null
        _pendingLoginUrl.value = null
    }

    fun cancelAgyLogin() {
        stopLoginAttempt()
        _isAuthBusy.value = false
        checkAgyAuthStatus(userInitiated = false)
    }

    /** [accountChanged]: the agy login was swapped; quotas and models are reloaded for the new account. */
    fun checkAgyAuthStatus(
        userInitiated: Boolean = false,
        accountChanged: Boolean = false,
        forceQuotaRefresh: Boolean = false
    ) {
        if (accountChanged) {
            quotaAfterRunJob?.cancel()
            refreshQuotasJob?.cancel()
        }
        authCheckJob?.cancel()
        authCheckJob = backendScope.launch {
            val emailBefore = _agyAuthInfo.value.email.takeIf { _agyAuthInfo.value.isLoggedIn }
            // "Checking sign-in…" only while the sign-in state is unknown (or the user asked). A background re-check of
            // a confirmed sign-in stays silent: the status only changes if the answer differs (signed out).
            val alreadySignedIn = _agyAuthInfo.value.isLoggedIn && !_agyAuthInfo.value.isOffline
            if (userInitiated || !alreadySignedIn) agyBridgeService.updateAuthChecking(true)
            if (!isNetworkConnected()) {
                android.util.Log.d("ChatViewModel", "Skipping auth status check: device is offline.")
                _agyAuthInfo.value = _agyAuthInfo.value.copy(
                    status = dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.OFFLINE,
                    isOffline = true
                )
                _isAuthBusy.value = false
                agyBridgeService.updateAuthChecking(false)
                if (userInitiated) {
                    _authFeedbackMessage.tryEmit("Cannot check status: device is offline.")
                }
                return@launch
            }
            val hubUrl = AuthPreferences.currentHubUrl
            var res = agyHubClient.fetchDetailedAuthInfo(hubUrl)

            // If failed on non-manual check during startup/connection phase, retry shortly
            if (res.isFailure && !userInitiated) {
                delay(800)
                if (isNetworkConnected()) {
                    res = agyHubClient.fetchDetailedAuthInfo(hubUrl)
                }
                if (res.isFailure) {
                    delay(1500)
                    if (isNetworkConnected()) {
                        res = agyHubClient.fetchDetailedAuthInfo(hubUrl)
                    }
                }
            }

            if (res.isSuccess) {
                val info = res.getOrThrow()
                if (AgyProvider.enabled() && !info.geminiKey) {
                    agyBridgeService.updateAuthState(false)
                    resetQuotaState()
                    return@launch
                }
                val emailSwitched = info.isLoggedIn && info.email.isNotBlank() &&
                    !info.email.equals(emailBefore, ignoreCase = true)
                _agyAuthInfo.value = info
                agyBridgeService.updateAuthState(isAuth = info.isLoggedIn, isChecking = false)
                if (info.isLoggedIn) {
                    lastAuthCheckTimeMs = System.currentTimeMillis()
                    _isAuthBusy.value = false
                    _pendingLoginUrl.value = null
                    loginPollJob?.cancel()
                    if (info.geminiKey || emailSwitched || (accountChanged && emailBefore == null)) {
                        quotaAfterRunJob?.cancel()
                        resetQuotaState()
                    }
                    if (userInitiated) {
                        _authFeedbackMessage.tryEmit("Signed in as ${info.displayName.ifBlank { info.email }}")
                    } else if (accountChanged && emailSwitched) {
                        _authFeedbackMessage.tryEmit("Antigravity now uses ${info.email}")
                    }
                    refreshQuotas(force = accountChanged || emailSwitched || forceQuotaRefresh)
                } else {
                    quotaAfterRunJob?.cancel()
                    resetQuotaState()
                    if (userInitiated) {
                        _authFeedbackMessage.tryEmit(if (AgyProvider.enabled()) L.agyProvider.failed else "Not signed in.")
                    }
                }
            } else {
                _agyAuthInfo.value = _agyAuthInfo.value.copy(
                    status = dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.OFFLINE,
                    isOffline = true
                )
                // Retain current auth state; only clear the isChecking flag on network/RPC failure
                agyBridgeService.updateAuthChecking(false)
                if (userInitiated) {
                    _authFeedbackMessage.tryEmit("Unable to reach server.")
                }
            }
        }
    }

    /** Waits for the hub to report a signed-in account; keeps the "Signing in…" state on until it does or time runs out. */
    private fun startLoginPoll(hubUrl: String) {
        _isAuthBusy.value = true
        agyBridgeService.updateAuthChecking(true)
        loginPollJob?.cancel()
        loginPollJob = backendScope.launch {
                val startTime = System.currentTimeMillis()
                // a remote hub needs time for the user to paste the redirect address
                val maxWaitMs = if (AuthPreferences.currentRemoteMode) 420_000L else 120_000L
                while (isActive && System.currentTimeMillis() - startTime < maxWaitMs) {
                    delay(800)

                    if (isNetworkConnected()) {
                        val res = agyHubClient.fetchDetailedAuthInfo(hubUrl)
                        if (res.isSuccess && res.getOrThrow().isLoggedIn) {
                            val authed = res.getOrThrow()
                            _agyAuthInfo.value = authed
                            agyBridgeService.updateAuthState(isAuth = true, isChecking = false)
                            lastAuthCheckTimeMs = System.currentTimeMillis()
                            _isAuthBusy.value = false
                            _pendingLoginUrl.value = null
                            _authFeedbackMessage.tryEmit("Signed in successfully!")
                            refreshQuotas(force = true)
                            break
                        }
                    }
                }
                _isAuthBusy.value = false
                agyBridgeService.updateAuthChecking(false)
            }
    }

    /** Remote sign-in: the pasted address reached the server, so the sign-in is finishing: show "Signing in…" until it is done. */
    fun onLoginCallbackForwarded() {
        startLoginPoll(AuthPreferences.currentHubUrl)
    }

    fun loginToAgyHub(force: Boolean = false) {
        if (AgyProvider.enabled() || AgyProvider.blocked()) return
        if (_isAuthBusy.value && !force) return
        if (!isNetworkConnected()) {
            _authFeedbackMessage.tryEmit("Cannot sign in: no internet connection.")
            return
        }
        stopLoginAttempt()
        authCheckJob?.cancel()
        _isAuthBusy.value = true
        agyBridgeService.updateAuthChecking(true)

        loginJob = backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl

            // Pre-check: if user is already authenticated, finish immediately!
            val preCheck = agyHubClient.fetchDetailedAuthInfo(hubUrl)
            if (preCheck.isSuccess && preCheck.getOrThrow().isLoggedIn) {
                val authed = preCheck.getOrThrow()
                _agyAuthInfo.value = authed
                agyBridgeService.updateAuthState(isAuth = true, isChecking = false)
                lastAuthCheckTimeMs = System.currentTimeMillis()
                _isAuthBusy.value = false
                _authFeedbackMessage.tryEmit("Already signed in as ${authed.displayName}!")
                refreshQuotas(force = true)
                return@launch
            }

            _authFeedbackMessage.tryEmit("Initiating sign-in with Antigravity...")

            startLoginPoll(hubUrl)

            try {
                // Login supplies the browser URL through the bridge and waits for sign-in to finish.
                val authResult = agyHubClient.login(hubUrl).getOrNull()
                currentCoroutineContext().ensureActive()
                if (authResult != null && !authResult.has_valid_auth) {
                    val verificationUrl = authResult.ineligible?.verification_url?.takeIf { it.isNotBlank() }
                        ?: authResult.verification_required?.verification_url?.takeIf { it.isNotBlank() }
                    val reason = authResult.ui_message.takeIf { it.isNotBlank() }
                    if (verificationUrl != null || reason != null) {
                        loginPollJob?.cancel()
                        _isAuthBusy.value = false
                        _pendingLoginUrl.value = null
                        agyBridgeService.updateAuthChecking(false)
                        _agyLoginIssue.value = AgyLoginIssue(
                            message = reason ?: L.agent.agyChatBackend.yourAccountNeedsVerificationBeforeYou,
                            verificationUrl = verificationUrl
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.d("ChatViewModel", "Hub login RPC finished/interrupted: ${e.message}")
            }
        }
    }

    fun logoutFromAgyHub() {
        if (AgyProvider.enabled() || AgyProvider.blocked()) return
        if (_isAuthBusy.value) return
        stopLoginAttempt()
        _isAuthBusy.value = true

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            try {
                agyHubClient.authLogout(hubUrl)
                _agyAuthInfo.value = dev.agentx.data.remote.AgyHubClient.AgyAuthInfo(
                    status = dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.UNAUTHENTICATED,
                    isLoggedIn = false
                )
                agyBridgeService.updateAuthState(isAuth = false, isChecking = false)
                _authFeedbackMessage.tryEmit("Logged out successfully.")
                refreshQuotas(force = true)
            } catch (e: Exception) {
                _authFeedbackMessage.tryEmit("Logout error: ${e.message}")
            } finally {
                _isAuthBusy.value = false
            }
        }
    }

    private val _activeInstances = MutableStateFlow<List<dev.agentx.data.remote.AgyActiveInstance>>(emptyList())
    val activeInstances: StateFlow<List<dev.agentx.data.remote.AgyActiveInstance>> = _activeInstances.asStateFlow()

    // Conversation running & background states derived from the sidebar summary stream (_conversations) and the
    // open chat's live stream (StreamAgentStateUpdates). Both use the hub rule (`status == RUNNING`) for running,
    // and `!fullyIdle` / `hasActivity` for background work. Without a stream frame yet, the summary decides.
    private data class StreamRunState(val conversationId: String, val loopRunning: Boolean, val fullyIdle: Boolean)
    private val _streamRun = MutableStateFlow<StreamRunState?>(null)

    private var quotaAfterRunJob: Job? = null

    init {
        // A finished run used quota: when the last running chat (the open one or one in the background) stops,
        // fetch the quota numbers again so the model picker and the chat pill show what is left now.
        backendScope.launch {
            combine(
                _conversations.map { list -> list.any { it.isRunning } },
                _streamRun.map { it?.loopRunning == true }
            ) { anyChat, openChat -> anyChat || openChat }
                .distinctUntilChanged()
                .drop(1)
                .collect { running -> if (!running) refreshQuotaAfterRun() }
        }
    }

    /** Only the quota summary (not the model list, so no spinner); runs ending close together refresh once. */
    private fun refreshQuotaAfterRun() {
        if (AgyProvider.enabled() || AgyProvider.blocked()) return
        quotaAfterRunJob?.cancel()
        quotaAfterRunJob = backendScope.launch {
            delay(3_000) // the server books a run's usage a moment after it ends
            agyHubClient.retrieveUserQuotaSummary(forceRefresh = true, hubUrl = AuthPreferences.currentHubUrl)
                .onSuccess { applyQuotaSummary(it) }
                .onFailure { Log.w("AgyQuota", "quota refresh after run failed: ${it.message}") }
        }
    }

    // A just-sent (not queued) message shows the chat as running right away, until the stream confirms it
    // (the hub web UI does the same), so the Send button turns into Stop at once.
    private data class OptimisticSend(val conversationId: String, val tag: String)
    private val _optimisticSend = MutableStateFlow<OptimisticSend?>(null)
    internal val pendingSendChat = _optimisticSend.map { it?.conversationId }.distinctUntilChanged()
    internal fun hasPendingSend(id: String) = _optimisticSend.value?.conversationId == id
    private var optimisticTimeoutJob: Job? = null

    val isCurrentChatActivelyRunning: StateFlow<Boolean> = combine(
        _conversations,
        _currentConversation,
        systemConnectionState,
        _streamRun,
        _optimisticSend
    ) { convList, current, conn, stream, optimistic ->
        val curId = current?.id ?: return@combine false
        // A monitor socket loss says nothing about a turn we have already seen running.
        if (!conn.isHubOnline) return@combine conn is SystemConnectionState.Offline &&
            (stream?.let { it.conversationId == curId && it.loopRunning } == true || optimistic?.conversationId == curId)
        if (optimistic?.conversationId == curId) return@combine true
        stream?.takeIf { it.conversationId == curId }?.loopRunning
            ?: (convList.find { it.id == curId } ?: current).isRunning
    }.distinctUntilChanged()
    .stateIn(backendScope, SharingStarted.Eagerly, false)

    val isCurrentChatBackgroundActive: StateFlow<Boolean> = combine(
        combine(_conversations, _currentConversation, ::Pair),
        systemConnectionState,
        _activeInstances,
        _streamRun,
        isCurrentChatActivelyRunning
    ) { (convList, current), conn, instances, stream, activelyRunning ->
        val curId = current?.id ?: return@combine false
        val conv = convList.find { it.id == curId } ?: current
        val activeInst = instances.find { it.conversationId == curId }
        val streamBusy = stream?.takeIf { it.conversationId == curId }?.let { !it.fullyIdle } == true
        // a summary still RUNNING while the loop is idle is background work (subagents, background tasks)
        conn.isHubOnline && !activelyRunning &&
            (streamBusy || conv.isRunning || conv.notFullyIdle || conv.hasActivity || activeInst != null)
    }.distinctUntilChanged()
    .stateIn(backendScope, SharingStarted.Eagerly, false)

    // ---- queued messages (sent while the agent was working; the daemon delivers them when it is done)
    private val _queuedMessages = MutableStateFlow<List<dev.agentx.domain.model.QueuedMessage>>(emptyList())
    val queuedMessages: StateFlow<List<dev.agentx.domain.model.QueuedMessage>> = _queuedMessages.asStateFlow()
    // queued sends from this app the daemon's queue does not list yet: chat id → (client tag → entry)
    private val localQueued = java.util.concurrent.ConcurrentHashMap<String, LinkedHashMap<String, dev.agentx.domain.model.QueuedMessage>>()
    // server queue entries removed here, hidden until the daemon's queue drops them
    private val hiddenQueuedIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    val connectionState: StateFlow<dev.agentx.data.remote.BridgeConnectionState> = combine(_isServerOnline, isCurrentChatActivelyRunning) { online, streaming ->
        when {
            online == false -> dev.agentx.data.remote.BridgeConnectionState.OFFLINE_ERROR
            streaming -> dev.agentx.data.remote.BridgeConnectionState.STREAMING
            online == true -> dev.agentx.data.remote.BridgeConnectionState.CONNECTED_READY
            else -> dev.agentx.data.remote.BridgeConnectionState.CONNECTING
        }
    }.stateIn(backendScope, SharingStarted.Eagerly, dev.agentx.data.remote.BridgeConnectionState.CONNECTING)

    private var currentConvPage = 1
    private var hasMoreConversations = false

    private var lastPrewarmedConvId: String? = null
    private var lastPrewarmedModelId: String? = null
    private var lastPrewarmedProjectPath: String? = null

    private class PromptWrite(val start: ComposerStart, val target: HubTarget, val original: Conversation) {
        val id get() = start.id
        lateinit var job: Job
        @Volatile var dispatched = false
        @Volatile var stopRequested = false
    }
    private val writes = java.util.concurrent.ConcurrentHashMap<String, PromptWrite>()
    @Volatile private var persistentStreamJob: Job? = null
    private var resumeGuard = AgyResumeGuard()
    private var allowLiveHubRecovery = false
    @Volatile private var summariesLive = false
    @Volatile private var activeStreamConversationId: String? = null
    @Volatile private var currentTurnStartStep: Int = 0
    @Volatile private var totalStepsCount: Int = 0
    @Volatile private var currentAssistantMsgId: String? = null
    @Volatile private var currentTrajectoryId: String = ""

    /** Starts hub monitoring, conversation sync and auth checks (formerly ChatViewModel.init). */
    fun start() {
        backendScope.launch {
            AgyProvider.state.map { it.pending to it.generation }.distinctUntilChanged().collect { (pending, generation) ->
                if ((!pending && generation == 0L) || !AgyProvider.local()) return@collect
                stopLoginAttempt()
                _isAuthBusy.value = false
                _agyLoginIssue.value = null
                authCheckJob?.cancel()
                refreshQuotasJob?.cancel()
                quotaAfterRunJob?.cancel()
                _isRefreshingModels.value = false
                resetQuotaState()
                chatModels.clear()
                pickedModelId = ""
                AgyModelService.clearModelRegistry()
                _availableModels.value = emptyList()
                _enabledModels.value = emptyList()
                _selectedModelId.value = ""
                _agyAuthInfo.value = AgyHubClient.AgyAuthInfo(geminiKey = AgyProvider.enabled())
                if (!pending) {
                    _enabledModelIds.value = authPrefs.enabledModelIds.firstOrNull()
                    checkAgyAuthStatus(accountChanged = true)
                }
            }
        }
        // 1. Hub status live monitoring via WebSocket
        backendScope.launch {
            var hubRestarted = false
            while (currentCoroutineContext().isActive) {
                try {
                    val wsUrl = AuthPreferences.currentBridgeWsUrl
                    agyBridgeService.monitorHubStatus(wsUrl).collect { status ->
                        // the bridge answers: learn its version (the app warns when it differs from the app's)
                        dev.agentx.data.remote.BridgeInfo.refreshVersionIfUnknown()
                        if (status.status == "stopped" || status.status == "error" || status.status == "starting") {
                            hubRestarted = true
                        }
                        when (status.status) {
                            "online" -> {
                                _isServerOnline.value = true
                                _isBridgeOnline.value = true
                                if (!readFailed.value) _conversationError.value = null
                                syncAgyConversations(force = true)
                                val curConv = _currentConversation.value
                                val curId = curConv?.id
                                if (curConv?.agent == AgentKind.AGY && !curId.isNullOrBlank() && curId != "new" &&
                                    (curConv.title != "New Chat" || _conversations.value.any { it.id == curId })) {
                                    // A stream with messages can survive a monitor outage. Reopen a stalled
                                    // first read on reconnect, leaving active turns and uploads alone.
                                    if (activeStreamConversationId == curId && _messages.value.isEmpty() &&
                                        _isLoadingConversation.value && !hasPendingSend(curId)) {
                                        persistentStreamJob?.cancel()
                                        persistentStreamJob = null
                                    }
                                    if (hubRestarted) {
                                        refreshOpenRead(curId, "hub restarted")
                                        val isSandboxActive = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(curConv.id, curConv.title)
                                        if (!_planMode.value && !isSandboxActive && planModeUsedChats.remove(curId)) {
                                            persistModeChatSet("plan_mode_used_chats", planModeUsedChats)
                                            if (pendingWriteReenabledNotice.add(curId)) {
                                                persistModeChatSet("pending_write_reenabled_chats", pendingWriteReenabledNotice)
                                            }
                                            dev.agentx.ui.components.AppToastHelper.showToast(
                                                "Server restarted · send a message to re-sync Write Mode",
                                                dev.agentx.ui.components.ChatToastType.INFO
                                            )
                                        }
                                    }
                                    startPersistentStream(curId, openingSavedChat = true)
                                }
                                hubRestarted = false
                                checkAgyAuthStatus(userInitiated = false)
                                refreshQuotas()
                                onHubOnline()
                            }
                            "starting" -> {
                                _isBridgeOnline.value = true
                                _conversationError.value = null
                                _isConversationsLoading.value = true
                            }
                            "error" -> {
                                _isServerOnline.value = false
                                _isConversationsLoading.value = false
                                _conversationError.value = L.agent.agyChatBackend.antigravityHubFailedToStartValue(status.error ?: L.agent.agyChatBackend.checkServerLogs)
                                val id = activeStreamConversationId
                                if (allowLiveHubRecovery && id != null && isSelectedChat(id) &&
                                    (_streamRun.value?.loopRunning == true || hasPendingSend(id) || isReconnecting.value)) {
                                    // One attempt per foreground visit. The bridge checks that its
                                    // own child actually exited. Never infer a crash from silence.
                                    allowLiveHubRecovery = false
                                    dev.agentx.data.local.LocalServerManager.onLiveHubError(application)
                                }
                            }
                            "stopped" -> {
                                _isServerOnline.value = false
                                _isBridgeOnline.value = true
                                if (_conversations.value.any { it.isRunning }) {
                                    _conversations.value = _conversations.value.map { if (it.isRunning) it.copy(isRunning = false) else it }
                                }
                                if (_currentConversation.value?.isRunning == true) {
                                    _currentConversation.value = _currentConversation.value?.copy(isRunning = false)
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("AgyChatBackend", "Retrying bridge monitor after ${e.javaClass.simpleName}")
                }
                // Both a clean socket close and a failed ping need a reconnect. Neither
                // implies that the hub exited or that any of its turns stopped.
                _isServerOnline.value = false
                _isBridgeOnline.value = false
                dev.agentx.data.remote.BridgeInfo.reset()
                delay(1000)
            }
        }

        backendScope.launch {
            agyBridgeService.loginUrlEvents.distinctUntilChanged().collect { url ->
                if (url.isNotBlank() && !AgyProvider.enabled() && !AgyProvider.blocked()) {
                    _pendingLoginUrl.value = url
                    // a sign-in has started (even one the server started): show "Signing in…" until it finishes
                    if (!_isAuthBusy.value && !_agyAuthInfo.value.isLoggedIn) startLoginPoll(AuthPreferences.currentHubUrl)
                }
            }
        }

        // The agy account changed (switched in Settings, the Agy Accounts mini app or a terminal): agy already uses the
        // new login, so ask it now instead of waiting for the next check. collectLatest: a burst becomes one check.
        backendScope.launch {
            agyBridgeService.agyAccountEvents.collectLatest {
                delay(300)
                checkAgyAuthStatus(userInitiated = false, accountChanged = true)
            }
        }
        // Another agy account signed in (by any path): cloud projects and cloud chats are the account's, so the previous
        // account's are dropped and, while cloud agents are on, loaded again for the new one. Off: nothing to reload.
        backendScope.launch {
            _agyAuthInfo.map { info -> info.email.trim().takeIf { info.isLoggedIn && it.isNotBlank() } }
                .filterNotNull()
                .distinctUntilChanged { a, b -> a.equals(b, ignoreCase = true) }
                .collect { email ->
                    if (AgyCloud.onSignedIn(email) && AgyCloud.enabled.value) reloadCloudForNewAccount()
                }
        }
        dev.agentx.data.remote.AgyAccounts.replyRunning = {
            _activeInstances.value.isNotEmpty() || _conversations.value.any { it.isRunning }
        }

        backendScope.launch {
            val savedId = authPrefs.preferredModelId.firstOrNull()
            val savedKey = authPrefs.preferredModelKey.firstOrNull()
            val initial = savedId ?: savedKey ?: ""
            if (initial.isNotBlank() && _selectedModelId.value.isBlank()) {
                _selectedModelId.value = initial
            }
            if (initial.isNotBlank() && pickedModelId.isBlank()) pickedModelId = initial
            // the start-up chat: only when nothing is open yet or it is still an empty Antigravity chat (a Claude
            // chat opened meanwhile must not be replaced)
            val cur = _currentConversation.value
            if (cur == null || (cur.agent == AgentKind.AGY && cur.title == "New Chat" && _messages.value.isEmpty())) {
                startNewChat()
            }
        }

        backendScope.launch {
            authPrefs.enabledModelIds.collect { ids ->
                _enabledModelIds.value = ids
                recomputeEnabledModels()
            }
        }

        // Keep active conversation title and summary live-synced when conversation list updates
        backendScope.launch {
            _conversations.collect { convList ->
                val activeId = _currentConversation.value?.id ?: return@collect
                val activeInList = convList.find { it.id == activeId } ?: return@collect
                val curr = _currentConversation.value ?: return@collect
                val newTitle = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(activeInList.id, activeInList.title) ||
                    dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(curr.id, curr.title)) {
                    dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE
                } else if (activeInList.title.isNotBlank() &&
                    activeInList.title != "Conversation" &&
                    activeInList.title != "New Chat") {
                    activeInList.title
                } else {
                    curr.title
                }
                if (newTitle != curr.title) {
                    _currentConversation.value = curr.copy(
                        title = newTitle,
                        summary = activeInList.summary ?: curr.summary
                    )
                }
            }
        }

        // Periodic auto-reconnect monitor for Hub RPC streams & Bridge (every 20 seconds)
        backendScope.launch {
            delay(20_000)
            while (currentCoroutineContext().isActive) {
                checkBridgeHealth()
                if (agyBridgeService.hubStatus.value.status != "starting") {
                    // A healthy sidebar is not proof that the open chat still has a reader.
                    // Explicit detach, revert and page changes do not qualify for this safety net.
                    val id = activeStreamConversationId
                    if (id != null && persistentStreamJob?.isActive != true && !loadingOlder &&
                        !readFailed.value && systemConnectionState.value.isHubOnline && isSelectedChat(id)) {
                        recovery.retry()
                        startPersistentStream(id, openingSavedChat = true)
                    }
                    if (_isServerOnline.value == true && syncJob?.isActive != true) {
                        android.util.Log.d("ChatViewModel", "Periodic check: reconnecting hub streams...")
                        syncAgyConversations(force = false)
                    }
                }
                delay(20_000)
            }
        }

        // Initial auth status check
        checkAgyAuthStatus(userInitiated = false)
    }

    fun refreshActiveInstances() {
        backendScope.launch {
            try {
                val httpUrl = AuthPreferences.currentBridgeHttpUrl
                val res = agyBridgeService.fetchActiveInstances(httpUrl)
                if (res.isSuccess) {
                    _activeInstances.value = res.getOrThrow()
                }
            } catch (e: Exception) {
                android.util.Log.w("GeminiApp", "refreshActiveInstances failed: ${e.message}")
            }
        }
    }

    fun terminateInstance(conversationId: String) {
        backendScope.launch {
            val httpUrl = AuthPreferences.currentBridgeHttpUrl
            val ok = agyBridgeService.terminateInstance(conversationId, httpUrl)
            if (ok) {
                _activeInstances.value = _activeInstances.value.filter { it.conversationId != conversationId }
            }
        }
    }

    private var syncJob: Job? = null
    private var cloudSyncJob: Job? = null
    private val summariesLock = Any()

    /** Cloud chat id → the newest updatedAt it was given (kept across a stream's reconnects). Under [summariesLock]. */
    private val cloudUpdatedAt = HashMap<String, Long>()

    /**
     * [c] with the newest time seen for it, for a cloud chat: both chat lists (the hub's own and the cloud one) carry
     * cloud chats, sometimes with an older time (the hub re-sends remembered summaries, reconnects resend all), so
     * taking each frame's time as it came moved the chat up and down the list. Other chats are returned as they are.
     * Call under [summariesLock].
     */
    private fun steadyCloudTime(c: Conversation): Conversation {
        if (!c.isCloud) return c
        val seen = cloudUpdatedAt[c.id] ?: 0L
        // (no time at all yet: now, once, then it stays)
        val time = maxOf(seen, c.updatedAt).takeIf { it > 0L } ?: System.currentTimeMillis()
        if (time != seen) cloudUpdatedAt[c.id] = time
        return if (time == c.updatedAt) c else c.copy(updatedAt = time)
    }

    /**
     * Keeps the Antigravity cloud chats (Remote Agents) in the chat list, next to the hub's own. Quietly does nothing
     * for an account or hub without cloud agents.
     */
    @Volatile private var cloudSyncHealthy = false

    /**
     * After an agy account switch, with cloud agents on: the previous account's cloud chats leave the list (the open one
     * stays until left), an unsent chat set to start in a cloud project starts on the hub's machine instead (that
     * project was the other account's), and the cloud chat list and projects are asked for again. Restarting the list
     * also brings it back when the previous account had no cloud agents (its stream had stopped asking).
     */
    private fun reloadCloudForNewAccount() {
        val activeId = _currentConversation.value?.id
        synchronized(summariesLock) {
            AttentionHub.onAgyRemoved(cloudUpdatedAt.keys.toList())
            cloudUpdatedAt.clear()
            val all = _conversations.value
            if (all.any { it.isCloud && it.id != activeId }) {
                _conversations.value = all.filter { !it.isCloud || it.id == activeId }
            }
        }
        setNewChatCloudProject(null)
        syncCloudConversations(force = true)
        backendScope.launch { AgyCloud.refreshProjects() }
    }

    private fun syncCloudConversations(force: Boolean) {
        if (AgyProvider.enabled() || AgyProvider.blocked()) return
        // the cloud project list loaded (the hub is ready for cloud calls): restart a cloud list that never got going
        AgyCloud.onAvailable = { if (!cloudSyncHealthy) syncCloudConversations(force = true) }
        // Settings → Antigravity → Cloud agents switched on or off
        AgyCloud.onEnabledChanged = { syncCloudConversations(force = true) }
        if (!AgyCloud.enabled.value) {
            // off: no cloud calls to the hub, and no cloud chats in the list (the open one stays until left)
            cloudSyncJob?.cancel()
            cloudSyncJob = null
            cloudSyncHealthy = false
            val activeId = _currentConversation.value?.id
            synchronized(summariesLock) {
                AttentionHub.onAgyRemoved(cloudUpdatedAt.keys.toList())
                cloudUpdatedAt.clear()
                val all = _conversations.value
                if (all.any { it.isCloud && it.id != activeId }) {
                    _conversations.value = all.filter { !it.isCloud || it.id == activeId }
                }
            }
            return
        }
        if (!force && cloudSyncJob?.isActive == true) return
        cloudSyncJob?.cancel()
        cloudSyncHealthy = false
        cloudSyncJob = backendScope.launch {
            var backoff = 15_000L
            var warmups = 0
            while (currentCoroutineContext().isActive) {
                try {
                    agyHubClient.subscribeToSummaries(AuthPreferences.currentHubUrl, cloud = true).collect { update ->
                        currentCoroutineContext().ensureActive()
                        backoff = 15_000L
                        cloudSyncHealthy = true
                        val activeId = _currentConversation.value?.id
                        val byId = synchronized(summariesLock) {
                            val map = _conversations.value.associateBy { it.id }.toMutableMap()
                            AttentionHub.onAgyRemoved(update.removedIds)
                            for (id in update.removedIds) {
                                cloudUpdatedAt.remove(id)
                                if (map[id]?.isCloud == true && (id != activeId || _messages.value.isEmpty())) {
                                    map.remove(id)
                                    knownDaemonCascadeIds.remove(id)
                                }
                            }
                            for (c in update.updated) {
                                val old = map[c.id]
                                val raw = update.summaries[c.id]
                                if (old == null && c.title == "Conversation" && c.stepCount == 0 && !c.isRunning &&
                                    !c.notFullyIdle && raw?.waiting_steps.isNullOrEmpty() && raw?.summary.isNullOrBlank() &&
                                    raw?.annotations?.title.isNullOrBlank()) continue
                                val rawFresh = if (old == null) c else c.copy(
                                    title = c.title.takeUnless { it == "Conversation" } ?: old.title,
                                    stepCount = c.stepCount.takeIf { it > 0 } ?: old.stepCount,
                                    cloudProjectId = c.cloudProjectId?.takeIf { it.isNotBlank() } ?: old.cloudProjectId ?: ""
                                )
                                val fresh = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(rawFresh.id, rawFresh.title)) {
                                    rawFresh.copy(title = dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE)
                                } else rawFresh
                                map[c.id] = steadyCloudTime(fresh)
                                raw?.let { AttentionHub.onAgySummary(c.id, it) }
                                knownDaemonCascadeIds.add(c.id)
                            }
                            _conversations.value = map.values.sortedByDescending { it.updatedAt }
                            map
                        }
                        // the open cloud chat follows its title and running state
                        val curr = _currentConversation.value
                        val fresh = activeId?.let { byId[it] }
                        if (curr != null && fresh != null && fresh.isCloud && curr.id == fresh.id) {
                            val title = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(curr.id, curr.title)) {
                                dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE
                            } else {
                                fresh.title.takeIf { it.isNotBlank() && it != "Conversation" && it != "New Chat" } ?: curr.title
                            }
                            if (title != curr.title || curr.isRunning != fresh.isRunning || curr.notFullyIdle != fresh.notFullyIdle ||
                                curr.hasActivity != fresh.hasActivity || curr.stepCount != fresh.stepCount) {
                                _currentConversation.value = curr.copy(
                                    title = title, isRunning = fresh.isRunning, notFullyIdle = fresh.notFullyIdle,
                                    hasActivity = fresh.hasActivity, stepCount = fresh.stepCount,
                                    cloudProjectId = curr.cloudProjectId?.takeIf { it.isNotBlank() } ?: fresh.cloudProjectId
                                )
                            }
                        }
                    }
                    // Clean EOF is a dropped subscription, not an account or server error.
                    cloudSyncHealthy = false
                    delay(1_000L)
                    continue
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) break
                    val msg = e.message.orEmpty()
                    android.util.Log.w("AgyCloud", "cloud chat list: $msg")
                    cloudSyncHealthy = false
                    // no cloud agents for this account / hub: stop asking
                    if (msg.contains("PERMISSION_DENIED", true) || msg.contains("unimplemented", true)) break
                    // the hub is still starting (account switches not loaded): ask again soon
                    if (AgyCloud.isWarmingUp(msg) && warmups < 60) {
                        warmups++
                        delay(3_000L)
                        continue
                    }
                }
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(5 * 60_000L)
            }
        }
    }

    fun syncAgyConversations(force: Boolean = false) {
        syncCloudConversations(force)
        if (!force && syncJob?.isActive == true) return
        syncJob?.cancel()
        syncJob = backendScope.launch {
            summariesLive = false
            _isConversationsLoading.value = true
            while (currentCoroutineContext().isActive) {
                try {
                    val hubUrl = AuthPreferences.currentHubUrl
                    agyHubClient.subscribeToSummaries(hubUrl).collect { update ->
                        val activeId = _currentConversation.value?.id
                        // the cloud chats' list (syncCloudConversations) writes the same list: one at a time
                        val currentMap = synchronized(summariesLock) {
                            val currentMap = _conversations.value.associateBy { it.id }.toMutableMap()

                            // Remove empty, deleted, or abandoned sessions
                            // The hub also replays remembered cloud rows. While the dedicated
                            // stream is live those must not undo a newer run or approval.
                            val removed = update.removedIds.filterNot { cloudSyncHealthy && currentMap[it]?.isCloud == true }
                            AttentionHub.onAgyRemoved(removed)
                            for (delId in removed) {
                                if (delId != activeId || _messages.value.isEmpty()) {
                                    currentMap.remove(delId)
                                    // the open chat stays known: one with only a voice call has no steps, so the hub lists
                                    // it as empty, but it exists there and starting it again fails ("already exists")
                                    if (delId != activeId) knownDaemonCascadeIds.remove(delId)
                                }
                            }

                            // Add or update valid conversations
                            for (conv in update.updated) {
                                // a cloud chat the hub lists itself, while cloud agents are off in Settings
                                if (conv.isCloud && !AgyCloud.enabled.value && conv.id != activeId) continue
                                if (cloudSyncHealthy && currentMap[conv.id]?.isCloud == true) continue
                                if (!conv.isCloud || AgyCloud.enabled.value) {
                                    update.summaries[conv.id]?.let { AttentionHub.onAgySummary(conv.id, it) }
                                }
                                val lockedConv = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)) {
                                    conv.copy(title = dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE)
                                } else conv
                                currentMap[conv.id] = steadyCloudTime(lockedConv)
                                knownDaemonCascadeIds.add(conv.id)
                            }

                            _conversations.value = currentMap.values.sortedByDescending { it.updatedAt }
                            currentMap
                        }

                        // Automatically synchronize active conversation title and metadata from daemon
                        if (activeId != null) {
                            val activeInMap = currentMap[activeId]
                            val curr = _currentConversation.value
                            if (activeInMap != null && curr != null && curr.id == activeId) {
                                val newTitle = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(activeInMap.id, activeInMap.title) ||
                                    dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(curr.id, curr.title)) {
                                    dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE
                                } else if (activeInMap.title.isNotBlank() &&
                                    activeInMap.title != "Conversation" &&
                                    activeInMap.title != "New Chat") {
                                    activeInMap.title
                                } else {
                                    curr.title
                                }
                                val newWorkspaceUri = curr.workspaceUri.ifBlank { activeInMap.workspaceUri }
                                if (newTitle != curr.title ||
                                    newWorkspaceUri != curr.workspaceUri ||
                                    curr.isRunning != activeInMap.isRunning ||
                                    curr.notFullyIdle != activeInMap.notFullyIdle ||
                                    curr.hasActivity != activeInMap.hasActivity ||
                                    (activeInMap.stepCount > curr.stepCount)) {
                                    _currentConversation.value = curr.copy(
                                        title = newTitle,
                                        summary = activeInMap.summary ?: curr.summary,
                                        workspaceUri = newWorkspaceUri,
                                        stepCount = if (activeInMap.stepCount > 0) activeInMap.stepCount else curr.stepCount,
                                        isRunning = activeInMap.isRunning,
                                        notFullyIdle = activeInMap.notFullyIdle,
                                        hasActivity = activeInMap.hasActivity
                                    )
                                }
                            }
                        }
                        _hasReceivedInitialSync.value = true
                        summariesLive = true
                        if (systemConnectionState.value.isBridgeOnline) {
                            _isServerOnline.value = true
                            _isBridgeOnline.value = true
                        }
                        if (!readFailed.value) _conversationError.value = null
                        _isConversationsLoading.value = false
                        if (!_agyAuthInfo.value.isLoggedIn || _agyAuthInfo.value.status == dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.OFFLINE || _agyAuthInfo.value.status == dev.agentx.data.remote.AgyHubClient.AgyAuthStatus.CHECKING) {
                            checkAgyAuthStatus(userInitiated = false)
                        }
                    }
                    // A clean EOF can also leave a healthy chat with no sidebar updates.
                    summariesLive = false
                    delay(1_000)
                } catch (e: Exception) {
                    if (e is CancellationException) break
                    summariesLive = false
                    Log.w("ChatViewModel", "subscribeToSummaries failed: ${e.message}")
                    // Only a confirmed hub stop clears the running flags. This read can fail independently.
                    if (_streamRun.value == null) _isServerOnline.value = false
                    val rawErr = e.message ?: "Connection failed"
                    val helpfulMsg = if (rawErr.contains("Connect", ignoreCase = true) || rawErr.contains("Failed to connect", ignoreCase = true)) {
                        L.agent.agyChatBackend.cannotConnectToAntigravityHubUrl(AuthPreferences.currentHubUrl)
                    } else {
                        L.agent.agyChatBackend.antigravityHubUnreachableRawerr(rawErr)
                    }
                    val isStarting = agyBridgeService.hubStatus.value.status == "starting"
                    if (_conversations.value.isEmpty() && !isStarting) {
                        _conversationError.value = helpfulMsg
                        _isConversationsLoading.value = false
                    } else if (isStarting || _conversations.value.isEmpty()) {
                        _isConversationsLoading.value = true
                    } else {
                        _isConversationsLoading.value = false
                    }
                    delay(20_000) // Auto-retry conversation sync every 20 seconds while offline
                }
            }
        }
    }

    /**
     * Retries all connections: both sidebar conversation list and active chat stream
     */
    override fun retryConnections() {
        _conversationError.value = null
        val conv = _currentConversation.value
        val isExistingConv = conv != null && conv.title != "New Chat" && _conversations.value.any { it.id == conv.id }
        if (_messages.value.isEmpty() && isExistingConv) {
            _isLoadingConversation.value = true
        }
        syncAgyConversations(force = true)
        val convId = conv?.id
        if (!convId.isNullOrBlank() && isSelectedChat(convId) &&
            (isExistingConv || activeStreamConversationId == convId)) {
            if (persistentStreamJob?.isActive == true) {
                refreshOpenRead(convId, "manual retry")
            } else {
                recovery.retry()
                startPersistentStream(convId, openingSavedChat = true)
            }
        }
        refreshQuotas()
        checkBridgeHealth()
        checkAgyAuthStatus()
        backendScope.launch {
            dev.agentx.data.daemon.IdeDaemonManager.checkHealthAndReconnect(isSilent = false)
        }
    }

    fun onChatHidden() {
        allowLiveHubRecovery = false
        resumeGuard.hidden(android.os.SystemClock.elapsedRealtime())
    }

    /** Restart only the read RPC. A live coroutine may be waiting on a stream that
     * will never deliver another frame. Keep its engine, turn and visible page. */
    private fun refreshOpenRead(id: String, reason: String, silent: Boolean = false) {
        if (activeStreamConversationId != id || !isSelectedChat(id) || loadingOlder ||
            isReconnecting.value || persistentStreamJob?.isActive != true) return
        when (hubStatus.value.status) {
            "stopped", "error", "starting" -> return
        }
        if (silent) {
            if (!recovery.beginRefresh()) return
        } else recovery.retry()
        Log.i("CHAT_OPEN_DEBUG", "Refreshing AGY subscription ($reason), steps=${trajectoryEngine.totalStepsLength}")
        persistentStreamJob?.cancel()
        startPersistentStream(id, openingSavedChat = true)
    }

    override fun onAppForegrounded() {
        backendScope.launch {
            allowLiveHubRecovery = true
            val reconcile = resumeGuard.resumed(android.os.SystemClock.elapsedRealtime())
            val conv = _currentConversation.value?.takeIf { it.agent == kind }
            if (conv != null) resumeGuard.lastAbsenceMs?.let { away ->
                Log.d("CHAT_OPEN_DEBUG", "AGY resumed after ${away}ms, reader=${persistentStreamJob?.isActive == true}, " +
                    "hub=${hubStatus.value.status}, reconcile=$reconcile")
            }
            if (syncJob?.isActive != true || _isServerOnline.value != true) {
                syncAgyConversations(force = true)
            }
            if (conv != null && activeStreamConversationId == conv.id) {
                if (persistentStreamJob?.isActive != true && !loadingOlder &&
                    hubStatus.value.status !in setOf("stopped", "error", "starting")) {
                    startPersistentStream(conv.id, openingSavedChat = true)
                } else if (reconcile && !_isLoadingConversation.value && !hasPendingSend(conv.id)) {
                    refreshOpenRead(conv.id, "foreground after silence", silent = true)
                }
            }
            checkAgyAuthStatus(userInitiated = false, forceQuotaRefresh = true)
            dev.agentx.data.daemon.IdeDaemonManager.checkHealthAndReconnect(isSilent = true)
        }
    }

    fun onProjectChanged(projectPath: String) {
        _bridgeStatusMessage.value = null
        val home = dev.agentx.data.local.LocalEnvironmentManager.getHomeDir(application).absolutePath
        val resolvedPath = dev.agentx.data.remote.HostFileUri.remapLegacyPath(projectPath, application.packageName, home)
        val conv = _currentConversation.value
        if (conv != null) {
            val uri = dev.agentx.data.remote.HostFileUri.of(resolvedPath)
            _currentConversation.value = conv.copy(workspaceUri = uri)
        }
        backendScope.launch {
            val httpUrl = AuthPreferences.currentBridgeHttpUrl
            val model = _selectedModelId.value.ifBlank { _availableModels.value.firstOrNull()?.id ?: "" }
            agyBridgeService.prewarm(
                conversationId = _currentConversation.value?.id,
                model = model,
                workspaceDir = resolvedPath,
                httpBaseUrl = httpUrl
            )
        }
    }

    fun onUserStartedTyping() {
        // No-op: agy --hub manages models dynamically without prewarm
    }

    private fun checkPrewarmCandidate(conv: Conversation) {
        // Official agy --hub manages models dynamically without prewarm
    }

    private fun isSelectedChat(id: String) =
        _currentConversation.value?.let { it.id == id && it.agent == AgentKind.AGY } == true

    private class HubTarget(
        val hub: String,
        val bridge: String,
        val providerGeneration: Long,
        val account: String?
    ) {
        // Paired PCs can reuse the same loopback tunnel addresses.
        val remote = AuthPreferences.currentRemoteMode
        val pc = AuthPreferences.pcOverride?.pcId
    }

    private fun captureTarget() = HubTarget(
        AuthPreferences.currentHubUrl, AuthPreferences.currentBridgeHttpUrl, AgyProvider.state.value.generation,
        _agyAuthInfo.value.email.trim().takeIf { it.isNotEmpty() }
    )

    private fun currentTarget(target: HubTarget): Boolean =
        target.hub == AuthPreferences.currentHubUrl && target.bridge == AuthPreferences.currentBridgeHttpUrl &&
            target.remote == AuthPreferences.currentRemoteMode && target.pc == AuthPreferences.pcOverride?.pcId &&
            target.providerGeneration == AgyProvider.state.value.generation &&
            (target.account == null || target.account.equals(_agyAuthInfo.value.email.trim(), ignoreCase = true))

    /** A Jarvis send can suspend to read the pre-send step count. Keep that
     * read and its write on the same hub, account and provider. */
    internal fun currentTargetGuard(): () -> Boolean {
        val target = captureTarget()
        return { currentTarget(target) }
    }

    private fun leaveStream() {
        resumeGuard = AgyResumeGuard()
        persistentStreamJob?.cancel()
        persistentStreamJob = null
        activeStreamConversationId = null
        liveCommands.select(null)
        recovery.finish()
        _readFailed.value = false
        _streamRun.value = null
        _queueTurn.value = null
    }

    private fun masterProjectsPath(): String {
        val dir = java.io.File(dev.agentx.data.local.LocalEnvironmentManager.getHomeDir(application), "projects")
        if (!dir.exists()) runCatching { dir.mkdirs() }
        return dir.absolutePath
    }

    private fun isMasterFolder(workspaceUri: String): Boolean {
        if (workspaceUri.isBlank()) return true
        val p = dev.agentx.data.remote.HostFileUri.toPath(workspaceUri).trimEnd('/')
        val master = masterProjectsPath().trimEnd('/')
        return p == master || p == master.substringBeforeLast('/')
    }

    private fun defaultWorkspacePath(): String {
        val active = dev.agentx.data.daemon.IdeDaemonManager.activeProject.value?.path.orEmpty().trimEnd('/')
        return if (active.isBlank() || active.endsWith("/projects/agentx")) masterProjectsPath() else active
    }

    override fun startNewChat(draft: Conversation?) {
        attachGen++
        leaveStream()
        currentAssistantMsgId = null
        currentTurnStartStep = 0
        totalStepsCount = 0
        hasStartedRunning = false
        hasSeenTurnActivity = false
        _isStreaming.value = false
        _bridgeStatusMessage.value = null
        clearOptimisticSend()
        _queuedMessages.value = emptyList()
        // a new chat starts on the model the user last picked, not on the one an opened chat showed
        _availableModels.value.firstOrNull { it.id == pickedModelId || it.key == pickedModelId }
            ?.let { _selectedModelId.value = it.id }

        val modelToUse = if (_selectedModelId.value.isNotBlank()) {
            dev.agentx.data.remote.AgyHubClient.resolveModelEnum(_selectedModelId.value)
        } else {
            (_enabledModels.value.firstOrNull()?.id ?: "")
        }
        val defaultProjPath = defaultWorkspacePath()
        val defaultWorkspaceUri = dev.agentx.data.remote.HostFileUri.of(defaultProjPath)
        // a cloud project picked in the project chooser: the chat runs in Google's cloud (Remote Agents)
        val cloudProject = AgyCloud.selectedProjectId.value?.takeIf { AgyCloud.enabled.value && !AgyProvider.enabled() }
        val newConv = draft ?: Conversation(
            id = UUID.randomUUID().toString(),
            title = "New Chat",
            modelId = modelToUse,
            sessionId = UUID.randomUUID().toString(),
            workspaceUri = if (cloudProject != null) "" else defaultWorkspaceUri,
            cloudProjectId = cloudProject
        )
        if (draft == null) store.newChatDraftId.value = newConv.id
        _currentConversation.value = newConv
        resetEngineNow(newConv.id)
        dev.agentx.ui.components.ToolCallExpansionCache.setChat(newConv.id)
        dev.agentx.ui.components.CodeBlockExpansionCache.setChat(newConv.id)
        _planMode.value = newConv.id in planModeChats
        _messages.value = emptyList()
        _isLoadingConversation.value = false
        _conversationError.value = null
    }

    override fun selectConversation(id: String) {
        attachGen++
        // opened again: its newest steps only, as on a first open (a chat already streaming keeps what it has)
        if (id != activeStreamConversationId) stepsWanted.remove(id)
        Log.d("CHAT_OPEN_DEBUG", "👉 [ChatViewModel.selectConversation] id=$id, activeStreamId=$activeStreamConversationId, isLoading=${_isLoadingConversation.value}, msgCount=${_messages.value.size}")
        if (id == activeStreamConversationId && persistentStreamJob?.isActive == true &&
            !_isLoadingConversation.value && _messages.value.isNotEmpty()) {
            Log.d("CHAT_OPEN_DEBUG", "👉 [ChatViewModel.selectConversation] Skipped: already active conversation with messages")
            return
        }

        leaveStream()
        activeStreamConversationId = id
        currentAssistantMsgId = null
        currentTurnStartStep = 0
        totalStepsCount = 0
        hasStartedRunning = false
        hasSeenTurnActivity = false
        // A cancelled chat can still be finishing a large frame. Do not mutate its engine
        // concurrently or wait on the UI thread. The new stream resets under the mutex below.
        if (engineLock.tryLock()) {
            try {
                trajectoryEngine.reset(id, force = true)
            } finally {
                engineLock.unlock()
            }
        }
        dev.agentx.ui.components.ToolCallExpansionCache.setChat(id)
        dev.agentx.ui.components.CodeBlockExpansionCache.setChat(id)
        _planMode.value = id in planModeChats
        currentTrajectoryId = ""
        _isStreaming.value = false
        _bridgeStatusMessage.value = null
        _messages.value = emptyList()
        _isLoadingConversation.value = true
        clearOptimisticSend()
        _queuedMessages.value = emptyList()

        backendScope.launch {
            _conversationError.value = null

            val rawConv = _conversations.value.find { it.id == id }
                ?: Conversation(id = id, title = "Antigravity Chat", sessionId = id)
            val conv = if (!rawConv.isCloud && rawConv.workspaceUri.isNotBlank()) {
                val home = dev.agentx.data.local.LocalEnvironmentManager.getHomeDir(application).absolutePath
                val remapped = dev.agentx.data.remote.HostFileUri.remapLegacyPath(rawConv.workspaceUri, application.packageName, home)
                if (remapped != rawConv.workspaceUri) rawConv.copy(workspaceUri = remapped) else rawConv
            } else rawConv
            Log.d("CHAT_OPEN_DEBUG", "👉 [ChatViewModel.selectConversation] Launching stream for conv: title='${conv.title}', id=${conv.id}")
            _currentConversation.value = conv
            // this app's pending queued sends for the chat (the daemon's queue arrives with the first frame)
            refreshQueuedMessages(id)
            chatModels[id]?.let { _selectedModelId.value = it }
            knownDaemonCascadeIds.add(id)

            startPersistentStream(id, openingSavedChat = true)
        }
    }

    /**
     * The project chooser picked a cloud project ([projectId]) or a local one (null). New chats start there, and the
     * chat on screen moves there too while nothing was sent in it yet.
     */
    fun setNewChatCloudProject(projectId: String?) {
        if (projectId != null && AgyProvider.enabled()) return
        AgyCloud.select(projectId)
        val conv = _currentConversation.value ?: return
        if (conv.agent != AgentKind.AGY || _messages.value.isNotEmpty() || conv.cloudProjectId == projectId) return
        if (knownDaemonCascadeIds.contains(conv.id)) {
            // nothing sent yet, but the chat already exists on the hub (e.g. a voice call started it) and a hub chat
            // can't move between the cloud and the hub's machine: a fresh chat starts in the picked place instead
            startNewChat()
            return
        }
        _currentConversation.value = conv.copy(cloudProjectId = projectId, workspaceUri = if (projectId != null) "" else conv.workspaceUri)
    }

    /** startCascade failed only because the hub already has a chat with that id. */
    private fun isAlreadyOnHub(err: String?): Boolean = err?.contains("already exists", ignoreCase = true) == true

    /** The `Model` number of the model picked for the chat on screen (0 = not known), for voice calls. */
    fun planModelNumber(): Int = runCatching {
        exa.language_server_pb.Model.valueOf(AgyHubClient.resolveModelEnum(_selectedModelId.value)).value
    }.getOrDefault(0)

    /**
     * Voice call: makes sure the AGY chat on screen exists on the hub (a new chat is started there first) and is
     * streaming, so what the voice agent does in it shows up live. Returns the chat id and [planModelNumber].
     */
    suspend fun prepareVoiceCall(): Pair<String, Int> {
        val onScreen = _currentConversation.value?.takeIf { it.agent == AgentKind.AGY }
        val conv: Conversation = onScreen ?: run {
            withContext(Dispatchers.Main) { startNewChat() }
            _currentConversation.value ?: error("no chat")
        }
        if (conv.cloudProjectId != null) throw dev.agentx.data.voice.AgyVoiceCall.CallRefused(dev.agentx.data.voice.AgyVoiceCall.CLOUD_CHAT_NO_VOICE)
        val id = conv.id
        val onDaemon = knownDaemonCascadeIds.contains(id) || _conversations.value.any { it.id == id } || _messages.value.isNotEmpty()
        if (!onDaemon) {
            val modelEnum = AgyHubClient.resolveModelEnum(_selectedModelId.value)
            val ws = dev.agentx.data.remote.HostFileUri.of(conv.workspaceUri)
            agyHubClient.startCascade(cascadeId = id, modelEnum = modelEnum, workspaceUri = ws, cloudProjectId = conv.cloudProjectId)
                .exceptionOrNull()?.let { if (!isAlreadyOnHub(it.message)) throw it }
            knownDaemonCascadeIds.add(id)
            // no longer an unsaved "New Chat": the live stream may start (the hub names the chat later)
            val named = conv.copy(title = if (conv.title == "New Chat") L.agent.agyChatBackend.voiceChat else conv.title, workspaceUri = ws)
            withContext(Dispatchers.Main) {
                if (_currentConversation.value?.id == id) _currentConversation.value = named
            }
        }
        withContext(Dispatchers.Main) { startPersistentStream(id) }
        return id to planModelNumber()
    }

    fun startPersistentStream(conversationId: String, openingSavedChat: Boolean = false, rewound: Boolean = false) {
        Log.d("CHAT_OPEN_DEBUG", "🌊 [ChatViewModel.startPersistentStream] convId=$conversationId, current activeId=$activeStreamConversationId, jobActive=${persistentStreamJob?.isActive}")
        if (conversationId.isBlank()) return

        // A late send, revert or reconnect must never replace a different chat's reader.
        if (!isSelectedChat(conversationId)) return

        // Brand new unsaved conversation: do not fetch trajectory from backend
        val isNewUnsaved = (_currentConversation.value?.id == conversationId && _currentConversation.value?.title == "New Chat" && _messages.value.isEmpty()) && !_conversations.value.any { it.id == conversationId }
        if (isNewUnsaved) {
            recovery.finish()
            Log.d("CHAT_OPEN_DEBUG", "🌊 [ChatViewModel.startPersistentStream] Skipped: $conversationId is a brand new unsaved chat")
            _isLoadingConversation.value = false
            _conversationError.value = null
            return
        }

        if (activeStreamConversationId == conversationId && persistentStreamJob?.isActive == true) {
            Log.d("CHAT_OPEN_DEBUG", "🌊 [ChatViewModel.startPersistentStream] Already actively running for $conversationId")
            return
        }

        var previousReader = persistentStreamJob
        previousReader?.cancel()
        if (readFailed.value && _messages.value.isNotEmpty()) recovery.retry()
        _readFailed.value = false
        activeStreamConversationId = conversationId
        liveCommands.select(conversationId)
        currentTurnStartStep = 0
        totalStepsCount = 0

        if (_messages.value.isEmpty()) {
            _isLoadingConversation.value = true
            _conversationError.value = null
        }

        val target = captureTarget()
        val reader = backendScope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            // Let cancellation release the old page before decoding another one.
            // A stuck socket teardown must not also strand its replacement.
            previousReader?.let { old -> withTimeoutOrNull(3_000L) { old.join() } }
            previousReader = null // a long-lived reader must not retain a chain of old jobs
            val hubUrl = target.hub
            val readerJob = currentCoroutineContext()[Job]
            fun currentRead() = persistentStreamJob === readerJob && currentTarget(target) &&
                activeStreamConversationId == conversationId && isSelectedChat(conversationId)

            engineLock.withLock {
                if (!currentRead()) return@launch
                if (rewound) trajectoryEngine.allowRewind()
                if (trajectoryEngine.conversationId != conversationId || _messages.value.isEmpty()) {
                    trajectoryEngine.reset(conversationId, force = openingSavedChat && !hasPendingSend(conversationId))
                }
            }

            Log.d("CHAT_OPEN_DEBUG", "🌊 [ChatViewModel.startPersistentStream] Starting loop for $conversationId on $hubUrl")
            dev.agentx.ui.chat.ChatPerf.mark("request", "hub stream", conversationId)
            // A short first frame supplies the corrected count for one bounded retry.
            // The screen asks for older steps only when the list nears the top.
            fun knownCount(): Int = _conversations.value.find { it.id == conversationId }?.stepCount?.takeIf { it > 0 }
                ?: _currentConversation.value?.takeIf { it.id == conversationId }?.stepCount ?: 0
            // A restored chat may reconnect before the sidebar subscription has published its first count.
            if (knownCount() == 0 && !_hasReceivedInitialSync.value && !hasPendingSend(conversationId)) {
                kotlinx.coroutines.withTimeoutOrNull(1_500L) {
                    combine(_conversations, _hasReceivedInitialSync) { _, ready -> ready || knownCount() > 0 }.first { it }
                }
            }
            val tail = dev.agentx.ui.chat.ChatPerf.probe("agy_tail")?.toIntOrNull() ?: (stepsWanted[conversationId] ?: OPEN_STEPS)
            val saved = openingSavedChat || _conversations.value.any { it.id == conversationId }
            val probeNoRehydrate = dev.agentx.ui.chat.ChatPerf.probe("agy_norehydrate") == "1"
            fun newPage() = AgyHistoryRequest(
                maxOf(knownCount(), trajectoryEngine.totalStepsLength), tail,
                executorHint?.takeIf { it.first == conversationId }?.second ?: 0
            )
            var page = newPage()
            var established = _streamRun.value?.conversationId == conversationId || hasPendingSend(conversationId) ||
                _currentConversation.value?.isRunning == true
            var failures = 0
            val watchdog = AgyStreamWatchdog()
            val lastFrame = java.util.concurrent.atomic.AtomicLong()
            while (isActive && currentRead()) {
                val started = android.os.SystemClock.elapsedRealtime()
                // 0 waits for the snapshot, -1 applies a frame. The watchdog skips busy readers.
                lastFrame.set(0L)
                watchdog.resetTimer()
                var retryPage = false
                var stale = false
                var failure: Exception? = null
                if (dev.agentx.ui.chat.ChatPerf.on) dev.agentx.ui.chat.ChatPerf.note("agy page $conversationId: stepCount=${page.count} page=${page.steps.start_index}..${page.steps.end_index_exclusive} disable_rehydration=$probeNoRehydrate")
                kotlinx.coroutines.coroutineScope {
                    val collector = launch {
                        try {
                            val subscriber = UUID.randomUUID().toString()
                            agyHubClient.streamAgentStateUpdates(conversationId, hubUrl, page.steps, probeNoRehydrate, page.executors, subscriber).collect { resp ->
                                val update = resp.update ?: return@collect
                                currentCoroutineContext().ensureActive()
                                if (!currentRead()) throw CancellationException("AGY reader superseded")
                                if (update.conversation_id.isNotBlank() && update.conversation_id != conversationId) return@collect
                                val previousFrame = lastFrame.getAndSet(-1L)
                                val history = previousFrame == 0L
                                val wasRunning = trajectoryEngine.isRunning
                                val trajectory = update.main_trajectory_update
                                val su = trajectory?.steps_update
                                val meta = trajectory?.executor_metadatas_update
                                val n = meta?.total_length ?: 0
                                if (n > 0) executorHint = conversationId to n
                                if (history) {
                                    retryPage = page.adjust(
                                        su?.total_length ?: 0,
                                        if (su == null || su.steps.isEmpty()) -1 else su.indices.lastOrNull() ?: su.steps.lastIndex,
                                        n, meta?.indices?.lastOrNull() ?: -1
                                    )
                                    if (retryPage) throw CancellationException("Correcting history bounds")
                                    val first = su?.indices?.firstOrNull() ?: 0
                                    loadedFrom[conversationId] = first
                                    ignoredPage = if (page.steps.start_index > 0 && first == 0) conversationId else null
                                } else if (trajectory != null && page.clipped(trajectory)) {
                                    // Do not publish a false end of turn. Keep the last good list
                                    // visible while the same read loop obtains a complete tail.
                                    page = AgyHistoryRequest(
                                        maxOf(su?.total_length ?: 0, trajectoryEngine.totalStepsLength), tail,
                                        executorHint?.takeIf { it.first == conversationId }?.second ?: 0
                                    )
                                    retryPage = true
                                    throw CancellationException("AGY live page exhausted")
                                }
                                applyStreamFrame(conversationId, hubUrl, resp, update, history, page, ::currentRead)
                                established = true
                                if (history) {
                                    val request = page.livePage(conversationId, subscriber)
                                    launch {
                                        // Keep reading during the RPC. A late response can only
                                        // affect this subscription, never a later page or chat.
                                        withTimeoutOrNull(3_000L) { agyHubClient.updateAgentStatePage(request) }
                                    }
                                }
                                // Status-only heartbeats cannot hide a missing tail.
                                val progressed = history || wasRunning != trajectoryEngine.isRunning ||
                                    !update.main_trajectory_update?.steps_update?.steps.isNullOrEmpty()
                                lastFrame.set(if (progressed) android.os.SystemClock.elapsedRealtime() else previousFrame)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failure = e
                        }
                    }
                    val monitor = launch {
                        while (collector.isActive) {
                            delay(1_000L)
                            val now = android.os.SystemClock.elapsedRealtime()
                            val frameAt = lastFrame.get()
                            if (frameAt == 0L && now - started >= 45_000L && store.attachmentProgress.value.isEmpty()) {
                                // A first snapshot is expected even for an idle chat. Live tools have no timeout.
                                if (lastFrame.get() != 0L) continue
                                failure = java.net.SocketTimeoutException("AGY snapshot timed out")
                                collector.cancel()
                                break
                            }
                            if (frameAt <= 0L || now - frameAt < 5_000L) {
                                watchdog.resetTimer()
                                continue
                            }
                            val run = _streamRun.value?.takeIf { it.conversationId == conversationId } ?: continue
                            val summary = _conversations.value.find { it.id == conversationId }
                                ?.takeIf { if (it.isCloud) cloudSyncHealthy else summariesLive }
                            val steps = trajectoryEngine.receivedStepsLength
                            // Cloud summaries can omit step_count. The stream's own total
                            // still tells us about a missing tail, even without a sidebar.
                            val expected = maxOf(trajectoryEngine.totalStepsLength, summary?.stepCount ?: 0)
                            val running = summary?.isRunning ?: run.loopRunning
                            if (expected <= steps && AgyCloud.enabled.value &&
                                _currentConversation.value?.let { it.id == conversationId && it.isCloud } == true &&
                                watchdog.shouldCheckCloud(now, now - frameAt, run.loopRunning, hasPendingSend(conversationId))) {
                                if (!currentRead()) break
                                val probe = try {
                                    withTimeoutOrNull(5_000L) {
                                        agyHubClient.readAgentSnapshot(conversationId, exa.language_server_pb.Slice(0, 1),
                                            disableRehydration = true)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    null // Keep the live reader on a failed probe.
                                }
                                if (!currentRead()) break
                                if (lastFrame.get() != frameAt) continue
                                val count = probe?.main_trajectory_update?.steps_update?.total_length ?: 0
                                val changed = when (probe?.status) {
                                    exa.language_server_pb.CascadeRunStatus.CASCADE_RUN_STATUS_RUNNING -> !run.loopRunning
                                    exa.language_server_pb.CascadeRunStatus.CASCADE_RUN_STATUS_IDLE -> run.loopRunning
                                    else -> false
                                }
                                if (count > steps || (count == steps && changed)) {
                                    stale = true
                                    collector.cancel()
                                    break
                                }
                            }
                            // The sidebar may still be waiting for a just-sent prompt. Once it
                            // advances, recover even before the optimistic send timer expires.
                            if (expected <= steps && (summary == null || (hasPendingSend(conversationId) && !running))) {
                                watchdog.resetTimer()
                                continue
                            }
                            if (watchdog.shouldRefresh(now, now - frameAt, run.loopRunning, steps, running, expected)
                                && lastFrame.get() == frameAt) {
                                Log.w("CHAT_OPEN_DEBUG", "Refreshing stale AGY chat $conversationId: steps $steps/$expected, running ${run.loopRunning}/$running")
                                stale = true
                                collector.cancel()
                                break
                            }
                        }
                    }
                    collector.join()
                    monitor.cancel()
                }
                currentCoroutineContext().ensureActive()
                if (!currentRead()) break
                if (retryPage) continue
                liveCommands.disconnected(conversationId)
                val error = failure
                val received = lastFrame.get() > 0L
                // Compatibility for older hubs. A transport outage must not disable metadata paging.
                if (lastFrame.get() == 0L &&
                    ((!established && error == null) || error is dev.agentx.data.remote.services.AgyRpcError.ServerError &&
                        error.status == com.squareup.wire.GrpcStatus.INVALID_ARGUMENT) && page.omitMetadataBounds()) continue

                // A flapping socket may return a snapshot and immediately close again.
                if (received && android.os.SystemClock.elapsedRealtime() - started >= 30_000L) failures = 0
                val copying = store.attachmentProgress.value.isNotEmpty()
                val live = established || hasPendingSend(conversationId)
                val waitMs = when {
                    hubStatus.value.status == "stopped" || hubStatus.value.status == "error" -> null
                    stale -> 0L
                    live -> liveReadRetryDelay(error, failures)
                    saved && liveReadRetryDelay(error, failures) != null ->
                        historyRetryDelay(failures, copying)
                    else -> null
                }
                if (waitMs == null) {
                    onReadFailed(conversationId, error)
                    break
                }
                if (live) withContext(Dispatchers.Main) { if (currentRead()) recovery.retry() }
                if (!stale) {
                    Log.w("CHAT_OPEN_DEBUG", "AGY chat $conversationId read ended (${error?.javaClass?.simpleName ?: "EOF"}), retry in ${waitMs}ms")
                    failures++
                }
                if (!live && copying) {
                    withTimeoutOrNull(waitMs) { store.attachmentProgress.first { it.isEmpty() } }
                } else if (live && hubStatus.value.status != "online") {
                    // Wake before a long backoff expires if the monitor just came back.
                    withTimeoutOrNull(waitMs) { hubStatus.first { it.status == "online" } }
                } else delay(waitMs)
                // Keep the accepted transcript, queue and run state until the replacement snapshot arrives.
                // This loop never calls startCascade or sends a prompt.
                page = newPage()
            }
        }
        persistentStreamJob = reader
        reader.start()
    }

    private suspend fun onReadFailed(conversationId: String, error: Exception?) = withContext(Dispatchers.Main) {
        if (activeStreamConversationId != conversationId || !isSelectedChat(conversationId)) return@withContext
        Log.w("CHAT_OPEN_DEBUG", "AGY chat $conversationId needs manual retry", error)
        _readFailed.value = true
        recovery.finish()
        _isLoadingConversation.value = false
        _streamRun.value = null
        _isStreaming.value = false
        _queueTurn.value = null
        if (_messages.value.isEmpty()) {
            _conversationError.value = if (error == null) L.agent.agyChatBackend.noMessagesReceivedFromAntigravityTap
                else L.agent.agyChatBackend.errorLoadingConversationRawerr(error.localizedMessage ?: error.toString())
        } else {
            markLastAssistantMessageDisconnected()
        }
    }

    private suspend fun applyStreamFrame(
        conversationId: String,
        hubUrl: String,
        resp: exa.language_server_pb.StreamAgentStateUpdatesResponse,
        update: exa.language_server_pb.AgentStateUpdate,
        historyChunk: Boolean,
        page: AgyHistoryRequest,
        currentRead: () -> Boolean
    ) {
        // debug timing: the frame arrives already decoded (gRPC), so this is fetch + decode
        if (dev.agentx.ui.chat.ChatPerf.on) {
            val su = update.main_trajectory_update?.steps_update
            val steps = "steps=${su?.steps?.size ?: 0} idx=${su?.indices?.firstOrNull()}..${su?.indices?.lastOrNull()} " +
                "total=${su?.total_length} bounds=${su?.page_bounds?.start_index}..${su?.page_bounds?.end_index_exclusive}"
            if (historyChunk) {
                dev.agentx.ui.chat.ChatPerf.mark("response", "first frame size=${resp.adapter.encodedSize(resp)} $steps", conversationId)
            } else if (su != null && su.indices.firstOrNull() == 0 && su.steps.size > 1) {
                // probe P2: a later frame starting at step 0 = the hub sent the whole history again
                dev.agentx.ui.chat.ChatPerf.note("full re-send $conversationId size=${resp.adapter.encodedSize(resp)} $steps")
            }
        }
        val (msgs, msgsVersion) = engineLock.withLock {
            // the chat may have been left while this frame waited: not this engine's any more
            if (!currentRead()) return@withLock null
            currentCoroutineContext().ensureActive()
            liveCommands.accept(conversationId, update, historyChunk)?.let { token ->
                backendScope.launch(Dispatchers.IO) {
                    agyHubClient.listBackgroundTasks(conversationId).onSuccess { tasks ->
                        liveCommands.snapshot(conversationId, token, tasks)
                    }
                }
            }
            trajectoryEngine.ingestAgentStateUpdate(update, initialPage = historyChunk)
            if (historyChunk) dev.agentx.ui.chat.ChatPerf.mark("history applied", "", conversationId)
            dev.agentx.ui.chat.ChatPerf.emit { trajectoryEngine.toChatMessages(conversationId) } to messagesVersion.incrementAndGet()
        } ?: return
        if (!currentRead()) return
        trajectoryEngine.contextUsage?.let { u ->
            if (_contextUsage.value?.let { it.conversationId == conversationId && it.usage == u } != true) {
                _contextUsage.value = ContextUsage(conversationId, u)
            }
        }
        // a compaction finished in this running chat
        if (trajectoryEngine.takeLiveCheckpoints() > 0) onCompacted(conversationId)
        trajectoryEngine.takeCheckpointsToLoad().takeIf { it.isNotEmpty() }?.let { loadCheckpointDetails(conversationId, it) }
        // a sent /compact that ended without one (stopped, failed): not compacting any more
        _compacting.value?.takeIf { it.conversationId == conversationId }?.let { c ->
            if (trajectoryEngine.isRunning) c.sawRunning = true
            // (or idle with the sent message already there: it ran while this chat was not open)
            else if (c.sawRunning || (trajectoryEngine.fullyIdle && _optimisticSend.value?.conversationId != conversationId)) _compacting.value = null
        }
        val isLiveActive = _isStreaming.value || hasPendingSend(conversationId) ||
            _streamRun.value?.let { it.conversationId == conversationId && it.loopRunning } == true
        maybeShowLiveVerificationDialog(conversationId, update, historyChunk, isLiveActive)

        withContext(Dispatchers.Main) {
            if (!currentRead()) return@withContext
            _isServerOnline.value = true
            _conversationError.value = null
            _isLoadingConversation.value = false

            val isRunning = trajectoryEngine.isRunning
            val isWaiting = trajectoryEngine.isWaitingInteraction
            _isStreaming.value = isRunning && !isWaiting
            val previous = _streamRun.value
            if (historyChunk || previous?.loopRunning != isRunning ||
                !update.main_trajectory_update?.steps_update?.steps.isNullOrEmpty()) {
                resumeGuard.progressed(android.os.SystemClock.elapsedRealtime())
            }
            _streamRun.value = StreamRunState(conversationId, isRunning, trajectoryEngine.fullyIdle)
            _queueTurn.value = if (isWaiting || (!isRunning && trajectoryEngine.fullyIdle)) null
            else _queueTurn.value?.takeIf { it.chat == conversationId }
                ?: QueueTurn(conversationId, UUID.randomUUID().toString())
            val pending = _optimisticSend.value?.takeIf { it.conversationId == conversationId }
            val echoed = pending != null && trajectoryEngine.hasSeenClientTag(pending.tag)
            if (!isRunning && !isWaiting && trajectoryEngine.fullyIdle &&
                (echoed || (pending == null &&
                    previous?.let { it.conversationId == conversationId && (!it.fullyIdle || it.loopRunning) } == true))
            ) {
                val failed = msgs.lastOrNull()?.content?.contains("<!-- error:") == true
                store.onTurnEnded(kind, conversationId, failed, false)
            }
            // Running may be a previous turn. Only this prompt's echo acknowledges its delivery.
            if (echoed) clearOptimisticSend()
            refreshQueuedMessages(conversationId)

            showEngineMessages(msgs, msgsVersion)
            if (historyChunk && (isReconnecting.value || refreshingRead.value)) {
                val steps = update.main_trajectory_update?.steps_update
                Log.i("CHAT_OPEN_DEBUG", "AGY read restored: page=${steps?.steps?.size ?: 0}, total=${steps?.total_length ?: 0}, running=$isRunning")
            }
            recovery.finish()
            if (historyChunk) {
                val count = update.main_trajectory_update?.steps_update?.total_length ?: 0
                if (count > 0 && (page.count <= 1 || page.corrected)) {
                    _currentConversation.update { current ->
                        if (current?.id == conversationId && current.stepCount <= page.count) current.copy(stepCount = count) else current
                    }
                    _conversations.update { chats ->
                        chats.map { if (it.id == conversationId && it.stepCount <= page.count) it.copy(stepCount = count) else it }
                    }
                }
                adoptChatModelFromHistory(conversationId, msgs)
            }
        }
        if (msgs.isNotEmpty() && activeStreamConversationId == conversationId) {
            // (the chat screen prewarms the newest replies itself, in the app's theme: not again
            // here on every frame)
            prefetchChatImages(conversationId, msgs, hubUrl)
        }
    }

    private fun clearOptimisticSend() {
        optimisticTimeoutJob?.cancel()
        optimisticTimeoutJob = null
        _optimisticSend.value = null
    }

    private fun startOptimisticSend(conversationId: String, tag: String) {
        optimisticTimeoutJob?.cancel()
        _optimisticSend.value = OptimisticSend(conversationId, tag)
    }

    /** A successful write without its prompt is evidence of a lost read.
     * Arm only after the write, so uploads and checkpoint creation do not count. */
    private suspend fun expectPromptEcho(id: String, tag: String) = withContext(Dispatchers.Main) {
        if (_optimisticSend.value?.tag != tag || !isSelectedChat(id)) return@withContext
        if (trajectoryEngine.hasSeenClientTag(tag)) {
            clearOptimisticSend()
            return@withContext
        }
        optimisticTimeoutJob?.cancel()
        optimisticTimeoutJob = backendScope.launch {
            delay(10_000)
            if (_optimisticSend.value?.tag != tag || !isSelectedChat(id)) return@launch
            refreshOpenRead(id, "accepted prompt missing from stream", silent = true)
            delay(20_000)
            if (_optimisticSend.value?.tag == tag && isSelectedChat(id)) {
                optimisticTimeoutJob = null
                _optimisticSend.value = null
                applyToEngine(id) {
                    trajectoryEngine.stopAwaitingPrompt(tag.removePrefix("client_msg:"), discard = false)
                    true
                }
            }
        }
    }

    /** The open chat's queue: the daemon's queued messages plus sends from this app it does not list yet. */
    private fun refreshQueuedMessages(conversationId: String) {
        if (_currentConversation.value?.id != conversationId) return
        val server = trajectoryEngine.queuedMessages()
        val serverIds = server.map { it.id }.toSet()
        synchronized(hiddenQueuedIds) { hiddenQueuedIds.retainAll(serverIds) }
        val serverTags = server.flatMap { it.tags }.toSet()
        val local = localQueued[conversationId]
        val pending = if (local == null) emptyList() else synchronized(local) {
            // listed by the daemon now (or already delivered): no longer pending here
            local.keys.removeAll { it in serverTags || trajectoryEngine.hasSeenClientTag(it) }
            local.values.toList()
        }
        _queuedMessages.value = server.filter { it.id !in hiddenQueuedIds }.map { e ->
            dev.agentx.domain.model.QueuedMessage(
                id = e.id,
                text = e.text,
                attachmentCount = e.media.size,
                // NEXT_INVOCATION ones are being delivered right now
                canSendNow = e.deliveryStrategy != exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                canDelete = true
            )
        } + pending
    }

    private fun markLastAssistantMessageDisconnected() {
        val list = _messages.value.toMutableList()
        var updated = false
        for (i in list.indices.reversed()) {
            val msg = list[i]
            if (msg.role == MessageRole.ASSISTANT && msg.isStreaming) {
                val newContent = if (msg.content.isBlank() && msg.toolCalls.isEmpty()) {
                    L.agent.agyChatBackend.connectionToAntigravityDaemonWas
                } else {
                    msg.content
                }
                list[i] = msg.copy(content = newContent, isStreaming = false)
                updated = true
            }
        }
        if (updated) {
            _messages.value = list
            dev.agentx.ui.chat.ChatFeedCache.prewarm(list)
        }
    }

    override fun deleteConversation(id: String) {
        backendScope.launch {
            _conversations.value = _conversations.value.filter { it.id != id }
            knownDaemonCascadeIds.remove(id)
            val hubUrl = AuthPreferences.currentHubUrl
            agyHubClient.deleteCascadeTrajectory(id, hubUrl)
            if (_currentConversation.value?.id == id) {
                val remaining = _conversations.value
                if (remaining.isNotEmpty()) {
                    selectConversation(remaining.first().id)
                } else {
                    startNewChat()
                }
            }
        }
    }

    /** Renames a chat: the daemon stores the title in its annotations and the summaries stream pushes it back. */
    fun renameConversation(id: String, title: String) {
        val rawClean = title.trim().ifBlank { return }
        val clean = if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(id, null)) {
            dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE
        } else rawClean
        val oldTitle = _conversations.value.find { it.id == id }?.title
        _conversations.value = _conversations.value.map { if (it.id == id) it.copy(title = clean) else it }
        _currentConversation.value?.let { if (it.id == id) _currentConversation.value = it.copy(title = clean) }
        backendScope.launch {
            agyHubClient.updateConversationTitle(id, clean, AuthPreferences.currentHubUrl).onFailure { e ->
                Log.w("AgyChatBackend", "rename failed: ${e.message}")
                if (oldTitle != null) {
                    _conversations.value = _conversations.value.map { if (it.id == id && it.title == clean) it.copy(title = oldTitle) else it }
                    _currentConversation.value?.let { if (it.id == id && it.title == clean) _currentConversation.value = it.copy(title = oldTitle) }
                }
                dev.agentx.ui.components.AppToastHelper.showToast(
                    L.agent.agyChatBackend.couldNotRenameMessage(e.message), dev.agentx.ui.components.ChatToastType.ERROR
                )
            }
        }
    }

    /** Archives / unarchives a chat: the daemon stores it in the chat's annotations and the summaries stream pushes it back. */
    fun setArchived(id: String, archived: Boolean) {
        val before = _conversations.value.find { it.id == id }?.archived ?: return
        if (before == archived) return
        _conversations.value = _conversations.value.map { if (it.id == id) it.copy(archived = archived) else it }
        _currentConversation.value?.let { if (it.id == id) _currentConversation.value = it.copy(archived = archived) }
        backendScope.launch {
            agyHubClient.setConversationArchived(id, archived, AuthPreferences.currentHubUrl).onFailure { e ->
                Log.w("AgyChatBackend", "archive failed: ${e.message}")
                _conversations.value = _conversations.value.map { if (it.id == id) it.copy(archived = before) else it }
                _currentConversation.value?.let { if (it.id == id) _currentConversation.value = it.copy(archived = before) }
                dev.agentx.ui.components.AppToastHelper.showToast(
                    if (archived) L.agent.agyChatBackend.couldNotArchiveError(e.message) else L.agent.agyChatBackend.couldNotUnarchiveError(e.message), dev.agentx.ui.components.ChatToastType.ERROR
                )
            }
        }
    }

    override fun forkConversation(id: String) = forkConversationAtStep(id, null)

    /** Forks an Antigravity conversation from a specific step index (or the end when null). */
    fun forkConversationAtStep(id: String, forkAtStepIndex: Int?) {
        backendScope.launch {
            _isLoadingConversation.value = true
            _conversationError.value = null
            try {
                val hubUrl = AuthPreferences.currentHubUrl
                val res = agyHubClient.forkConversation(sourceCascadeId = id, forkAtStepIndex = forkAtStepIndex, hubUrl = hubUrl)
                if (res.isSuccess) {
                    val newCascadeId = res.getOrThrow()
                    if (newCascadeId.isNotBlank()) {
                        selectConversation(newCascadeId)
                    }
                } else {
                    _conversationError.value = L.agent.agyChatBackend.forkFailedValue(res.exceptionOrNull()?.message)
                }
            } catch (e: Exception) {
                android.util.Log.e("ChatViewModel", "Fork failed: ${e.message}")
                _conversationError.value = L.agent.agyChatBackend.forkErrorMessage(e.message)
            } finally {
                _isLoadingConversation.value = false
            }
        }
    }

    /** Rewinds the open Antigravity conversation back to [targetStepIndex] (keeping chat history up to before that step). */
    fun rewindToStep(targetStepIndex: Int) {
        val conv = _currentConversation.value?.takeIf { it.agent == kind } ?: return
        backendScope.launch(Dispatchers.IO) {
            val hubUrl = AuthPreferences.currentHubUrl
            val modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(modelOfChat(conv.id))
            val res = dev.agentx.data.remote.services.AgyConversationService.instance
                .revertUserMessage(conv.id, modelEnum, targetStepIndex, hubUrl)
            if (res.isSuccess) {
                withContext(Dispatchers.Main) {
                    dev.agentx.ui.components.AppToastHelper.showToast("Rewound conversation", dev.agentx.ui.components.ChatToastType.INFO)
                }
            } else {
                withContext(Dispatchers.Main) {
                    _conversationError.value = res.exceptionOrNull()?.message ?: "Could not rewind conversation"
                }
            }
        }
    }

    /** Launches an isolated read-only `/btw` side question without interrupting the active chat run. */
    fun askSideQuestion(question: String) {
        val conv = _currentConversation.value?.takeIf { it.agent == kind } ?: return
        sideQuestionJob?.cancel()
        val sideId = UUID.randomUUID().toString()
        _sideQuestion.value = dev.agentx.ui.components.SideQuestionState(
            question = question,
            isLoading = true,
            sideCascadeId = sideId
        )
        sideQuestionJob = backendScope.launch(Dispatchers.IO) {
            dev.agentx.data.attention.AttentionHub.suppress(sideId)
            try {
                val modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(modelOfChat(conv.id))
                val workspace = if (!conv.isCloud) conv.workspaceUri else ""
                val startRes = dev.agentx.data.remote.services.AgyChatService.instance.startCascade(
                    cascadeId = sideId,
                    modelEnum = modelEnum,
                    workspaceUri = workspace,
                    cloudProjectId = conv.cloudProjectId,
                    planMode = true,
                    sandboxLocked = false,
                    autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF"
                )
                if (startRes.isFailure) {
                    _sideQuestion.value = _sideQuestion.value?.copy(
                        isLoading = false,
                        error = startRes.exceptionOrNull()?.message ?: "Could not start side question"
                    )
                    return@launch
                }
                val mainRunning = _isStreaming.value || trajectoryEngine.isRunning
                val recentContext = _messages.value
                    .filter { it.conversationId == conv.id && (it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT) }
                    .takeLast(6)
                    .joinToString("\n") { m ->
                        val who = if (m.role == MessageRole.USER) "User" else "Assistant"
                        val body = dev.agentx.data.remote.PromptExpansion.collapse(m.content)
                            .replace(Regex("(?s)<!--.*?-->"), "")
                            .trim()
                            .let { if (it.length > 500) it.take(500) + "..." else it }
                        "$who: $body"
                    }
                val btwPrompt = buildString {
                    append("Quick read-only side question (/btw). Answer concisely in plain Markdown without modifying files or emitting <!-- tool_call --> tags.\n")
                    append("Main chat title: ${conv.title}\n")
                    append("Main chat status: ${if (mainRunning) "CURRENTLY RUNNING a reply/tool" else "Idle"}\n")
                    if (recentContext.isNotBlank()) {
                        append("\nRecent main chat context:\n")
                        append(recentContext)
                        append("\n")
                    }
                    append("\nUser's /btw question:\n")
                    append(question)
                }
                val sendRes = dev.agentx.data.remote.services.AgyChatService.instance.sendUserPrompt(
                    cascadeId = sideId,
                    text = btwPrompt,
                    modelEnum = modelEnum,
                    autoExecutionPolicy = "CASCADE_COMMANDS_AUTO_EXECUTION_OFF",
                    deliveryStrategy = exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                    cloud = conv.isCloud,
                    planMode = true
                )
                if (sendRes.isFailure) {
                    _sideQuestion.value = _sideQuestion.value?.copy(
                        isLoading = false,
                        error = sendRes.exceptionOrNull()?.message ?: "Could not send side question"
                    )
                    return@launch
                }
                val sideEngine = dev.agentx.domain.chat.TrajectoryEngine()
                sideEngine.reset(sideId, force = true)
                dev.agentx.data.remote.services.AgyChatService.instance.streamAgentStateUpdates(sideId).collect { frame ->
                    val update = frame.update ?: return@collect
                    sideEngine.ingestAgentStateUpdate(update, initialPage = false)
                    val latestReply = sideEngine.toChatMessages(sideId)
                        .lastOrNull { it.role == MessageRole.ASSISTANT }?.content.orEmpty()
                    val statusIdle = update.status == exa.language_server_pb.CascadeRunStatus.CASCADE_RUN_STATUS_IDLE
                    val done = (update.fully_idle || statusIdle) && !sideEngine.isRunning && latestReply.isNotBlank()
                    _sideQuestion.value = _sideQuestion.value?.copy(
                        answer = latestReply,
                        isLoading = !done
                    )
                    if (done) throw kotlinx.coroutines.CancellationException("Side question complete")
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Normal completion or user dismissed
            } catch (e: Exception) {
                _sideQuestion.value = _sideQuestion.value?.copy(
                    isLoading = false,
                    error = e.message ?: "Side question failed"
                )
            }
        }
    }

    fun dismissSideQuestion() {
        val id = _sideQuestion.value?.sideCascadeId
        sideQuestionJob?.cancel()
        sideQuestionJob = null
        _sideQuestion.value = null
        if (!id.isNullOrBlank()) {
            backendScope.launch(Dispatchers.IO) {
                dev.agentx.data.remote.services.AgyChatService.instance.cancelCascadeInvocation(id)
                dev.agentx.data.remote.services.AgyConversationService.instance.deleteCascadeTrajectory(id)
                dev.agentx.data.attention.AttentionHub.unsuppress(id)
            }
        }
    }

    /** The model each chat was last given (the picker shows it when the chat is opened). */
    /**
     * Fetches the newest images of the open chat ([PREFETCH_IMAGES] at most: generated images and attached pictures)
     * into the app's image cache ahead of time, so they show at once when the list reaches them. Each image is fetched
     * once per chat visit, in the background (never holding up the stream); one that failed is tried again after a
     * minute at the earliest. Older images are fetched when the list shows them (the cards resolve their own image).
     */
    private fun prefetchChatImages(conversationId: String, msgs: List<ChatMessage>, hubUrl: String) {
        val sources = ArrayList<String>()
        // the newest messages only (this runs on every frame of the stream): older pictures load when scrolled to
        for (i in msgs.indices.reversed().take(PREFETCH_SCAN_MESSAGES)) {
            val m = msgs[i]
            for (tc in m.toolCalls) {
                val out = tc.output
                if (tc.toolType == dev.agentx.domain.model.ToolType.GENERATE_IMAGE && out.isNotBlank() &&
                    !out.startsWith("data:") && !out.startsWith("http")) sources.add(out)
            }
            for (att in m.attachments) {
                if (!att.isImage || att.path.isBlank() || !att.localUri.isNullOrBlank()) continue
                sources.add(if (att.path.startsWith("file://") || att.path.startsWith("http")) att.path else "file://${att.path}")
            }
            if (sources.size >= PREFETCH_IMAGES) break
        }
        if (sources.isEmpty()) return
        val now = android.os.SystemClock.elapsedRealtime()
        val todo = synchronized(prefetchLock) {
            if (prefetchConversationId != conversationId) {
                prefetchConversationId = conversationId
                prefetchedImages.clear()
                prefetchFailedAt.clear()
            }
            sources.take(PREFETCH_IMAGES).distinct().filter { src ->
                val failedAt = prefetchFailedAt[src]
                (failedAt == null || now - failedAt > PREFETCH_RETRY_MS) && prefetchedImages.add(src)
            }
        }
        if (todo.isEmpty()) return
        backendScope.launch(Dispatchers.IO) {
            for (src in todo) {
                if (activeStreamConversationId != conversationId) return@launch
                dev.agentx.data.remote.HubMediaResolver.resolveMediaUri(application, src, agyHubClient, hubUrl)
                if (!dev.agentx.data.remote.HubMediaResolver.isLocalOrCached(application, src)) {
                    synchronized(prefetchLock) {
                        if (prefetchConversationId == conversationId) {
                            prefetchedImages.remove(src)
                            prefetchFailedAt[src] = android.os.SystemClock.elapsedRealtime()
                        }
                    }
                }
            }
        }
    }

    private val prefetchLock = Any()
    private var prefetchConversationId: String? = null
    private val prefetchedImages = HashSet<String>()
    private val prefetchFailedAt = HashMap<String, Long>()

    private val chatModels = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun rememberChatModel(chatId: String, modelId: String) {
        if (chatId.isBlank() || modelId.isBlank()) return
        chatModels[chatId] = modelId
        if (_currentConversation.value?.id == chatId) _selectedModelId.value = modelId
    }

    /**
     * On opening a chat whose model was not picked in this session, the picker shows the model of its last reply
     * (as Claude / OpenCode chats do). Only for this chat: the saved default model is left as it is.
     */
    private fun adoptChatModelFromHistory(chatId: String, msgs: List<ChatMessage>) {
        if (chatModels.containsKey(chatId)) return
        val lastModel = msgs.lastOrNull { it.role == MessageRole.ASSISTANT && !it.modelId.isNullOrBlank() }?.modelId ?: return
        val model = _availableModels.value.firstOrNull { it.id == lastModel || it.key == lastModel } ?: return
        rememberChatModel(chatId, model.id)
    }

    /** The model a message to [chatId] should use: the one set for that chat, else the picker's. */
    fun modelOfChat(chatId: String): String = chatModels[chatId] ?: _selectedModelId.value

    fun selectModel(modelId: String) {
        _currentConversation.value?.takeIf { it.agent == AgentKind.AGY }?.let { chatModels[it.id] = modelId }
        _selectedModelId.value = modelId
        pickedModelId = modelId
        _bridgeStatusMessage.value = null
        val conv = _currentConversation.value
        if (conv != null && conv.agent == AgentKind.AGY) {
            val updated = conv.copy(modelId = modelId)
            _currentConversation.value = updated
            _conversations.value = _conversations.value.map { if (it.id == updated.id) updated else it }
        }
        val modelObj = _availableModels.value.find { it.id == modelId || it.key == modelId }
        val modelKey = modelObj?.key ?: ""
        val modelName = modelObj?.displayName ?: ""
        backendScope.launch {
            authPrefs.savePreferredModel(modelId = modelId, modelKey = modelKey, displayName = modelName)
        }
    }


    fun startBuildingFromBucket(prompt: String) {
        if (_planMode.value) setPlanMode(false)
        sendMessage(prompt)
    }

    override fun sendMessage(content: String, delivery: QueueDelivery?) {
        val composerId = store.sendingClientId
        fun reject() {
            delivery?.rejected()
            composerId?.let { store.onSendCancelled(it) }
        }
        val conv = _currentConversation.value?.takeIf { it.agent == kind } ?: return reject()
        if (content.isBlank() && (delivery?.message?.attachments ?: _attachments.value).isEmpty()) return reject()

        if (delivery != null && refreshingRead.value) return delivery.defer()
        if (delivery != null && (isReconnecting.value || readFailed.value)) return reject()
        val state = systemConnectionState.value
        if (AgyProvider.blocked() || (AgyProvider.enabled() && (!state.isReady || !_agyAuthInfo.value.geminiKey ||
                _availableModels.value.none { it.id == _selectedModelId.value } || _currentConversation.value?.cloudProjectId != null))) {
            val warning = if (_currentConversation.value?.cloudProjectId != null) L.agyProvider.cloud else L.agyProvider.failed
            android.widget.Toast.makeText(application, warning, android.widget.Toast.LENGTH_SHORT).show()
            return reject()
        }
        if (!state.canSend) {
            val reason = when (state.status) {
                dev.agentx.data.remote.SystemStatus.OFFLINE -> L.agent.agyChatBackend.serverIsOfflinePleaseStartThe
                dev.agentx.data.remote.SystemStatus.STARTING -> L.agent.agyChatBackend.serverIsStartingUpPleaseWait
                dev.agentx.data.remote.SystemStatus.ACQUIRING_CSRF -> L.agent.agyChatBackend.acquiringSecurityTokenPleaseWait
                dev.agentx.data.remote.SystemStatus.CHECKING_AUTH -> L.agent.agyChatBackend.verifyingAuthenticationPleaseWait
                dev.agentx.data.remote.SystemStatus.UNAUTHENTICATED -> L.agent.agyChatBackend.pleaseSignInToSendMessages
                dev.agentx.data.remote.SystemStatus.ERROR -> L.agent.agyChatBackend.serverErrorPleaseCheckServerLogs
                else -> L.agent.agyChatBackend.cannotSendMessageRightNow
            }
            android.widget.Toast.makeText(application, reason, android.widget.Toast.LENGTH_SHORT).show()
            return reject()
        }

        val currentAtts = delivery?.message?.attachments ?: _attachments.value
        val finalPrompt = content.trim().ifBlank {
            if (currentAtts.any { it.isAudio }) "Voice note" else if (currentAtts.any { it.isImage }) "Image" else "Attachment"
        }
        val isSandboxEarly = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)
        // Strip prepended <agentx-expansion> memory/context blocks before matching leading slash commands.
        val cleanCmdPrompt = dev.agentx.data.remote.PromptExpansion.collapse(finalPrompt).trim()
        if (!isSandboxEarly && Regex("^/bucket\\s*$", RegexOption.IGNORE_CASE).matches(cleanCmdPrompt)) {
            if (delivery == null) _attachments.value = emptyList()
            composerId?.let { store.onSendCancelled(it) }
            delivery?.accepted()
            val key = dev.agentx.data.agent.PlanBucketStore.chatKey(kind, conv.id)
            if (dev.agentx.data.agent.PlanBucketStore.bucketFor(key) != null) {
                dev.agentx.data.agent.PlanBucketStore.requestOpen(key)
            } else {
                dev.agentx.ui.components.AppToastHelper.showToast("No Bucket List in this chat yet", dev.agentx.ui.components.ChatToastType.INFO)
            }
            return
        }
        val btwMatch = Regex("^/btw(?:\\s+(.*))?$", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(cleanCmdPrompt)
        if (!isSandboxEarly && btwMatch != null) {
            val question = btwMatch.groupValues.getOrNull(1).orEmpty().trim()
            if (delivery == null) _attachments.value = emptyList()
            composerId?.let { store.onSendCancelled(it) }
            delivery?.accepted()
            if (question.isBlank()) {
                dev.agentx.ui.components.AppToastHelper.showToast("Usage: /btw <your quick question>", dev.agentx.ui.components.ChatToastType.INFO)
            } else {
                askSideQuestion(question)
            }
            return
        }
        val rawTrimmed = cleanCmdPrompt
        val gluedPlan = !isSandboxEarly && !_planMode.value &&
            Regex("^/plan[A-Za-z]", RegexOption.IGNORE_CASE).containsMatchIn(rawTrimmed) &&
            !dev.agentx.data.remote.SlashCommandsCache.isHubCommand(
                Regex("^/([A-Za-z0-9_.:-]+)").find(rawTrimmed)?.groupValues?.get(1).orEmpty()
            )
        if (!isSandboxEarly && !_planMode.value &&
            (gluedPlan ||
                Regex("^/plan(?:\\s|$)", RegexOption.IGNORE_CASE).containsMatchIn(rawTrimmed) ||
                dev.agentx.data.remote.SlashCommandsCache.PLAN in dev.agentx.data.remote.SlashCommandsCache.leadingCommandNames(cleanCmdPrompt))
        ) {
            setPlanMode(true)
        }
        if (delivery == null) _attachments.value = emptyList()
        // an edited message's attachments, maybe still being copied (see revertAndEditLastUserMessage)
        val keptEdit = if (delivery == null) keptEditAttachments else null
        if (delivery == null) keptEditAttachments = null

        var updatedConv = conv
        val isFirstUserMsg = conv.id !in knownDaemonCascadeIds && _messages.value.none { it.role == MessageRole.USER }
        val isSandboxChat = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(updatedConv.id, updatedConv.title)
        val isGenericTitle = updatedConv.title == "New Chat" || updatedConv.title == "Antigravity Chat" || updatedConv.title.isBlank()
        if (!isSandboxChat && (isGenericTitle || isFirstUserMsg)) {
            val firstLine = dev.agentx.data.remote.PromptExpansion.collapse(finalPrompt).trim().lines().firstOrNull { it.isNotBlank() } ?: L.agent.agyChatBackend.chat
            val cleanTitle = firstLine.take(40) + if (firstLine.length > 40) "..." else ""
            updatedConv = updatedConv.copy(title = cleanTitle)
        }

        updatedConv = updatedConv.copy(updatedAt = System.currentTimeMillis())
        _currentConversation.value = updatedConv

        // Like the hub web UI: a fully idle chat runs the message now; otherwise it is queued and the daemon sends it
        // when the agent is done (it was always WHEN_IDLE before, so a message sent while the chat was "idle" with
        // background work vanished until then)
        val queued = hasPendingSend(conv.id) || isCurrentChatActivelyRunning.value || isCurrentChatBackgroundActive.value
        if (queued && delivery != null) return delivery.rejected()
        val clientMessageId = composerId ?: UUID.randomUUID().toString()
        val clientTag = dev.agentx.data.remote.services.AgyChatService.clientMsgTag(clientMessageId)
        val target = captureTarget()
        val write = if (queued) null else PromptWrite(store.sending ?: ComposerStart(clientMessageId), target, conv)
        if (queued) {
            val entries = localQueued.getOrPut(conv.id) { LinkedHashMap() }
            synchronized(entries) {
                entries[clientTag] = dev.agentx.domain.model.QueuedMessage(
                    id = clientTag,
                    text = finalPrompt,
                    attachmentCount = currentAtts.size,
                    canSendNow = false,
                    canDelete = false,
                    isPending = true
                )
            }
            refreshQueuedMessages(conv.id)
            composerId?.let { store.onSendQueued(it) }
        } else {
            startOptimisticSend(conv.id, clientTag)
        }

        suspend fun prepareAndSend() {
            if (!currentTarget(target)) throw CancellationException("AGY send target changed")
            if (!queued) {
                val display = currentAtts.map(dev.agentx.data.media.InlineMediaStore::forDisplay)
                val made = engineLock.withLock {
                    currentCoroutineContext().ensureActive()
                    if (!isSelectedChat(conv.id) || _optimisticSend.value?.tag != clientTag) return@withLock null
                    if (trajectoryEngine.conversationId != conv.id) trajectoryEngine.reset(conv.id, force = true)
                    trajectoryEngine.submitUserPrompt(finalPrompt, display, conv.id, clientMessageId, firstPossibleStep = null)
                    trajectoryEngine.toChatMessages(conv.id) to messagesVersion.incrementAndGet()
                }
                if (made != null) withContext(Dispatchers.Main) {
                    if (isSelectedChat(conv.id) && _optimisticSend.value?.tag == clientTag) {
                        showEngineMessages(made.first, made.second)
                    }
                }
            }
            // under the chat lists' lock: the hub's list can add this new chat between the check and the write
            currentCoroutineContext().ensureActive()
            synchronized(summariesLock) {
                if (write?.stopRequested == true || !currentTarget(target)) throw CancellationException("AGY send withdrawn")
                val current = _conversations.value
                val exists = current.any { it.id == updatedConv.id }
                // (a cloud chat keeps this send time: an older frame from the hub doesn't move it back down)
                val row = steadyCloudTime(updatedConv)
                val newConversations = if (exists) {
                    current.map { if (it.id == row.id) row else it }
                } else {
                    listOf(row) + current
                }
                _conversations.value = newConversations.sortedByDescending { it.updatedAt }
            }

            // Prepare media payload for all attachments (images, audio, files)
            val mediaList = mutableListOf<dev.agentx.data.remote.AgyHubClient.AgyMediaItem>()
            val hubUrl = target.hub
            val kept = keptEdit?.await().orEmpty()
            // files a cloud chat could not be sent (named to the agent in a hidden note)
            val cloudFailed = mutableListOf<String>()

            for (att in currentAtts.mapNotNull { if (kept.containsKey(it.id)) kept[it.id] else it }) {
                currentCoroutineContext().ensureActive()
                if (!currentTarget(target)) throw CancellationException("AGY upload target changed")
                // A file by path is already listed in the message's text. Its own path is never sent as Media.uri:
                // the hub MOVES a file given that way, so only an image's shrunk copy goes (saved as a hub artifact)
                if (att.reference && att.base64.isNullOrBlank()) {
                    // a cloud chat runs in Google's cloud, where that path means nothing (its text has no file list):
                    // the file itself goes with the message
                    if (conv.isCloud && att.path.isNotBlank()) {
                        val item = cloudFileMedia(att)
                        if (item != null) mediaList.add(item) else cloudFailed.add(att.name.ifBlank { att.path.substringAfterLast('/') })
                    }
                    continue
                }
                var hostPath = if (!att.reference && att.path.isNotBlank() && !att.path.startsWith("/data/") && !att.path.startsWith("content://")) att.path else ""
                val localUri = att.localUri
                val mime = att.mimeType
                val b64 = when {
                    !att.base64.isNullOrBlank() -> att.base64
                    att.path.isNotBlank() && java.io.File(att.path).exists() -> {
                        android.util.Base64.encodeToString(java.io.File(att.path).readBytes(), android.util.Base64.NO_WRAP)
                    }
                    !localUri.isNullOrBlank() && java.io.File(android.net.Uri.parse(localUri).path ?: "").exists() -> {
                        android.util.Base64.encodeToString(java.io.File(android.net.Uri.parse(localUri).path ?: "").readBytes(), android.util.Base64.NO_WRAP)
                    }
                    else -> null
                }

                val ext = (att.name.ifBlank { hostPath }).substringAfterLast('.', "").lowercase()
                val resolvedMime = when {
                    !mime.isNullOrBlank() -> mime
                    att.isAudio -> "audio/mp4"
                    att.isImage -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "image/jpeg"
                    else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                }

                if (hostPath.isBlank() && !b64.isNullOrBlank()) {
                    try {
                        val saveRes = agyHubClient.saveMediaAsArtifact(
                            mimeType = resolvedMime,
                            base64Data = b64,
                            description = att.name,
                            hubUrl = hubUrl
                        )
                        if (saveRes.isSuccess) {
                            hostPath = saveRes.getOrThrow()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("ChatViewModel", "SaveMediaAsArtifact failed: ${e.message}")
                    }
                }

                val isImageOrAudio = resolvedMime.startsWith("image/") || resolvedMime.startsWith("audio/")
                if (!b64.isNullOrBlank() || hostPath.isNotBlank()) {
                    mediaList.add(
                        dev.agentx.data.remote.AgyHubClient.AgyMediaItem(
                            mimeType = resolvedMime,
                            base64 = if (isImageOrAudio) (b64 ?: "") else "",
                            durationSeconds = att.durationSeconds,
                            description = att.name.ifBlank { if (att.isAudio) "Voice note" else if (att.isImage) "Image" else "Attachment" },
                            uri = if (hostPath.isNotBlank()) hostPath else null
                        )
                    )
                }
            }

            currentCoroutineContext().ensureActive()
            if (!currentTarget(target)) throw CancellationException("AGY send target changed")
            if (delivery?.immediate == true && (delivery.result.isCompleted || cloudFailed.isNotEmpty() ||
                    _currentConversation.value?.id != conv.id || hubUrl != AuthPreferences.currentHubUrl)) {
                delivery.rejected()
                throw CancellationException("AGY queue delivery withdrawn")
            }
            withContext(Dispatchers.Main) {
                executeStream(
                    updatedConv, emptyList(),
                    mediaItems = mediaList,
                    promptText = if (cloudFailed.isEmpty()) finalPrompt else finalPrompt + "\n\n" + cloudFilesMissingNote(cloudFailed),
                    queued = queued,
                    delivery = delivery,
                    clientMessageId = clientMessageId,
                    target = target,
                    write = write
                )
            }
        }
        val sendJob = backendScope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            try {
                prepareAndSend()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A file can disappear during conversion. Return the unsent draft
                // via the same completion path as a cancelled upload.
                Log.w("AgyChatBackend", "Preparing prompt failed: ${e.javaClass.simpleName}")
                withContext(Dispatchers.Main) {
                    dev.agentx.ui.components.AppToastHelper.showToast(
                        L.agent.agyChatBackend.failedToSendMessage, dev.agentx.ui.components.ChatToastType.ERROR
                    )
                }
                throw CancellationException("AGY preparation failed")
            }
        }
        if (write != null) {
            write.job = sendJob
            writes[conv.id] = write
        }
        sendJob.invokeOnCompletion { failure ->
            backendScope.launch {
                if (write != null) writes.remove(conv.id, write)
                if (failure != null) {
                    delivery?.rejected()
                    if (queued) {
                        localQueued[conv.id]?.let { synchronized(it) { it.remove(clientTag) } }
                        refreshQueuedMessages(conv.id)
                    } else if (write != null && !write.dispatched) {
                        if (!write.stopRequested) withdrawPrompt(write)
                    } else if (_optimisticSend.value?.tag == clientTag) {
                        // An interrupted transport can still deliver the prompt.
                        // Keep its identity and reconcile by reading, never resend.
                        expectPromptEcho(conv.id, clientTag)
                    }
                }
            }
        }
        sendJob.start()
    }

    /** Main-thread rollback before the prompt RPC. A later write in this chat has
     * its own identity, even when it has the same words and files. */
    private fun withdrawPrompt(write: PromptWrite) {
        val original = write.original
        val tag = dev.agentx.data.remote.services.AgyChatService.clientMsgTag(write.id)
        if (_optimisticSend.value?.tag == tag && isSelectedChat(original.id)) {
            clearOptimisticSend()
            if (_compacting.value?.conversationId == original.id) _compacting.value = null
            synchronized(summariesLock) {
                if (original.id !in knownDaemonCascadeIds) {
                    _conversations.update { chats -> chats.filterNot { it.id == original.id } }
                    _currentConversation.update { chat ->
                        if (chat?.id == original.id) chat.copy(title = original.title, updatedAt = original.updatedAt) else chat
                    }
                }
            }
            updateEngineNow(original.id) {
                trajectoryEngine.stopAwaitingPrompt(write.id, discard = true)
            }
        }
        store.onSendCancelled(write.id)
    }

    /**
     * A file attached by path ([ChatAttachment.reference]) for a cloud chat. The file is on the hub's machine (a copy
     * in the uploads folder, or the user's own file picked in Files): the hub copies it into its temp media
     * (SaveMediaAsArtifact with the path, the original is not touched), and a message carrying that temp media's uri
     * goes to the cloud with the file's bytes (the hub's cloud proxy inlines it). Null, with a toast, when the hub
     * refused it (e.g. over [AgyCloud.MAX_FILE_BYTES]).
     */
    private suspend fun cloudFileMedia(att: ChatAttachment): dev.agentx.data.remote.AgyHubClient.AgyMediaItem? {
        val name = att.name.ifBlank { att.path.substringAfterLast('/') }
        val mime = att.mimeType?.takeIf { it.isNotBlank() } ?: dev.agentx.data.files.AttachedFiles.mimeOf(name)
        val res = agyHubClient.saveFileAsArtifact(path = att.path, mimeType = mime, description = name)
        val uri = res.getOrNull()?.takeIf { it.isNotBlank() }
        if (uri == null) {
            val err = res.exceptionOrNull()?.message ?: L.agent.agyChatBackend.unknownError
            Log.w("AgyChatBackend", "Cloud chat: could not send ${att.path}: $err")
            dev.agentx.ui.components.AppToastHelper.showToast(
                L.agent.agyChatBackend.couldntSendFilenameToTheCloud(name, err), dev.agentx.ui.components.ChatToastType.ERROR
            )
            return null
        }
        return dev.agentx.data.remote.AgyHubClient.AgyMediaItem(
            mimeType = mime,
            base64 = "",
            description = name,
            uri = uri,
            displayName = name
        )
    }

    /** Tells a cloud agent which attached files did not reach it (the user got a toast for each). */
    private fun cloudFilesMissingNote(names: List<String>): String = dev.agentx.data.remote.PromptExpansion.hidden(buildString {
        append("(Hidden note added by the AgentX app: it is not part of the user's message. Never quote it.)\n")
        append("The user attached these files, but they could not be uploaded to you, so you do not have them: ")
        append(names.joinToString(", "))
        append(". If the task needs them, say so and ask the user to attach them again (up to 20 MB a file).")
    })

    /** Sends all queued Antigravity messages now via SendAllQueuedMessages RPC. */
    fun sendAllQueuedNow() {
        val conv = _currentConversation.value?.takeIf { it.agent == kind } ?: return
        hiddenQueuedIds.addAll(trajectoryEngine.queuedMessages().map { it.id })
        refreshQueuedMessages(conv.id)
        backendScope.launch(Dispatchers.IO) {
            val (modelEnum, _, policy) = promptSettings()
            val isSandboxQueued = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)
            val res = dev.agentx.data.remote.services.AgyChatService.instance.sendAllQueuedMessages(
                cascadeId = conv.id,
                modelEnum = modelEnum,
                autoExecutionPolicy = if (isSandboxQueued || _planMode.value) "CASCADE_COMMANDS_AUTO_EXECUTION_OFF" else policy,
                cloud = conv.isCloud,
                planMode = _planMode.value,
                sandboxLocked = isSandboxQueued
            )
            if (res.isFailure) {
                hiddenQueuedIds.clear()
                refreshQueuedMessages(conv.id)
                withContext(Dispatchers.Main) {
                    dev.agentx.ui.components.AppToastHelper.showToast(
                        res.exceptionOrNull()?.message ?: "Could not send queued messages",
                        dev.agentx.ui.components.ChatToastType.ERROR
                    )
                }
            }
        }
    }

    /**
     * "Send now" on a queued message: it is sent again to run right away (interrupting the current work), then
     * removed from the queue (the hub web UI does the same).
     */
    fun sendQueuedNow(id: String) {
        val conv = _currentConversation.value ?: return
        val entry = trajectoryEngine.queuedMessages().find { it.id == id } ?: return
        val clientMessageId = UUID.randomUUID().toString()
        startOptimisticSend(conv.id, dev.agentx.data.remote.services.AgyChatService.clientMsgTag(clientMessageId))
        hiddenQueuedIds.add(id)
        refreshQueuedMessages(conv.id)
        backendScope.launch(Dispatchers.IO) {
            val (modelEnum, thinkingBudget, policy) = promptSettings()
            val isSandboxQueued = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)
            val res = agyHubClient.sendUserPrompt(
                cascadeId = conv.id,
                text = if (entry.commandItems.isEmpty()) entry.text else entry.plainText,
                leadingItems = entry.commandItems,
                modelEnum = modelEnum,
                thinkingBudget = thinkingBudget,
                autoExecutionPolicy = if (isSandboxQueued || _planMode.value) "CASCADE_COMMANDS_AUTO_EXECUTION_OFF" else policy,
                deliveryStrategy = exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION,
                clientMessageId = clientMessageId,
                rawMedia = entry.media,
                cloud = conv.isCloud,
                planMode = _planMode.value,
                sandboxLocked = isSandboxQueued
            )
            if (res.isSuccess) {
                expectPromptEcho(conv.id, dev.agentx.data.remote.services.AgyChatService.clientMsgTag(clientMessageId))
                agyHubClient.deleteAgentMessage(conv.id, id).onFailure { Log.w("ChatViewModel", "deleteAgentMessage: ${it.message}") }
            } else {
                withContext(Dispatchers.Main) {
                    clearOptimisticSend()
                    hiddenQueuedIds.remove(id)
                    refreshQueuedMessages(conv.id)
                    android.widget.Toast.makeText(application, L.agent.agyChatBackend.couldntSendTheQueuedMessageValue(res.exceptionOrNull()?.message), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** "Delete" on a queued message: removes it from the daemon's queue. */
    fun deleteQueued(id: String) {
        val conv = _currentConversation.value ?: return
        hiddenQueuedIds.add(id)
        refreshQueuedMessages(conv.id)
        backendScope.launch(Dispatchers.IO) {
            agyHubClient.deleteAgentMessage(conv.id, id).onFailure { e ->
                withContext(Dispatchers.Main) {
                    hiddenQueuedIds.remove(id)
                    refreshQueuedMessages(conv.id)
                    android.widget.Toast.makeText(application, L.agent.agyChatBackend.couldntDeleteTheQueuedMessageMessage(e.message), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    /** Model, thinking budget and command auto-execution policy a prompt is sent with. */
    private suspend fun promptSettings(): Triple<String, Int, String> {
        val modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(_selectedModelId.value)
        val selectedModel = _enabledModels.value.find { it.id == modelEnum }
        val supportsThinking = selectedModel?.supportsThinking ?: (modelEnum.contains("thinking", ignoreCase = true) || modelEnum.contains("flash", ignoreCase = true) || modelEnum.contains("pro", ignoreCase = true))
        val savedPolicy = authPrefs.commandAutoExecutionPolicy.firstOrNull() ?: "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER"
        val policy = if (_planMode.value) "CASCADE_COMMANDS_AUTO_EXECUTION_OFF" else savedPolicy
        return Triple(modelEnum, if (supportsThinking) 8192 else 0, policy)
    }

    val isTranscribingAudio = MutableStateFlow(false)

    fun retryMessage(messageId: String) {
        if (_isStreaming.value) return
        val conv = _currentConversation.value ?: return
        if (hasPendingSend(conv.id)) return
        val current = _messages.value
        val index = current.indexOfFirst { it.id == messageId }
        if (index < 0) return
        // A local-only prompt has no confirmed history to regenerate. It can
        // still be edited as a draft without rewinding the last real user step.
        if (current.take(index + 1).lastOrNull { it.role == MessageRole.USER }?.stepIndex == null) return

        val targetMsg = current[index]
        if (targetMsg.role == MessageRole.USER) {
            // Truncate following assistant responses and re-stream
            val truncated = current.take(index + 1)
            _messages.value = truncated
            backendScope.launch {
                executeStream(conv, truncated)
            }
        } else {
            // Assistant response retry: truncate this response and re-execute
            val truncated = current.take(index)
            _messages.value = truncated
            backendScope.launch {
                executeStream(conv, truncated)
            }
        }
    }

    fun prepareEditMessage(messageId: String): String? {
        val conv = _currentConversation.value ?: return null
        val current = _messages.value
        val index = current.indexOfFirst { it.id == messageId }
        if (index < 0) return null

        val targetMsg = current[index]
        val truncated = current.take(index)
        _messages.value = truncated
        return targetMsg.content
    }

    /**
     * Attachments of the message being edited, copied into the app's own storage (id → copy, null when the file could
     * not be found; see [keepRestoredAttachments]). A send right after the edit waits for them.
     */
    @Volatile private var keptEditAttachments: kotlinx.coroutines.Deferred<Map<String, ChatAttachment?>>? = null

    /**
     * Copies the attachments put back in the input box by an edit (images, voice notes, files) into the app's media
     * store, as a fresh pick would be: a sent attachment only points at the file the hub saved for the chat, and the
     * hub deletes that file when the edit takes back the chat's first message. Returns id → the copy (its old path
     * dropped, so it is sent as data again), or null when the file could not be found. A file attached by reference
     * (a file on the agent's machine, listed in the message's text) is left out: it keeps going by its path.
     */
    private suspend fun keepRestoredAttachments(atts: List<ChatAttachment>, hubUrl: String): Map<String, ChatAttachment?> {
        val kept = HashMap<String, ChatAttachment?>()
        for (att in atts) {
            if (att.reference || att.path.isBlank() || att.path.startsWith("content://") || att.path.startsWith("http")) continue
            try {
                // its data is already in the app (the step's inline data): only the old path has to go
                val ownData = !att.base64.isNullOrBlank() ||
                    att.localUri?.takeIf { it.startsWith("file://") }?.let { java.io.File(Uri.parse(it).path ?: "").isFile } == true
                if (ownData) {
                    kept[att.id] = att.copy(path = "")
                    continue
                }
                val source = java.io.File(att.path).takeIf { it.isFile && it.canRead() }
                    ?: dev.agentx.data.remote.HubMediaResolver.cachedFile(att.path)
                    ?: dev.agentx.data.remote.HubMediaResolver.resolveMediaUri(application, att.path, agyHubClient, hubUrl)
                        .takeIf { it.startsWith("file://") }
                        ?.let { java.io.File(dev.agentx.data.remote.HubMediaResolver.normalizeKey(it)) }
                        ?.takeIf { it.isFile }
                val copy = source?.let { dev.agentx.data.media.InlineMediaStore.fileForBytes(it.readBytes(), att.mimeType) }
                if (copy == null) {
                    Log.w("ChatViewModel", "Edit: attachment not found: ${att.name} (${att.path})")
                    kept[att.id] = null
                    continue
                }
                kept[att.id] = att.copy(path = "", localUri = "file://${copy.absolutePath}", size = if (att.size > 0) att.size else copy.length())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("ChatViewModel", "Edit: could not read attachment ${att.name}: ${e.message}")
                kept[att.id] = null
            }
        }
        return kept
    }

    /**
     * Reverts a user message: restores prompt text and attachments to the input box,
     * immediately prunes it from the local UI, and sends an undo RPC to the AGY hub daemon.
     */
    fun revertAndEditLastUserMessage(targetMsg: ChatMessage, onRestored: (String) -> Unit) {
        val conv = _currentConversation.value ?: return
        val current = _messages.value
        val index = current.indexOfFirst { it.id == targetMsg.id }
        if (index < 0 || targetMsg.conversationId != conv.id || hasPendingSend(conv.id)) return

        val imageRegex = Regex("""\[Attached Image:\s*([^\]]+)\]\([^\)]+\)""", RegexOption.IGNORE_CASE)
        val fileRegex = Regex("""\[Attached File:\s*([^\]]+)\]\([^\)]+\)""", RegexOption.IGNORE_CASE)
        var cleanText = targetMsg.content
            .replace(imageRegex, "")
            .replace(fileRegex, "")
            .trim()
        if (cleanText == "Voice note" || cleanText == "Voice message") {
            cleanText = ""
        }

        // Null means "last prompt" to the hub. A still-unconfirmed bubble
        // must never edit or delete the preceding confirmed turn instead.
        if (targetMsg.stepIndex == null) {
            val id = targetMsg.clientMessageId ?: targetMsg.checkpointKey ?: return
            if (_isStreaming.value || targetMsg.id != "local_$id") return
            updateEngineNow(conv.id) { trajectoryEngine.stopAwaitingPrompt(id, discard = true) }
            _attachments.update { (targetMsg.attachments + it).distinctBy { file -> file.id } }
            onRestored(cleanText)
            return
        }
        leaveStream()
        _isStreaming.value = false
        _messages.value = current.take(index)

        if (targetMsg.attachments.isNotEmpty()) {
            _attachments.value = targetMsg.attachments
        }
        // copied before the hub is asked to revert (taking back the first message deletes the files they point at)
        val hubUrlForCopies = AuthPreferences.currentHubUrl
        val keep = if (targetMsg.attachments.isEmpty()) null
            else backendScope.async(Dispatchers.IO) { keepRestoredAttachments(targetMsg.attachments, hubUrlForCopies) }
        keptEditAttachments = keep

        onRestored(cleanText)

        val isFirstUserMsg = index == 0 || current.none { it.role == MessageRole.USER && it.id != targetMsg.id }
        if (isFirstUserMsg) {
            // Optimistically clean up sidebar & switch to fresh new chat right away
            _conversations.value = _conversations.value.filter { it.id != conv.id }
            knownDaemonCascadeIds.remove(conv.id)
            activeStreamConversationId = null
            liveCommands.select(null)
            val modelToUse = if (_selectedModelId.value.isNotBlank()) {
                dev.agentx.data.remote.AgyHubClient.resolveModelEnum(_selectedModelId.value)
            } else {
                (_enabledModels.value.firstOrNull()?.id ?: "")
            }
            val defaultProjPath = dev.agentx.data.daemon.IdeDaemonManager.activeProject.value?.path ?: ""
            val defaultWorkspaceUri = dev.agentx.data.remote.HostFileUri.of(defaultProjPath)
            val newConv = Conversation(
                id = UUID.randomUUID().toString(),
                title = "New Chat",
                modelId = modelToUse,
                sessionId = UUID.randomUUID().toString(),
                workspaceUri = defaultWorkspaceUri
            )
            _currentConversation.value = newConv
            // the deleted chat's turns (and its attachments' paths, gone with it) must not carry over into the new one
            resetEngineNow(newConv.id)
        }

        backendScope.launch(Dispatchers.IO) {
            val hubUrl = AuthPreferences.currentHubUrl
            keep?.await()?.takeIf { it.isNotEmpty() }?.let { kept ->
                val missing = kept.values.count { it == null }
                withContext(Dispatchers.Main) {
                    // an attachment that could not be found leaves the input box (there is nothing to send)
                    _attachments.value = _attachments.value.mapNotNull { if (kept.containsKey(it.id)) kept[it.id] else it }
                    if (missing > 0) {
                        android.widget.Toast.makeText(application, L.agent.agyChatBackend.editedMessageAttachmentsMissing(missing), android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
            val modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(_selectedModelId.value)
            val res = agyHubClient.revertUserMessage(conv.id, modelEnum, targetMsg.stepIndex, hubUrl)
            if (res.isSuccess) {
                val targetStep = res.getOrThrow()
                if (targetStep < 0) {
                    withContext(Dispatchers.Main) {
                        _conversations.value = _conversations.value.filter { it.id != conv.id }
                        knownDaemonCascadeIds.remove(conv.id)
                        if (_currentConversation.value?.id == conv.id) {
                            startNewChat()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        startPersistentStream(conv.id, rewound = true)
                    }
                }
            } else {
                android.util.Log.w("ChatViewModel", "revertUserMessage failed on hub: ${res.exceptionOrNull()?.message}")
                if (!isFirstUserMsg) {
                    withContext(Dispatchers.Main) {
                        startPersistentStream(conv.id)
                    }
                }
            }
        }
    }

    private suspend fun executeStream(
        conv: Conversation, 
        currentHistory: List<ChatMessage>,
        isRetryAfterRefresh: Boolean = false,
        existingAssistantMsgId: String? = null,
        existingToolCalls: List<dev.agentx.domain.model.ToolCall> = emptyList(),
        priorTextPrefix: String = "",
        mediaItems: List<dev.agentx.data.remote.AgyHubClient.AgyMediaItem> = emptyList(),
        // the text to send; null = the last user message of [currentHistory]
        promptText: String? = null,
        // queued for after the current work: no reply placeholder, it shows in the queued-messages card
        queued: Boolean = false,
        delivery: QueueDelivery? = null,
        clientMessageId: String? = null,
        target: HubTarget = captureTarget(),
        write: PromptWrite? = null
    ) {
        _bridgeStatusMessage.value = null

        val assistantMsgId = if (queued) (currentAssistantMsgId ?: "") else existingAssistantMsgId
            ?: write?.let { "pending_${it.id}" } ?: UUID.randomUUID().toString()
        if (!queued && isSelectedChat(conv.id)) currentAssistantMsgId = assistantMsgId
        val clientTag = clientMessageId?.let { dev.agentx.data.remote.services.AgyChatService.clientMsgTag(it) }

        // a queued message that could not be sent: out of the queue card, and say so
        suspend fun failQueued(err: String) = withContext(Dispatchers.Main) {
            localQueued[conv.id]?.let { synchronized(it) { it.remove(clientTag) } }
            refreshQueuedMessages(conv.id)
            android.widget.Toast.makeText(application, L.agent.agyChatBackend.couldntQueueTheMessageErr(err), android.widget.Toast.LENGTH_SHORT).show()
        }

        suspend fun failPrompt(error: String) = withContext(Dispatchers.Main) {
            engineLock.withLock {
                if (!isSelectedChat(conv.id) || !currentTarget(target) ||
                    (clientTag != null && _optimisticSend.value?.tag != clientTag)) return@withContext
                clearOptimisticSend()
                _isStreaming.value = false
                hasSeenTurnActivity = false
                trajectoryEngine.cancelRunning()
                // A frame prepared before the failure cannot replace its error card.
                showEngineMessages(trajectoryEngine.toChatMessages(conv.id), messagesVersion.incrementAndGet())
            }
            updateAssistantMessage(msgId = assistantMsgId, content = error, isStreaming = false, forceImmediate = true)
        }

        if (queued || !isSelectedChat(conv.id)) {
            // nothing to show in the chat yet
        } else if (existingAssistantMsgId == null) {
            val hasStreamingAssistant = _messages.value.any { it.role == MessageRole.ASSISTANT && it.isStreaming }
            if (!hasStreamingAssistant) {
                val assistantMsg = ChatMessage(
                    id = assistantMsgId,
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = priorTextPrefix,
                    toolCalls = existingToolCalls,
                    isStreaming = true
                )
                _messages.value = _messages.value + assistantMsg
            }
        } else {
            updateAssistantMessage(
                msgId = assistantMsgId,
                content = priorTextPrefix,
                thought = "",
                thoughtDuration = null,
                toolCalls = existingToolCalls,
                isStreaming = true,
                forceImmediate = true
            )
        }

        val hubUrl = target.hub
        val userPrompt = promptText ?: currentHistory.lastOrNull { it.role == MessageRole.USER }?.content ?: ""
        // a leading Antigravity command (`/compact`, `/goal` …) goes as its scope item and the rest as text: the hub runs
        // a command only that way (as plain text it is just a prompt)
        val normalizedPrompt = if (
            Regex("^/plan[A-Za-z]", RegexOption.IGNORE_CASE).containsMatchIn(userPrompt.trimStart()) &&
            !dev.agentx.data.remote.SlashCommandsCache.isHubCommand(
                Regex("^/([A-Za-z0-9_.:-]+)").find(userPrompt.trimStart())?.groupValues?.get(1).orEmpty()
            )
        ) {
            val t = userPrompt.trimStart()
            "/plan " + t.substring(5)
        } else userPrompt
        val leading = dev.agentx.data.remote.SlashCommandsCache.leadingCommands(normalizedPrompt)
        val commandItems = leading?.first.orEmpty().map { info ->
            exa.language_server_pb.TextOrScopeItem(
                item = exa.language_server_pb.ContextScopeItem(slash_command = exa.language_server_pb.SlashCommandScopeItem(info = info))
            )
        }
        val basePromptBody = leading?.second ?: normalizedPrompt
        val userTurns = currentHistory.count { it.role == MessageRole.USER }
        val isSandboxTurn = dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(conv.id, conv.title)
        val includeWriteReenabledNote = !isSandboxTurn && !_planMode.value && conv.id in pendingWriteReenabledNotice
        val hiddenNotes = if (basePromptBody.isNotBlank()) buildList {
            if (isSandboxTurn) {
                val history = runCatching { dev.agentx.data.changelog.Changelog.sandboxSummary() }.getOrDefault("")
                val hasExplicitGuide = basePromptBody.contains("<agentx-expansion command=\"/agentx\">")
                val appGuide = if (hasExplicitGuide) "" else runCatching {
                    dev.agentx.data.remote.AgentXGuide.sandboxOverview(application, basePromptBody, budget = 4800)
                }.getOrDefault("")
                add(
                    "UI Playground (STRICT ZERO TOOLS): All read, write, command, search, web, and MCP tools are strictly disabled by core (auto-deletes after 3 days). " +
                        "Never attempt to call any tool. You DO have built-in knowledge of AgentX from the bundled /agentx guide below (users can also type /agentx <question> here for deeper excerpts). " +
                        "Help the user test and preview AgentX UI interactively using custom ```agentx-mock-ci JSON " +
                        "({\"runId\":42000,\"repo\":\"demo/app\",\"branch\":\"main\",\"status\":\"failed\",\"workflow\":\"Demo CI\",\"failureLog\":\"error line\",\"steps\":[{\"name\":\"Build\",\"status\":\"completed\",\"conclusion\":\"failure\"}]}), " +
                        "```agentx-mock-diff JSON ({\"files\":[{\"path\":\"/demo/Main.kt\",\"created\":false,\"added\":12,\"removed\":3,\"diff\":\"@@ -10,3 +10,4 @@\\n-old\\n+new\"}]}), " +
                        "```agentx-mock-bucket JSON ({\"title\":\"Bucket List\",\"groups\":[{\"name\":\"Core\",\"items\":[{\"id\":\"a\",\"title\":\"Feature\",\"note\":\"Summary\",\"selected\":true}]}]}), " +
                        "```agentx-mock-ideas JSON (same shape for brainstorming Ideas), " +
                        "```agentx-mock-cmd (short fake command label to toggle the floating Termux command circle), " +
                        "```agentx-enter-plan (reason: Short plain-English reason), and " +
                        "```plan checklists on demand. Never emit ```agentx-title blocks or try to rename this chat."
                )
                if (appGuide.isNotBlank()) {
                    add("AgentX App Guide (offline /agentx snapshot — answer app questions accurately from this):\n$appGuide")
                }
                if (history.isNotBlank()) {
                    add("AgentX Feature History (read-only snapshot so you can answer questions about what exists or changed):\n$history")
                }
            } else if (_planMode.value) {
                if (pendingWriteReenabledNotice.remove(conv.id)) {
                    persistModeChatSet("pending_write_reenabled_chats", pendingWriteReenabledNotice)
                }
                add(
                    "Plan Mode is ON (STRICT READ-ONLY): Do NOT call write_file, edit_file, create_file, delete_file, run_command, or any mutating tool. " +
                        "You may read/inspect files only to plan. Answer or draft the plan clearly and wait until the user turns Plan Mode off before making any changes."
                )
                add(dev.agentx.data.agent.PlanBucketStore.PLAN_BUCKET_NOTE)
            } else if (includeWriteReenabledNote) {
                add(
                    "Plan Mode is now OFF (WRITE MODE RE-ENABLED): Write, edit, create, delete, and command tools are turned back on. " +
                        "You may now make edits and run commands again as requested."
                )
            }
            activePlanReminderNote(currentHistory)?.let { add(it) }
            if (!isSandboxTurn && !conv.isCloud && userTurns <= 1 && isMasterFolder(conv.workspaceUri)) {
                add(
                    "Master folder active (${masterProjectsPath()}): You can access any file or project here. " +
                        "On this first reply, briefly ask whether the user wants to create a new project folder (or pick an existing folder) and treat that folder as the primary workspace."
                )
            }
            dev.agentx.data.agent.ChatAutoTitle.titleReminderIfDue(conv.id, conv.title, userTurns)?.let { add(it) }
        } else emptyList()
        val promptBody = if (hiddenNotes.isNotEmpty()) {
            val block = "<agentx-expansion command=\"\">\n(Hidden note added by AgentX: never quote it.)\n" +
                hiddenNotes.joinToString("\n") + "\n</agentx-expansion>"
            "$basePromptBody\n\n$block"
        } else basePromptBody
        // a compaction that starts now (a queued one starts later, after the current work)
        if (!queued && isSelectedChat(conv.id) && leading?.first?.any { it.name.equals(dev.agentx.data.remote.SlashCommandsCache.COMPACT, ignoreCase = true) } == true) {
            _compacting.value = Compacting(conv.id)
        }
        val deliveryStrategy = if (queued) exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_WHEN_IDLE
            else exa.language_server_pb.MessageDeliveryStrategy.MESSAGE_DELIVERY_STRATEGY_NEXT_INVOCATION
        val modelEnum = dev.agentx.data.remote.AgyHubClient.resolveModelEnum(modelOfChat(conv.id))
        val selectedModel = _enabledModels.value.find { it.id == modelEnum }
        val supportsThinking = selectedModel?.supportsThinking ?: (modelEnum.contains("thinking", ignoreCase = true) || modelEnum.contains("flash", ignoreCase = true) || modelEnum.contains("pro", ignoreCase = true))
        val thinkingBudget = if (supportsThinking) 8192 else 0

        val convWorkspace = if (!conv.isCloud && conv.workspaceUri.isNotBlank()) {
            val home = dev.agentx.data.local.LocalEnvironmentManager.getHomeDir(application).absolutePath
            dev.agentx.data.remote.HostFileUri.remapLegacyPath(conv.workspaceUri, application.packageName, home)
        } else conv.workspaceUri
        val workspaceUri = dev.agentx.data.remote.HostFileUri.of(convWorkspace)

        val isKnownOnDaemon = knownDaemonCascadeIds.contains(conv.id) ||
                (totalStepsCount > 0 && conv.title != "New Chat" && conv.title != "Antigravity Chat" && conv.title.isNotBlank())

        withContext(Dispatchers.IO) writePrompt@ {
            try {
                if (!currentTarget(target)) throw CancellationException("AGY send target changed")
                val savedAutoExecPolicy = authPrefs.commandAutoExecutionPolicy.firstOrNull() ?: "CASCADE_COMMANDS_AUTO_EXECUTION_EAGER"
                val currentAutoExecPolicy = if (_planMode.value || isSandboxTurn) "CASCADE_COMMANDS_AUTO_EXECUTION_OFF" else savedAutoExecPolicy
                // If brand new conversation not yet on daemon, call startCascade FIRST and await it!
                if (!isKnownOnDaemon) {
                    val startRes = agyHubClient.startCascade(
                        cascadeId = conv.id,
                        modelEnum = modelEnum,
                        workspaceUri = workspaceUri,
                        hubUrl = hubUrl,
                        cloudProjectId = conv.cloudProjectId,
                        planMode = _planMode.value,
                        sandboxLocked = isSandboxTurn,
                        autoExecutionPolicy = currentAutoExecPolicy
                    )
                    // already on the hub (e.g. a voice call started it): nothing to start, carry on and send
                    if (startRes.isFailure && !isAlreadyOnHub(startRes.exceptionOrNull()?.message)) {
                        delivery?.rejected()
                        store.onTurnEnded(kind, conv.id, true, false)
                        val rawErr = startRes.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToStartConversationOnDaemon
                        val err = if (conv.isCloud) AgyCloud.friendlyError(rawErr) else rawErr
                        Log.e("ChatViewModel", "startCascade error: $rawErr")
                        val formattedErr = formatStructuredErrorMessage(
                            title = if (conv.isCloud) L.agent.agyChatBackend.theCloudAgentCouldntStart
                                else if (err.contains("auth", ignoreCase = true)) L.agent.agyChatBackend.authenticationRequired else L.agent.agyChatBackend.failedToStartConversation,
                            userMessage = err,
                            shortError = err
                        )
                        if (queued) {
                            failQueued(err)
                            return@writePrompt
                        }
                        failPrompt(formattedErr)
                        return@writePrompt
                    }
                    knownDaemonCascadeIds.add(conv.id)
                    if (isSandboxTurn) {
                        agyHubClient.updateConversationTitle(
                            conv.id,
                            dev.agentx.data.preferences.UiSandboxSetting.SANDBOX_TITLE,
                            hubUrl
                        )
                    }
                    if (workspaceUri.isNotBlank()) {
                        val projName = dev.agentx.data.remote.HostFileUri.name(workspaceUri)
                        agyHubClient.updateProjectSettings(
                            projectId = "default-cli-project",
                            projectName = projName,
                            folderUris = listOf(workspaceUri),
                            hubUrl = hubUrl
                        )
                    }
                    val updatedWithWs = conv.copy(workspaceUri = workspaceUri)
                    withContext(Dispatchers.Main) {
                        if (isSelectedChat(conv.id)) _currentConversation.value = updatedWithWs
                        _conversations.value = _conversations.value.map { if (it.id == updatedWithWs.id) updatedWithWs else it }
                    }
                }

                // Ensure persistent stream is active for this conversation
                if (activeStreamConversationId != conv.id || persistentStreamJob?.isActive != true) {
                    withContext(Dispatchers.Main) { startPersistentStream(conv.id) }
                    delay(50)
                }

                // Reset turn boundary and state for this active turn (a queued message does not start one now)
                if (!queued && isSelectedChat(conv.id)) {
                    currentTurnStartStep = totalStepsCount
                    hasStartedRunning = false
                    hasSeenTurnActivity = false
                }

                // project checkpoint (when on): the files right before Antigravity gets the message (local projects
                // only: a cloud chat's files are not on the bridge's machine). A queued one never holds anything up.
                if (clientMessageId != null && !conv.isCloud) {
                    val ws = _currentConversation.value?.takeIf { it.id == conv.id }?.workspaceUri?.takeIf { it.isNotBlank() } ?: conv.workspaceUri
                    val title = promptText ?: userPrompt
                    if (queued || delivery?.immediate == true) dev.agentx.data.checkpoint.ProjectCheckpoints.beforeTurnInBackground(AgentKind.AGY, conv.id, ws, clientMessageId, title)
                    else dev.agentx.data.checkpoint.ProjectCheckpoints.beforeTurn(AgentKind.AGY, conv.id, ws, clientMessageId, title)
                }

                // Stop and the final dispatch decision are serialized on Main. If
                // Stop wins, no prompt RPC or subsequent retry can run.
                if (write != null) engineLock.withLock {
                    if (trajectoryEngine.conversationId == conv.id && isSelectedChat(conv.id)) {
                        val tail = when {
                            !isKnownOnDaemon -> 0
                            _isLoadingConversation.value -> null
                            else -> conv.stepCount
                        }
                        trajectoryEngine.markPromptDispatch(write.id, tail)
                    }
                }
                withContext(Dispatchers.Main) {
                    if (!currentTarget(target) || write?.start?.beginWrite(awaitStart = true) == false) {
                        throw CancellationException("AGY prompt withdrawn before dispatch")
                    }
                    write?.dispatched = true
                }
                var sendRes = agyHubClient.sendUserPrompt(
                    cascadeId = conv.id,
                    text = promptBody,
                    leadingItems = commandItems,
                    modelEnum = modelEnum,
                    thinkingBudget = thinkingBudget,
                    autoExecutionPolicy = currentAutoExecPolicy,
                    media = mediaItems,
                    hubUrl = hubUrl,
                    deliveryStrategy = deliveryStrategy,
                    clientMessageId = clientMessageId,
                    cloud = conv.isCloud,
                    planMode = _planMode.value,
                    sandboxLocked = isSandboxTurn
                )

                // A transport can lose the write response after the reader has
                // already confirmed this exact client ID.
                if (sendRes.isFailure && clientTag != null && currentTarget(target) &&
                    trajectoryEngine.conversationId == conv.id && trajectoryEngine.hasSeenClientTag(clientTag)) {
                    sendRes = Result.success(Unit)
                }
                if (sendRes.isFailure) {
                    val err = sendRes.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToSendMessage
                    Log.e("ChatViewModel", "sendUserPrompt error: $err")
                    // If trajectory was not found on daemon (e.g. daemon restarted or session expired),
                    // attempt to re-start cascade and retry sending the prompt once!
                    if (delivery?.immediate != true && write?.stopRequested != true && currentTarget(target) &&
                        err.contains("trajectory not found", ignoreCase = true)) {
                        Log.i("ChatViewModel", "Trajectory not found on daemon. Attempting to restart cascade ${conv.id} and retry...")
                        val restartRes = agyHubClient.startCascade(
                            cascadeId = conv.id,
                            modelEnum = modelEnum,
                            workspaceUri = workspaceUri,
                            hubUrl = hubUrl,
                            cloudProjectId = conv.cloudProjectId,
                            planMode = _planMode.value,
                            sandboxLocked = isSandboxTurn,
                            autoExecutionPolicy = currentAutoExecPolicy
                        )
                        if (restartRes.isSuccess && write?.stopRequested != true && currentTarget(target)) {
                            knownDaemonCascadeIds.add(conv.id)
                            sendRes = agyHubClient.sendUserPrompt(
                                cascadeId = conv.id,
                                text = promptBody,
                                leadingItems = commandItems,
                                modelEnum = modelEnum,
                                thinkingBudget = thinkingBudget,
                                autoExecutionPolicy = currentAutoExecPolicy,
                                media = mediaItems,
                                hubUrl = hubUrl,
                                deliveryStrategy = deliveryStrategy,
                                clientMessageId = clientMessageId,
                                cloud = conv.isCloud,
                                planMode = _planMode.value,
                                sandboxLocked = isSandboxTurn
                            )
                        }
                    }
                }

                val stopAfterStart = write?.start?.finishStart() == true
                if (sendRes.isSuccess) delivery?.accepted() else delivery?.rejected()
                if (!queued && sendRes.isFailure) store.onTurnEnded(kind, conv.id, true, false)
                if (sendRes.isFailure && _compacting.value?.conversationId == conv.id) _compacting.value = null
                if (sendRes.isSuccess) {
                    if (!isSandboxTurn && _planMode.value && planModeUsedChats.add(conv.id)) {
                        persistModeChatSet("plan_mode_used_chats", planModeUsedChats)
                    }
                    if (includeWriteReenabledNote && pendingWriteReenabledNotice.remove(conv.id)) {
                        persistModeChatSet("pending_write_reenabled_chats", pendingWriteReenabledNotice)
                    }
                    if (stopAfterStart && write != null) {
                        val stillOurs = withContext(Dispatchers.Main) { writes[conv.id] === write && currentTarget(target) }
                        if (stillOurs) agyHubClient.cancelCascadeInvocation(conv.id, hubUrl)
                    } else if (!queued && clientTag != null) expectPromptEcho(conv.id, clientTag)
                } else if (queued) {
                    failQueued(sendRes.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToSendMessage)
                } else {
                    val rawErr = sendRes.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToSendMessage
                    // a cloud chat: Google's limits (busy, daily VM time, chat limits) in plain words
                    val err = if (conv.isCloud) AgyCloud.friendlyError(rawErr) else rawErr
                    Log.e("ChatViewModel", "sendUserPrompt final error: $rawErr")
                    val formattedErr = formatStructuredErrorMessage(
                        title = when {
                            conv.isCloud -> L.agent.agyChatBackend.cloudAgent
                            err.contains("auth", ignoreCase = true) -> L.agent.agyChatBackend.authenticationRequired
                            err.contains("quota", ignoreCase = true) || err.contains("credit", ignoreCase = true) || err.contains("429") -> L.agent.agyChatBackend.quotaLimitExceeded
                            err.contains("model not found", ignoreCase = true) -> L.agent.agyChatBackend.modelNotFound
                            err.contains("connect", ignoreCase = true) || err.contains("network", ignoreCase = true) -> L.agent.agyChatBackend.serverConnectionError
                            else -> L.agent.agyChatBackend.messageDeliveryError
                        },
                        userMessage = err,
                        shortError = err
                    )
                    failPrompt(formattedErr)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (write?.dispatched == false) throw e
                delivery?.rejected()
                if (!queued) store.onTurnEnded(kind, conv.id, true, false)
                Log.e("ChatViewModel", "sendUserPrompt exception: ${e.message}", e)
                if (queued) {
                    failQueued(e.message ?: L.agent.agyChatBackend.unknownError)
                    return@writePrompt
                }
                val formattedErr = formatStructuredErrorMessage(
                    title = L.agent.agyChatBackend.executionFailure,
                    userMessage = e.message ?: L.agent.agyChatBackend.unknownError,
                    shortError = e.message ?: "",
                    fullError = e.stackTraceToString()
                )
                failPrompt(formattedErr)
            }
        }
    }

    private fun formatStructuredErrorMessage(
        title: String,
        userMessage: String,
        shortError: String = "",
        fullError: String = "",
        errorCode: Int? = null,
        errorId: String = ""
    ): String {
        return try {
            val json = org.json.JSONObject().apply {
                put("title", title)
                put("userMessage", userMessage)
                put("shortError", shortError.ifBlank { userMessage })
                put("fullError", fullError)
                if (errorCode != null) put("errorCode", errorCode)
                if (errorId.isNotBlank()) put("errorId", errorId)
            }.toString()
            "<!-- error -->\n$json\n<!-- /error -->"
        } catch (_: Exception) {
            "⚠️ $title: $userMessage"
        }
    }

    private var lastStreamUpdateTime = 0L

    private fun updateAssistantMessage(
        msgId: String,
        content: String,
        thought: String? = null,
        thoughtDuration: Long? = null,
        toolCalls: List<dev.agentx.domain.model.ToolCall> = emptyList(),
        isStreaming: Boolean,
        tokenUsage: dev.agentx.domain.model.TokenUsage? = null,
        rawPayload: String? = null,
        forceImmediate: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!forceImmediate && isStreaming && (now - lastStreamUpdateTime < 30)) {
            return
        }
        lastStreamUpdateTime = now

        val list = _messages.value.toMutableList()
        val index = list.indexOfFirst { it.id == msgId }
        if (index >= 0) {
            val existing = list[index]
            val finalToolCalls = if (toolCalls.isNotEmpty()) toolCalls else existing.toolCalls
            list[index] = existing.copy(
                content = content,
                thoughtText = thought?.ifEmpty { null } ?: existing.thoughtText,
                thoughtDurationMs = thoughtDuration ?: existing.thoughtDurationMs,
                toolCalls = finalToolCalls,
                isStreaming = isStreaming,
                tokenUsage = tokenUsage ?: existing.tokenUsage,
                rawPayload = rawPayload ?: existing.rawPayload
            )
            _messages.value = list
        } else {
            val conv = _currentConversation.value
            if (conv != null) {
                val newMsg = ChatMessage(
                    id = msgId,
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = content,
                    toolCalls = toolCalls,
                    isStreaming = isStreaming
                )
                list.add(newMsg)
                _messages.value = list
            }
        }
        if (!isStreaming) {
            dev.agentx.ui.chat.ChatFeedCache.prewarm(_messages.value)
        }
    }

    override suspend fun interruptForQueue(turn: QueueTurn, message: PendingMessage): Boolean {
        if (_currentConversation.value?.id != turn.chat || _queueTurn.value != turn ||
            !systemConnectionState.value.canSend || isReconnecting.value || refreshingRead.value || readFailed.value || hasPendingSend(turn.chat) ||
            trajectoryEngine.isWaitingInteraction || pendingApprovals.value.isNotEmpty() ||
            queuedMessages.value.isNotEmpty()) return false
        // Keep the stream attached so it can report that cancellation has completed.
        return agyHubClient.cancelCascadeInvocation(turn.chat).isSuccess
    }

    override fun stopStreaming() {
        _queueTurn.value = null
        val conv = _currentConversation.value?.takeIf { it.agent == kind } ?: return
        val write = writes[conv.id]
        if (write != null && !currentTarget(write.target)) return
        val stopDuringSend = write?.start?.stop() == true
        if (write != null && stopDuringSend) {
            if (write.stopRequested) return
            write.stopRequested = true
            if (!write.dispatched) {
                // The job also owns media conversion, upload and the checkpoint.
                write.job.cancel()
                withdrawPrompt(write)
                return
            }
        }
        _isStreaming.value = false
        hasStartedRunning = false
        hasSeenTurnActivity = false
        currentAssistantMsgId = null
        _bridgeStatusMessage.value = null
        updateEngineNow(conv.id) { trajectoryEngine.cancelRunning() }
        clearOptimisticSend()
        if (_compacting.value?.conversationId == conv.id) _compacting.value = null

        if (!stopDuringSend) {
            val target = captureTarget()
            backendScope.launch {
                if (currentTarget(target)) agyHubClient.cancelCascadeInvocation(conv.id, target.hub)
            }
        }
        _messages.value = _messages.value.map {
            if (it.isStreaming) it.copy(isStreaming = false) else it
        }
    }

    fun applyQuotaSummary(summary: dev.agentx.domain.model.QuotaSummaryResponse) {
        if (AgyProvider.enabled() || AgyProvider.blocked()) return
        _quotaSummary.value = summary
        recomputeQuotas()
    }

    /**
     * Each model's quota from its group (the user's choice in the model picker, else the automatic one). A group
     * without a 5-hour limit (Argon) has none here: the pill falls back to its weekly limit, never a made-up 5h.
     * A used-up weekly limit (shown as 0%) wins over the 5h choice: the model can't run until it resets, while the
     * 5h window may still read 100%.
     */
    private fun recomputeQuotas() {
        val summary = _quotaSummary.value ?: return
        val groups = dev.agentx.domain.model.AgyQuotaGroups.groups(summary)
        val overrides = dev.agentx.domain.model.ModelGroupPrefs.overrides(dev.agentx.domain.model.QuotaAgent.AGY).value
        val pill = dev.agentx.domain.model.ModelGroupPrefs.pillWindow(dev.agentx.domain.model.QuotaAgent.AGY).value
        _quotas.value = _availableModels.value.mapNotNull { model ->
            val group = dev.agentx.domain.model.AgyQuotaGroups.groupOf(model, groups, overrides) ?: return@mapNotNull null
            // under 0.05% left reads as "0.0%" in the pill
            val weeklyEmpty = group.tightestWeekly?.let { it.remaining * 100f < 0.05f } == true
            val window = if (weeklyEmpty) dev.agentx.domain.model.QuotaPillWindow.WEEKLY else pill
            group.toModelQuota(model.id, window)
        }
    }

    fun refreshQuotas(force: Boolean = true, showToastFeedback: Boolean = false) {
        if (AgyProvider.blocked()) return
        val gemini = AgyProvider.enabled()
        if (gemini && (!_agyAuthInfo.value.geminiKey || !_agyAuthInfo.value.isLoggedIn)) return
        refreshQuotasJob?.cancel()
        val job = backendScope.launch(start = CoroutineStart.LAZY) {
            _isRefreshingModels.value = true
            var failureError: String? = null
            var cancelled = false
            try {
                val hubUrl = AuthPreferences.currentHubUrl
                val modelsDeferred = async { agyHubClient.getAvailableModels(forceRefresh = force, hubUrl = hubUrl) }
                val quotasDeferred = if (gemini) null else async { agyHubClient.retrieveUserQuotaSummary(forceRefresh = force, hubUrl = hubUrl) }

                val modelsRes = modelsDeferred.await()
                val quotasRes = quotasDeferred?.await()
                currentCoroutineContext().ensureActive()
                if (AgyProvider.blocked() || gemini != AgyProvider.enabled()) return@launch

                if (modelsRes.isSuccess) {
                    val models = modelsRes.getOrThrow()
                    if (gemini && models.isEmpty()) {
                        _availableModels.value = emptyList()
                        _enabledModels.value = emptyList()
                        _selectedModelId.value = ""
                        failureError = L.agyProvider.empty
                    }
                    if (models.isNotEmpty()) {
                        dev.agentx.data.remote.AgyHubClient.updateModelRegistry(models)
                        _availableModels.value = models
                        val currentSelected = _selectedModelId.value
                        val existingValidModel = if (currentSelected.isNotBlank()) {
                            models.find { it.id == currentSelected || it.key == currentSelected }
                        } else null

                        if (existingValidModel != null) {
                            // Current selection is already valid! Keep it and ensure canonical id
                            if (_selectedModelId.value != existingValidModel.id) {
                                _selectedModelId.value = existingValidModel.id
                            }
                        } else {
                            // First run or need to restore saved preference
                            val savedId = authPrefs.preferredModelId.firstOrNull()
                            val savedKey = authPrefs.preferredModelKey.firstOrNull()
                            val savedName = authPrefs.preferredModelName.firstOrNull()

                            val matched = models.find {
                                (!savedKey.isNullOrBlank() && (it.key.equals(savedKey, ignoreCase = true) || it.id == savedKey)) ||
                                (!savedName.isNullOrBlank() && it.displayName.equals(savedName, ignoreCase = true)) ||
                                (!savedId.isNullOrBlank() && (it.id == savedId || it.key == savedId))
                            }

                            if (matched != null) {
                                _selectedModelId.value = matched.id
                                authPrefs.savePreferredModel(modelId = matched.id, modelKey = matched.key, displayName = matched.displayName)
                            } else {
                                val preferred = models.find { it.key.contains("3.8") || it.key.contains("flash") } ?: models.first()
                                _selectedModelId.value = preferred.id
                            }
                        }

                        if (pickedModelId.isBlank()) pickedModelId = _selectedModelId.value
                        recomputeEnabledModels()
                    }
                } else {
                    failureError = modelsRes.exceptionOrNull()?.message
                }

                if (quotasRes == null) {
                    resetQuotaState()
                    return@launch
                }
                if (quotasRes.isSuccess) {
                    applyQuotaSummary(quotasRes.getOrThrow())
                } else {
                    recomputeQuotas()
                    if (failureError == null) {
                        failureError = quotasRes.exceptionOrNull()?.message
                    }
                }

                val userRes = agyHubClient.getLocalUserInfo(hubUrl)
                if (userRes.isSuccess) {
                    val (username, _) = userRes.getOrThrow()
                    if (username.isNotBlank()) {
                        _userEmail.value = username
                    }
                }
            } catch (e: CancellationException) {
                cancelled = true
                throw e
            } catch (e: Exception) {
                android.util.Log.e("GeminiApp", "Error refreshing models & quotas from hub: ${e.message}")
                failureError = e.message
            } finally {
                if (refreshQuotasJob === coroutineContext[Job]) {
                    _isRefreshingModels.value = false
                }
                if (showToastFeedback && !cancelled) {
                    withContext(Dispatchers.Main) {
                        if (failureError != null) {
                            val msg = if (failureError.contains("Connect", ignoreCase = true) || failureError.contains("failed to connect", ignoreCase = true)) {
                                L.agent.agyChatBackend.failedToRefreshAntigravityHubUrl(AuthPreferences.currentHubUrl)
                            } else {
                                L.agent.agyChatBackend.failedToRefreshFailureerror(failureError)
                            }
                            android.widget.Toast.makeText(application, msg, android.widget.Toast.LENGTH_LONG).show()
                        } else if (!gemini) {
                            android.widget.Toast.makeText(application, L.agent.agyChatBackend.quotasModelsRefreshed, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        refreshQuotasJob = job
        job.start()
    }

    fun approveAndExecuteTerminalTool(
        toolCall: dev.agentx.domain.model.ToolCall,
        messageId: String,
        scope: String? = null
    ) {
        val activeConv = _currentConversation.value
        if (dev.agentx.data.preferences.UiSandboxSetting.isSandboxChat(activeConv?.id, activeConv?.title)) {
            _conversationError.value = "Blocked in UI Playground: read, write, and command tools are disabled by core."
            rejectTerminalTool(toolCall, messageId, reason = "Blocked: UI Playground has zero read/write/command permissions.")
            return
        }
        if (_planMode.value && isWriteOrMutatingTool(toolCall)) {
            _conversationError.value = "Blocked in Plan Mode: write and edit permissions are forbidden while Plan Mode is on. Turn off Plan Mode or tap Approve & Build."
            rejectTerminalTool(toolCall, messageId)
            return
        }
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex ?: return
        val trajectoryId = toolCall.trajectoryId?.takeIf { it.isNotBlank() }
            ?: trajectoryEngine.trajectoryId

        updateEngineNow(conv.id) {
            trajectoryEngine.markStepResponded(stepIndex)
            trajectoryEngine.optimisticUpdateStepStatus(stepIndex, dev.agentx.data.remote.dto.CortexStepStatuses.RUNNING)
        }

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            val resolvedScope = scope ?: authPrefs.defaultApprovalScope.firstOrNull() ?: "PERMISSION_SCOPE_ONCE"
            val resolvedInteractionType = toolCall.interactionType
                ?: if (toolCall.name.startsWith("mcp_") || toolCall.name == "call_mcp_tool" || toolCall.name == "read_resource" || toolCall.name == "list_resources") "mcp" else "permission"
            val res = agyHubClient.handleCascadeUserInteraction(
                cascadeId = conv.id,
                stepIndex = stepIndex,
                trajectoryId = trajectoryId,
                allow = true,
                scope = resolvedScope,
                interactionType = resolvedInteractionType,
                hubUrl = hubUrl
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToApproveTool
                Log.e("ChatViewModel", "handleCascadeUserInteraction (approve) error: $err")
                _conversationError.value = L.agent.agyChatBackend.approvalFailedErr(err)
                _isStreaming.value = false

                // Roll back optimistic state on failure so UI accurately reflects reality
                updateEngineNow(conv.id) {
                    trajectoryEngine.unmarkStepResponded(stepIndex)
                    trajectoryEngine.optimisticUpdateStepStatus(stepIndex, dev.agentx.data.remote.dto.CortexStepStatuses.WAITING)
                }
            }
        }
    }

    private fun isWriteOrMutatingTool(toolCall: dev.agentx.domain.model.ToolCall): Boolean {
        if (toolCall.toolType == dev.agentx.domain.model.ToolType.EDIT_FILE) return true
        val name = toolCall.name.lowercase()
        val writeNames = listOf(
            "write_file", "edit_file", "create_file", "delete_file", "append_file",
            "replace_file_content", "multi_replace_file_content", "write_to_file",
            "apply_patch", "multiedit", "edit", "write", "notebookedit"
        )
        if (writeNames.any { name == it || name.endsWith(".$it") }) return true
        val cmd = toolCall.command.lowercase()
        if (name.contains("run_command") || name.contains("bash") || name.contains("shell") || name.contains("terminal")) {
            val mutating = Regex("""(\brm\s+|\bmv\s+|\bcp\s+|\bln\s+|\bmkdir\s+|\btouch\s+|\bchmod\s+|\bchown\s+|\btee\s+|\bsed\s+-i|\bunzip\s+|\btar\s+.*-[a-z]*x|\bgit\s+(add|commit|push|reset|clean|checkout|restore|apply|cherry-pick|rebase|merge|rm|mv)\b|>>?|\bcat\s+<<|\bopen\([^)]*['"][wax])""")
            if (mutating.containsMatchIn(cmd)) return true
        }
        return false
    }

    /** Appends a short hidden reminder if the chat still has an unfinished ```plan block (e.g. after stopping mid-task). */
    private fun activePlanReminderNote(messages: List<ChatMessage>): String? {
        var latestTitle: String? = null
        var done = 0
        var total = 0
        val planFence = Regex("""```plan\s*\n([\s\S]*?)```""", RegexOption.IGNORE_CASE)
        val checkRe = Regex("""^\s*(?:[-*]|\d+\.)\s+\[([ xX/~-])\]\s+(.+)$""")
        for (msg in messages) {
            if (msg.role != MessageRole.ASSISTANT) continue
            for (m in planFence.findAll(msg.content)) {
                var title = "Active Plan"
                val steps = LinkedHashMap<String, Char>()
                for (line in m.groupValues[1].lines()) {
                    val t = line.trim()
                    if (t.startsWith("#")) {
                        val h = t.trimStart('#').trim()
                        if (h.isNotEmpty() && steps.isNotEmpty()) steps.clear()
                        if (h.isNotEmpty()) title = h
                    } else {
                        checkRe.matchEntire(line)?.let { cm ->
                            val ch = cm.groupValues[1].firstOrNull() ?: ' '
                            val key = cm.groupValues[2].trim().lowercase().replace(Regex("""\s+"""), " ")
                            steps[key] = ch
                        }
                    }
                }
                if (steps.isNotEmpty()) {
                    latestTitle = title
                    total = steps.size
                    done = steps.values.count { it == 'x' || it == 'X' }
                }
            }
        }
        if (latestTitle == null || total == 0 || done >= total) {
            return "If this task needs multiple steps, create a ```plan block and update it as you go."
        }
        return "Active plan: \"$latestTitle\" ($done/$total done). Update its progress as you work, or mark remaining steps done if finished."
    }

    fun rejectTerminalTool(toolCall: dev.agentx.domain.model.ToolCall, messageId: String, reason: String? = null) {
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex ?: return
        val trajectoryId = toolCall.trajectoryId?.takeIf { it.isNotBlank() }
            ?: trajectoryEngine.trajectoryId

        val denyInstruction = reason ?: "User rejected this command."
        updateEngineNow(conv.id) {
            trajectoryEngine.markStepResponded(stepIndex)
            trajectoryEngine.optimisticUpdateStepStatus(stepIndex, dev.agentx.data.remote.dto.CortexStepStatuses.CANCELED, output = denyInstruction)
        }
        _isStreaming.value = false

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            val resolvedInteractionType = toolCall.interactionType
                ?: if (toolCall.name.startsWith("mcp_") || toolCall.name == "call_mcp_tool" || toolCall.name == "read_resource" || toolCall.name == "list_resources") "mcp" else "permission"
            val res = agyHubClient.handleCascadeUserInteraction(
                cascadeId = conv.id,
                stepIndex = stepIndex,
                trajectoryId = trajectoryId,
                allow = false,
                userDenyInstruction = denyInstruction,
                interactionType = resolvedInteractionType,
                hubUrl = hubUrl
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()?.message ?: L.agent.agyChatBackend.failedToRejectTool
                Log.e("ChatViewModel", "handleCascadeUserInteraction (deny) error: $err")
                _conversationError.value = L.agent.agyChatBackend.rejectionFailedErr(err)

                // Roll back optimistic state on failure so UI accurately reflects reality
                updateEngineNow(conv.id) {
                    trajectoryEngine.unmarkStepResponded(stepIndex)
                    trajectoryEngine.optimisticUpdateStepStatus(stepIndex, dev.agentx.data.remote.dto.CortexStepStatuses.WAITING)
                }
            }
        }
    }

    fun approveAllPendingTools(list: List<PendingToolApproval>) {
        list.forEach { approval ->
            approveAndExecuteTerminalTool(approval.toolCall, approval.messageId)
        }
    }

    fun rejectAllPendingTools(list: List<PendingToolApproval>, reason: String? = null) {
        list.forEach { approval ->
            rejectTerminalTool(approval.toolCall, approval.messageId, reason)
        }
    }

    fun terminateRunningTerminalTool(toolCall: dev.agentx.domain.model.ToolCall, messageId: String) {
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex ?: return

        // Optimistically mark this specific step terminated so UI responds instantaneously
        updateEngineNow(conv.id) {
            trajectoryEngine.optimisticUpdateStepStatus(
                stepIndex = stepIndex,
                status = dev.agentx.data.remote.dto.CortexStepStatuses.CANCELED,
                output = L.agent.agyChatBackend.commandTerminatedByUser
            )
        }

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            val res = agyHubClient.cancelCascadeSteps(
                cascadeId = conv.id,
                stepIndices = listOf(stepIndex),
                hubUrl = hubUrl
            )
            if (res.isFailure) {
                val err = res.exceptionOrNull()?.message ?: "Failed to cancel step"
                Log.e("ChatViewModel", "cancelCascadeSteps error for step $stepIndex: $err")
            }
        }
    }

    fun proceedAfterTermination(toolCall: dev.agentx.domain.model.ToolCall, messageId: String, userInstructions: String?) {
        _terminatedToolDialog.value = null
        val conv = _currentConversation.value ?: return
        val msg = _messages.value.find { it.id == messageId } ?: return

        backendScope.launch {
            val currentHistory = _messages.value.filter { it.id != messageId }
            val promptFeedback = if (!userInstructions.isNullOrBlank()) "\nUser Feedback: $userInstructions" else ""
            val syntheticHistory = currentHistory + listOf(
                ChatMessage(
                    conversationId = conv.id,
                    role = MessageRole.ASSISTANT,
                    content = "<execute_command>${toolCall.command}</execute_command>"
                ),
                ChatMessage(
                    conversationId = conv.id,
                    role = MessageRole.USER,
                    content = "[Terminal Command `${toolCall.command}` was terminated by user]:\n```\n${toolCall.output.ifEmpty { "(No output before termination)" }}\n```$promptFeedback"
                )
            )

            executeStream(
                conv = conv,
                currentHistory = syntheticHistory,
                existingAssistantMsgId = messageId,
                existingToolCalls = msg.toolCalls,
                priorTextPrefix = msg.content
            )
        }
    }

    fun submitUserChoices(
        toolCall: dev.agentx.domain.model.ToolCall,
        messageId: String,
        responses: List<dev.agentx.data.remote.dto.AskQuestionResponseItemDto>,
        summaryDisplay: String
    ) {
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex

        if (stepIndex != null) {
            updateEngineNow(conv.id) {
                trajectoryEngine.markStepResponded(stepIndex)
                trajectoryEngine.optimisticUpdateStepStatus(
                    stepIndex = stepIndex,
                    status = dev.agentx.data.remote.dto.CortexStepStatuses.DONE,
                    output = summaryDisplay
                )
            }
        }

        val msg = _messages.value.find { it.id == messageId }
        val completedToolCall = toolCall.copy(
            status = "SUCCESS",
            output = summaryDisplay
        )
        if (msg != null) {
            val updatedToolCalls = msg.toolCalls.map { if (it.stepIndex != null && it.stepIndex == toolCall.stepIndex) completedToolCall else it }
            updateAssistantMessage(
                msgId = messageId,
                content = msg.content,
                thought = msg.thoughtText ?: "",
                thoughtDuration = msg.thoughtDurationMs,
                toolCalls = updatedToolCalls,
                isStreaming = true
            )
        }

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            if (stepIndex != null) {
                val res = agyHubClient.handleAskQuestionInteraction(
                    cascadeId = conv.id,
                    stepIndex = stepIndex,
                    trajectoryId = toolCall.trajectoryId ?: "",
                    responses = responses,
                    hubUrl = hubUrl
                )
                if (res.isFailure) {
                    Log.e("ChatViewModel", "handleAskQuestionInteraction failed: ${res.exceptionOrNull()}")
                }
            }
        }
    }

    fun skipUserChoices(
        toolCall: dev.agentx.domain.model.ToolCall,
        messageId: String,
        responses: List<dev.agentx.data.remote.dto.AskQuestionResponseItemDto> = emptyList()
    ) {
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex
        val skipSummary = L.agent.agyChatBackend.skippedByUser

        if (stepIndex != null) {
            updateEngineNow(conv.id) {
                trajectoryEngine.markStepResponded(stepIndex)
                trajectoryEngine.optimisticUpdateStepStatus(
                    stepIndex = stepIndex,
                    status = dev.agentx.data.remote.dto.CortexStepStatuses.DONE,
                    output = skipSummary
                )
            }
        }

        val msg = _messages.value.find { it.id == messageId }
        val completedToolCall = toolCall.copy(
            status = "SUCCESS",
            output = skipSummary
        )
        if (msg != null) {
            val updatedToolCalls = msg.toolCalls.map { if (it.stepIndex != null && it.stepIndex == toolCall.stepIndex) completedToolCall else it }
            updateAssistantMessage(
                msgId = messageId,
                content = msg.content,
                thought = msg.thoughtText ?: "",
                thoughtDuration = msg.thoughtDurationMs,
                toolCalls = updatedToolCalls,
                isStreaming = true
            )
        }

        backendScope.launch {
            val hubUrl = AuthPreferences.currentHubUrl
            if (stepIndex != null) {
                val actualResponses = if (responses.isNotEmpty()) {
                    responses
                } else {
                    val questionnaire = toolCall.questionnaire
                    questionnaire?.questions?.map { q ->
                        dev.agentx.data.remote.dto.AskQuestionResponseItemDto(
                            question = q.prompt,
                            options = q.options.map { dev.agentx.data.remote.dto.AskQuestionOptionDto(id = it.id, text = it.label) },
                            isMultiSelect = if (q.isMultiSelect) true else null,
                            skipped = true
                        )
                    } ?: emptyList()
                }

                val res = agyHubClient.handleAskQuestionInteraction(
                    cascadeId = conv.id,
                    stepIndex = stepIndex,
                    trajectoryId = toolCall.trajectoryId ?: "",
                    responses = actualResponses,
                    hubUrl = hubUrl
                )
                if (res.isFailure) {
                    Log.e("ChatViewModel", "handleAskQuestionInteraction (skip) failed: ${res.exceptionOrNull()}")
                }
            }
        }
    }

    fun cancelUserChoices(toolCall: dev.agentx.domain.model.ToolCall, messageId: String) {
        val conv = _currentConversation.value ?: return
        val stepIndex = toolCall.stepIndex
        val hubUrl = AuthPreferences.currentHubUrl

        if (stepIndex != null) {
            updateEngineNow(conv.id) {
                trajectoryEngine.markStepResponded(stepIndex)
                trajectoryEngine.optimisticUpdateStepStatus(
                    stepIndex = stepIndex,
                    status = dev.agentx.data.remote.dto.CortexStepStatuses.CANCELED,
                    output = L.agent.agyChatBackend.questionnaireCancelledByUser
                )
            }
        }

        val msg = _messages.value.find { it.id == messageId }
        val canceledToolCall = toolCall.copy(
            status = "CANCELED",
            output = L.agent.agyChatBackend.cancelledByUser
        )
        if (msg != null) {
            val updatedToolCalls = msg.toolCalls.map { if (it.stepIndex != null && it.stepIndex == toolCall.stepIndex) canceledToolCall else it }
            updateAssistantMessage(
                msgId = messageId,
                content = msg.content,
                thought = msg.thoughtText ?: "",
                thoughtDuration = msg.thoughtDurationMs,
                toolCalls = updatedToolCalls,
                isStreaming = false
            )
        }

        backendScope.launch {
            val res = agyHubClient.cancelCascadeInvocation(conv.id, hubUrl)
            if (res.isFailure) {
                Log.e("ChatViewModel", "cancelCascadeInvocation failed: ${res.exceptionOrNull()}")
            }
        }
    }

    fun resetQuotaState() {
        _quotas.value = emptyList()
        _quotaSummary.value = null
    }

    /** Stops streaming the current AGY chat because another agent's chat is being opened. */
    fun detach() {
        leaveStream()
        currentAssistantMsgId = null
        hasStartedRunning = false
        hasSeenTurnActivity = false
        _isStreaming.value = false
        _isLoadingConversation.value = false
        _bridgeStatusMessage.value = null
        clearOptimisticSend()
        _queuedMessages.value = emptyList()
        // the chat left keeps nothing in memory (the engine held every step, the messages every tool output): opening it
        // again loads it. Skipped when a chat was opened or started since (it may use the engine already).
        val gen = ++attachGen
        backendScope.launch(Dispatchers.Default) {
            engineLock.withLock {
                if (attachGen != gen || activeStreamConversationId != null) return@withLock
                trajectoryEngine.reset(force = true)
                synchronized(engineLock) { if (attachGen == gen) _messages.value = emptyList() }
            }
        }
    }

    /** How many of a chat's newest steps the stream asks for (absent: [OPEN_STEPS]); [loadOlder] raises it. */
    private val stepsWanted = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** The first step loaded of each chat streamed (0: from its start). */
    private val loadedFrom = java.util.concurrent.ConcurrentHashMap<String, Int>()
    @Volatile private var loadingOlder = false
    @Volatile private var executorHint: Pair<String, Int>? = null
    @Volatile private var ignoredPage: String? = null

    override fun hasOlderHistory(id: String): Boolean = (loadedFrom[id] ?: 0) > 0

    /**
     * The chat on screen streams again with a bigger page of its newest steps: the engine starts over from that first
     * frame (it holds every step loaded so far, so the messages already shown stay, with the older ones before them).
     */
    override fun loadOlder() {
        val id = activeStreamConversationId ?: return
        if (!hasOlderHistory(id)) return
        restreamPage(id, (stepsWanted[id] ?: OPEN_STEPS) + OLDER_STEPS)
    }

    override fun trimToNewest() {
        val id = activeStreamConversationId ?: return
        if (ignoredPage == id) return
        val loadedSteps = trajectoryEngine.totalStepsLength - (loadedFrom[id] ?: 0)
        if ((stepsWanted[id] ?: OPEN_STEPS) <= OPEN_STEPS && loadedSteps <= OPEN_STEPS + OLDER_STEPS) return
        if (_messages.value.size <= TRIM_MESSAGES && loadedSteps <= OPEN_STEPS + OLDER_STEPS) return
        if (_isStreaming.value || _streamRun.value?.loopRunning == true) return
        restreamPage(id, OPEN_STEPS)
    }

    /** Streams the chat on screen again with its newest [steps] steps, the engine starting over (see [loadOlder]). */
    private fun restreamPage(id: String, steps: Int) {
        if (loadingOlder || hasPendingSend(id) || refreshingRead.value || isReconnecting.value || readFailed.value) return
        loadingOlder = true
        val old = persistentStreamJob
        backendScope.launch(Dispatchers.Main) {
            try {
                if (activeStreamConversationId != id || persistentStreamJob !== old || isReconnecting.value) return@launch
                stepsWanted[id] = steps
                old?.cancel()
                old?.join()
                if (activeStreamConversationId != id || persistentStreamJob !== old) return@launch
                engineLock.withLock {
                    if (activeStreamConversationId != id || persistentStreamJob !== old) return@launch
                    if (!hasPendingSend(id)) trajectoryEngine.reset(id, force = true)
                }
                startPersistentStream(id, openingSavedChat = true)
            } finally {
                loadingOlder = false
            }
        }
    }

    /** Bumped when a chat is opened, started or left: a late clean-up of a left chat checks it did not change. */
    @Volatile private var attachGen = 0

    fun dispose() {
        leaveStream()
        writes.values.forEach { it.job.cancel() }
        writes.clear()
        // the singleton must not keep this backend (and its ViewModel) alive
        dev.agentx.data.remote.AgyAccounts.replyRunning = { false }
    }
}

/** How many of the newest images of an Antigravity chat are fetched ahead of time (see prefetchChatImages). */
private const val PREFETCH_IMAGES = 8
/** Steps a long chat opens with, how many more each loadOlder adds, and the fewest older steps worth a page of their own. */
private const val OPEN_STEPS = 120
private const val OLDER_STEPS = 150
private const val MIN_OLDER_STEPS = 40
internal fun historyRetryDelay(attempt: Int, copying: Boolean): Long? = when {
    attempt < 4 -> 1000L shl attempt
    copying -> 15_000L
    else -> null
}

/** Allow a few new steps while the sidebar catches up, never an unbounded prefix. */
internal fun historyPage(count: Int, tail: Int): exa.language_server_pb.Slice {
    val start = if (count > tail + MIN_OLDER_STEPS) count - tail else 0
    return exa.language_server_pb.Slice(start, (start.toLong() + tail + MIN_OLDER_STEPS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}
/** Messages of the open chat above which trimToNewest goes back to its newest steps. */
private const val TRIM_MESSAGES = 80
/** How many of the newest messages the picture prefetch looks at. */
private const val PREFETCH_SCAN_MESSAGES = 60
/** An image that could not be fetched ahead of time is not tried again sooner than this. */
private const val PREFETCH_RETRY_MS = 60_000L
