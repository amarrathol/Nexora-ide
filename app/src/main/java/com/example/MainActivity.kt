package com.example

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.ui.components.NexoraAnimatedLogo
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.NexoraAiService
import com.example.core.configureAppCheck
import com.example.core.performSignOut
import com.example.data.AppDestination
import com.example.data.NexoraPreferences
import com.example.data.NexoraRepository
import com.example.data.SUPER_ADMIN_EMAIL
import com.example.data.WorkspaceTab
import com.example.ui.LocalNexoraStrings
import com.example.ui.NexoraViewModel
import com.example.ui.nexoraStringsFor
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BuildManagerScreen
import com.example.ui.screens.CodeEditorScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.GitControlScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImportProjectScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.NewProjectScreen
import com.example.ui.screens.NexoraDrawerContent
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PackageManagerScreen
import com.example.ui.screens.PreviewScreen
import com.example.ui.screens.RuntimeManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TerminalScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.NexoraTheme
import com.example.ui.theme.ThemePreference
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // CRITICAL: Configure App Check with launch intent before any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            NexoraAppRoot()
        }
    }
}

@Composable
private fun NexoraAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember(context) { NexoraPreferences(context.applicationContext) }
    val onboardingDone by preferences.onboardingCompleted.collectAsStateWithLifecycle(initialValue = null)
    val themePreference by preferences.themePreference.collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
    val languageCode by preferences.languageCode.collectAsStateWithLifecycle(initialValue = "EN")
    val isOnline = remember(context) { isDeviceOnline(context) }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var isAuthTransitioning by remember { mutableStateOf(false) }
    var pendingDisplayName by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        val shouldRemember = preferences.rememberMe.first()
        if (!shouldRemember && Firebase.auth.currentUser != null) {
            Firebase.auth.signOut()
            currentUser = null
        }
    }

    NexoraTheme(themePreference = themePreference) {
        CompositionLocalProvider(LocalNexoraStrings provides nexoraStringsFor(languageCode)) {
            val user = currentUser
            val onboarded = onboardingDone
            if (onboarded == null) {
                NexoraSplashScreen(isOnline = isOnline)
            } else if (!onboarded) {
                OnboardingScreen(
                    onFinished = {
                        scope.launch { preferences.setOnboardingCompleted(true) }
                    }
                )
            } else if (user == null || isAuthTransitioning) {
                AuthScreen(
                    preferences = preferences,
                    onAuthTransitionChange = { transitioning ->
                        isAuthTransitioning = transitioning
                    },
                    onAuthSuccess = { fullName ->
                        pendingDisplayName = fullName
                        currentUser = Firebase.auth.currentUser
                    }
                )
            } else {
                key(user.uid) {
                    AuthenticatedNexoraShell(
                        user = user,
                        overrideDisplayName = pendingDisplayName,
                        themePreference = themePreference,
                        languageCode = languageCode,
                        preferences = preferences,
                        onSignOut = {
                            performSignOut(
                                scope = scope,
                                onSignOutComplete = {
                                    pendingDisplayName = null
                                    currentUser = null
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedNexoraShell(
    user: FirebaseUser,
    overrideDisplayName: String?,
    themePreference: ThemePreference,
    languageCode: String,
    preferences: NexoraPreferences,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val uid = user.uid
    val email = user.email.orEmpty()
    val displayName = overrideDisplayName?.takeIf { it.isNotBlank() }
        ?: user.displayName.orEmpty().ifBlank { email.substringBefore('@').ifBlank { "Developer" } }
    val photoUrl = user.photoUrl?.toString().orEmpty()

    val viewModel: NexoraViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val repository = NexoraRepository(db)
                NexoraViewModel(
                    repository = repository,
                    aiService = NexoraAiService(),
                    preferences = preferences,
                    currentUserId = uid,
                    currentUserEmail = email,
                    currentUserName = displayName,
                    currentUserPhoto = photoUrl
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val models by viewModel.aiModels.collectAsStateWithLifecycle()
    val runtimeConfigs by viewModel.runtimeConfigs.collectAsStateWithLifecycle()
    val files by viewModel.projectFiles.collectAsStateWithLifecycle()
    val checkpoints by viewModel.checkpoints.collectAsStateWithLifecycle()
    val buildJobs by viewModel.buildJobs.collectAsStateWithLifecycle()
    val packageJobs by viewModel.packageJobs.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val cloudServerUrl by viewModel.cloudServerUrl.collectAsStateWithLifecycle()
    val supportTickets by viewModel.supportTickets.collectAsStateWithLifecycle()

    val activeProject = remember(projects, uiState.activeProjectId) {
        projects.firstOrNull { it.id == uiState.activeProjectId }
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Voice Input Launcher (uses standard system recognizer intent cleanly)
    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                viewModel.appendPromptText(spoken)
            }
        }
    }

    // Zero-permission SAF document attachment reader
    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachFileFromUri(context, uri)
        }
    }

    val launchVoice: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Describe your coding task")
        }
        try {
            voiceLauncher.launch(intent)
        } catch (_: Exception) {
            viewModel.postMessage("Voice input is unavailable on this device.")
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(uiState.destination) {
        if (uiState.destination == AppDestination.ADMIN_DASHBOARD) {
            viewModel.loadAdminData(context)
        }
    }

    val effectiveRole = if (email.equals(SUPER_ADMIN_EMAIL, ignoreCase = true)) {
        "SUPER_ADMIN"
    } else profile?.role ?: "USER"

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = uiState.destination == AppDestination.HOME,
        drawerContent = {
            NexoraDrawerContent(
                currentDestination = uiState.destination,
                isAdmin = viewModel.isAdminUser,
                onNewChat = {
                    scope.launch { drawerState.close() }
                    viewModel.startNewChat()
                },
                onNavigate = { dest ->
                    scope.launch { drawerState.close() }
                    viewModel.navigateTo(dest)
                }
            )
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding() * 0f)
            ) {
                when (uiState.destination) {
                    AppDestination.HOME -> HomeScreen(
                        displayName = profile?.displayName ?: displayName,
                        photoUrl = photoUrl,
                        projects = projects,
                        conversations = conversations,
                        activeProject = activeProject,
                        models = models,
                        selectedModelId = uiState.selectedModelId,
                        selectedPermission = uiState.selectedPermissionMode,
                        promptDraft = uiState.promptDraft,
                        attachedFileName = uiState.attachedFileName,
                        isGenerating = uiState.aiStream.isGenerating,
                        onOpenDrawer = { scope.launch { drawerState.open() } },
                        onOpenAccount = { viewModel.navigateTo(AppDestination.ACCOUNT) },
                        onPromptChange = viewModel::updatePromptDraft,
                        onClearAttachment = viewModel::clearAttachment,
                        onSendPrompt = { viewModel.sendPrompt() },
                        onStopPrompt = viewModel::stopAgentGeneration,
                        onSelectModel = viewModel::selectModel,
                        onSelectPermission = viewModel::selectPermissionMode,
                        onSelectProject = { viewModel.selectActiveProject(it, openWorkspace = false) },
                        onOpenProjectWorkspace = { viewModel.selectActiveProject(it, openWorkspace = true) },
                        onCreateNewProject = { viewModel.navigateTo(AppDestination.NEW_PROJECT) },
                        onOpenConversation = viewModel::openConversation,
                        onAttachClick = { attachLauncher.launch(arrayOf("*/*")) },
                        onVoiceClick = launchVoice
                    )

                    AppDestination.NEW_PROJECT -> NewProjectScreen(
                        models = models,
                        selectedModelId = uiState.selectedModelId,
                        isBusy = uiState.isBusy,
                        onBack = { viewModel.navigateBack() },
                        onCreateProject = viewModel::createProjectAndScaffold
                    )

                    AppDestination.MY_PROJECTS -> MyProjectsScreen(
                        projects = projects,
                        onBack = { viewModel.navigateBack() },
                        onCreateNew = { viewModel.navigateTo(AppDestination.NEW_PROJECT) },
                        onOpenProject = { viewModel.selectActiveProject(it, openWorkspace = true) },
                        onRenameProject = viewModel::renameProject,
                        onToggleArchive = viewModel::toggleArchiveProject,
                        onDeleteProject = viewModel::deleteProject
                    )

                    AppDestination.IMPORT_PROJECT -> ImportProjectScreen(
                        isBusy = uiState.isBusy,
                        onBack = { viewModel.navigateBack() },
                        onImportZip = { uri, name ->
                            viewModel.importZipProject(
                                context = context,
                                uri = uri,
                                customName = name
                            )
                        }
                    )

                    AppDestination.WORKSPACE -> WorkspaceScreen(
                        activeProject = activeProject,
                        selectedTab = uiState.workspaceTab,
                        messages = messages,
                        files = files,
                        models = models,
                        selectedModelId = uiState.selectedModelId,
                        selectedAgentMode = uiState.selectedAgentMode,
                        selectedPermission = uiState.selectedPermissionMode,
                        promptDraft = uiState.promptDraft,
                        attachedFileName = uiState.attachedFileName,
                        aiStream = uiState.aiStream,
                        terminalLines = uiState.terminalLines,
                        cloudServerUrl = cloudServerUrl,
                        onBack = { viewModel.navigateBack() },
                        onSelectTab = viewModel::selectWorkspaceTab,
                        onSelectModel = viewModel::selectModel,
                        onSelectAgentMode = viewModel::selectAgentMode,
                        onSelectPermission = viewModel::selectPermissionMode,
                        onPromptChange = viewModel::updatePromptDraft,
                        onClearAttachment = viewModel::clearAttachment,
                        onSendPrompt = { viewModel.sendPrompt() },
                        onStopPrompt = viewModel::stopAgentGeneration,
                        onAttachClick = { attachLauncher.launch(arrayOf("*/*")) },
                        onVoiceClick = launchVoice,
                        onOpenFile = { viewModel.openFileInEditor(it, navigateToEditor = true) },
                        onCreateFile = { path, content, isDir -> viewModel.saveFile(path, content, isDir) },
                        onSaveMultipleFiles = viewModel::saveMultipleFiles,
                        onRenameFile = viewModel::renameFile,
                        onDeleteFile = viewModel::deleteFile,
                        onRunTerminalCommand = viewModel::runTerminalCommand,
                        onOpenBuildManager = { viewModel.navigateTo(AppDestination.BUILD_MANAGER) },
                        onOpenPreview = { viewModel.navigateTo(AppDestination.PREVIEW) },
                        onGeneratePreviewPrompt = viewModel::openPreviewWithAgentPrompt,
                        onCopyMessageFeedback = viewModel::postMessage
                    )

                    AppDestination.CODE_EDITOR -> CodeEditorScreen(
                        files = files,
                        openFileIds = uiState.openFileIds,
                        activeFileId = uiState.activeFileId,
                        defaultFontSize = (profile?.editorFontSize ?: 13L).toInt(),
                        tabSize = (profile?.tabSize ?: 4L).toInt(),
                        autoSaveEnabled = profile?.autoSave ?: true,
                        onBack = { viewModel.navigateBack() },
                        onSelectTab = { viewModel.openFileInEditor(it, navigateToEditor = false) },
                        onCloseTab = viewModel::closeFileTab,
                        onSaveFile = { path, content, id -> viewModel.saveFile(path, content, false, id) },
                        onOpenWorkspaceFiles = {
                            viewModel.selectWorkspaceTab(WorkspaceTab.FILES)
                            viewModel.navigateTo(AppDestination.WORKSPACE)
                        },
                        onOpenPreview = { viewModel.navigateTo(AppDestination.PREVIEW) },
                        onCopyFeedback = viewModel::postMessage
                    )

                    AppDestination.TERMINAL -> TerminalScreen(
                        lines = uiState.terminalLines,
                        cloudServerUrl = cloudServerUrl,
                        onBack = { viewModel.navigateBack() },
                        onRunCommand = viewModel::runTerminalCommand
                    )

                    AppDestination.PACKAGES -> PackageManagerScreen(
                        activeProject = activeProject,
                        packageJobs = packageJobs,
                        onBack = { viewModel.navigateBack() },
                        onAddPackage = viewModel::addPackageSpec,
                        onRemovePackage = viewModel::removePackageSpec,
                        onCopyFeedback = viewModel::postMessage
                    )

                    AppDestination.RUNTIMES -> RuntimeManagerScreen(
                        runtimeConfigs = runtimeConfigs,
                        onBack = { viewModel.navigateBack() },
                        onToggleRuntime = viewModel::saveRuntimeConfig
                    )

                    AppDestination.PREVIEW -> PreviewScreen(
                        project = activeProject,
                        files = files,
                        onBack = { viewModel.navigateBack() },
                        onGeneratePreviewWithAgent = viewModel::openPreviewWithAgentPrompt
                    )

                    AppDestination.BUILD_MANAGER -> BuildManagerScreen(
                        activeProject = activeProject,
                        buildJobs = buildJobs,
                        isBusy = uiState.isBusy,
                        onBack = { viewModel.navigateBack() },
                        onRunBuildAction = viewModel::recordBuildConfiguration,
                        onDeleteBuildJob = viewModel::deleteBuildJob,
                        onOpenDownloads = { viewModel.navigateTo(AppDestination.DOWNLOADS) },
                        onCopyFeedback = viewModel::postMessage
                    )

                    AppDestination.GIT_CONTROL -> GitControlScreen(
                        activeProject = activeProject,
                        checkpoints = checkpoints,
                        onBack = { viewModel.navigateBack() },
                        onCreateCheckpoint = viewModel::createCheckpoint,
                        onDeleteCheckpoint = viewModel::deleteCheckpoint
                    )

                    AppDestination.DOWNLOADS -> DownloadsScreen(
                        exports = uiState.localExports,
                        onBack = { viewModel.navigateBack() },
                        onRefresh = viewModel::refreshExports,
                        onDeleteExport = viewModel::deleteExport
                    )

                    AppDestination.HISTORY -> HistoryScreen(
                        conversations = conversations,
                        onBack = { viewModel.navigateBack() },
                        onOpenConversation = viewModel::openConversation,
                        onDeleteConversation = viewModel::deleteConversation
                    )

                    AppDestination.ADMIN_DASHBOARD -> AdminDashboardScreen(
                        isAdmin = viewModel.isAdminUser,
                        adminEmail = email,
                        projects = projects,
                        conversations = conversations,
                        models = models,
                        apiKeys = uiState.apiKeys,
                        testingKeyId = uiState.testingKeyId,
                        adminUsers = uiState.adminUsers,
                        adminTickets = if (uiState.adminTickets.isNotEmpty()) uiState.adminTickets else supportTickets,
                        isLoading = uiState.adminLoading,
                        globalNote = uiState.adminGlobalNote,
                        cloudServerUrl = cloudServerUrl,
                        onBack = { viewModel.navigateBack() },
                        onRefresh = { viewModel.loadAdminData(context) },
                        onToggleModelActive = viewModel::toggleAiModelActive,
                        onUpsertModel = viewModel::addCustomAiModel,
                        onDeleteModel = viewModel::deleteAiModel,
                        onSaveApiKey = { provider, label, key, url, existingId ->
                            viewModel.addOrUpdateApiKey(context, provider, label, key, url, existingId)
                        },
                        onToggleApiKey = { id, enabled -> viewModel.toggleApiKey(context, id, enabled) },
                        onDeleteApiKey = { id -> viewModel.deleteApiKey(context, id) },
                        onTestApiKey = { entry -> viewModel.testApiKey(context, entry) },
                        onUpdateUserRole = viewModel::updateUserRole,
                        onUpdateTicketStatus = viewModel::updateTicketStatus,
                        onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) },
                        onFeedback = viewModel::postMessage
                    )

                    AppDestination.SETTINGS -> SettingsScreen(
                        themePreference = themePreference,
                        languageCode = languageCode,
                        profile = profile,
                        cloudServerUrl = cloudServerUrl,
                        serverCheckStatus = uiState.serverCheckStatus,
                        isCheckingServer = uiState.isCheckingServer,
                        onBack = { viewModel.navigateBack() },
                        onThemeChange = viewModel::setThemePreference,
                        onLanguageChange = viewModel::setLanguageCode,
                        onSaveEditorPrefs = viewModel::setEditorPrefs,
                        onSaveServerUrl = viewModel::setCloudServerUrl,
                        onTestServerConnection = viewModel::testCloudServerConnection,
                        onReplayOnboarding = viewModel::replayOnboarding
                    )

                    AppDestination.ACCOUNT -> AccountScreen(
                        displayName = profile?.displayName ?: displayName,
                        email = email,
                        role = effectiveRole,
                        tickets = supportTickets,
                        onBack = { viewModel.navigateBack() },
                        onUpdateDisplayName = viewModel::updateDisplayName,
                        onSendPasswordReset = viewModel::sendAccountPasswordReset,
                        onSubmitTicket = viewModel::submitTicket,
                        onDeleteTicket = viewModel::deleteSupportTicket,
                        onSignOut = onSignOut
                    )
                }
            }
        }
    }
}

@Composable
private fun NexoraSplashScreen(isOnline: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NexoraAnimatedLogo(size = 120.dp)
            Text(
                text = "Nexora IDE",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Imagine. Code. Build. Deploy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isOnline) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                )
                Text(
                    text = if (isOnline) "Connected • Loading workspace..." else "Offline mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun isDeviceOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}
