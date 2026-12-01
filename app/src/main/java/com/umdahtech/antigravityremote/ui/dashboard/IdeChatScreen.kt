package com.umdahtech.antigravityremote.ui.dashboard

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.umdahtech.antigravityremote.network.ChatMessageDto
import com.umdahtech.antigravityremote.network.ModelDetailDto
import com.umdahtech.antigravityremote.network.WsConnectionState
import com.umdahtech.antigravityremote.ui.components.FolderBrowserSheet
import com.umdahtech.antigravityremote.ui.components.MarkdownMessageText
import com.umdahtech.antigravityremote.ui.notifications.TaskAlertNotifier
import com.umdahtech.antigravityremote.ui.voice.VoiceInputHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun IdeChatScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsState()
    val wsState by viewModel.wsState.collectAsState()

    var promptInput by remember { mutableStateOf("") }
    var modelSheetOpen by remember { mutableStateOf(false) }
    var windowMenuExpanded by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleTaskAlert(true)
        }
    }

    val voiceHelper = remember { VoiceInputHelper(context) }
    val isListening by voiceHelper.isListening.collectAsState()
    val voiceError by voiceHelper.error.collectAsState()

    DisposableEffect(Unit) {
        onDispose { voiceHelper.stopListening() }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceHelper.startListening(
                onPartialResult = { partial -> promptInput = partial },
                onFinalResult = { finalText ->
                    promptInput = if (promptInput.isBlank()) finalText else "$promptInput $finalText"
                }
            )
        }
    }

    val attachPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    readUriAsAttachment(context, uri)?.let { att ->
                        viewModel.addPendingAttachment(att)
                    }
                }
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Workspace Folder Selector Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.openFolderBrowser() }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Browse PC Folders",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = state.activeCwd.ifBlank { "Select PC workspace folder..." },
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state.activeBranch.isNotBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = state.activeBranch,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Connection + Window Bar (model selector moved into bottom composer)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val (dotColor, statusLabel) = when (wsState) {
                        WsConnectionState.Connected -> MaterialTheme.colorScheme.secondary to "Live"
                        WsConnectionState.Connecting -> Color(0xFFD29922) to "Connecting"
                        WsConnectionState.Disconnected -> Color(0xFF8B949E) to "Offline"
                        is WsConnectionState.Error -> MaterialTheme.colorScheme.error to "Disconnected"
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    IconButton(
                        onClick = { viewModel.reconnectTunnel() },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Reconnect",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.windows.size > 1) {
                        Box {
                            OutlinedButton(
                                onClick = { windowMenuExpanded = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = state.windows.getOrNull(state.selectedWindowIndex)?.title?.take(14)
                                        ?: "Window",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(14.dp))
                            }
                            DropdownMenu(
                                expanded = windowMenuExpanded,
                                onDismissRequest = { windowMenuExpanded = false }
                            ) {
                                state.windows.forEachIndexed { idx, win ->
                                    DropdownMenuItem(
                                        text = { Text(win.title.ifBlank { "Window ${idx + 1}" }) },
                                        onClick = {
                                            windowMenuExpanded = false
                                            viewModel.selectWindow(idx)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Manual Chat Refresh Button before Alert button
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.clickable { viewModel.refreshChatAndWindows() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Refresh",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Toggleable Task Completion Alert Button
                    Surface(
                        color = if (state.isTaskAlertEnabled) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(
                            1.dp,
                            if (state.isTaskAlertEnabled) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier.clickable {
                            if (state.isTaskAlertEnabled) {
                                viewModel.toggleTaskAlert(false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.toggleTaskAlert(true)
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (state.isTaskAlertEnabled) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Default.NotificationsOff
                                },
                                contentDescription = "Toggle Task Alert",
                                tint = if (state.isTaskAlertEnabled) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (state.isTaskAlertEnabled) "Alert On" else "Alert",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (state.isTaskAlertEnabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        // Optional status / error banner
        (state.chatStatusBanner ?: voiceError)?.let { banner ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            viewModel.clearChatBanner()
                            voiceHelper.clearError()
                        }
                    ) {
                        Text("Dismiss")
                    }
                }
            }
        }

        // Chat Feed
        if (state.messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No chat messages yet.\nSend a prompt, attach a file, or tap the folder bar above to switch workspaces.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.messages) { idx, msg ->
                    ChatBubble(
                        message = msg,
                        isActiveWorking = state.isAgentExecuting && idx == state.messages.lastIndex &&
                            !msg.role.equals("user", ignoreCase = true),
                        onCopyReply = { text ->
                            clipboard.setText(AnnotatedString(text))
                            scope.launch {
                                snackbarHostState.showSnackbar("Copied reply to clipboard")
                            }
                        }
                    )
                }
                if (state.isAgentExecuting && state.messages.lastOrNull()?.role?.equals("user", ignoreCase = true) == true) {
                    item {
                        AgentWorkingPlaceholderCard()
                    }
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState)

        // Quick IDE Action Chips (Accept & Reject highlighted only when IDE has pending review changes)
        val hasPendingChanges = state.hasPendingIdeReview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(
                onClick = { viewModel.performAction("accept") },
                label = {
                    Text(
                        text = "Accept",
                        fontWeight = if (hasPendingChanges) FontWeight.Bold else FontWeight.Normal
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (hasPendingChanges) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                colors = if (hasPendingChanges) {
                    AssistChipDefaults.assistChipColors(
                        containerColor = Color(0xFF10B981).copy(alpha = 0.16f),
                        labelColor = Color(0xFF10B981)
                    )
                } else {
                    AssistChipDefaults.assistChipColors()
                },
                border = if (hasPendingChanges) {
                    BorderStroke(1.dp, Color(0xFF10B981))
                } else {
                    AssistChipDefaults.assistChipBorder(enabled = true)
                }
            )
            AssistChip(
                onClick = { viewModel.performAction("reject") },
                label = {
                    Text(
                        text = "Reject",
                        fontWeight = if (hasPendingChanges) FontWeight.Bold else FontWeight.Normal
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (hasPendingChanges) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                colors = if (hasPendingChanges) {
                    AssistChipDefaults.assistChipColors(
                        containerColor = Color(0xFFEF4444).copy(alpha = 0.14f),
                        labelColor = Color(0xFFEF4444)
                    )
                } else {
                    AssistChipDefaults.assistChipColors()
                },
                border = if (hasPendingChanges) {
                    BorderStroke(1.dp, Color(0xFFEF4444))
                } else {
                    AssistChipDefaults.assistChipBorder(enabled = true)
                }
            )
            AssistChip(
                onClick = { viewModel.performAction("stop") },
                label = { Text("Stop") },
                leadingIcon = { Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = { viewModel.performAction("run") },
                label = { Text("Run") },
                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = { viewModel.performAction("new-chat") },
                label = { Text("New Chat") },
                leadingIcon = { Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }

        // Queued Messages Box (Edit / Force Execute / Delete)
        if (state.queuedMessages.isNotEmpty()) {
            QueuedMessagesCard(
                queuedMessages = state.queuedMessages,
                onEdit = { item ->
                    promptInput = item.text
                    viewModel.deleteQueuedMessage(item.id)
                },
                onForceExecute = { item ->
                    viewModel.forceExecuteQueuedMessage(item.id)
                },
                onDelete = { item ->
                    viewModel.deleteQueuedMessage(item.id)
                }
            )
        }

        // Pending Attachments Preview Bar
        if (state.pendingAttachments.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.pendingAttachments, key = { it.id }) { att ->
                    InputChip(
                        selected = true,
                        onClick = { viewModel.removePendingAttachment(att.id) },
                        label = {
                            Text(
                                text = att.filename,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 150.dp)
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (att.isImage) Icons.Default.Image else Icons.Default.Description,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove attachment",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }
        }

        // Antigravity Desktop-Style Unified Full-Width Chat Composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TextField(
                    value = promptInput,
                    onValueChange = { promptInput = it },
                    placeholder = {
                        Text(
                            text = if (isListening) "Listening..." else "Ask Antigravity anything...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    minLines = 1,
                    maxLines = 5,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Bottom Action Row: Left = Attach | Center = Model Pill | Right = Voice + Send
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            attachPickerLauncher.launch(
                                arrayOf("image/*", "text/*", "application/json", "application/octet-stream", "*/*")
                            )
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "Attach file or image",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Center: Model Selection Pill (with Thinking Level)
                    Box(modifier = Modifier.weight(1f)) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clickable { modelSheetOpen = true }
                                .widthIn(max = 230.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        append(state.currentModel ?: "Select Model")
                                        append(" · ${state.thinkingLevel}")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Select Model",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }

                    // Right: Voice Input + Send
                    IconButton(
                        onClick = {
                            if (isListening) {
                                voiceHelper.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceHelper.startListening(
                                        onPartialResult = { partial -> promptInput = partial },
                                        onFinalResult = { finalText ->
                                            promptInput = if (promptInput.isBlank()) finalText else "$promptInput $finalText"
                                        }
                                    )
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            contentColor = if (isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        ),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = "Voice Input",
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    if (state.isAgentExecuting && promptInput.isBlank() && state.pendingAttachments.isEmpty()) {
                        FilledIconButton(
                            onClick = { viewModel.stopAgentExecution() },
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.Stop,
                                contentDescription = "Stop Execution",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (state.isAgentExecuting && promptInput.isNotBlank()) {
                        FilledIconButton(
                            onClick = {
                                val toQueue = promptInput
                                promptInput = ""
                                viewModel.queuePrompt(toQueue)
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "Queue Message",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        FilledIconButton(
                            onClick = {
                                val toSend = promptInput
                                promptInput = ""
                                viewModel.sendPrompt(toSend)
                            },
                            enabled = (promptInput.isNotBlank() || state.pendingAttachments.isNotEmpty()) &&
                                !state.isSendingPrompt,
                            modifier = Modifier.size(36.dp)
                        ) {
                            if (state.isSendingPrompt) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "Send Prompt",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (modelSheetOpen) {
        ModelPickerSheet(
            models = state.models,
            modelDetails = state.modelDetails,
            usageSummary = state.modelUsageSummary,
            currentModel = state.currentModel,
            thinkingLevel = state.thinkingLevel,
            onSelectThinkingLevel = { level -> viewModel.setThinkingLevel(level) },
            onSelectModel = { model ->
                viewModel.selectModel(model, state.thinkingLevel)
                modelSheetOpen = false
            },
            onRefreshModels = { viewModel.refreshChatAndWindows() },
            onDismiss = { modelSheetOpen = false }
        )
    }

    if (state.isFolderBrowserOpen) {
        FolderBrowserSheet(
            currentDir = state.fsCurrentDir,
            parentDir = state.fsParentDir,
            entries = state.fsEntries,
            isLoading = state.isFsLoading,
            error = state.fsError,
            onBrowsePath = { path -> viewModel.browseFsPath(path) },
            onOpenInAntigravity = { path -> viewModel.openFolderInAntigravity(path) },
            onDismiss = { viewModel.closeFolderBrowser() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelPickerSheet(
    models: List<String>,
    modelDetails: List<ModelDetailDto>,
    usageSummary: String?,
    currentModel: String?,
    thinkingLevel: String,
    onSelectThinkingLevel: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onRefreshModels: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val levels = listOf("High", "Medium", "Low")

    val options = remember(models, modelDetails) {
        val base = if (modelDetails.isNotEmpty()) {
            modelDetails.map { detail ->
                val locked = detail.disabled || detail.isPaid ||
                    detail.name.contains("(Pro)", ignoreCase = true) ||
                    detail.name.contains("(Paid)", ignoreCase = true) ||
                    detail.name.contains("Pro Only", ignoreCase = true)
                detail.copy(isPaid = locked)
            }.toMutableList()
        } else {
            models.map { name ->
                val locked = name.contains("(Pro)", ignoreCase = true) ||
                    name.contains("(Paid)", ignoreCase = true) ||
                    name.contains("Pro Only", ignoreCase = true) ||
                    name.contains("Upgrade", ignoreCase = true)
                ModelDetailDto(name = name, disabled = locked, isPaid = locked)
            }.toMutableList()
        }

        val paidPlaceholders = listOf(
            "Claude Opus 4.5 (Pro Only)",
            "OpenAI o1-pro (Paid)"
        )
        paidPlaceholders.forEach { paid ->
            if (base.none { it.name.contains(paid.substringBefore(" ("), ignoreCase = true) }) {
                base.add(ModelDetailDto(name = paid, disabled = true, isPaid = true))
            }
        }
        base
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Model & Thinking Level",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onRefreshModels) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh Models")
                }
            }

            if (!usageSummary.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = usageSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Thinking / Reasoning Effort",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    levels.forEachIndexed { idx, level ->
                        SegmentedButton(
                            selected = thinkingLevel.equals(level, ignoreCase = true),
                            onClick = { onSelectThinkingLevel(level) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = levels.size)
                        ) {
                            Text(level)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(options, key = { it.name }) { opt ->
                    val isSelected = currentModel != null && opt.name == currentModel
                    val isLocked = opt.isPaid || opt.disabled
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isLocked) 0.55f else 1f)
                            .clickable(enabled = !isLocked) {
                                onSelectModel(opt.name)
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                val quotaLine = listOfNotNull(opt.usage5h, opt.usageWeekly, opt.usageText)
                                    .distinct()
                                    .joinToString(" · ")
                                if (quotaLine.isNotBlank()) {
                                    Text(
                                        text = quotaLine,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isLocked) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Text(
                                            text = "Pro Only",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            } else if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueuedMessagesCard(
    queuedMessages: List<QueuedMessage>,
    onEdit: (QueuedMessage) -> Unit,
    onForceExecute: (QueuedMessage) -> Unit,
    onDelete: (QueuedMessage) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Queued Messages",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "${queuedMessages.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = "Sends after agent finishes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            queuedMessages.forEach { item ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { onEdit(item) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit queued message",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onForceExecute(item) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = "Force execute now",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDelete(item) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete queued message",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentWorkingPlaceholderCard() {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.widthIn(max = 340.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                text = "Antigravity is working...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private data class ParsedAgentReply(
    val thoughtLabel: String?,
    val steps: List<String>,
    val bodyText: String,
    val filesChangedBadge: String?,
    val timestampLabel: String?
)

private val STEP_LINE_REGEX = Regex(
    "^(?:Analyzed|Read|Edited|Created|Ran|Searched|Checked|Listed|Viewed|Updated|Fixed|Wrote|Deleted|✓|•)\\b.*",
    RegexOption.IGNORE_CASE
)
private val THOUGHT_LINE_REGEX = Regex("^(?:Thought for\\s+[^\\n]+|Thinking\\.{0,3})$", RegexOption.IGNORE_CASE)
private val FILES_CHANGED_REGEX = Regex("^(\\d+\\s+files?\\s+changed(?:\\s+[+\\-]\\d+)*)$", RegexOption.IGNORE_CASE)
private val TIMESTAMP_LINE_REGEX = Regex("^(?:just now|\\d+[smhd]\\s+ago)$", RegexOption.IGNORE_CASE)

private fun parseAgentReply(raw: String): ParsedAgentReply {
    val lines = raw.replace(Regex("\\n{3,}"), "\n\n").trim().lines()
    var thoughtLabel: String? = null
    val steps = mutableListOf<String>()
    var filesChanged: String? = null
    var timestamp: String? = null
    val bodyLines = mutableListOf<String>()

    var inCodeFence = false
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("```")) {
            inCodeFence = !inCodeFence
            bodyLines.add(line)
            continue
        }
        if (inCodeFence) {
            bodyLines.add(line)
            continue
        }
        when {
            thoughtLabel == null && THOUGHT_LINE_REGEX.matches(trimmed) -> thoughtLabel = trimmed
            STEP_LINE_REGEX.matches(trimmed) -> steps.add(trimmed.removePrefix("•").removePrefix("✓").trim())
            FILES_CHANGED_REGEX.matches(trimmed) -> filesChanged = trimmed
            TIMESTAMP_LINE_REGEX.matches(trimmed) -> timestamp = trimmed
            trimmed.startsWith("+") && trimmed.contains("-") && filesChanged != null && trimmed.length < 20 -> {
                filesChanged = "$filesChanged $trimmed"
            }
            else -> bodyLines.add(line)
        }
    }

    return ParsedAgentReply(
        thoughtLabel = thoughtLabel,
        steps = steps,
        bodyText = bodyLines.joinToString("\n").trim(),
        filesChangedBadge = filesChanged,
        timestampLabel = timestamp
    )
}

@Composable
private fun ChatBubble(
    message: ChatMessageDto,
    isActiveWorking: Boolean = false,
    onCopyReply: (String) -> Unit
) {
    val isUser = message.role.equals("user", ignoreCase = true)
    val bgColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val textColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(
                topStart = 14.dp,
                topEnd = 14.dp,
                bottomStart = if (isUser) 14.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 14.dp
            ),
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.widthIn(max = 350.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isUser) "You" else "Antigravity",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (isActiveWorking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.5.dp
                            )
                        }
                    }
                    if (!isUser && message.text.isNotBlank()) {
                        IconButton(
                            onClick = { onCopyReply(message.text) },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy reply",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))

                if (isUser) {
                    MarkdownMessageText(
                        text = message.text,
                        textColor = textColor
                    )
                } else {
                    val parsed = remember(message.text) { parseAgentReply(message.text) }
                    var stepsExpanded by remember { mutableStateOf(true) }

                    // Thought / Working pill
                    if (parsed.thoughtLabel != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                                .clickable { stepsExpanded = !stepsExpanded }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Psychology,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = parsed.thoughtLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (parsed.steps.isNotEmpty()) {
                                    Icon(
                                        imageVector = if (stepsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Step-by-step tool actions (Desktop UI style)
                    if (parsed.steps.isNotEmpty() && stepsExpanded) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                parsed.steps.forEachIndexed { stepIdx, stepText ->
                                    val isLastActive = isActiveWorking && stepIdx == parsed.steps.lastIndex
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isLastActive) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.5.dp
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        Text(
                                            text = stepText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Main markdown reply body
                    if (parsed.bodyText.isNotBlank()) {
                        MarkdownMessageText(
                            text = parsed.bodyText,
                            textColor = textColor
                        )
                    }

                    // Compact footer: Files Changed Badge + Timestamp
                    if (parsed.filesChangedBadge != null || parsed.timestampLabel != null) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (parsed.filesChangedBadge != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = parsed.filesChangedBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                Spacer(Modifier.size(1.dp))
                            }
                            parsed.timestampLabel?.let { ts ->
                                Text(
                                    text = ts,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private suspend fun readUriAsAttachment(context: Context, uri: Uri): PendingAttachment? =
    withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var filename = "attachment"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        filename = cursor.getString(idx) ?: filename
                    }
                }
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
            if (bytes.isEmpty() || bytes.size > 15 * 1024 * 1024) return@withContext null

            PendingAttachment(
                filename = filename,
                mimeType = mimeType,
                dataBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
                sizeBytes = bytes.size.toLong(),
                isImage = mimeType.startsWith("image/")
            )
        }.getOrNull()
    }
