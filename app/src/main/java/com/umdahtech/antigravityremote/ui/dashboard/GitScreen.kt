package com.umdahtech.antigravityremote.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umdahtech.antigravityremote.ui.components.FolderBrowserSheet

private data class GitQuickChip(
    val command: String,
    val prefillOnly: Boolean = false
)

private val GIT_QUICK_CHIPS = listOf(
    GitQuickChip("git status"),
    GitQuickChip("git pull"),
    GitQuickChip("git add ."),
    GitQuickChip("git commit -m \"\"", prefillOnly = true),
    GitQuickChip("git push"),
    GitQuickChip("git diff"),
    GitQuickChip("git log -n 5 --oneline")
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GitScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    var gitCmdInput by remember { mutableStateOf("") }
    val consoleListState = rememberLazyListState()

    LaunchedEffect(state.gitConsoleLines.size) {
        if (state.gitConsoleLines.isNotEmpty()) {
            consoleListState.animateScrollToItem(state.gitConsoleLines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Top PC Folder Browser Workspace Bar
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
                IconButton(
                    onClick = { viewModel.refreshWorkspace() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh Git Status",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Diff Overlay View when user taps a changed file or "View Diff"
        if (state.gitDiff != null) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Diff: ${state.selectedDiffFile ?: "All Changes"}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace
                    )
                    IconButton(onClick = { viewModel.closeGitDiff() }) {
                        Icon(Icons.Default.Close, contentDescription = "Close Diff")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SyntaxHighlightedDiffViewer(
                    diffText = state.gitDiff.orEmpty(),
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            // Middle Section: Branch, Changed Files & Commit Status
            val git = state.gitStatus
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = if (git?.isGitRepo == true) {
                                    "Branch: ${git.branch}"
                                } else {
                                    "Not a Git repository"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val count = git?.files?.size ?: 0
                            Text(
                                text = when {
                                    git?.isGitRepo != true -> "Select a Git folder above to inspect changes."
                                    count == 0 -> "Working tree clean"
                                    else -> "$count changed file(s) — tap a file to view diff"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (git?.isGitRepo == true) {
                            OutlinedButton(
                                onClick = { viewModel.loadGitDiff("") },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("Full Diff", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (git?.isGitRepo == true && git.files.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(git.files) { file ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.loadGitDiff(file.path) }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = file.status,
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = file.path,
                                            fontFamily = FontFamily.Monospace,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (git?.isGitRepo == true) "No uncommitted changes." else "No Git repository detected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Bottom Section: Dedicated Git Command Console
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f)
                    .background(Color(0xFF0D1117))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF161B22))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Git Console",
                        color = Color(0xFF3FB950),
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    IconButton(
                        onClick = { viewModel.clearGitConsole() },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear Git Console",
                            tint = Color(0xFF8B949E),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF161B22)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(GIT_QUICK_CHIPS, key = { it.command }) { chip ->
                        Surface(
                            color = Color(0xFF0D1117),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, Color(0xFF30363D)),
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    if (chip.prefillOnly) {
                                        gitCmdInput = chip.command
                                    } else {
                                        viewModel.runGitConsoleCommand(chip.command)
                                    }
                                },
                                onLongClick = {
                                    gitCmdInput = chip.command
                                }
                            )
                        ) {
                            Text(
                                text = chip.command,
                                color = Color(0xFF3FB950),
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFF30363D))

                LazyColumn(
                    state = consoleListState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(state.gitConsoleLines, key = { it.id }) { line ->
                        val textColor = when {
                            line.isError -> Color(0xFFFF7B72)
                            line.isCommand -> Color(0xFF58A6FF)
                            else -> Color(0xFFE6EDF3)
                        }
                        SelectionContainer {
                            Text(
                                text = line.text,
                                color = textColor,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (line.isCommand) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Manual Git command input box + Send
                Surface(
                    color = Color(0xFF161B22),
                    border = BorderStroke(1.dp, Color(0xFF30363D)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = gitCmdInput,
                            onValueChange = { gitCmdInput = it },
                            placeholder = {
                                Text(
                                    "Enter git command...",
                                    fontFamily = FontFamily.Monospace,
                                    color = Color(0xFF8B949E)
                                )
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color(0xFFE6EDF3),
                                unfocusedTextColor = Color(0xFFE6EDF3),
                                cursorColor = Color(0xFF3FB950),
                                focusedBorderColor = Color(0xFF3FB950),
                                unfocusedBorderColor = Color(0xFF30363D),
                                focusedContainerColor = Color(0xFF0D1117),
                                unfocusedContainerColor = Color(0xFF0D1117)
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val cmd = gitCmdInput
                                    if (cmd.isNotBlank()) {
                                        gitCmdInput = ""
                                        viewModel.runGitConsoleCommand(cmd)
                                    }
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )

                        FilledIconButton(
                            enabled = !state.isRunningGitCmd,
                            onClick = {
                                val cmd = gitCmdInput
                                if (cmd.isNotBlank()) {
                                    gitCmdInput = ""
                                    viewModel.runGitConsoleCommand(cmd)
                                }
                            }
                        ) {
                            if (state.isRunningGitCmd) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Run Git Command")
                            }
                        }
                    }
                }
            }
        }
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

@Composable
private fun SyntaxHighlightedDiffViewer(
    diffText: String,
    modifier: Modifier = Modifier
) {
    val lines = remember(diffText) { diffText.lines() }
    val hScroll = rememberScrollState()

    Surface(
        color = Color(0xFF0D1117),
        modifier = modifier
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(lines.size) { index ->
                val line = lines[index]
                val isFileHeader = line.startsWith("diff --git") ||
                    line.startsWith("index ") ||
                    line.startsWith("+++ ") ||
                    line.startsWith("--- ")
                val isHunkHeader = line.startsWith("@@")
                val isAdded = line.startsWith("+") && !line.startsWith("+++")
                val isRemoved = line.startsWith("-") && !line.startsWith("---")

                val bgColor = when {
                    isAdded -> Color(0xFF2EA043).copy(alpha = 0.18f)
                    isRemoved -> Color(0xFFF85149).copy(alpha = 0.18f)
                    isHunkHeader -> Color(0xFF58A6FF).copy(alpha = 0.12f)
                    else -> Color.Transparent
                }
                val fgColor = when {
                    isAdded -> Color(0xFF3FB950)
                    isRemoved -> Color(0xFFFF7B72)
                    isHunkHeader -> Color(0xFF58A6FF)
                    isFileHeader -> Color(0xFF8B949E)
                    else -> Color(0xFFE6EDF3)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bgColor)
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}".padStart(4),
                        color = Color(0xFF6E7681),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.width(38.dp)
                    )
                    SelectionContainer {
                        Text(
                            text = line.ifEmpty { " " },
                            color = fgColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = if (isFileHeader || isHunkHeader) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}
