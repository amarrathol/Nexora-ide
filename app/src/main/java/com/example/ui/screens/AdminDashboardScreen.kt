package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.NexoraKeyVault
import com.example.core.ProviderApiKey
import com.example.data.AgentMode
import com.example.data.AiModelRecord
import com.example.data.Conversation
import com.example.data.IdeProject
import com.example.data.NexoraCatalog
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.ui.components.EmptyPlaceholderCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NexoraAmber
import com.example.ui.theme.NexoraCyan
import com.example.ui.theme.NexoraEmerald
import com.example.ui.theme.NexoraIndigo
import com.example.ui.theme.NexoraRose
import org.json.JSONArray
import org.json.JSONObject

private enum class AdminTab(val label: String) {
    OVERVIEW("Overview"),
    API_KEYS("API Keys"),
    MODELS("Models"),
    USERS_TICKETS("Users & Tickets")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    adminEmail: String,
    projects: List<IdeProject>,
    conversations: List<Conversation>,
    models: List<AiModelRecord>,
    apiKeys: List<ProviderApiKey>,
    testingKeyId: String?,
    adminUsers: List<UserProfile>,
    adminTickets: List<SupportTicket>,
    isLoading: Boolean,
    globalNote: String?,
    cloudServerUrl: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleModelActive: (AiModelRecord) -> Unit,
    onUpsertModel: (provider: String, modelId: String, displayName: String, capability: String, contextWindow: String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onSaveApiKey: (provider: String, label: String, rawKey: String, baseUrl: String, existingId: String?) -> Unit,
    onToggleApiKey: (String, Boolean) -> Unit,
    onDeleteApiKey: (String) -> Unit,
    onTestApiKey: (ProviderApiKey) -> Unit,
    onUpdateUserRole: (String, String) -> Unit,
    onUpdateTicketStatus: (SupportTicket, String) -> Unit,
    onOpenSettings: () -> Unit,
    onFeedback: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current

    var selectedTab by remember { mutableStateOf(AdminTab.OVERVIEW) }
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var editKeyTarget by remember { mutableStateOf<ProviderApiKey?>(null) }
    var deleteKeyConfirm by remember { mutableStateOf<ProviderApiKey?>(null) }
    var showAddModelDialog by remember { mutableStateOf(false) }
    var editModelTarget by remember { mutableStateOf<AiModelRecord?>(null) }

    val defaultModelIds = remember { NexoraCatalog.defaultModels.map { it.modelId }.toSet() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Admin Control Center", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = if (isAdmin) "Super Admin • Full Access" else "Read-Only Preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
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
                        onClick = onRefresh,
                        modifier = Modifier.testTag("admin_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh admin data")
                    }
                }
            )
        },
        floatingActionButton = {
            if (isAdmin && (selectedTab == AdminTab.API_KEYS || selectedTab == AdminTab.MODELS)) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == AdminTab.API_KEYS) {
                            editKeyTarget = null
                            showAddKeyDialog = true
                        } else {
                            editModelTarget = null
                            showAddModelDialog = true
                        }
                    },
                    modifier = Modifier.testTag("admin_fab_add")
                ) {
                    Icon(
                        imageVector = if (selectedTab == AdminTab.API_KEYS) Icons.Rounded.Key else Icons.Rounded.Add,
                        contentDescription = if (selectedTab == AdminTab.API_KEYS) "Add API key" else "Add AI model"
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Tab Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AdminTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                    )
                }
            }

            AnimatedContent(
                targetState = selectedTab,
                label = "admin_tab_content",
                modifier = Modifier.weight(1f)
            ) { tab ->
                when (tab) {
                    AdminTab.OVERVIEW -> AdminOverviewTab(
                        adminEmail = adminEmail,
                        projects = projects,
                        conversations = conversations,
                        models = models,
                        apiKeys = apiKeys,
                        tickets = adminTickets,
                        usersCount = adminUsers.size.coerceAtLeast(1),
                        cloudServerUrl = cloudServerUrl,
                        onAddApiKey = {
                            editKeyTarget = null
                            showAddKeyDialog = true
                        },
                        onAddModel = {
                            editModelTarget = null
                            showAddModelDialog = true
                        },
                        onExportSnapshot = {
                            val snapshot = JSONObject().apply {
                                put("app", "Nexora IDE")
                                put("cloudServerConfigured", cloudServerUrl.isNotBlank())
                                put("activeModels", models.count { it.active })
                                put("totalProjects", projects.size)
                                put("totalConversations", conversations.size)
                                put("configuredProviders", JSONArray(apiKeys.filter { it.enabled }.map { it.provider }))
                            }
                            clipboard.setText(AnnotatedString(snapshot.toString(2)))
                            onFeedback("Copied non-secret config snapshot JSON.")
                        },
                        onOpenTickets = { selectedTab = AdminTab.USERS_TICKETS },
                        onOpenApiKeys = { selectedTab = AdminTab.API_KEYS },
                        onOpenSettings = onOpenSettings
                    )

                    AdminTab.API_KEYS -> AdminApiKeysTab(
                        isAdmin = isAdmin,
                        apiKeys = apiKeys,
                        testingKeyId = testingKeyId,
                        onAddKey = {
                            editKeyTarget = null
                            showAddKeyDialog = true
                        },
                        onEditKey = {
                            editKeyTarget = it
                            showAddKeyDialog = true
                        },
                        onToggleKey = onToggleApiKey,
                        onTestKey = onTestApiKey,
                        onCopyKey = { key ->
                            clipboard.setText(AnnotatedString(key.apiKey))
                            onFeedback("Copied ${key.label} to clipboard.")
                        },
                        onRequestDelete = { deleteKeyConfirm = it }
                    )

                    AdminTab.MODELS -> AdminModelsTab(
                        isAdmin = isAdmin,
                        models = models,
                        defaultModelIds = defaultModelIds,
                        onAddModel = {
                            editModelTarget = null
                            showAddModelDialog = true
                        },
                        onEditModel = {
                            editModelTarget = it
                            showAddModelDialog = true
                        },
                        onToggleActive = onToggleModelActive,
                        onDeleteModel = onDeleteModel
                    )

                    AdminTab.USERS_TICKETS -> AdminUsersTicketsTab(
                        isAdmin = isAdmin,
                        users = adminUsers,
                        tickets = adminTickets,
                        globalNote = globalNote,
                        onUpdateRole = onUpdateUserRole,
                        onUpdateTicketStatus = onUpdateTicketStatus
                    )
                }
            }
        }
    }

    if (showAddKeyDialog) {
        AddEditApiKeyDialog(
            existing = editKeyTarget,
            onSave = { provider, label, key, url ->
                onSaveApiKey(provider, label, key, url, editKeyTarget?.id)
                showAddKeyDialog = false
                editKeyTarget = null
            },
            onDismiss = {
                showAddKeyDialog = false
                editKeyTarget = null
            }
        )
    }

    deleteKeyConfirm?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteKeyConfirm = null },
            title = { Text("Delete API Key?") },
            text = { Text("Remove '${target.label}' (${target.provider}) from the encrypted on-device Keystore vault?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteApiKey(target.id)
                        deleteKeyConfirm = null
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteKeyConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddModelDialog) {
        AddEditModelDialog(
            existing = editModelTarget,
            onSave = { provider, modelId, displayName, capability, contextWindow ->
                onUpsertModel(provider, modelId, displayName, capability, contextWindow)
                showAddModelDialog = false
                editModelTarget = null
            },
            onDismiss = {
                showAddModelDialog = false
                editModelTarget = null
            }
        )
    }
}

