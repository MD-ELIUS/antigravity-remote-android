package com.umdahtech.antigravityremote.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.umdahtech.antigravityremote.data.SecureProfileStore
import com.umdahtech.antigravityremote.data.ThemePreferenceStore
import com.umdahtech.antigravityremote.domain.PcProfile
import com.umdahtech.antigravityremote.network.ChatMessageDto
import com.umdahtech.antigravityremote.network.FileContentResponse
import com.umdahtech.antigravityremote.network.FileEntryDto
import com.umdahtech.antigravityremote.network.FsEntryDto
import com.umdahtech.antigravityremote.network.GitStatusResponse
import com.umdahtech.antigravityremote.network.IdeWindowDto
import com.umdahtech.antigravityremote.network.ModelDetailDto
import com.umdahtech.antigravityremote.network.NostrSignalingClient
import com.umdahtech.antigravityremote.network.PendingActionsDto
import com.umdahtech.antigravityremote.network.ProjectDto
import com.umdahtech.antigravityremote.network.RemoteApiClient
import com.umdahtech.antigravityremote.network.SystemHealthResponse
import com.umdahtech.antigravityremote.network.WsConnectionState
import com.umdahtech.antigravityremote.ssh.SshManager
import com.umdahtech.antigravityremote.ui.notifications.TaskAlertNotifier
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

data class TerminalLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isCommand: Boolean = false,
    val isError: Boolean = false
)

data class PendingAttachment(
    val id: String = UUID.randomUUID().toString(),
    val filename: String,
    val mimeType: String,
    val dataBase64: String,
    val sizeBytes: Long,
    val isImage: Boolean
)

data class QueuedMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String
)

data class DashboardUiState(
    val profile: PcProfile? = null,
    // Active PC Workspace Context (shared by IDE Chat & Terminal)
    val activeCwd: String = "",
    val activeBranch: String = "",
    // PC Folder Browser Bottom Sheet
    val isFolderBrowserOpen: Boolean = false,
    val pendingSwitchFolderPath: String? = null,
    val fsCurrentDir: String = "",
    val fsParentDir: String? = null,
    val fsDrives: List<String> = emptyList(),
    val fsEntries: List<FsEntryDto> = emptyList(),
    val isFsLoading: Boolean = false,
    val fsError: String? = null,
    // Tab 1: IDE Chat
    val windows: List<IdeWindowDto> = emptyList(),
    val selectedWindowIndex: Int = 0,
    val messages: List<ChatMessageDto> = emptyList(),
    val models: List<String> = emptyList(),
    val modelDetails: List<ModelDetailDto> = emptyList(),
    val modelUsageSummary: String? = null,
    val currentModel: String? = null,
    val thinkingLevel: String = "Medium",
    val isTaskAlertEnabled: Boolean = false,
    val isAgentExecuting: Boolean = false,
    val hasPendingIdeReview: Boolean = false,
    val queuedMessages: List<QueuedMessage> = emptyList(),
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val isSendingPrompt: Boolean = false,
    val isPerformingAction: Boolean = false,
    val chatStatusBanner: String? = null,
    // Tab 2: Files & Git
    val projects: List<ProjectDto> = emptyList(),
    val selectedProject: String = ".",
    val currentSubpath: String = ".",
    val files: List<FileEntryDto> = emptyList(),
    val openedFile: FileContentResponse? = null,
    val isLoadingWorkspace: Boolean = false,
    val workspaceError: String? = null,
    val gitStatus: GitStatusResponse? = null,
    val selectedDiffFile: String? = null,
    val gitDiff: String? = null,
    val isCommitting: Boolean = false,
    val gitActionMessage: String? = null,
    val gitConsoleLines: List<TerminalLine> = listOf(
        TerminalLine(text = "Git Console ready. Commands run in the active PC folder.")
    ),
    val isRunningGitCmd: Boolean = false,
    // Tab 3: System & Recovery
    val serverOnline: Boolean = false,
    val daemonOnline: Boolean = false,
    val activeTransportLabel: String = "",
    val isDiscoveringEndpoint: Boolean = false,
    val systemHealth: SystemHealthResponse? = null,
    val sshBusy: Boolean = false,
    val lastSshActionTitle: String = "",
    val sshActionOutput: String = "",
    // Tab 4: Daemon Direct Terminal
    val terminalLines: List<TerminalLine> = listOf(
        TerminalLine(text = "Daemon Direct Terminal ready. Commands execute on host PC.")
    ),
    val commandHistory: List<String> = emptyList(),
    val isRunningTerminalCmd: Boolean = false
)

