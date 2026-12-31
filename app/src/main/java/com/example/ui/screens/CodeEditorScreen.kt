package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ProjectFile
import com.example.ui.components.EmptyPlaceholderCard
import com.example.ui.components.highlightCode
import com.example.ui.theme.LocalNexoraColors
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CodeEditorScreen(
    files: List<ProjectFile>,
    openFileIds: List<String>,
    activeFileId: String?,
    defaultFontSize: Int = 13,
    tabSize: Int = 4,
    autoSaveEnabled: Boolean = true,
    onBack: () -> Unit,
    onSelectTab: (ProjectFile) -> Unit,
    onCloseTab: (String) -> Unit,
    onSaveFile: (filePath: String, content: String, existingId: String?) -> Unit,
    onOpenWorkspaceFiles: () -> Unit,
    onOpenPreview: () -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    val editableFiles = remember(files) { files.filterNot { it.directory } }
    val activeFile = files.firstOrNull { it.id == activeFileId }
        ?: editableFiles.firstOrNull()

    var editorText by remember(activeFile?.id) { mutableStateOf(activeFile?.content ?: "") }
    var lastSavedContent by remember(activeFile?.id) { mutableStateOf(activeFile?.content ?: "") }
    val undoStack = remember(activeFile?.id) { mutableStateListOf<String>() }
    val redoStack = remember(activeFile?.id) { mutableStateListOf<String>() }

    // Keep editor synced only if external content updates and buffer is clean
    LaunchedEffect(activeFile?.content) {
        val incoming = activeFile?.content ?: return@LaunchedEffect
        if (editorText == lastSavedContent && incoming != lastSavedContent) {
            editorText = incoming
            lastSavedContent = incoming
        }
    }

    val isDirty = activeFile != null && editorText != lastSavedContent
    val isHtml = activeFile?.name?.endsWith(".html", ignoreCase = true) == true ||
        activeFile?.language == "html"

    val latestText by rememberUpdatedState(editorText)
    val latestSaved by rememberUpdatedState(lastSavedContent)
    val latestFile by rememberUpdatedState(activeFile)
    val latestAutoSave by rememberUpdatedState(autoSaveEnabled)
    val latestOnSave by rememberUpdatedState(onSaveFile)

    val flushPendingSave: () -> Unit = {
        val file = latestFile
        if (file != null && latestAutoSave && latestText != latestSaved) {
            latestOnSave(file.path, latestText, file.id)
            lastSavedContent = latestText
        }
    }

    DisposableEffect(activeFile?.id) {
        onDispose {
            val file = latestFile
            if (file != null && latestAutoSave && latestText != latestSaved) {
                latestOnSave(file.path, latestText, file.id)
            }
        }
    }

    BackHandler {
        flushPendingSave()
        onBack()
    }

    // Debounced auto-save when enabled in Settings
    LaunchedEffect(activeFile?.id, editorText, autoSaveEnabled) {
        val file = activeFile ?: return@LaunchedEffect
        if (autoSaveEnabled && editorText != lastSavedContent) {
            delay(1600L)
            onSaveFile(file.path, editorText, file.id)
            lastSavedContent = editorText
        }
    }

    var fontSizeSp by remember(defaultFontSize) { mutableIntStateOf(defaultFontSize.coerceIn(10, 24)) }
    var highlightPreview by remember { mutableStateOf(false) }
    var showFindBar by remember { mutableStateOf(false) }
    var showFileSwitcher by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }

    val nexoraColors = LocalNexoraColors.current
    val lineCount = remember(editorText) { editorText.count { it == '\n' } + 1 }
    val matchCount = remember(editorText, findQuery) {
        if (findQuery.isBlank()) 0
        else Regex.escape(findQuery).toRegex(RegexOption.IGNORE_CASE).findAll(editorText).count()
    }

    val applyChange: (String) -> Unit = { next ->
        if (next != editorText) {
            undoStack.add(editorText)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
            editorText = next
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(activeFile?.name ?: "Code Editor", style = MaterialTheme.typography.titleMedium)
                            if (isDirty) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Text(
                            text = if (activeFile != null) {
                                val status = if (isDirty) "unsaved" else if (autoSaveEnabled) "auto-save" else "saved"
                                "${activeFile.language} • $lineCount lines • $status"
                            } else "No file open",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        flushPendingSave()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (editableFiles.isNotEmpty()) {
                        Box {
                            IconButton(
                                onClick = { showFileSwitcher = true },
                                modifier = Modifier.testTag("editor_file_switcher_button")
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Switch file")
                            }
                            DropdownMenu(
                                expanded = showFileSwitcher,
                                onDismissRequest = { showFileSwitcher = false }
                            ) {
                                editableFiles.forEach { file ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = file.path,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (file.id == activeFile?.id) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            showFileSwitcher = false
                                            flushPendingSave()
                                            onSelectTab(file)
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (isHtml) {
                        IconButton(
                            onClick = {
                                activeFile?.let {
                                    if (isDirty) {
                                        onSaveFile(it.path, editorText, it.id)
                                        lastSavedContent = editorText
                                    }
                                }
                                onOpenPreview()
                            },
                            modifier = Modifier.testTag("editor_preview_button")
                        ) {
                            Icon(Icons.Rounded.Preview, contentDescription = "Open in Live Preview")
                        }
                    }
                    IconButton(onClick = { showFindBar = !showFindBar }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Find and Replace")
                    }
                    IconButton(onClick = { highlightPreview = !highlightPreview }) {
                        Icon(
                            imageVector = if (highlightPreview) Icons.Rounded.Edit else Icons.Rounded.Code,
                            contentDescription = if (highlightPreview) "Switch to edit mode" else "Syntax preview"
                        )
                    }
                    IconButton(
                        onClick = {
                            activeFile?.let {
                                onSaveFile(it.path, editorText, it.id)
                                lastSavedContent = editorText
                            }
                        },
                        enabled = activeFile != null,
                        modifier = Modifier.testTag("save_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Save file",
                            tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .background(nexoraColors.editorBackground)
        ) {
            // Multiple File Tabs
            val tabFiles = openFileIds.mapNotNull { id -> files.firstOrNull { it.id == id } }
            if (tabFiles.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(nexoraColors.editorGutter)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tabFiles.forEach { file ->
                        val active = file.id == activeFile?.id
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    flushPendingSave()
                                    onSelectTab(file)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (active && isDirty) "• ${file.name}" else file.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { onCloseTab(file.id) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Close tab",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showFindBar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { findQuery = it },
                            placeholder = { Text("Find text...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$matchCount",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = { replaceQuery = it },
                            placeholder = { Text("Replace with...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (findQuery.isNotEmpty()) {
                                    val regex = Regex.escape(findQuery).toRegex(RegexOption.IGNORE_CASE)
                                    applyChange(regex.replaceFirst(editorText, Regex.escapeReplacement(replaceQuery)))
                                }
                            },
                            enabled = findQuery.isNotEmpty() && matchCount > 0
                        ) { Text("Replace") }
                        TextButton(
                            onClick = {
                                if (findQuery.isNotEmpty()) {
                                    val regex = Regex.escape(findQuery).toRegex(RegexOption.IGNORE_CASE)
                                    applyChange(regex.replace(editorText, Regex.escapeReplacement(replaceQuery)))
                                }
                            },
                            enabled = findQuery.isNotEmpty() && matchCount > 0
                        ) { Text("All") }
                    }
                }
            }

            // Editor toolbar: Undo / Redo / Copy / Font size
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(nexoraColors.editorGutter)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack.add(editorText)
                                editorText = undoStack.removeAt(undoStack.lastIndex)
                            }
                        },
                        enabled = undoStack.isNotEmpty() && !highlightPreview
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack.add(editorText)
                                editorText = redoStack.removeAt(redoStack.lastIndex)
                            }
                        },
                        enabled = redoStack.isNotEmpty() && !highlightPreview
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(editorText))
                            onCopyFeedback("Code copied to clipboard.")
                        },
                        enabled = editorText.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy all code", modifier = Modifier.size(18.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) }) {
                        Icon(Icons.Rounded.TextDecrease, contentDescription = "Decrease font", modifier = Modifier.size(18.dp))
                    }
                    Text("${fontSizeSp}sp", style = MaterialTheme.typography.labelSmall)
                    IconButton(onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(24) }) {
                        Icon(Icons.Rounded.TextIncrease, contentDescription = "Increase font", modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (activeFile == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyPlaceholderCard(
                        title = "No file selected",
                        subtitle = "Open a project in the Workspace and pick any source file to start editing.",
                        ctaLabel = "Open Files",
                        onCtaClick = onOpenWorkspaceFiles
                    )
                }
            } else {
                val verticalScroll = rememberScrollState()
                val horizontalScroll = rememberScrollState()
                val lineHeightSp = (fontSizeSp * 1.5f).sp
                val codeStyle = TextStyle(
                    fontFamily = MonoFontFamily,
                    fontSize = fontSizeSp.sp,
                    lineHeight = lineHeightSp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(verticalScroll)
                        .padding(vertical = 10.dp)
                ) {
                    // Line Numbers Gutter
                    Column(
                        modifier = Modifier
                            .width(46.dp)
                            .padding(end = 8.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        for (i in 1..lineCount) {
                            Text(
                                text = i.toString(),
                                style = codeStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
                            )
                        }
                    }

                    // Code Area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(horizontalScroll)
                            .padding(end = 24.dp)
                    ) {
                        if (highlightPreview) {
                            val highlighted = remember(editorText, nexoraColors) {
                                highlightCode(editorText, nexoraColors)
                            }
                            Text(text = highlighted, style = codeStyle)
                        } else {
                            BasicTextField(
                                value = editorText,
                                onValueChange = applyChange,
                                textStyle = codeStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("code_editor_textfield")
                            )
                        }
                    }
                }

                // Quick coding symbol bar
                if (!highlightPreview) {
                    val tabSpaces = remember(tabSize) { " ".repeat(tabSize.coerceIn(2, 8)) }
                    val symbols = remember(tabSpaces) {
                        listOf("TAB" to tabSpaces, "{" to "{", "}" to "}", "(" to "(", ")" to ")", "[" to "[", "]" to "]", ";" to ";", "=" to "=", "<" to "<", ">" to ">", "\"" to "\"")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(nexoraColors.editorGutter)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        symbols.forEach { (label, insertText) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { applyChange(editorText + insertText) }
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
