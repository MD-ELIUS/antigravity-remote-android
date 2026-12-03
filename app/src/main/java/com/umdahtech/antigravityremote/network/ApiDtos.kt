package com.umdahtech.antigravityremote.network

import kotlinx.serialization.Serializable

@Serializable
data class ApiErrorResponse(
    val ok: Boolean = false,
    val error: String = "Unknown error"
)

@Serializable
data class PairRequestBody(
    val deviceName: String,
    val clientType: String = "android"
)

@Serializable
data class PairChallengeResponse(
    val ok: Boolean = false,
    val challengeId: String = "",
    val expiresInSec: Int = 120,
    val cooldownSec: Int = 0,
    val error: String = ""
)

@Serializable
data class PairVerifyBody(
    val challengeId: String,
    val code: String
)

@Serializable
data class PairVerifyResponse(
    val ok: Boolean = false,
    val token: String = "",
    val sessionId: String = "",
    val deviceName: String = "",
    val error: String = ""
)

@Serializable
data class CdpStatusDto(
    val reachable: Boolean = false,
    val url: String = ""
)

@Serializable
data class HealthResponse(
    val ok: Boolean = false,
    val server: String = "",
    val cliVersion: String = "",
    val protocolVersion: Int = 1,
    val cdp: CdpStatusDto? = null,
    val cdpReachable: Boolean = false,
    val cdpUrl: String = "",
    val projectsDir: String = "",
    val defaultProject: String = ".",
    val timestamp: String = ""
)

@Serializable
data class IdeWindowDto(
    val index: Int = 0,
    val title: String = "",
    val url: String = ""
)

@Serializable
data class WindowsResponse(
    val ok: Boolean = false,
    val windows: List<IdeWindowDto> = emptyList()
)

@Serializable
data class ChatMessageDto(
    val role: String = "agent",
    val text: String = "",
    val html: String = ""
)

@Serializable
data class PendingActionsDto(
    val accept: Boolean = false,
    val reject: Boolean = false,
    val run: Boolean = false,
    val stop: Boolean = false
)

@Serializable
data class ChatMessagesResponse(
    val ok: Boolean = false,
    val skipped: Boolean = false,
    val messages: List<ChatMessageDto> = emptyList(),
    val pendingActions: PendingActionsDto? = null
)

@Serializable
data class WsSubscribeMessage(
    val type: String = "subscribe",
    val windowTitle: String = ""
)

@Serializable
data class WsChatUpdateMessage(
    val type: String = "",
    val windowTitle: String = "",
    val messages: List<ChatMessageDto> = emptyList(),
    val pendingActions: PendingActionsDto? = null
)

@Serializable
data class PromptRequest(
    val prompt: String,
    val windowIndex: Int = 0
)

@Serializable
data class PromptResponse(
    val ok: Boolean = false,
    val sent: Boolean = false
)

@Serializable
data class ActionRequest(
    val action: String,
    val windowIndex: Int = 0
)

@Serializable
data class ActionResponse(
    val ok: Boolean = false,
    val action: String = "",
    val detail: String? = null,
    val clickedLabel: String? = null
)

@Serializable
data class ModelDetailDto(
    val name: String = "",
    val disabled: Boolean = false,
    val isPaid: Boolean = false,
    val usage5h: String? = null,
    val usageWeekly: String? = null,
    val usageText: String? = null
)

@Serializable
data class ModelsResponse(
    val ok: Boolean = false,
    val currentModel: String? = null,
    val models: List<String> = emptyList(),
    val modelDetails: List<ModelDetailDto> = emptyList(),
    val usageSummary: String? = null
)

@Serializable
data class SelectModelRequest(
    val modelName: String,
    val windowIndex: Int = 0,
    val windowTitle: String? = null
)

@Serializable
data class SelectModelResponse(
    val ok: Boolean = false,
    val currentModel: String? = null
)

@Serializable
data class ProjectDto(
    val name: String = ".",
    val label: String = "",
    val path: String = ".",
    val fullPath: String = "",
    val isRoot: Boolean = false
)

@Serializable
data class ProjectsResponse(
    val ok: Boolean = false,
    val projectsDir: String = "",
    val defaultProject: String = ".",
    val projects: List<ProjectDto> = emptyList()
)

@Serializable
data class OpenProjectRequest(
    val project: String
)

