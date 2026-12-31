package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AiModelRecord
import com.example.data.NexoraCatalog
import com.example.data.ProjectCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProjectScreen(
    models: List<AiModelRecord>,
    selectedModelId: String,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreateProject: (
        name: String,
        category: ProjectCategory,
        framework: String,
        packageName: String,
        initialPrompt: String,
        modelId: String
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    var category by remember { mutableStateOf(ProjectCategory.ANDROID_APP) }
    val frameworks = NexoraCatalog.frameworksByCategory[category].orEmpty()
    var framework by remember(category) { mutableStateOf(frameworks.firstOrNull().orEmpty()) }
    var projectName by remember { mutableStateOf("") }
    var packageName by remember { mutableStateOf("com.nexora.myapp") }
    var initialPrompt by remember { mutableStateOf("") }
    var modelId by remember { mutableStateOf(selectedModelId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Create New Project", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Category Tabs
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Platform", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProjectCategory.entries.forEach { item ->
                            val active = item == category
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { category = item }
                            ) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                // Project Name
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project Name") },
                    placeholder = { Text("e.g. TaskFlow Pro") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )

                // Package Name (hidden for Website projects per PDR!)
                if (category == ProjectCategory.ANDROID_APP) {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it },
                        label = { Text("Package Name") },
                        placeholder = { Text("com.example.app") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("package_name_input")
                    )
                }

                // Framework Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Framework", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        frameworks.forEach { fw ->
                            FilterChip(
                                selected = framework == fw,
                                onClick = { framework = fw },
                                label = { Text(fw) }
                            )
                        }
                    }
                }

                // Initial AI Prompt
                OutlinedTextField(
                    value = initialPrompt,
                    onValueChange = { initialPrompt = it },
                    label = { Text("Initial Prompt (Optional)") },
                    placeholder = { Text("Describe the screens, features, and styling you want Nexora Agent to generate...") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("initial_prompt_input")
                )

                // Model selection compact strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("AI Model Selection", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        models.filter { it.active }.forEach { model ->
                            FilterChip(
                                selected = model.modelId == modelId,
                                onClick = { modelId = model.modelId },
                                label = { Text(model.displayName) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Button(
                    onClick = {
                        onCreateProject(
                            projectName,
                            category,
                            framework,
                            if (category == ProjectCategory.WEBSITE) "" else packageName,
                            initialPrompt,
                            modelId
                        )
                    },
                    enabled = projectName.isNotBlank() && !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("create_project_submit_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create Project & Generate Files", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
