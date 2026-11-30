package com.umdahtech.antigravityremote.ui.dashboard

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umdahtech.antigravityremote.network.WsConnectionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun SystemControlScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val wsState by viewModel.wsState.collectAsState()
    val profile = state.profile

    val isServerOnline = state.serverOnline
    val isDaemonOnline = state.daemonOnline || isServerOnline

    LaunchedEffect(Unit) {
        while (isActive) {
            viewModel.refreshDaemonAndEndpoints()
            delay(5000)
        }
    }

    // 2-step shutdown confirmation: 0 = hidden, 1 = first warning, 2 = final confirmation
    var shutdownStep by remember { mutableIntStateOf(0) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Decoupled Daemon & Server Status Card
        item {
            val statusColor = when {
                isDaemonOnline && isServerOnline -> Color(0xFF10B981)
                isDaemonOnline && !isServerOnline -> Color(0xFFF59E0B)
                else -> Color(0xFFEF4444)
            }
            val statusTitle = when {
                isDaemonOnline && isServerOnline -> "Full Online"
                isDaemonOnline && !isServerOnline -> "Daemon Online / Main Server Offline (Recovery Mode)"
                else -> "Daemon Offline"
            }
            val statusDesc = when {
                isDaemonOnline && isServerOnline ->
                    "Daemon (4000) & Main Antigravity Server (4001) running" +
                        (if (state.activeTransportLabel.isNotBlank()) " via ${state.activeTransportLabel}." else ".")
                isDaemonOnline && !isServerOnline ->
                    "Main Server (4001) is stopped. Direct Terminal & Recovery are ready on Port 4000."
                else ->
                    "Could not reach PC Daemon. Tap Re-Discover to query Nostr relays."
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.refreshDaemonAndEndpoints() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Re-Discover Endpoints")
                        }
                    }
                    Text(
                        text = statusDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isDaemonOnline && !isServerOnline) {
                        Button(
                            enabled = !state.sshBusy,
                            onClick = { viewModel.startMainServerViaDaemon() }
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Main Server")
                        }
                    } else if (!isDaemonOnline) {
                        OutlinedButton(
                            enabled = !state.isDiscoveringEndpoint,
                            onClick = { viewModel.refreshDaemonAndEndpoints() }
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isDiscoveringEndpoint) "Discovering..." else "Re-Discover via Nostr")
                        }
                    }
                }
            }
        }

        // PC Health Card (from /api/system)
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Host PC Health",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            onClick = { viewModel.refreshSystemHealth() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh PC Health")
                        }
                    }

                    val health = state.systemHealth
                    if (health == null) {
                        Text(
                            "Main Server (4001) offline or stats not loaded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "CPU: ${health.cpuPercent}%",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            progress = { (health.cpuPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "RAM: ${health.ramUsedGb} / ${health.ramTotalGb} GB (${health.ramPercent}%)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        LinearProgressIndicator(
                            progress = { (health.ramPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Power & Server Controls (Dynamic Start/Stop Toggle + Restart)
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Main Server (4001)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            color = (if (isServerOnline) Color(0xFF10B981) else Color(0xFFEF4444)).copy(alpha = 0.16f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = if (isServerOnline) "Running" else "Stopped",
                                color = if (isServerOnline) Color(0xFF10B981) else Color(0xFFEF4444),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = if (isServerOnline) {
                            "Main Server (4001) is running. Stop it while keeping Daemon (4000) & Direct Terminal online."
                        } else {
                            "Main Server (4001) is stopped. Tap Start Server to launch it via Daemon (4000)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            enabled = !state.sshBusy && (isServerOnline || isDaemonOnline),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isServerOnline) Color(0xFFDC2626) else Color(0xFF10B981)
                            ),
                            onClick = {
                                if (isServerOnline) {
                                    viewModel.runPowerAction("Stop Server", "stop")
                                } else {
                                    viewModel.startMainServerViaDaemon()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (isServerOnline) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (isServerOnline) "Stop Server" else "Start Server")
                        }

                        OutlinedButton(
                            enabled = !state.sshBusy && isServerOnline,
                            onClick = { viewModel.runPowerAction("Restart Server", "restart") }
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restart")
                        }
                    }
                }
            }
        }

        item {
            ActionCard(
                title = "Shutdown PC",
                description = "Powers off the host PC. Protected by a 2-step confirmation.",
                buttonLabel = "Shutdown PC",
                icon = Icons.Default.PowerSettingsNew,
                isDestructive = true,
                enabled = !state.sshBusy && isServerOnline,
                onClick = { shutdownStep = 1 }
            )
        }

        // Live Execution Output
        if (state.sshActionOutput.isNotBlank()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Output: ${state.lastSshActionTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = Color(0xFF0D1117),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SelectionContainer {
                                Text(
                                    text = state.sshActionOutput,
                                    color = Color(0xFFE6EDF3),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (shutdownStep == 1) {
        AlertDialog(
            onDismissRequest = { shutdownStep = 0 },
            title = { Text("Shutdown Host PC?") },
            text = { Text("This will power off ${profile?.name ?: "your PC"} immediately. Unsaved work may be lost.") },
            confirmButton = {
                TextButton(onClick = { shutdownStep = 2 }) {
                    Text("Continue", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { shutdownStep = 0 }) {
                    Text("Cancel")
                }
            }
        )
    } else if (shutdownStep == 2) {
        AlertDialog(
            onDismissRequest = { shutdownStep = 0 },
            title = { Text("Final Confirmation") },
            text = { Text("Shut down ${profile?.name ?: "your PC"} right now?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        shutdownStep = 0
                        viewModel.runPowerAction("Shutdown PC", "shutdown")
                    }
                ) {
                    Text("Yes, Shutdown Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { shutdownStep = 0 }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ActionCard(
    title: String,
    description: String,
    buttonLabel: String,
    icon: ImageVector,
    enabled: Boolean,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onClick,
                enabled = enabled,
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(buttonLabel)
            }
        }
    }
}