@Serializable
data class OpenProjectResponse(
    val ok: Boolean = false,
    val project: String = "",
    val executable: String = "",
    val cdpPort: Int = 9222
)

@Serializable
data class FileEntryDto(
    val name: String = "",
    val path: String = "",
    val type: String = "file",
    val size: Long = 0L
)

@Serializable
data class FilesResponse(
    val ok: Boolean = false,
    val cwd: String = ".",
    val items: List<FileEntryDto> = emptyList(),
    val entries: List<FileEntryDto> = emptyList()
)

@Serializable
data class FileContentResponse(
    val ok: Boolean = false,
    val path: String = "",
    val size: Long = 0L,
    val content: String = ""
)

@Serializable
data class WriteFileRequest(
    val file: String,
    val content: String,
    val project: String = "."
)

@Serializable
data class WriteFileResponse(
    val ok: Boolean = false,
    val path: String = "",
    val size: Long = 0L,
    val message: String = ""
)

@Serializable
data class GitFileStatusDto(
    val status: String = "M",
    val path: String = ""
)

@Serializable
data class GitStatusResponse(
    val ok: Boolean = false,
    val isGitRepo: Boolean = false,
    val branch: String = "",
    val files: List<GitFileStatusDto> = emptyList()
)

@Serializable
data class GitDiffResponse(
    val ok: Boolean = false,
    val diff: String = ""
)

@Serializable
data class GitCommitRequest(
    val project: String = ".",
    val message: String,
    val push: Boolean = false
)

@Serializable
data class GitCommitResponse(
    val ok: Boolean = false,
    val output: String = ""
)

@Serializable
data class SystemHealthResponse(
    val ok: Boolean = false,
    val cpuPercent: Int = 0,
    val ramUsedGb: Double = 0.0,
    val ramTotalGb: Double = 0.0,
    val ramPercent: Int = 0,
    val uptimeSec: Long = 0L,
    val platform: String = ""
)

@Serializable
data class FsEntryDto(
    val name: String = "",
    val path: String = "",
    val type: String = "dir", // "drive" | "dir" | "file"
    val isGitRepo: Boolean = false
)

@Serializable
data class FsListResponse(
    val ok: Boolean = false,
    val currentDir: String = "",
    val parentDir: String? = null,
    val homeDir: String = "",
    val drives: List<String> = emptyList(),
    val entries: List<FsEntryDto> = emptyList()
)

@Serializable
data class OpenFolderRequest(
    val path: String
)

@Serializable
data class OpenFolderResponse(
    val ok: Boolean = false,
    val folderPath: String = "",
    val opened: String = "",
    val cwd: String = "",
    val projectsDir: String = "",
    val defaultProject: String = ".",
    val message: String = ""
)

@Serializable
data class ChatAttachRequest(
    val filename: String,
    val mimeType: String,
    val dataBase64: String,
    val prompt: String = "",
    val windowIndex: Int = 0
)

@Serializable
data class ChatAttachResponse(
    val ok: Boolean = false,
    val attachmentId: String = "",
    val localPath: String = "",
    val filename: String = "",
    val mimeType: String = "",
    val method: String = ""
)

@Serializable
data class ClickRequest(
    val xRatio: Double,
    val yRatio: Double,
    val windowIndex: Int = 0
)

@Serializable
data class ScrollRequest(
    val direction: String = "down",
    val amount: Int = 400,
    val windowIndex: Int = 0
)

@Serializable
data class TerminalCommandRequest(
    val command: String,
    val cwd: String? = null,
    val project: String = "."
)

@Serializable
data class TerminalCommandResponse(
    val ok: Boolean = false,
    val exitCode: Int = 0,
    val stdout: String = "",
    val stderr: String = "",
    val cwd: String = "",
    val timedOut: Boolean = false
)

@Serializable
data class SystemPowerRequest(
    val action: String
)

@Serializable
data class SystemPowerResponse(
    val ok: Boolean = false,
    val action: String = "",
    val message: String = ""
)

@Serializable
data class DaemonStatusResponse(
    val ok: Boolean = false,
    val daemonPort: Int = 4000,
    val serverPort: Int = 4001,
    val serverOnline: Boolean = false,
    val directTerminalReady: Boolean = true
)

@Serializable
data class DaemonTerminalInputRequest(
    val command: String
)

@Serializable
data class SimpleOkResponse(
    val ok: Boolean = false,
    val respawned: Boolean = false,
    val message: String = ""
)
