package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Commit
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.BuildJob
import com.example.data.IdeProject
import com.example.data.LocalExportArtifact
import com.example.data.NexoraCatalog
import com.example.data.PackageJob
import com.example.data.ProjectCheckpoint
import com.example.data.RuntimeConfig
import com.example.ui.components.CloudServerNoticeBanner
import com.example.ui.components.EmptyPlaceholderCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576L -> "%.2f MB".format(bytes / 1_048_576.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatTimestamp(millis: Long): String =
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(millis))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RuntimeManagerScreen(
    runtimeConfigs: List<RuntimeConfig>,
    onBack: () -> Unit,
    onToggleRuntime: (id: String, name: String, version: String, enabled: Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Runtime Manager", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CloudServerNoticeBanner(
                    title = "Cloud Runtime Preferences",
                    body = "Select the SDK versions your workspace expects. Actual Node.js, Flutter, Java JDK, Gradle, Python, and OpenVSCode containers run on your external Linux build host."
                )
            }
            items(NexoraCatalog.runtimes, key = { it.id }) { spec ->
                val saved = runtimeConfigs.firstOrNull { it.id == spec.id }
                val enabled = saved?.enabled ?: (spec.id == "node" || spec.id == "git")
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(spec.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v${saved?.version ?: spec.latestVersion} • ${spec.executionTarget}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = {
                                onToggleRuntime(spec.id, spec.name, spec.latestVersion, it)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageManagerScreen(
    activeProject: IdeProject?,
    packageJobs: List<PackageJob>,
    onBack: () -> Unit,
    onAddPackage: (manager: String, name: String, version: String, command: String) -> Unit,
    onRemovePackage: (String) -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    var selectedManager by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var showCustomPkgDialog by remember { mutableStateOf(false) }

    val catalogFiltered = remember(selectedManager, search) {
        NexoraCatalog.packages
            .filter { selectedManager == "ALL" || it.manager == selectedManager }
            .filter {
                search.isBlank() ||
                    it.name.contains(search, ignoreCase = true) ||
                    it.description.contains(search, ignoreCase = true)
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Package Manager", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCustomPkgDialog = true },
                modifier = Modifier.testTag("add_custom_package_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add custom package")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                CloudServerNoticeBanner(
                    title = "Queued Cloud Dependency Specs",
                    body = "Adding a package saves its exact CLI command to Firestore for ${activeProject?.name ?: "your active project"}. Real npm/flutter/pip installation executes on your external cloud worker."
                )
            }
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search packages...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("ALL", "NPM", "FLUTTER", "GRADLE", "PIP").forEach { mgr ->
                        FilterChip(
                            selected = selectedManager == mgr,
                            onClick = { selectedManager = mgr },
                            label = { Text(mgr) }
                        )
                    }
                }
            }
            if (packageJobs.isNotEmpty()) {
                item { SectionHeader(title = "Project Dependency Queue") }
                items(packageJobs, key = { it.id }) { job ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${job.packageName} (${job.manager})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    job.command,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(job.command))
                                    onCopyFeedback("Copied: ${job.command}")
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy install command")
                            }
                            IconButton(onClick = { onRemovePackage(job.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove spec")
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "Registry Catalog") }
            items(catalogFiltered, key = { "${it.manager}_${it.name}" }) { pkg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(pkg.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                pkg.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${pkg.manager} • ${pkg.version}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        OutlinedButton(
                            onClick = { onAddPackage(pkg.manager, pkg.name, pkg.version, pkg.command) }
                        ) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Queue")
                        }
                    }
                }
            }
        }
    }

    if (showCustomPkgDialog) {
        var mgr by remember { mutableStateOf("NPM") }
        var pkgName by remember { mutableStateOf("") }
        var pkgVersion by remember { mutableStateOf("latest") }
        AlertDialog(
            onDismissRequest = { showCustomPkgDialog = false },
            title = { Text("Add Custom Package") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("NPM", "FLUTTER", "GRADLE", "PIP").forEach { item ->
                            FilterChip(selected = mgr == item, onClick = { mgr = item }, label = { Text(item) })
                        }
                    }
                    OutlinedTextField(
                        value = pkgName,
                        onValueChange = { pkgName = it },
                        label = { Text("Package Name") },
                        placeholder = { Text("e.g. zustand, dio, gson") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pkgVersion,
                        onValueChange = { pkgVersion = it },
                        label = { Text("Version") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = pkgName.trim()
                        val ver = pkgVersion.trim().ifBlank { "latest" }
                        val cmd = when (mgr) {
                            "FLUTTER" -> "flutter pub add $clean"
                            "PIP" -> "pip install $clean"
                            "GRADLE" -> "implementation(\"$clean:$ver\")"
                            else -> "npm install $clean"
                        }
                        onAddPackage(mgr, clean, ver, cmd)
                        showCustomPkgDialog = false
                    },
                    enabled = pkgName.isNotBlank()
                ) { Text("Queue") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomPkgDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuildManagerScreen(
    activeProject: IdeProject?,
    buildJobs: List<BuildJob>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRunBuildAction: (format: String, mode: String, versionName: String, versionCode: Long, Context) -> Unit,
    onDeleteBuildJob: (String) -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onCopyFeedback: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var format by remember { mutableStateOf("ZIP") }
    var buildMode by remember { mutableStateOf("DEBUG") }
    var versionName by remember { mutableStateOf("1.0.0") }
    var versionCodeStr by remember { mutableStateOf("1") }

    val command = remember(activeProject?.framework, format, buildMode) {
        NexoraCatalog.buildCommandFor(activeProject?.framework ?: "HTML, CSS, JavaScript", format, buildMode)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Build Manager", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                CloudServerNoticeBanner(
                    title = "ZIP Exports Work On-Device • APK/AAB Needs Cloud Build",
                    body = "Source ZIP export computes a real SHA-256 checksum on device. APK and AAB binaries require an external Docker Gradle/Flutter/Expo pipeline."
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Build Format",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("ZIP", "APK", "AAB").forEach { item ->
                                FilterChip(
                                    selected = format == item,
                                    onClick = { format = item },
                                    label = { Text(item) }
                                )
                            }
                        }
                        Text(
                            text = "Build Mode",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("DEBUG", "RELEASE").forEach { mode ->
                                FilterChip(
                                    selected = buildMode == mode,
                                    onClick = { buildMode = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = versionName,
                                onValueChange = { versionName = it },
                                label = { Text("Version Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = versionCodeStr,
                                onValueChange = { versionCodeStr = it.filter(Char::isDigit) },
                                label = { Text("Code") },
                                singleLine = true,
                                modifier = Modifier.weight(0.6f)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = command,
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(command))
                                        onCopyFeedback("Build command copied.")
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy build command", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Button(
                            onClick = {
                                onRunBuildAction(
                                    format,
                                    buildMode,
                                    versionName,
                                    versionCodeStr.toLongOrNull() ?: 1L,
                                    context
                                )
                            },
                            enabled = activeProject != null && !isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("build_action_button")
                        ) {
                            Icon(if (format == "ZIP") Icons.Rounded.FolderZip else Icons.Rounded.Build, null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (format == "ZIP") "Export Source Code ZIP"
                                else "Save $buildMode $format Config"
                            )
                        }
                    }
                }
            }

            if (buildJobs.isNotEmpty()) {
                item { SectionHeader(title = "Build History") }
                items(buildJobs, key = { it.id }) { job ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${job.buildMode} ${job.format} v${job.versionName}", style = MaterialTheme.typography.titleSmall)
                                Text(job.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            if (job.logs.isNotBlank()) {
                                Text(
                                    job.logs,
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (job.checksum.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(job.checksum))
                                            onCopyFeedback("SHA-256 checksum copied.")
                                        }
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy SHA-256")
                                    }
                                }
                                if (job.status == "EXPORTED") {
                                    TextButton(onClick = onOpenDownloads) {
                                        Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Downloads")
                                    }
                                }
                                IconButton(
                                    onClick = { onDeleteBuildJob(job.id) },
                                    modifier = Modifier.testTag("delete_build_job_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete build record",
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitControlScreen(
    activeProject: IdeProject?,
    checkpoints: List<ProjectCheckpoint>,
    onBack: () -> Unit,
    onCreateCheckpoint: (label: String, summary: String) -> Unit,
    onDeleteCheckpoint: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    var label by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Git & Checkpoints", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Create Restore Checkpoint",
                            style = MaterialTheme.typography.titleMedium
                        )
                        OutlinedTextField(
                            value = label,
                            onValueChange = { label = it },
                            label = { Text("Commit / Checkpoint Title") },
                            placeholder = { Text("feat: added auth flow") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = summary,
                            onValueChange = { summary = it },
                            label = { Text("Notes (Optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onCreateCheckpoint(label, summary)
                                label = ""
                                summary = ""
                            },
                            enabled = activeProject != null && label.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Commit, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Save Checkpoint")
                        }
                    }
                }
            }
            if (checkpoints.isEmpty()) {
                item {
                    EmptyPlaceholderCard(
                        title = "No checkpoints yet",
                        subtitle = "Record project milestones here to track history across coding sessions."
                    )
                }
            } else {
                items(checkpoints, key = { it.id }) { chk ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.History, null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(chk.label, style = MaterialTheme.typography.titleSmall)
                                if (chk.summary.isNotBlank()) {
                                    Text(
                                        chk.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${chk.fileCount} files recorded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(onClick = { onDeleteCheckpoint(chk.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete checkpoint")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    exports: List<LocalExportArtifact>,
    onBack: () -> Unit,
    onRefresh: (Context) -> Unit,
    onDeleteExport: (Context, String) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    LaunchedEffect(Unit) { onRefresh(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Downloads & Exports", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (exports.isEmpty()) {
                item {
                    EmptyPlaceholderCard(
                        title = "No exported archives yet",
                        subtitle = "Open Build Manager and export your project source code as a ZIP archive."
                    )
                }
            } else {
                items(exports, key = { it.filePath }) { item ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.FolderZip, null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatFileSize(item.sizeBytes)} • ${formatTimestamp(item.createdAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    runCatching {
                                        val file = File(item.filePath)
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/zip"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Project ZIP"))
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share ZIP archive")
                            }
                            IconButton(onClick = { onDeleteExport(context, item.filePath) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete export")
                            }
                        }
                    }
                }
            }
        }
    }
}
