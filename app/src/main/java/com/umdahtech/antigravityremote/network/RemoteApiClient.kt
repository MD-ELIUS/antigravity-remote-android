package com.umdahtech.antigravityremote.network

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.min

sealed interface WsConnectionState {
    data object Disconnected : WsConnectionState
    data object Connecting : WsConnectionState
    data object Connected : WsConnectionState
    data class Error(val message: String) : WsConnectionState
}

class RemoteApiClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var baseUrl: String = ""

    @Volatile
    private var apiKey: String = ""

    @Volatile
    private var subscribedWindowTitle: String = ""

    @Volatile
    private var manualDisconnect: Boolean = true

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt: Int = 0

    private val _wsState = MutableStateFlow<WsConnectionState>(WsConnectionState.Disconnected)
    val wsState: StateFlow<WsConnectionState> = _wsState.asStateFlow()

    private val _chatUpdates = MutableSharedFlow<WsChatUpdateMessage>(extraBufferCapacity = 16)
    val chatUpdates: SharedFlow<WsChatUpdateMessage> = _chatUpdates.asSharedFlow()

    suspend fun requestPairingCode(targetBaseUrl: String, deviceName: String): Result<PairChallengeResponse> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = targetBaseUrl.trim().trimEnd('/')
                val payload = json.encodeToString(PairRequestBody(deviceName = deviceName, clientType = "android"))
                val request = Request.Builder()
                    .url("$cleanBase/api/pair/request")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                executeJson<PairChallengeResponse>(request)
            }
        }
    }

    suspend fun verifyPairingCode(
        targetBaseUrl: String,
        challengeId: String,
        code: String
    ): Result<PairVerifyResponse> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val cleanBase = targetBaseUrl.trim().trimEnd('/')
                val payload = json.encodeToString(PairVerifyBody(challengeId = challengeId, code = code))
                val request = Request.Builder()
                    .url("$cleanBase/api/pair/verify")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                executeJson<PairVerifyResponse>(request)
            }
        }
    }

    fun configure(baseUrl: String, apiKey: String) {
        this.baseUrl = baseUrl.trim().trimEnd('/')
        this.apiKey = apiKey.trim()
    }

    fun connectWebSocket(windowTitle: String = "") {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            _wsState.value = WsConnectionState.Error("Missing server URL or API key")
            return
        }
        subscribedWindowTitle = windowTitle
        manualDisconnect = false
        reconnectJob?.cancel()
        reconnectAttempt = 0
        openSocket()
    }

    fun subscribeWindow(windowTitle: String) {
        subscribedWindowTitle = windowTitle
        val payload = json.encodeToString(WsSubscribeMessage(windowTitle = windowTitle))
        webSocket?.send(payload)
    }

    fun disconnectWebSocket() {
        manualDisconnect = true
        reconnectJob?.cancel()
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
        _wsState.value = WsConnectionState.Disconnected
    }

    private fun openSocket() {
        webSocket?.cancel()
        _wsState.value = WsConnectionState.Connecting

        val wsSchemeBase = when {
            baseUrl.startsWith("https://", ignoreCase = true) ->
                "wss://" + baseUrl.removePrefix("https://")
            baseUrl.startsWith("http://", ignoreCase = true) ->
                "ws://" + baseUrl.removePrefix("http://")
            else -> "wss://$baseUrl"
        }

        val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
        val wsUrl = "$wsSchemeBase/ws?key=$encodedKey"

        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                _wsState.value = WsConnectionState.Connected
                val sub = json.encodeToString(WsSubscribeMessage(windowTitle = subscribedWindowTitle))
                webSocket.send(sub)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val msg = json.decodeFromString<WsChatUpdateMessage>(text)
                    if (msg.type == "chat_update") {
                        _chatUpdates.tryEmit(msg)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!manualDisconnect) {
                    _wsState.value = WsConnectionState.Error("Closed ($code): ${reason.ifBlank { "Disconnected" }}")
                    scheduleReconnect()
                } else {
                    _wsState.value = WsConnectionState.Disconnected
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!manualDisconnect) {
                    _wsState.value = WsConnectionState.Error(t.message ?: "WebSocket error")
                    scheduleReconnect()
                }
            }
        })
    }

    private fun scheduleReconnect() {
        if (manualDisconnect) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delaySec = min(15L, 2L * (1 shl min(reconnectAttempt, 3)))
            reconnectAttempt++
            delay(delaySec * 1000L)
            if (!manualDisconnect) {
                openSocket()
            }
        }
    }

    // ---- REST Endpoints mapped 1:1 to C:\Projects\antigravity-remote-cli\src\server.js ----

    suspend fun getHealth(
        customBaseUrl: String = baseUrl,
        customApiKey: String = apiKey
    ): Result<HealthResponse> = get("/api/health", customBaseUrl = customBaseUrl, customApiKey = customApiKey)

    suspend fun getWindows(): Result<WindowsResponse> = get("/api/windows")

    suspend fun getChatMessages(windowIndex: Int = 0): Result<ChatMessagesResponse> =
        get("/api/chat-messages", query = mapOf("windowIndex" to windowIndex.toString()))

    suspend fun sendPrompt(prompt: String, windowIndex: Int = 0): Result<PromptResponse> =
        post("/api/prompt", PromptRequest(prompt = prompt, windowIndex = windowIndex))

    suspend fun performAction(action: String, windowIndex: Int = 0): Result<ActionResponse> =
        post("/api/action", ActionRequest(action = action, windowIndex = windowIndex))

    suspend fun getModels(windowTitle: String? = null, windowIndex: Int = 0): Result<ModelsResponse> {
        val query = buildMap {
            if (!windowTitle.isNullOrBlank()) put("windowTitle", windowTitle)
            else put("windowIndex", windowIndex.toString())
        }
        return get("/api/models", query = query)
    }

    suspend fun selectModel(
        modelName: String,
        windowTitle: String? = null,
        windowIndex: Int = 0
    ): Result<SelectModelResponse> = post(
        "/api/models",
        SelectModelRequest(modelName = modelName, windowIndex = windowIndex, windowTitle = windowTitle)
    )

    suspend fun getProjects(): Result<ProjectsResponse> = get("/api/projects")

    suspend fun openProject(project: String): Result<OpenProjectResponse> =
        post("/api/open-project", OpenProjectRequest(project = project))

    suspend fun listFiles(subpath: String = ".", project: String = "."): Result<FilesResponse> =
        get("/api/files", query = mapOf("subpath" to subpath, "project" to project))

    suspend fun readFile(file: String, project: String = "."): Result<FileContentResponse> =
        get("/api/file", query = mapOf("file" to file, "project" to project))

    suspend fun writeFile(file: String, content: String, project: String = "."): Result<WriteFileResponse> =
        post("/api/file", WriteFileRequest(file = file, content = content, project = project))

    suspend fun getGitStatus(project: String = "."): Result<GitStatusResponse> =
        get("/api/git/status", query = mapOf("project" to project))

    suspend fun getGitDiff(project: String = ".", file: String = ""): Result<GitDiffResponse> {
        val query = buildMap {
            put("project", project)
            if (file.isNotBlank()) put("file", file)
        }
        return get("/api/git/diff", query = query)
    }

    suspend fun gitCommit(project: String = ".", message: String, push: Boolean = false): Result<GitCommitResponse> =
        post("/api/git/commit", GitCommitRequest(project = project, message = message, push = push))

    suspend fun getSystemHealth(): Result<SystemHealthResponse> = get("/api/system")

    suspend fun listFileSystem(path: String = ""): Result<FsListResponse> =
        get("/api/fs/list", query = mapOf("path" to path))

    suspend fun openFolderInIde(path: String): Result<OpenFolderResponse> =
        post("/api/projects/open", OpenFolderRequest(path = path))

    suspend fun attachToChat(
        filename: String,
        mimeType: String,
        dataBase64: String,
        prompt: String = "",
        windowIndex: Int = 0
    ): Result<ChatAttachResponse> = post(
        "/api/chat/attach",
        ChatAttachRequest(
            filename = filename,
            mimeType = mimeType,
            dataBase64 = dataBase64,
            prompt = prompt,
            windowIndex = windowIndex
        )
    )

    suspend fun runTerminalCommand(
        command: String,
        cwd: String? = null,
        project: String = "."
    ): Result<TerminalCommandResponse> =
        post("/api/terminal", TerminalCommandRequest(command = command, cwd = cwd, project = project))

    suspend fun triggerSystemPower(action: String): Result<SystemPowerResponse> =
        post("/api/system/power", SystemPowerRequest(action = action))

    suspend fun getDaemonStatus(
        customBaseUrl: String = baseUrl,
        customApiKey: String = apiKey
    ): Result<DaemonStatusResponse> =
        get("/api/daemon/status", customBaseUrl = customBaseUrl, customApiKey = customApiKey)

    suspend fun sendDaemonTerminalInput(command: String): Result<SimpleOkResponse> =
        post("/api/terminal/input", DaemonTerminalInputRequest(command = command))

    suspend fun interruptDaemonTerminal(): Result<SimpleOkResponse> =
        post("/api/terminal/interrupt", emptyMap<String, String>())

    suspend fun fetchScreenshot(windowIndex: Int = 0): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = baseUrl.trim().trimEnd('/')
            require(cleanBase.isNotBlank()) { "Server URL is not configured." }
            val request = Request.Builder()
                .url("$cleanBase/api/screenshot?windowIndex=$windowIndex")
                .header("Authorization", "Bearer $apiKey")
                .header("x-api-key", apiKey)
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error(formatFriendlyError(response.code, response.body?.string().orEmpty()))
                }
                response.body?.bytes() ?: error("Empty screenshot response")
            }
        }
    }

    suspend fun clickAt(xRatio: Double, yRatio: Double, windowIndex: Int = 0): Result<ActionResponse> =
        post("/api/click", ClickRequest(xRatio = xRatio, yRatio = yRatio, windowIndex = windowIndex))

    suspend fun scrollScreen(direction: String, amount: Int = 400, windowIndex: Int = 0): Result<ActionResponse> =
        post("/api/scroll", ScrollRequest(direction = direction, amount = amount, windowIndex = windowIndex))

    fun openTerminalSseStream(
        coroutineScope: CoroutineScope,
        onOutput: (text: String, isError: Boolean) -> Unit,
        onStatus: (state: String) -> Unit
    ): Job = coroutineScope.launch(Dispatchers.IO) {
        val sseClient = client.newBuilder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

        while (isActive) {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val key = apiKey.trim()
            if (cleanBase.isBlank() || key.isBlank()) {
                delay(1500)
                continue
            }

            runCatching {
                val request = Request.Builder()
                    .url("$cleanBase/api/terminal/stream")
                    .header("Authorization", "Bearer $key")
                    .header("x-api-key", key)
                    .get()
                    .build()

                sseClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        onStatus("error")
                        return@use
                    }
                    val source = response.body?.source() ?: return@use
                    var currentEvent = "message"
                    while (isActive && !source.exhausted()) {
                        val line = source.readUtf8Line() ?: break
                        when {
                            line.startsWith("event:") -> {
                                currentEvent = line.removePrefix("event:").trim()
                            }
                            line.startsWith("data:") -> {
                                val rawData = line.removePrefix("data:").trim()
                                runCatching {
                                    val obj = json.parseToJsonElement(rawData).jsonObject
                                    if (currentEvent == "output") {
                                        val text = obj["text"]?.jsonPrimitive?.content.orEmpty()
                                        val stream = obj["stream"]?.jsonPrimitive?.content.orEmpty()
                                        if (text.isNotEmpty()) {
                                            onOutput(text, stream == "stderr")
                                        }
                                    } else if (currentEvent == "status") {
                                        val st = obj["state"]?.jsonPrimitive?.content.orEmpty()
                                        if (st.isNotEmpty()) onStatus(st)
                                    }
                                }
                            }
                            line.isBlank() -> {
                                currentEvent = "message"
                            }
                        }
                    }
                }
            }
            if (isActive) {
                delay(2500)
            }
        }
    }

    // ---- Internal HTTP helpers ----

    private suspend inline fun <reified Res> get(
        path: String,
        query: Map<String, String> = emptyMap(),
        customBaseUrl: String = baseUrl,
        customApiKey: String = apiKey
    ): Result<Res> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = customBaseUrl.trim().trimEnd('/')
            require(cleanBase.isNotBlank()) { "Server URL is not configured." }
            val httpUrlBuilder = ("$cleanBase$path").toHttpUrlOrNull()?.newBuilder()
                ?: error("Invalid URL: $cleanBase$path")
            query.forEach { (k, v) -> httpUrlBuilder.addQueryParameter(k, v) }

            val request = Request.Builder()
                .url(httpUrlBuilder.build())
                .header("Authorization", "Bearer $customApiKey")
                .header("x-api-key", customApiKey)
                .get()
                .build()

            executeJson<Res>(request)
        }
    }

    private suspend inline fun <reified Req, reified Res> post(
        path: String,
        body: Req,
        customBaseUrl: String = baseUrl,
        customApiKey: String = apiKey
    ): Result<Res> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = customBaseUrl.trim().trimEnd('/')
            require(cleanBase.isNotBlank()) { "Server URL is not configured." }
            val jsonBody = json.encodeToString(body)
            val request = Request.Builder()
                .url("$cleanBase$path")
                .header("Authorization", "Bearer $customApiKey")
                .header("x-api-key", customApiKey)
                .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            executeJson<Res>(request)
        }
    }

    private inline fun <reified Res> executeJson(request: Request): Res {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val parsedError = runCatching {
                    json.decodeFromString<ApiErrorResponse>(raw).error
                }.getOrNull()
                error(formatFriendlyError(response.code, parsedError ?: raw))
            }
            return json.decodeFromString<Res>(raw)
        }
    }

    private fun formatFriendlyError(status: Int, bodyText: String): String {
        val raw = bodyText.trim()
        val lower = raw.lowercase()
        val isHtml = lower.contains("<!doctype") || lower.contains("<html") || lower.contains("<head")

        return when {
            status == 530 || lower.contains("cloudflare") || lower.contains("trycloudflare") || lower.contains("error 1033") ->
                "Tunnel offline — PC disconnected or restarting. Waiting to reconnect..."
            status in listOf(502, 503, 504) ->
                "Server is starting or temporarily unreachable. Retrying..."
            status == 401 || status == 403 ->
                "Invalid API Key — please rescan the QR code."
            isHtml ->
                "Server returned an unexpected response (HTTP $status)."
            raw.isNotBlank() ->
                raw.take(160)
            else ->
                "Request failed (HTTP $status)."
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
