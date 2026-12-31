package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    lines: List<String>,
    cloudServerUrl: String,
    onBack: () -> Unit,
    onRunCommand: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text("Cloud Terminal", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { onRunCommand("clear") }) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear terminal")
                    }
                }
            )
        }
    ) { padding ->
        TerminalPane(
            lines = lines,
            cloudServerUrl = cloudServerUrl,
            onRunCommand = onRunCommand,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun TerminalPane(
    lines: List<String>,
    cloudServerUrl: String,
    onRunCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var commandInput by remember { mutableStateOf("") }
    val history = remember { mutableStateListOf<String>() }
    var historyIndex by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val colors = LocalNexoraColors.current

    val submit: (String) -> Unit = { raw ->
        val cmd = raw.trim()
        if (cmd.isNotEmpty()) {
            history.add(cmd)
            if (history.size > 30) history.removeAt(0)
            historyIndex = -1
            onRunCommand(cmd)
            commandInput = ""
        }
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem(lines.lastIndex)
        }
    }

    val quickCommands = remember {
        listOf("help", "ls", "tree", "status", "pwd", "build-cmd", "pkg-cmd", "clear")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.terminalBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.terminalYellow.copy(alpha = 0.14f)
        ) {
            Text(
                text = if (cloudServerUrl.isBlank()) {
                    "Local console mode • Remote Linux WebSocket not configured"
                } else {
                    "Configured endpoint: $cloudServerUrl (connects via external host)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.terminalYellow,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(lines) { line ->
                val tint = when {
                    line.startsWith("$ ") -> colors.terminalCyan
                    line.contains("Execution blocked") || line.contains("Error") || line.contains("No such file") -> colors.terminalRed
                    line.contains("Connected") || line.contains("✓") -> colors.terminalGreen
                    else -> colors.terminalMuted
                }
                Text(
                    text = line,
                    fontFamily = MonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = tint
                )
            }
        }

        // Quick command chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickCommands.forEach { cmd ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = colors.terminalCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.terminalCyan.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { submit(cmd) }
                ) {
                    Text(
                        text = cmd,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.terminalCyan,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                placeholder = { Text("help, ls, cat file, touch file, clear", color = colors.terminalMuted) },
                prefix = { Text("$ ", color = colors.terminalGreen, fontFamily = MonoFontFamily) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit(commandInput) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.terminalGreen,
                    unfocusedTextColor = colors.terminalGreen,
                    focusedBorderColor = colors.terminalCyan,
                    unfocusedBorderColor = colors.terminalMuted.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("terminal_command_input")
            )
            IconButton(
                onClick = {
                    if (history.isNotEmpty()) {
                        historyIndex = if (historyIndex < 0) history.lastIndex else (historyIndex - 1).coerceAtLeast(0)
                        commandInput = history[historyIndex]
                    }
                },
                enabled = history.isNotEmpty()
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Previous command",
                    tint = colors.terminalMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = { submit(commandInput) },
                modifier = Modifier.testTag("terminal_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Run command",
                    tint = colors.terminalCyan
                )
            }
        }
    }
}
