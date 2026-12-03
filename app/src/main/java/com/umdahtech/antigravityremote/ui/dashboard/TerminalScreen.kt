package com.umdahtech.antigravityremote.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.umdahtech.antigravityremote.ui.components.FolderBrowserSheet

private val CLI_QUICK_CHIPS = listOf(
    "ag-remote status",
    "ag-remote code",
    "ag-remote start",
    "ag-remote tunnel",
    "ag-remote funnel",
    "ag-remote lan",
    "ag-remote restart-daemon",
    "ag-remote stop --all"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TerminalScreen(
    viewModel: DashboardViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember(state.commandHistory.size) { mutableIntStateOf(state.commandHistory.size) }

    val listState = rememberLazyListState()
    LaunchedEffect(state.terminalLines.size) {
        if (state.terminalLines.isNotEmpty()) {
            listState.animateScrollToItem(state.terminalLines.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .background(Color(0xFF0D1117))
    ) {
        // Clickable PC Folder Browser Workspace Bar + Ctrl+C Interrupt + Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B22))
                .clickable { viewModel.openFolderBrowser() }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = "Browse PC Folders",
                tint = Color(0xFF58A6FF),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = state.activeCwd.ifBlank { "Select PC workspace folder..." },
                color = Color(0xFFE6EDF3),
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = Color(0xFF8B949E),
                modifier = Modifier.size(14.dp)
            )

            // Ctrl+C Interrupt Pill
            Surface(
                color = Color(0xFF3D171A),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, Color(0xFFF85149)),
                modifier = Modifier.clickable { viewModel.interruptTerminal() }
            ) {
                Text(
                    text = "Ctrl+C",
                    color = Color(0xFFFF7B72),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            IconButton(
                onClick = { viewModel.clearTerminal() },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.DeleteSweep,
                    contentDescription = "Clear terminal",
                    tint = Color(0xFF8B949E),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(color = Color(0xFF30363D))

        // Horizontally Scrollable CLI Quick Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B22)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(CLI_QUICK_CHIPS, key = { it }) { command ->
                Surface(
                    color = Color(0xFF0D1117),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFF30363D)),
                    modifier = Modifier.combinedClickable(
                        onClick = { viewModel.runTerminalCommand(command) },
                        onLongClick = { commandInput = command }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CLI",
                            color = Color(0xFF58A6FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = command,
                            color = Color(0xFFE6EDF3),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = Color(0xFF30363D))

        // Monospace console output
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(state.terminalLines, key = { it.id }) { line ->
                val textColor = when {
                    line.isError -> Color(0xFFFF7B72)
                    line.isCommand -> Color(0xFF58A6FF)
                    else -> Color(0xFFE6EDF3)
                }
                SelectionContainer {
                    Text(
                        text = linkifyTerminalLine(line.text),
                        color = textColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (line.isCommand) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }

        // Command input bar with history up/down arrows
        Surface(
            color = Color(0xFF161B22),
            border = BorderStroke(1.dp, Color(0xFF30363D)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    enabled = state.commandHistory.isNotEmpty() && historyCursor > 0,
                    onClick = {
                        if (historyCursor > 0) {
                            historyCursor--
                            commandInput = state.commandHistory[historyCursor]
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        contentDescription = "Previous command",
                        tint = Color(0xFF8B949E),
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    enabled = state.commandHistory.isNotEmpty() && historyCursor < state.commandHistory.size,
                    onClick = {
                        if (historyCursor < state.commandHistory.lastIndex) {
                            historyCursor++
                            commandInput = state.commandHistory[historyCursor]
                        } else {
                            historyCursor = state.commandHistory.size
                            commandInput = ""
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.ArrowDownward,
                        contentDescription = "Next command",
                        tint = Color(0xFF8B949E),
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            "Enter command...",
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF8B949E)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color(0xFFE6EDF3),
                        unfocusedTextColor = Color(0xFFE6EDF3),
                        cursorColor = Color(0xFF58A6FF),
                        focusedBorderColor = Color(0xFF58A6FF),
                        unfocusedBorderColor = Color(0xFF30363D),
                        focusedContainerColor = Color(0xFF0D1117),
                        unfocusedContainerColor = Color(0xFF0D1117)
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            val cmd = commandInput
                            if (cmd.isNotBlank()) {
                                commandInput = ""
                                viewModel.runTerminalCommand(cmd)
                            }
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )

                FilledIconButton(
                    enabled = !state.isRunningTerminalCmd,
                    onClick = {
                        val cmd = commandInput
                        if (cmd.isNotBlank()) {
                            commandInput = ""
                            viewModel.runTerminalCommand(cmd)
                        }
                    }
                ) {
                    if (state.isRunningTerminalCmd) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Run Command")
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

private val TERMINAL_URL_REGEX = Regex("""https?://[^\s<>"'`\])]+""")

private fun linkifyTerminalLine(text: String) = buildAnnotatedString {
    var cursor = 0
    for (match in TERMINAL_URL_REGEX.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val url = match.value.trimEnd('.', ',', ';')
        withLink(
            LinkAnnotation.Url(
                url = url,
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = Color(0xFF39C5CF),
                        textDecoration = TextDecoration.Underline,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            )
        ) {
            append(url)
        }
        cursor = match.range.first + url.length
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