@Composable
private fun AdminOverviewTab(
    adminEmail: String,
    projects: List<IdeProject>,
    conversations: List<Conversation>,
    models: List<AiModelRecord>,
    apiKeys: List<ProviderApiKey>,
    tickets: List<SupportTicket>,
    usersCount: Int,
    cloudServerUrl: String,
    onAddApiKey: () -> Unit,
    onAddModel: () -> Unit,
    onExportSnapshot: () -> Unit,
    onOpenTickets: () -> Unit,
    onOpenApiKeys: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeModels = models.count { it.active }
    val enabledKeys = apiKeys.count { it.enabled }
    val openTickets = tickets.count { it.status == "OPEN" }
    val closedTickets = tickets.count { it.status == "CLOSED" }
    val totalMessages = conversations.sumOf { it.messageCount }

    val androidCount = projects.count { it.category == "ANDROID_APP" }
    val websiteCount = projects.count { it.category == "WEBSITE" }
    val backendCount = projects.count { it.category == "BACKEND" }

    val modeBars = remember(conversations) {
        val grouped = conversations.groupingBy { it.mode.uppercase() }.eachCount()
        AgentMode.entries.map { mode ->
            BarDatum(
                label = mode.label.take(4),
                value = grouped[mode.name] ?: 0
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(listOf(NexoraIndigo, Color(0xFF3B82F6), NexoraCyan))
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Nexora Super Admin",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = adminEmail.ifBlank { "Administrator" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroBadge("Gemini Active")
                        HeroBadge("$usersCount Users")
                        HeroBadge("$enabledKeys Keys Active")
                    }
                }
            }
        }

        // 2x2 KPI Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiCard(
                        title = "Projects",
                        value = projects.size.toString(),
                        subtitle = "${projects.count { !it.archived }} active",
                        icon = Icons.Rounded.FolderOpen,
                        accent = NexoraIndigo,
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiCard(
                        title = "AI Chats",
                        value = conversations.size.toString(),
                        subtitle = "$totalMessages messages",
                        icon = Icons.Rounded.ChatBubbleOutline,
                        accent = NexoraCyan,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AdminKpiCard(
                        title = "Active Models",
                        value = activeModels.toString(),
                        subtitle = "of ${models.size} total",
                        icon = Icons.Rounded.AutoAwesome,
                        accent = NexoraEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    AdminKpiCard(
                        title = "API Key Vault",
                        value = apiKeys.size.toString(),
                        subtitle = if (openTickets > 0) "$openTickets tickets open" else "$enabledKeys active",
                        icon = Icons.Rounded.Key,
                        accent = NexoraAmber,
                        modifier = Modifier.weight(1f),
                        onClick = onOpenApiKeys
                    )
                }
            }
        }

        // Quick Actions 2x2 Grid
        item { SectionHeader(title = "Quick Actions") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionCard(
                        title = "Add API Key",
                        subtitle = "Encrypted Keystore",
                        icon = Icons.Rounded.Key,
                        accent = NexoraAmber,
                        onClick = onAddApiKey,
                        modifier = Modifier.weight(1f).testTag("quick_add_api_key")
                    )
                    QuickActionCard(
                        title = "Add AI Model",
                        subtitle = "Update catalog",
                        icon = Icons.Rounded.Add,
                        accent = NexoraIndigo,
                        onClick = onAddModel,
                        modifier = Modifier.weight(1f).testTag("quick_add_model")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionCard(
                        title = "Tickets Queue",
                        subtitle = "$openTickets open now",
                        icon = Icons.Rounded.SupportAgent,
                        accent = NexoraCyan,
                        onClick = onOpenTickets,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        title = "Export Config",
                        subtitle = "Non-secret JSON",
                        icon = Icons.Rounded.ContentCopy,
                        accent = NexoraEmerald,
                        onClick = onExportSnapshot,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (cloudServerUrl.isBlank()) "Configure Cloud Build Server Endpoint"
                        else "Manage Cloud Server Settings"
                    )
                }
            }
        }

        // KPI Charts
        item { SectionHeader(title = "Analytics & KPI Charts") }
        item {
            ProjectCategoryDonutChart(
                androidCount = androidCount,
                websiteCount = websiteCount,
                backendCount = backendCount
            )
        }
        item {
            AgentActivityBarChart(bars = modeBars)
        }
        item {
            SystemHealthCard(
                activeModels = activeModels,
                totalModels = models.size,
                enabledApiKeys = enabledKeys,
                totalApiKeys = apiKeys.size,
                resolvedTickets = closedTickets,
                totalTickets = tickets.size,
                serverConfigured = cloudServerUrl.isNotBlank()
            )
        }
    }
}

