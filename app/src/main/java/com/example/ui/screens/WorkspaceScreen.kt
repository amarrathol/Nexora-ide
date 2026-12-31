package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentMode
import com.example.data.AiModelRecord
import com.example.data.ChatMessage
import com.example.data.IdeProject
import com.example.data.PermissionMode
import com.example.data.ProjectFile
import com.example.data.WorkspaceTab
import com.example.ui.AiStreamState
import com.example.ui.components.AntigravityPromptComposer
import com.example.ui.components.EmptyPlaceholderCard
import com.example.ui.components.ModelSelectorSheet
import com.example.ui.components.PermissionSelectorSheet
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    activeProject: IdeProject?,
    selectedTab: WorkspaceTab,
    messages: List<ChatMessage>,
    files: List<ProjectFile>,
    models: List<AiModelRecord>,
    selectedModelId: String,
    selectedAgentMode: AgentMode,
    selectedPermission: PermissionMode,
    promptDraft: String,
    attachedFileName: String = "",
    aiStream: AiStreamState,
    terminalLines: List<String>,
    cloudServerUrl: String,
    onBack: () -> Unit,
    onSelectTab: (WorkspaceTab) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectAgentMode: (AgentMode) -> Unit,
    onSelectPermission: (PermissionMode) -> Unit,
    onPromptChange: (String) -> Unit,
    onClearAttachment: () -> Unit = {},
    onSendPrompt: () -> Unit,
    onStopPrompt: () -> Unit,
    onAttachClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onOpenFile: (ProjectFile) -> Unit,
    onCreateFile: (path: String, content: String, isDir: Boolean) -> Unit,
    onSaveMultipleFiles: (List<Pair<String, String>>) -> Unit = {},
    onRenameFile: (ProjectFile, String) -> Unit,
    onDeleteFile: (String) -> Unit,
    onRunTerminalCommand: (String) -> Unit,
    onOpenBuildManager: () -> Unit,
    onOpenPreview: () -> Unit,
    onGeneratePreviewPrompt: () -> Unit,
    onCopyMessageFeedback: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    var showModelSheet by remember { mutableStateOf(false) }
    var showPermissionSheet by remember { mutableStateOf(false) }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectFile?>(null) }
    var saveBlocksDialog by remember { mutableStateOf<List<Pair<String, String>>?>(null) }

    val selectedModelLabel = remember(models, selectedModelId) {
        models.firstOrNull { it.modelId == selectedModelId }?.displayName ?: "Auto Model"
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = activeProject?.name ?: "Nexora Agent",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeProject?.framework ?: "General Workspace",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenPreview,
                        modifier = Modifier.testTag("workspace_preview_button")
                    ) {
                        Icon(Icons.Rounded.Preview, contentDescription = "Live preview")
                    }
                    if (activeProject != null) {
                        IconButton(
                            onClick = onOpenBuildManager,
                            modifier = Modifier.testTag("workspace_build_button")
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = "Build manager")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab.ordinal) {
                WorkspaceTab.entries.forEach { tab ->
                    Tab(
                        selected = tab == selectedTab,
                        onClick = { onSelectTab(tab) },
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        modifier = Modifier.testTag("workspace_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (aiStream.isGenerating) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            when (selectedTab) {
                WorkspaceTab.AGENT -> {
                    // Agent Mode selector strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AgentMode.entries.forEach { mode ->
                            FilterChip(
                                selected = mode == selectedAgentMode,
                                onClick = { onSelectAgentMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    val listState = rememberLazyListState()
                    LaunchedEffect(messages.size, aiStream.streamingText.length) {
                        val totalItems = messages.size + if (aiStream.isGenerating) 1 else 0
                        if (totalItems > 0) {
                            listState.animateScrollToItem((totalItems - 1).coerceAtLeast(0))
                        }
                    }

                    val clipboard = LocalClipboardManager.current

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (messages.isEmpty() && !aiStream.isGenerating) {
                            item {
                                EmptyPlaceholderCard(
                                    title = "Nexora Coding Agent Ready",
                                    subtitle = "Pick a mode (Agent, Planning, Ask, Edit, Debug, Review, Build) and send your prompt below."
                                )
                            }
                        }

                        items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                            AgentMessageCard(
                                msg = msg,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    onCopyMessageFeedback("Message copied to clipboard.")
                                },
                                onSaveBlocks = { blocks ->
                                    saveBlocksDialog = blocks
                                }
                            )
                        }

                        if (aiStream.isGenerating) {
                            item(key = "streaming") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = aiStream.statusLabel.ifBlank { "Generating..." },
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        if (aiStream.streamingText.isNotBlank()) {
                                            Text(
                                                text = aiStream.streamingText,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!aiStream.errorMessage.isNullOrBlank()) {
                            item(key = "error") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = aiStream.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    AntigravityPromptComposer(
                        value = promptDraft,
                        onValueChange = onPromptChange,
                        placeholder = "Describe your next task...",
                        selectedModelLabel = selectedModelLabel,
                        selectedPermissionLabel = selectedPermission.label,
                        selectedMode = selectedAgentMode,
                        attachedFileName = attachedFileName,
                        isGenerating = aiStream.isGenerating,
                        onSend = onSendPrompt,
                        onStop = onStopPrompt,
                        onAttachClick = onAttachClick,
                        onClearAttachment = onClearAttachment,
                        onVoiceClick = onVoiceClick,
                        onModelClick = { showModelSheet = true },
                        onPermissionClick = { showPermissionSheet = true }
                    )
                }

                WorkspaceTab.FILES -> {
                    FileExplorerPane(
                        files = files,
                        onOpenFile = onOpenFile,
                        onAddFileClick = { showNewFileDialog = true },
                        onRenameFileClick = { renameTarget = it },
                        onDeleteFile = onDeleteFile
                    )
                }

                WorkspaceTab.TERMINAL -> {
                    TerminalPane(
                        lines = terminalLines,
                        cloudServerUrl = cloudServerUrl,
                        onRunCommand = onRunTerminalCommand,
                        modifier = Modifier.weight(1f)
                    )
                }

                WorkspaceTab.PREVIEW -> {
                    PreviewPane(
                        project = activeProject,
                        files = files,
                        onGeneratePreviewWithAgent = onGeneratePreviewPrompt,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showModelSheet) {
        ModelSelectorSheet(
            models = models,
            selectedModelId = selectedModelId,
            onSelect = onSelectModel,
            onDismiss = { showModelSheet = false }
        )
    }
    if (showPermissionSheet) {
        PermissionSelectorSheet(
            selected = selectedPermission,
            onSelect = onSelectPermission,
            onDismiss = { showPermissionSheet = false }
        )
    }
    if (showNewFileDialog) {
        NewFileDialog(
            onCreate = { path, isDir ->
                onCreateFile(path, if (isDir) "" else "// Created in Nexora IDE\n", isDir)
                showNewFileDialog = false
            },
            onDismiss = { showNewFileDialog = false }
        )
    }
    renameTarget?.let { target ->
        var updatedPath by remember(target.id) { mutableStateOf(target.path) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename File") },
            text = {
                OutlinedTextField(
                    value = updatedPath,
                    onValueChange = { updatedPath = it },
                    label = { Text("Relative Path") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameFile(target, updatedPath)
                        renameTarget = null
                    },
                    enabled = updatedPath.isNotBlank()
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }
    saveBlocksDialog?.let { blocks ->
        SaveCodeBlocksDialog(
            blocks = blocks,
            onSave = { selected ->
                if (selected.size == 1) {
                    onCreateFile(selected.first().first, selected.first().second, false)
                } else if (selected.isNotEmpty()) {
                    onSaveMultipleFiles(selected)
                }
                saveBlocksDialog = null
            },
            onDismiss = { saveBlocksDialog = null }
        )
    }
}

private fun detectFilePathHint(code: String): String? {
    val firstLine = code.lineSequence().firstOrNull()?.trim().orEmpty()
    val patterns = listOf(
        Regex("^//\\s*(?:file:\\s*)?([A-Za-z0-9_./-]+\\.[A-Za-z0-9]+)\\s*$", RegexOption.IGNORE_CASE),
        Regex("^#\\s*(?:file:\\s*)?([A-Za-z0-9_./-]+\\.[A-Za-z0-9]+)\\s*$", RegexOption.IGNORE_CASE),
        Regex("^<!--\\s*(?:file:\\s*)?([A-Za-z0-9_./-]+\\.[A-Za-z0-9]+)\\s*-->$", RegexOption.IGNORE_CASE),
        Regex("^/\\*\\s*(?:file:\\s*)?([A-Za-z0-9_./-]+\\.[A-Za-z0-9]+)\\s*\\*/$", RegexOption.IGNORE_CASE)
    )
    for (p in patterns) {
        val m = p.matchEntire(firstLine)
        if (m != null) {
            val candidate = m.groupValues[1].trimStart('/')
            if (!candidate.contains("..")) return candidate
        }
    }
    return null
}

private fun defaultFileNameForLang(lang: String): String = when (lang) {
    "html", "htm" -> "index.html"
    "css" -> "styles.css"
    "js", "javascript" -> "app.js"
    "ts", "typescript" -> "src/index.ts"
    "tsx" -> "src/App.tsx"
    "jsx" -> "src/App.jsx"
    "kt", "kotlin" -> "Main.kt"
    "java" -> "Main.java"
    "py", "python" -> "main.py"
    "dart" -> "lib/main.dart"
    "json" -> "package.json"
    "xml" -> "layout.xml"
    "md", "markdown" -> "README.md"
    else -> "snippet.txt"
}

private fun extractAllCodeBlocks(markdown: String): List<Pair<String, String>> {
    val regex = Regex("```([a-zA-Z0-9_+.-]*)\\s*\\n([\\s\\S]*?)```")
    val usedNames = mutableSetOf<String>()
    val results = mutableListOf<Pair<String, String>>()
    regex.findAll(markdown).forEach { match ->
        val lang = match.groupValues[1].lowercase().trim()
        val code = match.groupValues[2].trimEnd()
        if (code.isBlank()) return@forEach
        val base = detectFilePathHint(code) ?: defaultFileNameForLang(lang)
        var unique = base
        var suffix = 2
        while (!usedNames.add(unique.lowercase())) {
            val dot = base.lastIndexOf('.')
            unique = if (dot > 0) "${base.substring(0, dot)}_$suffix${base.substring(dot)}" else "${base}_$suffix"
            suffix++
        }
        results.add(unique to code)
    }
    return results
}

@Composable
private fun SaveCodeBlocksDialog(
    blocks: List<Pair<String, String>>,
    onSave: (List<Pair<String, String>>) -> Unit,
    onDismiss: () -> Unit
) {
    var paths by remember(blocks) { mutableStateOf(blocks.map { it.first }) }
    var checked by remember(blocks) { mutableStateOf(List(blocks.size) { true }) }
    val selectedCount = checked.count { it }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (blocks.size == 1) "Save AI Code to File"
                else "Save ${blocks.size} Generated Files"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_code_blocks_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (blocks.size == 1) {
                        "Edit the relative path and save (${blocks.first().second.lines().size} lines)."
                    } else {
                        "Choose which code blocks to save into your project workspace."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                blocks.forEachIndexed { idx, (_, code) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (blocks.size > 1) {
                            Checkbox(
                                checked = checked[idx],
                                onCheckedChange = { isChecked ->
                                    checked = checked.toMutableList().apply { set(idx, isChecked) }
                                }
                            )
                        }
                        OutlinedTextField(
                            value = paths[idx],
                            onValueChange = { next ->
                                paths = paths.toMutableList().apply { set(idx, next) }
                            },
                            label = { Text("${code.lines().size} lines") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val toSave = blocks.mapIndexedNotNull { idx, (_, code) ->
                        val p = paths[idx].trim().trimStart('/')
                        if (checked[idx] && p.isNotEmpty()) p to code else null
                    }
                    onSave(toSave)
                },
                enabled = selectedCount > 0 && blocks.indices.any { checked[it] && paths[it].isNotBlank() }
            ) {
                Text(if (selectedCount <= 1) "Save File" else "Save ($selectedCount)")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AgentMessageCard(
    msg: ChatMessage,
    onCopy: () -> Unit,
    onSaveBlocks: (List<Pair<String, String>>) -> Unit
) {
    val isUser = msg.senderRole == "USER"
    val nexoraColors = LocalNexoraColors.current
    val extractedBlocks = remember(msg.content, isUser) {
        if (isUser) emptyList() else extractAllCodeBlocks(msg.content)
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
            border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(if (isUser) 0.88f else 1f)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Nexora Agent",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = msg.mode,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (msg.planSteps.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Implementation Plan",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            msg.planSteps.forEach { step ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = nexoraColors.success,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = step,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = msg.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )

                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelMedium)
                        }
                        if (extractedBlocks.isNotEmpty()) {
                            TextButton(
                                onClick = { onSaveBlocks(extractedBlocks) },
                                modifier = Modifier.testTag("save_ai_code_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (extractedBlocks.size == 1) "Save File"
                                    else "Save Files (${extractedBlocks.size})",
                                    style = MaterialTheme.typography.labelMedium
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
private fun FileExplorerPane(
    files: List<ProjectFile>,
    onOpenFile: (ProjectFile) -> Unit,
    onAddFileClick: () -> Unit,
    onRenameFileClick: (ProjectFile) -> Unit,
    onDeleteFile: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(files, searchQuery) {
        if (searchQuery.isBlank()) files
        else files.filter { it.path.contains(searchQuery, ignoreCase = true) }
    }
    val nexoraColors = LocalNexoraColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search files...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onAddFileClick)
                    .testTag("add_file_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, contentDescription = "New file", tint = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyPlaceholderCard(
                title = "No project files yet",
                subtitle = "Create a file manually or ask the AI Agent to generate your project scaffold.",
                ctaLabel = "New File",
                onCtaClick = onAddFileClick
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.id.ifBlank { it.path } }) { file ->
                    val badgeColor = when (file.gitStatus) {
                        "ADDED" -> nexoraColors.success
                        "MODIFIED" -> nexoraColors.warning
                        "DELETED" -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = !file.directory) { onOpenFile(file) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (file.directory) Icons.Rounded.Folder else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (file.directory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = file.path,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = file.gitStatus.take(1),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = badgeColor,
                                modifier = Modifier
                                    .background(badgeColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            IconButton(onClick = { onRenameFileClick(file) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Rename file",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteFile(file.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete file",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun NewFileDialog(
    onCreate: (path: String, isDir: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var path by remember { mutableStateOf("") }
    var isDir by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create File or Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text("Relative Path") },
                    placeholder = { Text("src/App.tsx or index.html") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !isDir, onClick = { isDir = false }, label = { Text("File") })
                    FilterChip(selected = isDir, onClick = { isDir = true }, label = { Text("Folder") })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (path.isNotBlank()) onCreate(path.trim(), isDir) },
                enabled = path.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
