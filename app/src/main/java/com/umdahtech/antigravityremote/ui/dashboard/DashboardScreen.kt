package com.umdahtech.antigravityremote.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umdahtech.antigravityremote.data.ThemeMode
import com.umdahtech.antigravityremote.ui.components.LiveScreenDialog

private enum class DashboardTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CHAT("IDE Chat", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    GIT("Git", Icons.Filled.Code, Icons.Outlined.Code),
    SYSTEM("System", Icons.Filled.Build, Icons.Outlined.Build),
    TERMINAL("Terminal", Icons.Filled.Terminal, Icons.Outlined.Terminal)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    themeMode: ThemeMode,
    onCycleTheme: () -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showLiveScreen by rememberSaveable { mutableStateOf(false) }
    val tabs = DashboardTab.entries
    val isImeVisible = WindowInsets.isImeVisible

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.profile?.name ?: "Antigravity Dashboard",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to PCs")
                    }
                },
                actions = {
                    IconButton(onClick = { showLiveScreen = true }) {
                        Icon(
                            imageVector = Icons.Default.ScreenshotMonitor,
                            contentDescription = "Live Screen"
                        )
                    }
                    IconButton(onClick = onCycleTheme) {
                        Icon(
                            imageVector = if (themeMode == ThemeMode.DARK) {
                                Icons.Default.LightMode
                            } else {
                                Icons.Default.DarkMode
                            },
                            contentDescription = if (themeMode == ThemeMode.DARK) {
                                "Switch to Light Mode"
                            } else {
                                "Switch to Dark Mode"
                            }
                        )
                    }
                }
            )
        },
        bottomBar = {
            if (!isImeVisible) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val selected = selectedTabIndex == index
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        Color.Transparent
                                    },
                                    label = "navPillBg"
                                )
                                val contentColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    label = "navContentColor"
                                )

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(pillBg)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) { selectedTabIndex = index }
                                        .padding(vertical = 7.dp)
                                ) {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                        tint = contentColor,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = tab.label,
                                        color = contentColor,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        when (tabs[selectedTabIndex]) {
            DashboardTab.CHAT -> IdeChatScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(padding)
            )
            DashboardTab.GIT -> GitScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(padding)
            )
            DashboardTab.SYSTEM -> SystemControlScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(padding)
            )
            DashboardTab.TERMINAL -> TerminalScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(padding)
            )
        }
    }

    if (showLiveScreen) {
        LiveScreenDialog(
            onFetchScreenshot = { viewModel.fetchLiveScreenshot() },
            onClickAt = { x, y -> viewModel.clickLiveScreen(x, y) },
            onScroll = { dir -> viewModel.scrollLiveScreen(dir) },
            onDismiss = { showLiveScreen = false }
        )
    }

    state.pendingSwitchFolderPath?.let { targetPath ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingFolderSwitch() },
            title = { Text("Unaccepted IDE Changes") },
            text = {
                Text(
                    "You have unaccepted changes in Antigravity IDE. " +
                        "Save/accept or reject them before switching to:\n$targetPath"
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.openFolderInAntigravity(targetPath, forceResolution = "save_accept") }
                ) {
                    Text("Save & Switch")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = { viewModel.openFolderInAntigravity(targetPath, forceResolution = "dont_save") }
                    ) {
                        Text("Don't Save", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = { viewModel.dismissPendingFolderSwitch() }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }
}