class DashboardViewModel(
    private val profileId: String,
    private val profileStore: SecureProfileStore,
    private val apiClient: RemoteApiClient,
    private val sshManager: SshManager,
    private val taskAlertNotifier: TaskAlertNotifier? = null,
    private val prefsStore: ThemePreferenceStore? = null
) : ViewModel() {

    private val cacheJson = Json { ignoreUnknownKeys = true }
    private val nostrClient = NostrSignalingClient()
    private var nostrSyncJob: Job? = null
    private var terminalSseJob: Job? = null
    private var executionSettleJob: Job? = null
    private var backgroundPollJob: Job? = null
    private var lastNormalizedAgentText: String = ""
    private var lastPromptSentAtMs: Long = 0L
    private var hasSyncedSavedCwdThisSession: Boolean = false

    private val _taskCompletedEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val taskCompletedEvents: SharedFlow<String> = _taskCompletedEvents.asSharedFlow()

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    val wsState: StateFlow<WsConnectionState> = apiClient.wsState

    init {
        val loaded = profileStore.getProfile(profileId)
        val savedAlert = prefsStore?.isTaskAlertEnabled() ?: false
        val savedCwd = prefsStore?.getLastActiveCwd(profileId).orEmpty()
        val cachedMessages = prefsStore?.getCachedChatJson(profileId)?.let { raw ->
            runCatching { cacheJson.decodeFromString<List<ChatMessageDto>>(raw) }.getOrNull()
        }.orEmpty()

        _uiState.update {
            it.copy(
                profile = loaded,
                isTaskAlertEnabled = savedAlert,
                activeCwd = savedCwd,
                messages = cachedMessages
            )
        }

        viewModelScope.launch {
            apiClient.chatUpdates.collect { update ->
                applyPendingActions(update.pendingActions)
                if (update.messages.isNotEmpty()) {
                    val normalizedMessages = normalizeChatMessages(update.messages)
                    _uiState.update { it.copy(messages = normalizedMessages) }
                    persistChatCache(normalizedMessages)
                    val lastMsg = normalizedMessages.lastOrNull()
                    if (_uiState.value.isAgentExecuting && lastMsg != null && !lastMsg.role.equals("user", ignoreCase = true)) {
                        val stripped = stripTrailingTimestamp(lastMsg.text)
                        if (stripped != lastNormalizedAgentText && stripped.isNotBlank()) {
                            lastNormalizedAgentText = stripped
                            executionSettleJob?.cancel()
                            if (!isStillWorkingText(stripped)) {
                                executionSettleJob = viewModelScope.launch {
                                    delay(4500)
                                    completeAgentExecution(stripped.lineSequence().firstOrNull().orEmpty().take(90))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (loaded != null) {
            connectAndLoadAll(loaded)
        }
    }

    fun connectAndLoadAll(profile: PcProfile) {
        apiClient.configure(profile.baseUrl, profile.apiKey)
        apiClient.connectWebSocket("")
        startTerminalSseStream()
        refreshActiveContext()
        refreshChatAndWindows()
        refreshWorkspace()
        refreshSystemHealth()
        startBackgroundNostrSync(profile)
    }

    private fun startTerminalSseStream() {
        terminalSseJob?.cancel()
        terminalSseJob = apiClient.openTerminalSseStream(
            coroutineScope = viewModelScope,
            onOutput = { text, isError ->
                val cleaned = text.trimEnd('\r', '\n')
                if (cleaned.isNotEmpty()) {
                    _uiState.update { state ->
                        val next = (state.terminalLines + TerminalLine(text = cleaned, isError = isError))
                            .takeLast(500)
                        state.copy(terminalLines = next)
                    }
                }
            },
            onStatus = { _ -> }
        )
    }

    private fun startBackgroundNostrSync(profile: PcProfile) {
        if (!profile.hasNostrPairing) return
        nostrSyncJob?.cancel()
        nostrSyncJob = viewModelScope.launch {
            while (isActive) {
                val latestProfile = _uiState.value.profile ?: profile
                val discovered = nostrClient.discoverBestEndpoint(latestProfile)
                val newUrl = discovered.bestUrl
                if (!newUrl.isNullOrBlank() && newUrl != latestProfile.baseUrl) {
                    val updated = profileStore.updateTunnelCredentials(
                        profileId = latestProfile.id,
                        newBaseUrl = newUrl,
                        newApiKey = null
                    )
                    if (updated != null) {
                        _uiState.update {
                            it.copy(
                                profile = updated,
                                serverOnline = discovered.serverOnline,
                                daemonOnline = discovered.daemonOnline,
                                activeTransportLabel = discovered.transportLabel
                            )
                        }
                        apiClient.configure(updated.baseUrl, updated.apiKey)
                        val winTitle = _uiState.value.windows.getOrNull(_uiState.value.selectedWindowIndex)?.title.orEmpty()
                        apiClient.connectWebSocket(winTitle)
                    }
                }
                delay(30_000L)
            }
        }
    }

    fun reconnectTunnel() {
        val profile = _uiState.value.profile ?: return
        apiClient.configure(profile.baseUrl, profile.apiKey)
        val winTitle = _uiState.value.windows.getOrNull(_uiState.value.selectedWindowIndex)?.title.orEmpty()
        apiClient.connectWebSocket(winTitle)
        startTerminalSseStream()
        refreshActiveContext()
        refreshChatAndWindows()
    }

    fun refreshActiveContext() {
        viewModelScope.launch {
            val savedCwd = prefsStore?.getLastActiveCwd(profileId).orEmpty()
            apiClient.getHealth().onSuccess { health ->
                val serverDir = health.projectsDir.trim()
                val isBareHomeDir = HOME_DIR_REGEX.matches(serverDir)
                if (isBareHomeDir && savedCwd.isNotBlank() && savedCwd != serverDir) {
                    _uiState.update { it.copy(activeCwd = savedCwd) }
                    if (!hasSyncedSavedCwdThisSession) {
                        hasSyncedSavedCwdThisSession = true
                        apiClient.openFolderInIde(savedCwd)
                    }
                } else if (serverDir.isNotBlank()) {
                    _uiState.update { it.copy(activeCwd = serverDir) }
                    if (!isBareHomeDir) {
                        prefsStore?.saveLastActiveCwd(profileId, serverDir)
                    }
                }
                if (health.ok && health.protocolVersion < 2) {
                    _uiState.update {
                        it.copy(
                            chatStatusBanner = "CLI update available: run 'npm install -g antigravity-remote-cli@latest' on PC."
                        )
                    }
                }
            }
            apiClient.getGitStatus(".").onSuccess { git ->
                _uiState.update {
                    it.copy(activeBranch = if (git.isGitRepo) git.branch else "")
                }
            }
        }
    }

    // ---- PC Folder Browser Bottom Sheet ----

    fun openFolderBrowser() {
        _uiState.update { it.copy(isFolderBrowserOpen = true, fsError = null) }
        val startPath = _uiState.value.activeCwd
        browseFsPath(startPath)
    }

    fun closeFolderBrowser() {
        _uiState.update { it.copy(isFolderBrowserOpen = false) }
    }

    fun browseFsPath(path: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFsLoading = true, fsError = null) }
            apiClient.listFileSystem(path)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isFsLoading = false,
                            fsCurrentDir = res.currentDir,
                            fsParentDir = res.parentDir,
                            fsDrives = res.drives,
                            fsEntries = res.entries
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isFsLoading = false, fsError = err.message) }
                }
        }
    }

    fun openFolderInAntigravity(path: String, forceResolution: String? = null) {
        if (path.isBlank()) return
        val currentCwd = _uiState.value.activeCwd.trim()
        val hasPendingChanges = _uiState.value.hasPendingIdeReview

        if (forceResolution == null && hasPendingChanges && !path.equals(currentCwd, ignoreCase = true)) {
            _uiState.update { it.copy(pendingSwitchFolderPath = path) }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isFsLoading = true, fsError = null, pendingSwitchFolderPath = null) }
            if (forceResolution == "save_accept") {
                apiClient.performAction("accept", _uiState.value.selectedWindowIndex)
                apiClient.performAction("save", _uiState.value.selectedWindowIndex)
                delay(350)
            } else if (forceResolution == "dont_save") {
                apiClient.performAction("reject", _uiState.value.selectedWindowIndex)
                delay(250)
            }

            apiClient.openFolderInIde(path)
                .onSuccess { res ->
                    val newCwd = res.cwd.ifBlank { res.folderPath.ifBlank { path } }
                    prefsStore?.saveLastActiveCwd(profileId, newCwd)
                    _uiState.update {
                        it.copy(
                            isFsLoading = false,
                            isFolderBrowserOpen = false,
                            activeCwd = newCwd,
                            selectedProject = ".",
                            currentSubpath = ".",
                            chatStatusBanner = res.message.ifBlank { "Opened $newCwd in Antigravity" }
                        )
                    }
                    refreshActiveContext()
                    refreshWorkspace()
                    refreshChatAndWindows()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isFsLoading = false, fsError = err.message) }
                }
        }
    }

    fun dismissPendingFolderSwitch() {
        _uiState.update { it.copy(pendingSwitchFolderPath = null) }
    }

    // ---- Tab 1: IDE Chat & Attachments ----

    fun addPendingAttachment(attachment: PendingAttachment) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments + attachment)
        }
    }

    fun removePendingAttachment(id: String) {
        _uiState.update { state ->
            state.copy(pendingAttachments = state.pendingAttachments.filterNot { it.id == id })
        }
    }

    fun refreshChatAndWindows() {
        val winIdx = _uiState.value.selectedWindowIndex
        // Fetch chat messages immediately in parallel (with retry if server-side poll was in flight)
        viewModelScope.launch {
            var res = apiClient.getChatMessages(winIdx).getOrNull()
            if (res?.skipped == true) {
                delay(650)
                res = apiClient.getChatMessages(winIdx).getOrNull()
            }
            if (res != null && !res.skipped) {
                val normalized = normalizeChatMessages(res.messages)
                _uiState.update {
                    it.copy(
                        messages = normalized,
                        chatStatusBanner = null
                    )
                }
                applyPendingActions(res.pendingActions)
                persistChatCache(normalized)
            }
        }
        viewModelScope.launch {
            apiClient.getWindows().onSuccess { res ->
                _uiState.update { it.copy(windows = res.windows) }
                val title = res.windows.getOrNull(winIdx)?.title.orEmpty()
                apiClient.subscribeWindow(title)
            }
        }
        viewModelScope.launch {
            apiClient.getModels(windowIndex = winIdx).onSuccess { res ->
                _uiState.update {
                    it.copy(
                        models = res.models,
                        modelDetails = res.modelDetails,
                        modelUsageSummary = res.usageSummary,
                        currentModel = res.currentModel
                    )
                }
            }
        }
    }

    private fun persistChatCache(messages: List<ChatMessageDto>) {
        val store = prefsStore ?: return
        if (messages.isEmpty()) return
        runCatching {
            store.saveCachedChatJson(profileId, cacheJson.encodeToString(messages.takeLast(30)))
        }
    }

    fun selectWindow(index: Int) {
        val title = _uiState.value.windows.getOrNull(index)?.title.orEmpty()
        _uiState.update { it.copy(selectedWindowIndex = index) }
        apiClient.subscribeWindow(title)
        refreshChatAndWindows()
    }

    fun queuePrompt(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            state.copy(queuedMessages = state.queuedMessages + QueuedMessage(text = trimmed))
        }
    }

    fun deleteQueuedMessage(id: String) {
        _uiState.update { state ->
            state.copy(queuedMessages = state.queuedMessages.filterNot { it.id == id })
        }
    }

    fun forceExecuteQueuedMessage(id: String) {
        val target = _uiState.value.queuedMessages.firstOrNull { it.id == id } ?: return
        _uiState.update { state ->
            state.copy(queuedMessages = state.queuedMessages.filterNot { it.id == id })
        }
        viewModelScope.launch {
            executionSettleJob?.cancel()
            backgroundPollJob?.cancel()
            apiClient.performAction("stop", _uiState.value.selectedWindowIndex)
            delay(450)
            sendPrompt(target.text)
        }
    }

    fun sendPrompt(text: String) {
        val trimmed = text.trim()
        val attachments = _uiState.value.pendingAttachments
        if (trimmed.isEmpty() && attachments.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingPrompt = true, chatStatusBanner = null) }
            val winIdx = _uiState.value.selectedWindowIndex

            if (attachments.isEmpty()) {
                apiClient.sendPrompt(trimmed, winIdx)
                    .onSuccess {
                        lastNormalizedAgentText = ""
                        lastPromptSentAtMs = System.currentTimeMillis()
                        _uiState.update { state ->
                            state.copy(
                                isSendingPrompt = false,
                                isAgentExecuting = true,
                                messages = state.messages + ChatMessageDto(role = "user", text = trimmed)
                            )
                        }
                        startBackgroundCompletionMonitor()
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(isSendingPrompt = false, chatStatusBanner = "Send failed: ${err.message}")
                        }
                    }
            } else {
                var lastError: String? = null
                val uploadedNames = mutableListOf<String>()
                attachments.forEachIndexed { idx, att ->
                    val promptForItem = if (idx == attachments.lastIndex) trimmed else ""
                    apiClient.attachToChat(
                        filename = att.filename,
                        mimeType = att.mimeType,
                        dataBase64 = att.dataBase64,
                        prompt = promptForItem,
                        windowIndex = winIdx
                    ).onSuccess {
                        uploadedNames.add(att.filename)
                    }.onFailure { err ->
                        lastError = err.message
                    }
                }

                val indicator = uploadedNames.joinToString(", ") { "📎 $it" }
                val optimisticText = listOf(indicator, trimmed).filter { it.isNotBlank() }.joinToString("\n")
                if (lastError == null) lastPromptSentAtMs = System.currentTimeMillis()
                _uiState.update { state ->
                    state.copy(
                        isSendingPrompt = false,
                        isAgentExecuting = lastError == null,
                        pendingAttachments = if (lastError == null) emptyList() else state.pendingAttachments,
                        messages = if (optimisticText.isNotBlank()) {
                            state.messages + ChatMessageDto(role = "user", text = optimisticText)
                        } else {
                            state.messages
                        },
                        chatStatusBanner = lastError?.let { "Attach error: $it" }
                    )
                }
                if (lastError == null) startBackgroundCompletionMonitor()
            }
        }
    }

    fun toggleTaskAlert(enabled: Boolean) {
        prefsStore?.setTaskAlertEnabled(enabled)
        _uiState.update { it.copy(isTaskAlertEnabled = enabled) }
    }

    private fun applyPendingActions(pending: PendingActionsDto?) {
        if (pending == null) return
        val withinSendGrace = (System.currentTimeMillis() - lastPromptSentAtMs) < 4000L
        val wasExecuting = _uiState.value.isAgentExecuting
        val nowExecuting = pending.stop || (withinSendGrace && wasExecuting)

        _uiState.update {
            it.copy(
                hasPendingIdeReview = pending.accept || pending.reject,
                isAgentExecuting = if (nowExecuting) true else it.isAgentExecuting
            )
        }

        if (wasExecuting && !nowExecuting) {
            executionSettleJob?.cancel()
            val lastAgentMsg = _uiState.value.messages
                .lastOrNull { !it.role.equals("user", ignoreCase = true) }
                ?.text.orEmpty()
            val summary = stripTrailingTimestamp(lastAgentMsg)
                .lineSequence()
                .firstOrNull()
                .orEmpty()
                .take(90)
            completeAgentExecution(summary, preserveDomReviewState = true)
        }
    }

    private fun completeAgentExecution(summary: String, preserveDomReviewState: Boolean = false) {
        if (!_uiState.value.isAgentExecuting) return
        backgroundPollJob?.cancel()
        val lastAgentText = _uiState.value.messages.lastOrNull { !it.role.equals("user", ignoreCase = true) }?.text.orEmpty()
        val editedFiles = !preserveDomReviewState &&
            Regex("(?im)^(?:Edited|Created|Wrote|Deleted|\\d+\\s+files?\\s+changed)\\b").containsMatchIn(lastAgentText)
        _uiState.update {
            it.copy(
                isAgentExecuting = false,
                hasPendingIdeReview = it.hasPendingIdeReview || editedFiles
            )
        }
        if (_uiState.value.isTaskAlertEnabled) {
            val pcName = _uiState.value.profile?.name ?: "PC"
            taskAlertNotifier?.notifyTaskCompleted(pcName, summary)
            _taskCompletedEvents.tryEmit(summary)
        }
        // Refresh git status
        refreshWorkspace()
        // Auto-send next queued message once agent finishes
        val nextQueued = _uiState.value.queuedMessages.firstOrNull()
        if (nextQueued != null) {
            _uiState.update { it.copy(queuedMessages = it.queuedMessages.drop(1)) }
            sendPrompt(nextQueued.text)
        }
    }

    private fun startBackgroundCompletionMonitor() {
        backgroundPollJob?.cancel()
        val initialCount = _uiState.value.messages.size
        backgroundPollJob = viewModelScope.launch {
            var lastAgentText = ""
            var stablePolls = 0
            while (isActive && _uiState.value.isAgentExecuting) {
                delay(2500)
                if (!_uiState.value.isAgentExecuting) break
                apiClient.getChatMessages(_uiState.value.selectedWindowIndex).onSuccess { res ->
                    if (!res.skipped && res.messages.isNotEmpty()) {
                        val normalized = normalizeChatMessages(res.messages)
                        _uiState.update {
                            it.copy(messages = normalized)
                        }
                        applyPendingActions(res.pendingActions)
                        val last = normalized.lastOrNull()
                        if (last != null && !last.role.equals("user", ignoreCase = true) && normalized.size >= initialCount) {
                            val stripped = stripTrailingTimestamp(last.text)
                            if (!isStillWorkingText(stripped) && stripped == lastAgentText && stripped.isNotBlank()) {
                                stablePolls++
                                if (stablePolls >= 2) {
                                    completeAgentExecution(stripped.lineSequence().firstOrNull().orEmpty().take(90))
                                }
                            } else {
                                lastAgentText = stripped
                                stablePolls = 0
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Separates accidentally merged agent working steps (e.g., "Thought for ...", "Analyzed ...")
     * out of `user` message bubbles into dedicated `agent` bubbles.
     */
    private fun normalizeChatMessages(raw: List<ChatMessageDto>): List<ChatMessageDto> {
        val result = mutableListOf<ChatMessageDto>()
        for (msg in raw) {
            if (!msg.role.equals("user", ignoreCase = true)) {
                val cleanedAgent = msg.text
                    .replace(QUEUED_DOM_STRIP_REGEX, "")
                    .replace(Regex("\\n{3,}"), "\n\n")
                    .trim()
                if (cleanedAgent.isNotEmpty()) {
                    result.add(msg.copy(text = cleanedAgent))
                }
                continue
            }
            val match = AGENT_SPLIT_REGEX.find(msg.text)
            if (match != null && match.range.first > 0) {
                val userPart = msg.text.substring(0, match.range.first).trim()
                val agentPart = msg.text.substring(match.range.first).trim()
                if (userPart.isNotEmpty()) {
                    result.add(msg.copy(text = userPart))
                }
                if (agentPart.isNotEmpty() && !agentPart.equals("Agent working", ignoreCase = true)) {
                    result.add(ChatMessageDto(role = "agent", text = agentPart, html = ""))
                }
            } else {
                result.add(msg)
            }
        }
        return result
    }

    private fun stripTrailingTimestamp(text: String): String {
        return text.replace(TRAILING_TIMESTAMP_REGEX, "").trim()
    }

    private fun isStillWorkingText(text: String): Boolean {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return true
        val lastLine = lines.last()
        if (ACTIVE_WORKING_LINE_REGEX.matches(lastLine)) return true
        // If every line is only a Thought/step header with no final prose reply yet
        val hasFinalProse = lines.any { line ->
            !ACTIVE_WORKING_LINE_REGEX.matches(line) && !TOOL_STEP_LINE_REGEX.matches(line)
        }
        return !hasFinalProse
    }

    fun stopAgentExecution() {
        executionSettleJob?.cancel()
        backgroundPollJob?.cancel()
        _uiState.update { it.copy(isAgentExecuting = false) }
        performAction("stop")
    }

    fun performAction(action: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isPerformingAction = true) }
            apiClient.performAction(action, _uiState.value.selectedWindowIndex)
                .onSuccess { res ->
                    val clearsReview = action == "accept" || action == "reject" || action == "new-chat"
                    _uiState.update {
                        it.copy(
                            isPerformingAction = false,
                            hasPendingIdeReview = if (clearsReview) false else it.hasPendingIdeReview,
                            chatStatusBanner = res.clickedLabel?.let { lbl -> "Clicked: $lbl" }
                                ?: res.detail
                                ?: "Action '$action' executed"
                        )
                    }
                    if (action == "accept" || action == "reject" || action == "save") {
                        delay(400)
                        refreshChatAndWindows()
                        refreshWorkspace()
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isPerformingAction = false, chatStatusBanner = "Action failed: ${err.message}")
                    }
                }
        }
    }

    fun selectModel(modelName: String, thinkingLevel: String = _uiState.value.thinkingLevel) {
        viewModelScope.launch {
            _uiState.update { it.copy(thinkingLevel = thinkingLevel) }
            val winIdx = _uiState.value.selectedWindowIndex
            val winTitle = _uiState.value.windows.getOrNull(winIdx)?.title
            // If IDE exposes level-specific variants like "Model (High)", prefer that match
            val available = _uiState.value.models
            val levelVariant = available.firstOrNull {
                it.contains(modelName, ignoreCase = true) && it.contains(thinkingLevel, ignoreCase = true)
            } ?: modelName
            apiClient.selectModel(levelVariant, windowTitle = winTitle, windowIndex = winIdx)
                .onSuccess { res ->
                    _uiState.update { it.copy(currentModel = res.currentModel ?: levelVariant) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(chatStatusBanner = "Model switch failed: ${err.message}") }
                }
        }
    }

    fun setThinkingLevel(level: String) {
        _uiState.update { it.copy(thinkingLevel = level) }
        val current = _uiState.value.currentModel ?: return
        val base = current.replace(Regex("\\s*\\((High|Medium|Low)\\)", RegexOption.IGNORE_CASE), "").trim()
        val match = _uiState.value.models.firstOrNull {
            it.contains(base, ignoreCase = true) && it.contains(level, ignoreCase = true)
        }
        if (match != null && match != current) {
            selectModel(match, level)
        }
    }

    suspend fun fetchLiveScreenshot(): Result<ByteArray> =
        apiClient.fetchScreenshot(_uiState.value.selectedWindowIndex)

    suspend fun clickLiveScreen(xRatio: Double, yRatio: Double) {
        apiClient.clickAt(xRatio, yRatio, _uiState.value.selectedWindowIndex)
    }

    suspend fun scrollLiveScreen(direction: String) {
        apiClient.scrollScreen(direction, 400, _uiState.value.selectedWindowIndex)
    }

    fun clearChatBanner() {
        _uiState.update { it.copy(chatStatusBanner = null) }
    }

    // ---- Tab 2: Files & Git ----

    fun refreshWorkspace() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingWorkspace = true, workspaceError = null) }
            apiClient.getProjects().onSuccess { res ->
                val dir = res.projectsDir.trim()
                val shouldKeepCurrent = dir.isBlank() || (HOME_DIR_REGEX.matches(dir) && _uiState.value.activeCwd.isNotBlank())
                _uiState.update {
                    it.copy(
                        projects = res.projects,
                        activeCwd = if (shouldKeepCurrent) it.activeCwd else dir
                    )
                }
            }
            val project = _uiState.value.selectedProject
            val subpath = _uiState.value.currentSubpath

            apiClient.listFiles(subpath = subpath, project = project)
                .onSuccess { res ->
                    val list = res.items.ifEmpty { res.entries }
                    _uiState.update { it.copy(files = list, currentSubpath = res.cwd) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(workspaceError = err.message) }
                }

            apiClient.getGitStatus(project = project)
                .onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            gitStatus = status,
                            activeBranch = if (status.isGitRepo) status.branch else it.activeBranch
                        )
                    }
                }

            _uiState.update { it.copy(isLoadingWorkspace = false) }
        }
    }

    fun selectProject(projectPath: String) {
        _uiState.update {
            it.copy(
                selectedProject = projectPath,
                currentSubpath = ".",
                openedFile = null,
                selectedDiffFile = null,
                gitDiff = null
            )
        }
        viewModelScope.launch {
            apiClient.openProject(projectPath)
            refreshWorkspace()
        }
    }

    fun browseSubpath(subpath: String) {
        _uiState.update { it.copy(currentSubpath = subpath, openedFile = null) }
        refreshWorkspace()
    }

    fun navigateUpDirectory() {
        val current = _uiState.value.currentSubpath.trim('/')
        if (current.isEmpty() || current == ".") return
        val parent = current.substringBeforeLast('/', ".")
        browseSubpath(parent.ifEmpty { "." })
    }

    fun openFile(filePath: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingWorkspace = true, workspaceError = null) }
            apiClient.readFile(filePath, project = _uiState.value.selectedProject)
                .onSuccess { fileRes ->
                    _uiState.update { it.copy(openedFile = fileRes, isLoadingWorkspace = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(workspaceError = err.message, isLoadingWorkspace = false) }
                }
        }
    }

    fun closeOpenedFile() {
        _uiState.update { it.copy(openedFile = null) }
    }

    fun loadGitDiff(filePath: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedDiffFile = filePath.ifBlank { null }) }
            apiClient.getGitDiff(project = _uiState.value.selectedProject, file = filePath)
                .onSuccess { res ->
                    _uiState.update { it.copy(gitDiff = res.diff) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(gitActionMessage = "Diff error: ${err.message}") }
                }
        }
    }

    fun closeGitDiff() {
        _uiState.update { it.copy(gitDiff = null, selectedDiffFile = null) }
    }

    fun commitChanges(message: String, push: Boolean) {
        if (message.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCommitting = true, gitActionMessage = null) }
            apiClient.gitCommit(
                project = _uiState.value.selectedProject,
                message = message.trim(),
                push = push
            ).onSuccess { res ->
                _uiState.update {
                    it.copy(isCommitting = false, gitActionMessage = res.output)
                }
                refreshWorkspace()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isCommitting = false, gitActionMessage = "Commit failed: ${err.message}")
                }
            }
        }
    }

    // ---- Tab 3: System & Recovery (SSH) ----

    fun refreshSystemHealth() {
        viewModelScope.launch {
            apiClient.getSystemHealth()
                .onSuccess { health ->
                    _uiState.update { it.copy(systemHealth = health, serverOnline = true) }
                }
                .onFailure {
                    _uiState.update { it.copy(serverOnline = false) }
                }
        }
    }

    fun refreshDaemonAndEndpoints() {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDiscoveringEndpoint = true) }
            val daemonStatus = apiClient.getDaemonStatus().getOrNull()
            val healthOk = apiClient.getHealth().isSuccess
            val serverRunning = (daemonStatus?.serverOnline == true) || healthOk
            val daemonRunning = (daemonStatus?.ok == true) || serverRunning
            val sshOk = if (!daemonRunning) sshManager.isPortReachable(profile.sshHost, profile.sshPort) else false
            val transport = when {
                (daemonRunning || serverRunning) && profile.baseUrl.contains("trycloudflare.com", ignoreCase = true) -> "Cloudflare Tunnel"
                daemonRunning || serverRunning -> "Direct / LAN"
                sshOk -> "SSH"
                else -> ""
            }
            _uiState.update {
                it.copy(
                    isDiscoveringEndpoint = false,
                    serverOnline = serverRunning,
                    daemonOnline = daemonRunning || sshOk,
                    activeTransportLabel = transport,
                    systemHealth = if (serverRunning) it.systemHealth else null
                )
            }
            if (serverRunning) {
                refreshSystemHealth()
            }
        }
    }

    fun startMainServerViaDaemon() {
        val profile = _uiState.value.profile ?: return
        if (profile.hasTunnelConfig) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        sshBusy = true,
                        lastSshActionTitle = "Start Server",
                        sshActionOutput = "Sending `ag-remote start` to Daemon (4000)..."
                    )
                }
                apiClient.sendDaemonTerminalInput("ag-remote start")
                    .onSuccess {
                        repeat(3) {
                            delay(1500)
                            val status = apiClient.getDaemonStatus().getOrNull()
                            if (status?.serverOnline == true) {
                                _uiState.update { s -> s.copy(serverOnline = true, daemonOnline = true) }
                                return@repeat
                            }
                        }
                        refreshDaemonAndEndpoints()
                        reconnectTunnel()
                        _uiState.update {
                            it.copy(
                                sshBusy = false,
                                sshActionOutput = "Main Server start requested via Daemon (4000)."
                            )
                        }
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(sshBusy = false, sshActionOutput = "Daemon error: ${err.message}")
                        }
                    }
            }
        } else if (profile.hasSshConfig) {
            startAgRemoteTunnel()
        } else {
            _uiState.update {
                it.copy(
                    lastSshActionTitle = "Start Server",
                    sshActionOutput = "No Daemon URL configured."
                )
            }
        }
    }

    fun runPowerAction(title: String, action: String) {
        val profile = _uiState.value.profile ?: return
        if (profile.hasTunnelConfig) {
            viewModelScope.launch {
                _uiState.update {
                    it.copy(
                        sshBusy = true,
                        lastSshActionTitle = title,
                        sshActionOutput = "Sending `$action` to PC server..."
                    )
                }
                apiClient.triggerSystemPower(action)
                    .onSuccess { res ->
                        if (action == "stop") {
                            apiClient.disconnectWebSocket()
                        }
                        _uiState.update {
                            it.copy(
                                sshBusy = false,
                                sshActionOutput = res.message.ifBlank { "Action '$action' executed." },
                                serverOnline = if (action == "stop") false else it.serverOnline,
                                systemHealth = if (action == "stop") null else it.systemHealth
                            )
                        }
                        if (action == "restart") {
                            delay(1000)
                            reconnectTunnel()
                            refreshDaemonAndEndpoints()
                        } else if (action == "stop") {
                            delay(800)
                            refreshDaemonAndEndpoints()
                        }
                    }
                    .onFailure { err ->
                        val msg = err.message.orEmpty()
                        val isProxyStartingOrStopped = msg.contains("starting", ignoreCase = true) ||
                            msg.contains("unavailable", ignoreCase = true) ||
                            msg.contains("503") ||
                            msg.contains("refused", ignoreCase = true)

                        if (isProxyStartingOrStopped && (action == "stop" || action == "restart")) {
                            val daemonStatus = apiClient.getDaemonStatus().getOrNull()
                            if (daemonStatus?.ok == true) {
                                if (action == "stop" && !daemonStatus.serverOnline) {
                                    _uiState.update {
                                        it.copy(
                                            sshBusy = false,
                                            serverOnline = false,
                                            daemonOnline = true,
                                            sshActionOutput = "Main Server (4001) is already stopped; Daemon (4000) is online."
                                        )
                                    }
                                } else {
                                    val daemonCmd = if (action == "stop") "ag-remote stop" else "ag-remote restart"
                                    apiClient.sendDaemonTerminalInput(daemonCmd)
                                    delay(1200)
                                    refreshDaemonAndEndpoints()
                                    if (action == "restart") reconnectTunnel()
                                    _uiState.update {
                                        it.copy(
                                            sshBusy = false,
                                            serverOnline = action != "stop",
                                            daemonOnline = true,
                                            sshActionOutput = if (action == "stop") {
                                                "Main Server (4001) stopped via Daemon (4000); Daemon remains online."
                                            } else {
                                                "Main Server (4001) restart requested via Daemon (4000)."
                                            }
                                        )
                                    }
                                }
                            } else {
                                _uiState.update {
                                    it.copy(sshBusy = false, sshActionOutput = "Server error: $msg")
                                }
                            }
                        } else {
                            _uiState.update {
                                it.copy(sshBusy = false, sshActionOutput = "Server error: $msg")
                            }
                        }
                    }
            }
        } else if (profile.hasSshConfig) {
            val command = when (action) {
                "restart" -> "ag-remote restart"
                "stop" -> "ag-remote stop"
                "shutdown" -> "shutdown /s /t 0"
                else -> action
            }
            runRecoverySshCommand(title, command)
        } else {
            _uiState.update {
                it.copy(
                    lastSshActionTitle = title,
                    sshActionOutput = "Server URL is not configured."
                )
            }
        }
    }

    fun updateProfileSsh(updated: PcProfile) {
        val saved = profileStore.saveOrUpdate(updated)
        _uiState.update { it.copy(profile = saved) }
    }

    fun startAgRemoteTunnel() {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    sshBusy = true,
                    lastSshActionTitle = "Start ag-remote (--tunnel)",
                    sshActionOutput = "Connecting via SSH to ${profile.sshUser}@${profile.sshHost}...\nRunning `ag-remote start --tunnel`..."
                )
            }

            sshManager.startAgRemoteAndParseLogs(profile)
                .onSuccess { recovery ->
                    var statusNote = recovery.commandOutput
                    if (!recovery.discoveredUrl.isNullOrBlank()) {
                        val updated = profileStore.updateTunnelCredentials(
                            profileId = profile.id,
                            newBaseUrl = recovery.discoveredUrl,
                            newApiKey = recovery.discoveredApiKey
                        )
                        if (updated != null) {
                            _uiState.update { it.copy(profile = updated) }
                            apiClient.configure(updated.baseUrl, updated.apiKey)
                            apiClient.connectWebSocket("")
                            refreshActiveContext()
                            refreshChatAndWindows()
                            refreshWorkspace()
                            refreshSystemHealth()
                            statusNote += "\n\n[Android App] Updated Tunnel URL to ${updated.baseUrl} and reconnected IDE Chat."
                        }
                    } else {
                        statusNote += "\n\n[Android App] Started server, but no new trycloudflare.com URL was found in logs."
                    }
                    _uiState.update { it.copy(sshBusy = false, sshActionOutput = statusNote) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(sshBusy = false, sshActionOutput = "SSH Error: ${err.message}")
                    }
                }
        }
    }

    fun runRecoverySshCommand(title: String, command: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    sshBusy = true,
                    lastSshActionTitle = title,
                    sshActionOutput = "Executing `$command` via SSH..."
                )
            }
            sshManager.executeCommand(profile, command)
                .onSuccess { res ->
                    val output = res.combinedOutput.ifBlank { "Exited with code ${res.exitCode}" }
                    _uiState.update { it.copy(sshBusy = false, sshActionOutput = output) }
                    if (command.contains("restart")) {
                        reconnectTunnel()
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(sshBusy = false, sshActionOutput = "SSH Error: ${err.message}")
                    }
                }
        }
    }

    // ---- Tab 4: Context-Aware Daemon Direct Terminal ----

    fun runTerminalCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        // Bare `ag-remote` defaults to starting with Cloudflare Tunnel
        val cmd = if (trimmed.equals("ag-remote", ignoreCase = true)) {
            "ag-remote start --tunnel"
        } else {
            trimmed
        }

        val cwd = _uiState.value.activeCwd.trim()
        val isAgRemote = cmd.startsWith("ag-remote", ignoreCase = true)
        val isLifecycleCmd = isAgRemote && (
            cmd.contains("start", ignoreCase = true) ||
                cmd.contains("stop", ignoreCase = true) ||
                cmd.contains("restart", ignoreCase = true)
            )
        val scopedCmd = when {
            cwd.isEmpty() || isAgRemote -> cmd
            WINDOWS_DRIVE_PATH.containsMatchIn(cwd) -> "Set-Location -LiteralPath \"$cwd\"; $cmd"
            else -> "cd \"$cwd\" && $cmd"
        }

        viewModelScope.launch {
            _uiState.update { state ->
                val updatedHistory = (state.commandHistory.filterNot { it == cmd } + cmd).takeLast(50)
                val prefix = if (cwd.isNotEmpty()) cwd else "daemon"
                state.copy(
                    isRunningTerminalCmd = true,
                    commandHistory = updatedHistory,
                    terminalLines = state.terminalLines + TerminalLine(
                        text = "$prefix> $cmd",
                        isCommand = true
                    )
                )
            }

            // Prefer synchronous /api/terminal when Main Server is online and command is non-lifecycle
            // so stdout/stderr (e.g. `ag-remote tunnel`, `ag-remote status`) is never dropped by stream resets.
            val syncResult = if (_uiState.value.serverOnline && !isLifecycleCmd) {
                apiClient.runTerminalCommand(cmd, cwd = ".")
            } else {
                Result.failure(IllegalStateException("Use daemon stream"))
            }

            if (syncResult.isSuccess) {
                val res = syncResult.getOrThrow()
                val outLines = buildList {
                    if (res.stdout.isNotBlank()) add(TerminalLine(text = res.stdout.trimEnd()))
                    if (res.stderr.isNotBlank()) add(TerminalLine(text = res.stderr.trimEnd(), isError = true))
                    if (res.stdout.isBlank() && res.stderr.isBlank()) {
                        add(TerminalLine(text = "(exit ${res.exitCode})"))
                    }
                }
                _uiState.update {
                    it.copy(
                        isRunningTerminalCmd = false,
                        terminalLines = (it.terminalLines + outLines).takeLast(500)
                    )
                }
                if (cmd.startsWith("git ")) refreshActiveContext()
            } else {
                apiClient.sendDaemonTerminalInput(scopedCmd)
                    .onSuccess {
                        _uiState.update { it.copy(isRunningTerminalCmd = false) }
                        if (isAgRemote) {
                            delay(1500)
                            refreshDaemonAndEndpoints()
                        }
                        if (cmd.startsWith("git ")) {
                            refreshActiveContext()
                        }
                    }
                    .onFailure { daemonErr ->
                        apiClient.runTerminalCommand(cmd, cwd = ".")
                            .onSuccess { res ->
                                val outLines = buildList {
                                    if (res.stdout.isNotBlank()) add(TerminalLine(text = res.stdout.trimEnd()))
                                    if (res.stderr.isNotBlank()) add(TerminalLine(text = res.stderr.trimEnd(), isError = true))
                                    if (res.stdout.isBlank() && res.stderr.isBlank()) {
                                        add(TerminalLine(text = "(exit ${res.exitCode})"))
                                    }
                                }
                                _uiState.update {
                                    it.copy(
                                        isRunningTerminalCmd = false,
                                        terminalLines = (it.terminalLines + outLines).takeLast(500)
                                    )
                                }
                            }
                            .onFailure {
                                _uiState.update {
                                    it.copy(
                                        isRunningTerminalCmd = false,
                                        terminalLines = it.terminalLines + TerminalLine(
                                            text = "Terminal error: ${daemonErr.message}",
                                            isError = true
                                        )
                                    )
                                }
                            }
                    }
            }
        }
    }

    fun interruptTerminal() {
        viewModelScope.launch {
            apiClient.interruptDaemonTerminal()
        }
    }

    fun clearTerminal() {
        _uiState.update {
            it.copy(terminalLines = listOf(TerminalLine(text = "Terminal cleared.")))
        }
    }

    fun runGitConsoleCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        val cwd = _uiState.value.activeCwd.trim()

        viewModelScope.launch {
            _uiState.update { state ->
                val prefix = if (cwd.isNotEmpty()) cwd else "git"
                state.copy(
                    isRunningGitCmd = true,
                    gitConsoleLines = (state.gitConsoleLines + TerminalLine(text = "$prefix> $cmd", isCommand = true))
                        .takeLast(300)
                )
            }

            apiClient.runTerminalCommand(cmd, cwd = ".")
                .onSuccess { res ->
                    val outLines = buildList {
                        if (res.stdout.isNotBlank()) add(TerminalLine(text = res.stdout.trimEnd()))
                        if (res.stderr.isNotBlank()) add(TerminalLine(text = res.stderr.trimEnd(), isError = true))
                        if (res.stdout.isBlank() && res.stderr.isBlank()) {
                            add(TerminalLine(text = "(exit ${res.exitCode})"))
                        }
                    }
                    _uiState.update { state ->
                        state.copy(
                            isRunningGitCmd = false,
                            gitConsoleLines = (state.gitConsoleLines + outLines).takeLast(300)
                        )
                    }
                    refreshWorkspace()
                    refreshActiveContext()
                }
                .onFailure { err ->
                    _uiState.update { state ->
                        state.copy(
                            isRunningGitCmd = false,
                            gitConsoleLines = (state.gitConsoleLines + TerminalLine(
                                text = "Git command error: ${err.message}",
                                isError = true
                            )).takeLast(300)
                        )
                    }
                }
        }
    }

    fun clearGitConsole() {
        _uiState.update {
            it.copy(gitConsoleLines = listOf(TerminalLine(text = "Git console cleared.")))
        }
    }

    override fun onCleared() {
        executionSettleJob?.cancel()
        backgroundPollJob?.cancel()
        terminalSseJob?.cancel()
        nostrSyncJob?.cancel()
        apiClient.disconnectWebSocket()
        super.onCleared()
    }

    class Factory(
        private val profileId: String,
        private val profileStore: SecureProfileStore,
        private val apiClient: RemoteApiClient,
        private val sshManager: SshManager,
        private val taskAlertNotifier: TaskAlertNotifier? = null,
        private val prefsStore: ThemePreferenceStore? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(profileId, profileStore, apiClient, sshManager, taskAlertNotifier, prefsStore) as T
        }
    }

    companion object {
        private val WINDOWS_DRIVE_PATH = Regex("^[A-Za-z]:[\\\\/]")
        private val HOME_DIR_REGEX = Regex("^(?:[A-Za-z]:\\\\Users\\\\[^\\\\]+|/home/[^/]+|/Users/[^/]+)$", RegexOption.IGNORE_CASE)
        private val TRAILING_TIMESTAMP_REGEX = Regex("(?i)(\\n|\\s)*(just now|\\d+[smhd]\\s+ago)\\s*$")
        private val AGENT_SPLIT_REGEX = Regex(
            "(?m)^(?:Agent working\\b|Working\\.{0,3}$|Generating\\.{0,3}$|Thought for\\b|Thinking\\.{0,3}$|Agent said\\b|Analyzed\\b|Read\\b|Edited\\b|Created\\b|Ran command\\b|Searched\\b|Checked\\b|Listed\\b)",
            RegexOption.IGNORE_CASE
        )
        private val ACTIVE_WORKING_LINE_REGEX = Regex(
            "^(?:Agent working.*|Working\\.{0,3}|Thinking\\.{0,3}|Generating\\.{0,3}|Running.*|Reading.*|Analyzing.*|Searching.*|Editing.*|Thought for\\s+[^\\n]+)$",
            RegexOption.IGNORE_CASE
        )
        private val TOOL_STEP_LINE_REGEX = Regex(
            "^(?:Analyzed|Read|Edited|Created|Ran|Searched|Checked|Listed|Viewed|Updated|Fixed|Wrote|Deleted|✓|•)\\b.*",
            RegexOption.IGNORE_CASE
        )
        private val QUEUED_DOM_STRIP_REGEX = Regex(
            "(?is)Queued\\s+Messages\\s*\\d*\\s*Sends\\s+after\\s+agent\\s+finishes\\s+working.*$"
        )
    }
}
