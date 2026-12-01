package com.umdahtech.antigravityremote.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.umdahtech.antigravityremote.data.ThemeMode
import com.umdahtech.antigravityremote.domain.PcLiveStatus
import com.umdahtech.antigravityremote.domain.PcProfile
import com.umdahtech.antigravityremote.ui.components.SshConfigDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onScanQrClick: () -> Unit,
    onSetupGuideClick: () -> Unit,
    onContactClick: () -> Unit,
    onOpenDashboard: (String) -> Unit
) {
    val profiles by viewModel.profiles.collectAsState()
    val statuses by viewModel.statuses.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var showManualAddSheet by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<PcProfile?>(null) }
    var renamingProfile by remember { mutableStateOf<PcProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<PcProfile?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Antigravity Remote", fontWeight = FontWeight.Bold)
                        Text(
                            "Antigravity Remote & Daemon Controller",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onCycleTheme) {
                        Icon(
                            imageVector = if (themeMode == ThemeMode.DARK) {
                                Icons.Default.LightMode
                            } else {
                                Icons.Default.DarkMode
                            },
                            contentDescription = if (themeMode == ThemeMode.DARK) "Switch to Light Mode" else "Switch to Dark Mode"
                        )
                    }
                    IconButton(
                        onClick = { viewModel.refreshAllStatuses() },
                        enabled = !isRefreshing
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh statuses")
                        }
                    }
                    IconButton(
                        onClick = { showManualAddSheet = true }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add PC manually")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onScanQrClick,
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan PC QR")
            }
        }
    ) { padding ->
        if (profiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Computer,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "No Paired PCs Yet",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Run `ag-remote start --tunnel` on your PC and scan the QR code to connect natively.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onScanQrClick) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Scan PC QR Code")
                    }
                    OutlinedButton(
                        onClick = { showManualAddSheet = true }
                    ) {
                        Text("Add PC Manually")
                    }
                    TextButton(onClick = onSetupGuideClick) {
                        Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Setup Guide")
                    }
                    TextButton(onClick = onContactClick) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Contact")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onScanQrClick,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Scan PC QR Code")
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showManualAddSheet = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add PC Manually")
                            }
                            OutlinedButton(
                                onClick = onSetupGuideClick,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Setup Guide")
                            }
                            OutlinedButton(
                                onClick = onContactClick,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Contact")
                            }
                        }
                    }
                }

                items(profiles, key = { it.id }) { profile ->
                    val status = statuses[profile.id] ?: PcLiveStatus()
                    PcProfileCard(
                        profile = profile,
                        status = status,
                        onClick = { onOpenDashboard(profile.id) },
                        onRename = { renamingProfile = profile },
                        onEditSsh = { editingProfile = profile },
                        onDelete = { deletingProfile = profile }
                    )
                }
            }
        }
    }

    if (showManualAddSheet) {
        ManualAddPcSheet(
            onDismiss = { showManualAddSheet = false },
            onSave = { newProfile ->
                viewModel.saveProfile(newProfile)
                showManualAddSheet = false
            }
        )
    }

    editingProfile?.let { target ->
        ManualAddPcSheet(
            initialProfile = target,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                viewModel.saveProfile(updated)
                editingProfile = null
            }
        )
    }

    renamingProfile?.let { target ->
        var customName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingProfile = null },
            title = { Text("Rename PC") },
            text = {
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Custom PC Name") },
                    placeholder = { Text("e.g., HP Laptop, Home PC") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = customName.isNotBlank(),
                    onClick = {
                        viewModel.renameProfile(target.id, customName)
                        renamingProfile = null
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingProfile = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("This will remove the saved tunnel URL, API key, and SSH credentials from encrypted storage.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProfile(target.id)
                        deletingProfile = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingProfile = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualAddPcSheet(
    initialProfile: PcProfile? = null,
    onDismiss: () -> Unit,
    onSave: (PcProfile) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(initialProfile) { mutableStateOf(initialProfile?.name.orEmpty()) }
    var serverUrl by remember(initialProfile) { mutableStateOf(initialProfile?.baseUrl.orEmpty()) }
    var apiKey by remember(initialProfile) { mutableStateOf(initialProfile?.apiKey.orEmpty()) }
    var pairId by remember(initialProfile) { mutableStateOf(initialProfile?.pairId.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialProfile != null) "Edit PC Credentials" else "Add PC Manually",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enter the Server URL and API Key displayed by `ag-remote` on your PC.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("PC Name") },
                placeholder = { Text("e.g., HP Laptop, Home PC") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = serverUrl,
                onValueChange = { serverUrl = it },
                label = { Text("Server / Tunnel URL") },
                placeholder = { Text("https://xxxx.trycloudflare.com or http://192.168.1.10:4000") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API Key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pairId,
                onValueChange = { pairId = it },
                label = { Text("Nostr Pair ID (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = serverUrl.isNotBlank() && apiKey.isNotBlank(),
                    onClick = {
                        val trimmedName = name.trim()
                        val updated = if (initialProfile != null) {
                            initialProfile.copy(
                                name = trimmedName.ifBlank { initialProfile.name },
                                isCustomName = initialProfile.isCustomName || (trimmedName.isNotEmpty() && trimmedName != initialProfile.name),
                                baseUrl = serverUrl.trim().trimEnd('/'),
                                apiKey = apiKey.trim(),
                                pairId = pairId.trim()
                            )
                        } else {
                            PcProfile(
                                name = trimmedName.ifBlank { "Antigravity PC" },
                                isCustomName = trimmedName.isNotEmpty(),
                                baseUrl = serverUrl.trim().trimEnd('/'),
                                apiKey = apiKey.trim(),
                                pairId = pairId.trim()
                            )
                        }
                        onSave(updated)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save PC")
                }
            }
        }
    }
}

@Composable
private fun PcProfileCard(
    profile: PcProfile,
    status: PcLiveStatus,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onEditSsh: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Computer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = profile.displayHost.ifBlank { "No tunnel URL configured" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onRename) {
                    Icon(Icons.Default.Edit, contentDescription = "Rename PC")
                }
                IconButton(onClick = onEditSsh) {
                    Icon(Icons.Default.Key, contentDescription = "Edit SSH & Credentials")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete PC",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val badgeLabel = when {
                    status.checking -> "Checking..."
                    status.daemonOnline && status.serverOnline -> "Online"
                    status.daemonOnline && !status.serverOnline -> "Recovery Mode"
                    else -> "Offline"
                }
                StatusBadge(
                    label = badgeLabel,
                    isPositive = status.daemonOnline && status.serverOnline,
                    isWarning = status.daemonOnline && !status.serverOnline
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(label: String, isPositive: Boolean, isWarning: Boolean = false) {
    val dotColor = when {
        isPositive -> Color(0xFF2EA043)
        isWarning -> Color(0xFFF59E0B)
        else -> Color(0xFF8B949E)
    }
    val bgColor = when {
        isPositive -> Color(0xFF2EA043).copy(alpha = 0.14f)
        isWarning -> Color(0xFFF59E0B).copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
