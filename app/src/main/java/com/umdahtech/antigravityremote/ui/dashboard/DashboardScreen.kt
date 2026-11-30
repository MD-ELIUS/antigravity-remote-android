package com.umdahtech.antigravityremote.ui.dashboard

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.umdahtech.antigravityremote.data.ThemeMode
import com.umdahtech.antigravityremote.ui.components.LiveScreenDialog

private enum class DashboardTab(val label: String, val icon: ImageVector) {
    CHAT("IDE Chat", Icons.AutoMirrored.Filled.Chat),
    GIT("Git", Icons.Default.Code),
    SYSTEM("System", Icons.Default.Build),
    TERMINAL("Terminal", Icons.Default.Terminal)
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
                NavigationBar {
                    tabs.forEachIndexed { index, tab ->
                        NavigationBarItem(
                            selected = selectedTabIndex == index,
                            onClick = { selectedTabIndex = index },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, maxLines = 1) }
                        )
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
}