@Composable
private fun HeroBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.2f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AdminKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accent
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AdminApiKeysTab(
    isAdmin: Boolean,
    apiKeys: List<ProviderApiKey>,
    testingKeyId: String?,
    onAddKey: () -> Unit,
    onEditKey: (ProviderApiKey) -> Unit,
    onToggleKey: (String, Boolean) -> Unit,
    onTestKey: (ProviderApiKey) -> Unit,
    onCopyKey: (ProviderApiKey) -> Unit,
    onRequestDelete: (ProviderApiKey) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Encrypted On-Device API Vault", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Keys added here are encrypted with Android Keystore AES-256-GCM locally on this device — never saved in plaintext Firestore or hardcoded in the APK. For multi-user production apps, proxy keys through a secure backend.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Built-in Gemini status card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, NexoraEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = NexoraEmerald)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Google Gemini (Built-in)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Authenticated automatically via Firebase AI Logic & App Check — no API key required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "External Provider API Keys (${apiKeys.size})",
                actionLabel = if (isAdmin) "+ Add Key" else null,
                onActionClick = if (isAdmin) onAddKey else null
            )
        }

        if (apiKeys.isEmpty()) {
            item {
                EmptyPlaceholderCard(
                    title = "No external API keys added",
                    subtitle = "Store OpenRouter, Groq, NVIDIA NIM, OpenAI, Anthropic, or custom provider keys securely in your encrypted Keystore vault.",
                    ctaLabel = if (isAdmin) "Add First API Key" else null,
                    onCtaClick = if (isAdmin) onAddKey else null
                )
            }
        } else {
            items(apiKeys, key = { it.id }) { entry ->
                var reveal by remember(entry.id) { mutableStateOf(false) }
                val isTesting = testingKeyId == entry.id

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(entry.label, style = MaterialTheme.typography.titleSmall)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = entry.provider,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.baseUrl,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = entry.enabled,
                                enabled = isAdmin,
                                onCheckedChange = { onToggleKey(entry.id, it) }
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (reveal) entry.apiKey else entry.maskedKey,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row {
                                    IconButton(onClick = { reveal = !reveal }) {
                                        Icon(
                                            imageVector = if (reveal) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (reveal) "Hide key" else "Reveal key",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onCopyKey(entry) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy key", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        if (entry.lastTestStatus.isNotBlank()) {
                            val ok = entry.lastTestStatus.startsWith("Verified")
                            Text(
                                text = entry.lastTestStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ok) NexoraEmerald else NexoraAmber
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onTestKey(entry) },
                                enabled = !isTesting,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                } else {
                                    Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Test")
                            }
                            if (isAdmin) {
                                IconButton(onClick = { onEditKey(entry) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit key", modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onRequestDelete(entry) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete key", tint = NexoraRose, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminModelsTab(
    isAdmin: Boolean,
    models: List<AiModelRecord>,
    defaultModelIds: Set<String>,
    onAddModel: () -> Unit,
    onEditModel: (AiModelRecord) -> Unit,
    onToggleActive: (AiModelRecord) -> Unit,
    onDeleteModel: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(models, query) {
        if (query.isBlank()) models
        else models.filter {
            it.displayName.contains(query, ignoreCase = true) ||
                it.provider.contains(query, ignoreCase = true) ||
                it.modelId.contains(query, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search models or providers...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            SectionHeader(
                title = "AI Models Catalog (${filtered.size})",
                actionLabel = if (isAdmin) "+ Add Model" else null,
                onActionClick = if (isAdmin) onAddModel else null
            )
        }
        items(filtered, key = { it.id.ifBlank { it.modelId } }) { model ->
            val isBuiltIn = model.modelId in defaultModelIds
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(model.displayName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${model.provider} • ${model.contextWindow} • ${model.modelId}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            model.capability,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isAdmin) {
                        IconButton(onClick = { onEditModel(model) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit model", modifier = Modifier.size(18.dp))
                        }
                        if (!isBuiltIn) {
                            IconButton(onClick = { onDeleteModel(model.id.ifBlank { model.modelId }) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete model", tint = NexoraRose, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Switch(
                        checked = model.active,
                        enabled = isAdmin,
                        onCheckedChange = { onToggleActive(model) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminUsersTicketsTab(
    isAdmin: Boolean,
    users: List<UserProfile>,
    tickets: List<SupportTicket>,
    globalNote: String?,
    onUpdateRole: (String, String) -> Unit,
    onUpdateTicketStatus: (SupportTicket, String) -> Unit
) {
    var statusFilter by remember { mutableStateOf("ALL") }
    val filteredTickets = remember(tickets, statusFilter) {
        if (statusFilter == "ALL") tickets else tickets.filter { it.status == statusFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!globalNote.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NexoraAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, NexoraAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = globalNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item { SectionHeader(title = "Registered Users (${users.size})") }
        items(users, key = { it.id.ifBlank { it.userId.ifBlank { it.email } } }) { user ->
            var showRoleMenu by remember { mutableStateOf(false) }
            val targetId = user.id.ifBlank { user.userId }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = user.displayName.firstOrNull()?.uppercase() ?: "U",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            user.email.ifBlank { "No email" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (user.role != "USER") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = isAdmin && targetId.isNotBlank()) { showRoleMenu = true }
                        ) {
                            Text(
                                text = user.role,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showRoleMenu,
                            onDismissRequest = { showRoleMenu = false }
                        ) {
                            listOf("USER", "ADMIN", "SUPER_ADMIN").forEach { roleOpt ->
                                DropdownMenuItem(
                                    text = { Text(roleOpt) },
                                    onClick = {
                                        showRoleMenu = false
                                        onUpdateRole(targetId, roleOpt)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Support Tickets Queue (${filteredTickets.size})") }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL", "OPEN", "IN_REVIEW", "CLOSED").forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st.replace('_', ' ')) }
                    )
                }
            }
        }

        if (filteredTickets.isEmpty()) {
            item {
                EmptyPlaceholderCard(
                    title = "No tickets in this queue",
                    subtitle = "User support requests, bug reports, and feedback submitted from Account appear here."
                )
            }
        } else {
            items(filteredTickets, key = { "${it.userId}_${it.id}" }) { ticket ->
                val statusColor = when (ticket.status) {
                    "CLOSED" -> NexoraEmerald
                    "IN_REVIEW" -> NexoraAmber
                    else -> NexoraCyan
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ticket.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = ticket.status,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            "${ticket.ticketType} • ${ticket.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
                            ) {
                                if (ticket.status != "IN_REVIEW") {
                                    TextButton(onClick = { onUpdateTicketStatus(ticket, "IN_REVIEW") }) {
                                        Text("In Review")
                                    }
                                }
                                if (ticket.status != "CLOSED") {
                                    TextButton(onClick = { onUpdateTicketStatus(ticket, "CLOSED") }) {
                                        Text("Close")
                                    }
                                } else {
                                    TextButton(onClick = { onUpdateTicketStatus(ticket, "OPEN") }) {
                                        Text("Reopen")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditApiKeyDialog(
    existing: ProviderApiKey?,
    onSave: (provider: String, label: String, rawKey: String, baseUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    var provider by remember(existing) { mutableStateOf(existing?.provider ?: NexoraKeyVault.supportedProviders.first()) }
    var label by remember(existing) { mutableStateOf(existing?.label ?: "") }
    var apiKey by remember(existing) { mutableStateOf(existing?.apiKey ?: "") }
    var baseUrl by remember(existing) { mutableStateOf(existing?.baseUrl ?: NexoraKeyVault.defaultBaseUrlFor(provider)) }
    var showKey by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Provider API Key" else "Edit API Key") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_api_key_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Select Provider", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NexoraKeyVault.supportedProviders.forEach { item ->
                        FilterChip(
                            selected = provider == item,
                            onClick = {
                                provider = item
                                if (existing == null) baseUrl = NexoraKeyVault.defaultBaseUrlFor(item)
                            },
                            label = { Text(item.substringBefore(" ")) }
                        )
                    }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Key Label") },
                    placeholder = { Text("e.g. Production OpenRouter") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key") },
                    placeholder = { Text("sk-...") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showKey) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input")
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base API URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(provider, label, apiKey, baseUrl) },
                enabled = apiKey.trim().length >= 6,
                modifier = Modifier.testTag("save_api_key_button")
            ) {
                Text("Save Encrypted")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddEditModelDialog(
    existing: AiModelRecord?,
    onSave: (provider: String, modelId: String, displayName: String, capability: String, contextWindow: String) -> Unit,
    onDismiss: () -> Unit
) {
    var provider by remember(existing) { mutableStateOf(existing?.provider ?: "Google Gemini") }
    var modelId by remember(existing) { mutableStateOf(existing?.modelId ?: "") }
    var displayName by remember(existing) { mutableStateOf(existing?.displayName ?: "") }
    var capability by remember(existing) { mutableStateOf(existing?.capability ?: "Coding & Reasoning") }
    var contextWindow by remember(existing) { mutableStateOf(existing?.contextWindow ?: "1M") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add AI Model" else "Edit AI Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = provider, onValueChange = { provider = it }, label = { Text("Provider") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = modelId,
                    onValueChange = { modelId = it },
                    label = { Text("Model ID") },
                    placeholder = { Text("gemini-2.5-pro") },
                    singleLine = true,
                    enabled = existing == null,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = capability, onValueChange = { capability = it }, label = { Text("Capability") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contextWindow, onValueChange = { contextWindow = it }, label = { Text("Context Window") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(provider, modelId, displayName, capability, contextWindow) },
                enabled = modelId.isNotBlank() && displayName.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
