package com.umdahtech.antigravityremote.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umdahtech.antigravityremote.BuildConfig
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupGuideScreen(onBack: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun copyText(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        scope.launch {
            snackbarHostState.showSnackbar("Copied $label")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Setup Guide (A–Z)", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GuideSectionCard(
                    step = "Overview",
                    title = "How Antigravity Remote Works",
                    icon = Icons.Default.Computer,
                    body = "Antigravity Remote connects your Android phone directly to your PC's Antigravity IDE over HTTPS and WebSocket. " +
                        "A lightweight background Daemon (Port 4000) stays alive to stream the Direct Terminal and start or stop the Main Server (Port 4001), " +
                        "which bridges IDE chat, models, workspace files, Git, and Live Screen over Cloudflare Tunnel, Tailscale, or local LAN."
                )
            }

            item {
                GuideSectionCard(
                    step = "Step 1",
                    title = "Install & Start the CLI on Your PC",
                    icon = Icons.Default.Terminal,
                    body = "On your Windows, macOS, or Linux PC (with Node.js 18+ and Antigravity IDE installed), first install the CLI globally and then launch the server with Cloudflare Tunnel:"
                ) {
                    CopyableCommandBox(
                        label = "Install npm package",
                        command = "npm install -g antigravity-remote-cli",
                        onCopy = { copyText("install command", "npm install -g antigravity-remote-cli") }
                    )
                    CopyableCommandBox(
                        label = "Start tunnel server",
                        command = "ag-remote start",
                        onCopy = { copyText("start command", "ag-remote start") }
                    )
                }
            }

            item {
                GuideSectionCard(
                    step = "Step 2",
                    title = "Pair Your Phone with [QR 1] + OTP",
                    icon = Icons.Default.QrCodeScanner,
                    body = "On the Home screen, tap 'Scan PC QR Code' and point your camera at [QR 1] in your PC terminal. " +
                        "With CLI v1.3.0+, the app asks for the 6-digit One-Time Code shown in your PC terminal (valid for 120s) and issues a dedicated per-device token saved in EncryptedSharedPreferences. " +
                        "The app automatically picks the best reachable endpoint (Cloudflare Tunnel -> Tailscale Funnel -> Local LAN -> Tailscale IP) and syncs updates via encrypted Nostr relays. " +
                        "If you prefer manual entry, tap 'Add PC Manually' and enter your PC Name, Server URL, and API Key."
                )
            }

            item {
                GuideSectionCard(
                    step = "Step 3",
                    title = "IDE Chat & Live Screen",
                    icon = Icons.Default.ScreenshotMonitor,
                    body = "Use IDE Chat to stream live Antigravity replies, switch PC folders from the top workspace bar, attach images or code files, choose models and thinking levels (High, Medium, Low), dictate with Voice Input, or enable 'Alert' for push notifications with sound when a task finishes. " +
                        "Tap the monitor icon in the top-right bar to open Live Screen with landscape rotation, pinch-to-zoom, and remote tap/scroll."
                )
            }

            item {
                GuideSectionCard(
                    step = "Step 4",
                    title = "Git, System & Direct Terminal",
                    icon = Icons.Default.Code,
                    body = "Use the Git tab to browse PC folders, inspect branch and changed files, view syntax-highlighted diffs, and run quick Git commands. " +
                        "Use the System tab to monitor CPU/RAM, check real-time Daemon (4000) and Main Server (4001) status, and toggle Stop/Start Server. " +
                        "Use the Terminal tab to execute commands directly in your active PC folder via the Daemon shell."
                )
            }

            item {
                GuideSectionCard(
                    step = "Tips",
                    title = "Quick Troubleshooting",
                    icon = Icons.Default.Build,
                    body = "If Main Server (4001) is stopped, the Daemon (4000) keeps Terminal and System controls online so you can tap 'Start Server' anytime. " +
                        "If Cloudflare Quick Tunnel is rate-limited or unavailable, `ag-remote` automatically falls back to Tailscale Funnel and then Local LAN. " +
                        "Run `ag-remote code` anytime in Terminal to generate a fresh 6-digit pairing code, and rename any paired PC using the pencil icon on its Home card."
                )
            }

            // Final Links Card
            item {
                GuideSectionCard(
                    step = "Resources",
                    title = "Official Package & Source Links",
                    icon = Icons.Default.Link,
                    body = "Access the published npm package or inspect the source code and documentation on GitHub:"
                ) {
                    LinkRow(
                        label = "npm Package",
                        url = "https://www.npmjs.com/package/antigravity-remote-cli",
                        onOpen = { uriHandler.openUri("https://www.npmjs.com/package/antigravity-remote-cli") },
                        onCopy = { copyText("npm URL", "https://www.npmjs.com/package/antigravity-remote-cli") }
                    )
                    LinkRow(
                        label = "GitHub Repository",
                        url = "https://github.com/MD-ELIUS/antigravity-remote-cli",
                        onOpen = { uriHandler.openUri("https://github.com/MD-ELIUS/antigravity-remote-cli") },
                        onCopy = { copyText("GitHub URL", "https://github.com/MD-ELIUS/antigravity-remote-cli") }
                    )
                }
            }

            item {
                Text(
                    text = "Antigravity Remote · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun GuideSectionCard(
    step: String,
    title: String,
    icon: ImageVector,
    body: String,
    extraContent: (@Composable () -> Unit)? = null
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Row 1: Centered section label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = step,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Row 2: Centered headline
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Row 3: Left-started justified body
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Justify,
                modifier = Modifier.fillMaxWidth()
            )

            extraContent?.invoke()
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun CopyableCommandBox(
    label: String,
    command: String,
    onCopy: () -> Unit
) {
    Surface(
        color = Color(0xFF0D1117),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFF30363D)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161B22))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    color = Color(0xFF8B949E),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copy $label",
                        tint = Color(0xFF58A6FF),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Text(
                text = command,
                color = Color(0xFFE6EDF3),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun LinkRow(
    label: String,
    url: String,
    onOpen: () -> Unit,
    onCopy: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = "Copy $label",
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onOpen,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open $label",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
