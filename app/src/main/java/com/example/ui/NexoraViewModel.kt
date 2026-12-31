package com.example.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import com.example.ai.NexoraAiService
import com.example.core.NexoraKeyVault
import com.example.core.ProviderApiKey
import com.example.core.unwrapFirestoreError
import com.example.data.AgentMode
import com.example.data.AiModelRecord
import com.example.data.AppDestination
import com.example.data.BuildJob
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.IdeProject
import com.example.data.LocalExportArtifact
import com.example.data.NexoraCatalog
import com.example.data.NexoraPreferences
import com.example.data.NexoraRepository
import com.example.data.PackageJob
import com.example.data.PermissionMode
import com.example.data.ProjectCategory
import com.example.data.ProjectCheckpoint
import com.example.data.ProjectFile
import com.example.data.RuntimeConfig
import com.example.data.SUPER_ADMIN_EMAIL
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.data.WorkspaceTab
import com.example.ui.theme.ThemePreference
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "NexoraViewModel"

data class AiStreamState(
    val isGenerating: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val statusLabel: String = ""
)

data class NexoraUiState(
    val destination: AppDestination = AppDestination.HOME,
    val backStack: List<AppDestination> = emptyList(),
    val workspaceTab: WorkspaceTab = WorkspaceTab.AGENT,
    val activeProjectId: String? = null,
    val activeConversationId: String? = null,
    val openFileIds: List<String> = emptyList(),
    val activeFileId: String? = null,
    val selectedModelId: String = "auto",
    val selectedAgentMode: AgentMode = AgentMode.AGENT,
    val selectedPermissionMode: PermissionMode = PermissionMode.ASK,
    val promptDraft: String = "",
    val terminalLines: List<String> = listOf(
        "Nexora IDE Cloud Terminal (Configuration Console)",
        "Status: No external Docker Linux server endpoint configured.",
        "Tip: Configure your remote WebSocket server in Settings to run live bash, npm, flutter, or gradlew commands.",
        "Local commands available: help, status, ls, tree, cat, touch, rm, pwd, whoami, date, echo, build-cmd, pkg-cmd, clear"
    ),
    val localExports: List<LocalExportArtifact> = emptyList(),
    val attachedFileName: String = "",
    val attachedFileContent: String = "",
    val serverCheckStatus: String? = null,
    val isCheckingServer: Boolean = false,
    val apiKeys: List<ProviderApiKey> = emptyList(),
    val testingKeyId: String? = null,
    val adminUsers: List<UserProfile> = emptyList(),
    val adminTickets: List<SupportTicket> = emptyList(),
    val adminLoading: Boolean = false,
    val adminGlobalNote: String? = null,
    val snackbarMessage: String? = null,
    val isBusy: Boolean = false,
    val aiStream: AiStreamState = AiStreamState()
)

@OptIn(ExperimentalCoroutinesApi::class)
class NexoraViewModel(
    private val repository: NexoraRepository,
    private val aiService: NexoraAiService,
    private val preferences: NexoraPreferences,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserName: String,
    private val currentUserPhoto: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(NexoraUiState())
    val uiState: StateFlow<NexoraUiState> = _uiState.asStateFlow()

    private val _activeProjectIdFlow = MutableStateFlow<String?>(null)
    private val _activeConversationIdFlow = MutableStateFlow<String?>(null)
    private var activeAiJob: Job? = null

    val isAdminUser: Boolean
        get() = currentUserEmail.equals(SUPER_ADMIN_EMAIL, ignoreCase = true) ||
            profile.value?.role in listOf("ADMIN", "SUPER_ADMIN")

    val profile: StateFlow<UserProfile?> = repository.observeProfile(currentUserId)
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "Profile observe error", root)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val projects: StateFlow<List<IdeProject>> = repository.observeProjects(currentUserId)
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "Projects observe error", root)
            postMessage(root.message ?: "Failed to sync projects.")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations(currentUserId)
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "Conversations observe error", root)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val aiModels: StateFlow<List<AiModelRecord>> = repository.observeAiModels()
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "AI models observe error", root)
            emit(NexoraCatalog.defaultModels)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NexoraCatalog.defaultModels)

    val runtimeConfigs: StateFlow<List<RuntimeConfig>> = repository.observeRuntimeConfigs(currentUserId)
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "Runtime configs observe error", root)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val projectFiles: StateFlow<List<ProjectFile>> = _activeProjectIdFlow
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeProjectFiles(currentUserId, projectId)
                .catch { err ->
                    val root = unwrapFirestoreError(err) ?: throw err
                    Log.w(TAG, "Project files observe error", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val checkpoints: StateFlow<List<ProjectCheckpoint>> = _activeProjectIdFlow
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeCheckpoints(currentUserId, projectId)
                .catch { err ->
                    val root = unwrapFirestoreError(err) ?: throw err
                    Log.w(TAG, "Checkpoints observe error", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val buildJobs: StateFlow<List<BuildJob>> = _activeProjectIdFlow
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeBuildJobs(currentUserId, projectId)
                .catch { err ->
                    val root = unwrapFirestoreError(err) ?: throw err
                    Log.w(TAG, "Build jobs observe error", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val packageJobs: StateFlow<List<PackageJob>> = _activeProjectIdFlow
        .flatMapLatest { projectId ->
            if (projectId.isNullOrBlank()) flowOf(emptyList())
            else repository.observePackageJobs(currentUserId, projectId)
                .catch { err ->
                    val root = unwrapFirestoreError(err) ?: throw err
                    Log.w(TAG, "Package jobs observe error", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeMessages: StateFlow<List<ChatMessage>> = _activeConversationIdFlow
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(currentUserId, convId)
                .catch { err ->
                    val root = unwrapFirestoreError(err) ?: throw err
                    Log.w(TAG, "Messages observe error", root)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cloudServerUrl: StateFlow<String> = preferences.cloudServerUrl
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "")

    val supportTickets: StateFlow<List<SupportTicket>> = repository.observeSupportTickets(currentUserId)
        .catch { err ->
            val root = unwrapFirestoreError(err) ?: throw err
            Log.w(TAG, "Support tickets observe error", root)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                displayName = currentUserName,
                email = currentUserEmail,
                photoUrl = currentUserPhoto
            )
        }
    }

    // --- Navigation ---

    fun navigateTo(destination: AppDestination, clearStack: Boolean = false) {
        _uiState.update { state ->
            if (state.destination == destination) state
            else if (clearStack || destination == AppDestination.HOME) {
                state.copy(destination = destination, backStack = emptyList())
            } else {
                state.copy(
                    destination = destination,
                    backStack = state.backStack + state.destination
                )
            }
        }
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value
        if (current.backStack.isEmpty()) {
            if (current.destination != AppDestination.HOME) {
                _uiState.update { it.copy(destination = AppDestination.HOME) }
                return true
            }
            return false
        }
        _uiState.update { state ->
            val previous = state.backStack.last()
            state.copy(
                destination = previous,
                backStack = state.backStack.dropLast(1)
            )
        }
        return true
    }

    fun selectWorkspaceTab(tab: WorkspaceTab) {
        _uiState.update { it.copy(workspaceTab = tab) }
    }

    fun postMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // --- Selectors ---

    fun updatePromptDraft(text: String) {
        _uiState.update { it.copy(promptDraft = text) }
    }

    fun appendPromptText(extra: String) {
        _uiState.update { state ->
            val next = if (state.promptDraft.isBlank()) extra else "${state.promptDraft} $extra"
            state.copy(promptDraft = next)
        }
    }

    fun attachFileFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    var name = uri.lastPathSegment?.substringAfterLast('/') ?: "attached_file"
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) {
                                val resolved = c.getString(idx)
                                if (!resolved.isNullOrBlank()) name = resolved
                            }
                        }
                    }
                    val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = ByteArray(12_000)
                        val read = input.read(buffer)
                        if (read > 0) buffer.copyOf(read) else ByteArray(0)
                    } ?: ByteArray(0)
                    val isLikelyBinary = bytes.any { it == 0.toByte() }
                    val content = if (isLikelyBinary) {
                        "[Binary file attached: $name (${bytes.size}+ bytes)]"
                    } else {
                        bytes.toString(Charsets.UTF_8)
                    }
                    name to content
                }
            }
            loaded.onSuccess { (name, content) ->
                _uiState.update {
                    it.copy(
                        attachedFileName = name,
                        attachedFileContent = content
                    )
                }
                postMessage("Attached $name (${content.length} chars)")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not read attached file.")
            }
        }
    }

    fun clearAttachment() {
        _uiState.update { it.copy(attachedFileName = "", attachedFileContent = "") }
    }

    fun selectModel(modelId: String) {
        _uiState.update { it.copy(selectedModelId = modelId) }
        viewModelScope.launch { repository.updateProfilePreferences(defaultModel = modelId) }
    }

    fun selectAgentMode(mode: AgentMode) {
        _uiState.update { it.copy(selectedAgentMode = mode) }
        viewModelScope.launch { repository.updateProfilePreferences(agentMode = mode.name) }
    }

    fun selectPermissionMode(permission: PermissionMode) {
        _uiState.update { it.copy(selectedPermissionMode = permission) }
    }

    fun selectActiveProject(projectId: String?, openWorkspace: Boolean = false) {
        _activeProjectIdFlow.value = projectId
        _uiState.update { state ->
            state.copy(
                activeProjectId = projectId,
                openFileIds = emptyList(),
                activeFileId = null,
                destination = if (openWorkspace && projectId != null) AppDestination.WORKSPACE else state.destination,
                backStack = if (openWorkspace && projectId != null && state.destination != AppDestination.WORKSPACE) {
                    state.backStack + state.destination
                } else state.backStack,
                workspaceTab = if (openWorkspace) WorkspaceTab.AGENT else state.workspaceTab
            )
        }
    }

    fun openConversation(conversation: Conversation) {
        _activeConversationIdFlow.value = conversation.id
        if (conversation.projectId.isNotBlank()) {
            _activeProjectIdFlow.value = conversation.projectId
        }
        _uiState.update { state ->
            state.copy(
                activeConversationId = conversation.id,
                activeProjectId = conversation.projectId.ifBlank { state.activeProjectId },
                workspaceTab = WorkspaceTab.AGENT,
                destination = AppDestination.WORKSPACE,
                backStack = if (state.destination != AppDestination.WORKSPACE) state.backStack + state.destination else state.backStack
            )
        }
    }

    fun startNewChat() {
        _activeConversationIdFlow.value = null
        _uiState.update {
            it.copy(
                activeConversationId = null,
                aiStream = AiStreamState(),
                destination = AppDestination.HOME,
                backStack = emptyList()
            )
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
                .onSuccess {
                    if (_activeConversationIdFlow.value == conversationId) {
                        _activeConversationIdFlow.value = null
                        _uiState.update { it.copy(activeConversationId = null) }
                    }
                    postMessage("Conversation deleted.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun openPreviewWithAgentPrompt() {
        val project = projects.value.firstOrNull { it.id == _activeProjectIdFlow.value }
        val prompt = if (project != null) {
            "Create a single self-contained index.html preview prototype for '${project.name}' (${project.framework}) with modern inline CSS and interactive JavaScript."
        } else {
            "Create a modern single self-contained index.html web app prototype with inline CSS and JavaScript."
        }
        _uiState.update {
            it.copy(
                promptDraft = prompt,
                destination = AppDestination.WORKSPACE,
                workspaceTab = WorkspaceTab.AGENT
            )
        }
        postMessage("Ready to generate live preview. Tap Send!")
    }

    // --- Create & Manage Projects ---

    fun createProjectAndScaffold(
        name: String,
        category: ProjectCategory,
        framework: String,
        packageName: String,
        initialPrompt: String,
        modelId: String
    ) {
        if (name.isBlank()) {
            postMessage("Enter a project name to continue.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    aiStream = AiStreamState(
                        isGenerating = true,
                        statusLabel = "Creating workspace & generating starter files..."
                    )
                )
            }
            val projectRes = repository.createProject(
                name = name,
                category = category,
                framework = framework,
                packageName = if (category == ProjectCategory.WEBSITE) "" else packageName,
                initialPrompt = initialPrompt,
                modelId = modelId
            )
            projectRes.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        aiStream = AiStreamState(errorMessage = err.localizedMessage ?: "Failed to create project.")
                    )
                }
                postMessage(err.localizedMessage ?: "Failed to create project.")
                return@launch
            }
            val projectId = projectRes.getOrThrow()
            _activeProjectIdFlow.value = projectId

            val convId = repository.createConversation(
                title = name,
                projectId = projectId,
                mode = AgentMode.AGENT.name,
                modelId = modelId,
                permissionMode = _uiState.value.selectedPermissionMode.name
            ).getOrNull()
            _activeConversationIdFlow.value = convId

            _uiState.update { state ->
                state.copy(
                    activeProjectId = projectId,
                    activeConversationId = convId,
                    selectedModelId = modelId,
                    destination = AppDestination.WORKSPACE,
                    workspaceTab = WorkspaceTab.AGENT,
                    backStack = listOf(AppDestination.HOME)
                )
            }

            if (initialPrompt.isNotBlank() && convId != null) {
                repository.appendMessage(
                    conversationId = convId,
                    senderRole = "USER",
                    content = initialPrompt,
                    mode = AgentMode.AGENT.name,
                    modelId = modelId
                )
                val scaffoldRes = aiService.generateProjectScaffold(name, framework, initialPrompt)
                scaffoldRes.onSuccess { plan ->
                    val savedCount = repository.saveGeneratedFilesBatch(projectId, plan.files).getOrDefault(0)
                    repository.createCheckpoint(
                        projectId = projectId,
                        label = "Initial AI Scaffold",
                        summary = plan.summary.take(400),
                        fileCount = savedCount.toLong()
                    )
                    val formatted = buildString {
                        appendLine(plan.summary)
                        appendLine()
                        appendLine("Generated $savedCount files synced to Cloud Firestore:")
                        plan.files.forEach { appendLine("• ${it.path}") }
                    }
                    repository.appendMessage(
                        conversationId = convId,
                        senderRole = "AGENT",
                        content = formatted,
                        mode = AgentMode.AGENT.name,
                        modelId = modelId,
                        planSteps = plan.planSteps
                    )
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            aiStream = AiStreamState(isGenerating = false)
                        )
                    }
                    postMessage("Generated $savedCount files for $name.")
                }.onFailure { err ->
                    repository.appendMessage(
                        conversationId = convId,
                        senderRole = "SYSTEM",
                        content = "Project created. AI scaffold failed: ${err.localizedMessage ?: "Unknown error"}",
                        mode = AgentMode.AGENT.name,
                        modelId = modelId
                    )
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            aiStream = AiStreamState(
                                isGenerating = false,
                                errorMessage = err.localizedMessage ?: "AI scaffold failed."
                            )
                        )
                    }
                }
            } else {
                // Save clean starter README so file explorer is never empty
                repository.saveProjectFile(
                    projectId = projectId,
                    filePath = "README.md",
                    content = "# $name\n\nFramework: $framework\n\nCreated with Nexora IDE. Use the AI Agent tab to generate source files.\n",
                    gitStatus = "ADDED"
                )
                repository.updateProjectMeta(projectId = projectId, fileCount = 1L, sizeBytes = 128L)
                _uiState.update { it.copy(isBusy = false, aiStream = AiStreamState()) }
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        viewModelScope.launch {
            repository.updateProjectMeta(projectId = projectId, name = newName)
                .onSuccess { postMessage("Project renamed.") }
                .onFailure { postMessage(it.localizedMessage ?: "Rename failed.") }
        }
    }

    fun toggleArchiveProject(project: IdeProject) {
        viewModelScope.launch {
            repository.updateProjectMeta(projectId = project.id, archived = !project.archived)
                .onSuccess { postMessage(if (!project.archived) "Project archived." else "Project restored.") }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onSuccess {
                    if (_activeProjectIdFlow.value == projectId) {
                        selectActiveProject(null)
                    }
                    postMessage("Project deleted.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    // --- AI Coding Agent Prompt Execution ---

    fun sendPrompt(overrideText: String? = null) {
        val state = _uiState.value
        val prompt = (overrideText ?: state.promptDraft).trim()
        if (prompt.isEmpty() || state.aiStream.isGenerating) return

        _uiState.update { it.copy(promptDraft = "") }

        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            val activeProject = projects.value.firstOrNull { it.id == state.activeProjectId }
            var convId = state.activeConversationId
            if (convId.isNullOrBlank()) {
                val created = repository.createConversation(
                    title = prompt.take(48),
                    projectId = activeProject?.id ?: "",
                    mode = state.selectedAgentMode.name,
                    modelId = state.selectedModelId,
                    permissionMode = state.selectedPermissionMode.name
                )
                convId = created.getOrNull()
                if (convId == null) {
                    postMessage("Could not start conversation.")
                    return@launch
                }
                _activeConversationIdFlow.value = convId
                _uiState.update {
                    it.copy(
                        activeConversationId = convId,
                        destination = AppDestination.WORKSPACE,
                        workspaceTab = WorkspaceTab.AGENT,
                        backStack = if (it.destination != AppDestination.WORKSPACE) it.backStack + it.destination else it.backStack
                    )
                }
            }

            repository.appendMessage(
                conversationId = convId,
                senderRole = "USER",
                content = prompt,
                mode = state.selectedAgentMode.name,
                modelId = state.selectedModelId
            )

            _uiState.update {
                it.copy(
                    aiStream = AiStreamState(
                        isGenerating = true,
                        streamingText = "",
                        statusLabel = "${state.selectedAgentMode.label} thinking..."
                    )
                )
            }

            val attachedName = state.attachedFileName
            val attachedContent = state.attachedFileContent
            _uiState.update { it.copy(attachedFileName = "", attachedFileContent = "") }

            val result = aiService.streamAgentResponse(
                userPrompt = prompt,
                mode = state.selectedAgentMode,
                permissionMode = state.selectedPermissionMode,
                selectedModelId = state.selectedModelId,
                projectContextName = activeProject?.name ?: "",
                projectFramework = activeProject?.framework ?: "",
                existingFiles = projectFiles.value,
                attachedFileName = attachedName,
                attachedFileContent = attachedContent,
                onChunk = { accumulated ->
                    _uiState.update {
                        it.copy(
                            aiStream = AiStreamState(
                                isGenerating = true,
                                streamingText = accumulated,
                                statusLabel = "Streaming response..."
                            )
                        )
                    }
                }
            )

            result.onSuccess { fullText ->
                repository.appendMessage(
                    conversationId = convId,
                    senderRole = "AGENT",
                    content = fullText,
                    mode = state.selectedAgentMode.name,
                    modelId = state.selectedModelId
                )
                _uiState.update {
                    it.copy(aiStream = AiStreamState(isGenerating = false))
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val errMsg = err.localizedMessage ?: "AI request failed."
                _uiState.update {
                    it.copy(aiStream = AiStreamState(isGenerating = false, errorMessage = errMsg))
                }
                postMessage(errMsg)
            }
        }
    }

    fun stopAgentGeneration() {
        activeAiJob?.cancel()
        activeAiJob = null
        _uiState.update {
            it.copy(aiStream = AiStreamState(isGenerating = false, statusLabel = "Stopped"))
        }
    }

    // --- File Explorer & Code Editor ---

    fun openFileInEditor(file: ProjectFile, navigateToEditor: Boolean = true) {
        if (file.directory) return
        _uiState.update { state ->
            val updatedTabs = if (file.id in state.openFileIds) state.openFileIds else state.openFileIds + file.id
            state.copy(
                openFileIds = updatedTabs,
                activeFileId = file.id,
                destination = if (navigateToEditor) AppDestination.CODE_EDITOR else state.destination,
                backStack = if (navigateToEditor && state.destination != AppDestination.CODE_EDITOR) {
                    state.backStack + state.destination
                } else state.backStack
            )
        }
    }

    fun closeFileTab(fileId: String) {
        _uiState.update { state ->
            val nextTabs = state.openFileIds.filterNot { it == fileId }
            val nextActive = if (state.activeFileId == fileId) nextTabs.lastOrNull() else state.activeFileId
            state.copy(openFileIds = nextTabs, activeFileId = nextActive)
        }
    }

    fun saveFile(filePath: String, content: String, isDirectory: Boolean = false, existingId: String? = null) {
        val projectId = _activeProjectIdFlow.value ?: run {
            postMessage("Select or create a project first.")
            return
        }
        viewModelScope.launch {
            repository.saveProjectFile(
                projectId = projectId,
                filePath = filePath,
                content = content,
                gitStatus = if (existingId == null) "ADDED" else "MODIFIED",
                isDirectory = isDirectory,
                existingFileId = existingId
            ).onSuccess { savedId ->
                if (!isDirectory) {
                    _uiState.update { s ->
                        val tabs = if (savedId in s.openFileIds) s.openFileIds else s.openFileIds + savedId
                        s.copy(openFileIds = tabs, activeFileId = savedId)
                    }
                }
                postMessage("Saved $filePath")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not save file.")
            }
        }
    }

    fun saveMultipleFiles(specs: List<Pair<String, String>>) {
        val projectId = _activeProjectIdFlow.value ?: run {
            postMessage("Select or create a project first.")
            return
        }
        if (specs.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            for ((path, content) in specs) {
                val res = repository.saveProjectFile(
                    projectId = projectId,
                    filePath = path,
                    content = content,
                    gitStatus = "ADDED"
                )
                if (res.isSuccess) count++
            }
            postMessage("Saved $count of ${specs.size} files to project.")
        }
    }

    fun deleteFile(fileId: String) {
        val projectId = _activeProjectIdFlow.value ?: return
        viewModelScope.launch {
            repository.deleteProjectFile(projectId, fileId)
                .onSuccess {
                    closeFileTab(fileId)
                    postMessage("File deleted.")
                }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun renameFile(file: ProjectFile, newPath: String) {
        val clean = newPath.trim().trimStart('/')
        if (clean.isEmpty()) return
        saveFile(
            filePath = clean,
            content = file.content,
            isDirectory = file.directory,
            existingId = file.id
        )
    }

    fun createCheckpoint(label: String, summary: String) {
        val projectId = _activeProjectIdFlow.value ?: return
        viewModelScope.launch {
            repository.createCheckpoint(
                projectId = projectId,
                label = label,
                summary = summary,
                fileCount = projectFiles.value.size.toLong()
            ).onSuccess { postMessage("Checkpoint created.") }
                .onFailure { postMessage(it.localizedMessage ?: "Checkpoint failed.") }
        }
    }

    fun deleteCheckpoint(checkpointId: String) {
        val projectId = _activeProjectIdFlow.value ?: return
        viewModelScope.launch {
            repository.deleteCheckpoint(projectId, checkpointId)
                .onSuccess { postMessage("Checkpoint deleted.") }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    // --- Packages & Runtimes ---

    fun addPackageSpec(manager: String, packageName: String, version: String, command: String) {
        val projectId = _activeProjectIdFlow.value ?: run {
            postMessage("Select a project first to attach package specs.")
            return
        }
        viewModelScope.launch {
            repository.addPackageSpec(projectId, manager, packageName, version, command)
                .onSuccess { postMessage("Added $packageName ($manager) to project specs.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to save package spec.") }
        }
    }

    fun removePackageSpec(pkgId: String) {
        val projectId = _activeProjectIdFlow.value ?: return
        viewModelScope.launch {
            repository.removePackageSpec(projectId, pkgId)
                .onSuccess { postMessage("Package spec removed.") }
        }
    }

    fun saveRuntimeConfig(id: String, name: String, version: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.saveRuntimeConfig(id, name, version, enabled)
                .onSuccess { postMessage("$name runtime preference saved.") }
                .onFailure { postMessage(it.localizedMessage ?: "Failed to save runtime.") }
        }
    }

    // --- Build & ZIP Export / Import ---

    fun recordBuildConfiguration(
        format: String,
        buildMode: String,
        versionName: String,
        versionCode: Long,
        context: Context
    ) {
        val project = projects.value.firstOrNull { it.id == _activeProjectIdFlow.value } ?: run {
            postMessage("Select a project first.")
            return
        }
        val command = NexoraCatalog.buildCommandFor(project.framework, format, buildMode)
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            if (format == "ZIP") {
                val exportRes = repository.exportProjectToZip(context, project.name, projectFiles.value)
                exportRes.onSuccess { artifact ->
                    repository.saveBuildJob(
                        projectId = project.id,
                        format = "ZIP",
                        buildMode = buildMode,
                        status = "EXPORTED",
                        command = command,
                        versionName = versionName,
                        versionCode = versionCode,
                        checksum = artifact.sha256,
                        logs = "Exported ${artifact.fileName} (${artifact.sizeBytes} bytes)\nSHA-256: ${artifact.sha256}"
                    )
                    refreshExports(context)
                    postMessage("Exported ${artifact.fileName}")
                }.onFailure { err ->
                    postMessage(err.localizedMessage ?: "ZIP export failed.")
                }
            } else {
                val note = "Build configuration saved. APK/AAB compilation requires an external Docker Linux build server running: $command"
                repository.saveBuildJob(
                    projectId = project.id,
                    format = format,
                    buildMode = buildMode,
                    status = "CONFIGURED",
                    command = command,
                    versionName = versionName,
                    versionCode = versionCode,
                    logs = note
                ).onSuccess {
                    postMessage("Saved $buildMode $format build configuration.")
                }.onFailure { err ->
                    postMessage(err.localizedMessage ?: "Could not save build config.")
                }
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    fun refreshExports(context: Context) {
        val exports = repository.listLocalExports(context)
        _uiState.update { it.copy(localExports = exports) }
    }

    fun deleteExport(context: Context, filePath: String) {
        if (repository.deleteLocalExport(filePath)) {
            refreshExports(context)
            postMessage("Export removed.")
        }
    }

    fun deleteBuildJob(jobId: String) {
        val projectId = _activeProjectIdFlow.value ?: return
        viewModelScope.launch {
            repository.deleteBuildJob(projectId, jobId)
                .onSuccess { postMessage("Build log removed.") }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun importZipProject(context: Context, uri: Uri, customName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val entriesRes = repository.readZipEntriesFromUri(context, uri)
            entriesRes.onSuccess { files ->
                if (files.isEmpty()) {
                    postMessage("ZIP file contained no readable source files.")
                    _uiState.update { it.copy(isBusy = false) }
                    return@launch
                }
                val hasPackageJson = files.any { it.path.endsWith("package.json") }
                val hasPubspec = files.any { it.path.endsWith("pubspec.yaml") }
                val hasGradle = files.any { it.path.endsWith("build.gradle.kts") || it.path.endsWith("build.gradle") }
                val (category, framework) = when {
                    hasPubspec -> ProjectCategory.ANDROID_APP to "Flutter Dart"
                    hasGradle -> ProjectCategory.ANDROID_APP to "Kotlin Compose"
                    hasPackageJson -> ProjectCategory.WEBSITE to "React Vite"
                    else -> ProjectCategory.WEBSITE to "HTML, CSS, JavaScript"
                }
                val projectId = repository.createProject(
                    name = customName.ifBlank { "Imported Project" },
                    category = category,
                    framework = framework,
                    packageName = "",
                    initialPrompt = "Imported from local ZIP archive (${files.size} files)",
                    modelId = _uiState.value.selectedModelId
                ).getOrNull()
                if (projectId != null) {
                    val saved = repository.saveGeneratedFilesBatch(projectId, files).getOrDefault(0)
                    selectActiveProject(projectId, openWorkspace = true)
                    postMessage("Imported $saved files ($framework).")
                }
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to import ZIP.")
            }
            _uiState.update { it.copy(isBusy = false) }
        }
    }

    // --- Terminal Console (Transparent Local Utility Commands) ---

    fun runTerminalCommand(rawCommand: String) {
        val cmd = rawCommand.trim()
        if (cmd.isEmpty()) return
        val currentLines = _uiState.value.terminalLines
        val project = projects.value.firstOrNull { it.id == _activeProjectIdFlow.value }
        val responseLines = when {
            cmd == "clear" -> {
                _uiState.update { it.copy(terminalLines = listOf("Terminal cleared. Type 'help' for available commands.")) }
                return
            }
            cmd == "help" -> listOf(
                "$ $cmd",
                "Local commands: help, status, ls, tree, cat <file>, touch <file>, rm <file>, pwd, whoami, date, echo <text>, build-cmd, pkg-cmd, clear",
                "Remote execution (bash, npm, flutter, gradlew) requires an external Cloud Linux server configured in Settings."
            )
            cmd == "status" -> listOf(
                "$ $cmd",
                "Cloud Server URL: ${cloudServerUrl.value.ifBlank { "Not configured" }}",
                "Firestore Sync: Connected (project: ${project?.name ?: "No active project"})",
                "Files indexed: ${projectFiles.value.size} | Packages queued: ${packageJobs.value.size}"
            )
            cmd == "whoami" -> listOf(
                "$ $cmd",
                "${currentUserName.ifBlank { "Developer" }} <$currentUserEmail>"
            )
            cmd == "date" -> listOf(
                "$ $cmd",
                java.text.SimpleDateFormat("EEE MMM dd HH:mm:ss z yyyy", java.util.Locale.getDefault()).format(java.util.Date())
            )
            cmd.startsWith("echo ") -> listOf(
                "$ $cmd",
                cmd.removePrefix("echo ")
            )
            cmd == "pwd" -> listOf(
                "$ $cmd",
                "/workspace/${project?.name?.replace(" ", "_")?.lowercase() ?: "nexora"}"
            )
            cmd == "ls" -> listOf("$ $cmd") + if (projectFiles.value.isEmpty()) {
                listOf("(no files yet)")
            } else {
                projectFiles.value.map { "  ${if (it.directory) "[D]" else "[F]"} ${it.path}" }
            }
            cmd == "tree" -> listOf("$ $cmd", project?.name ?: "workspace") + if (projectFiles.value.isEmpty()) {
                listOf("  └── (empty)")
            } else {
                projectFiles.value.mapIndexed { idx, file ->
                    val branch = if (idx == projectFiles.value.lastIndex) "└── " else "├── "
                    "  $branch${file.path} (${file.content.length} B)"
                }
            }
            cmd.startsWith("cat ") -> {
                val target = cmd.removePrefix("cat ").trim()
                val file = projectFiles.value.firstOrNull {
                    it.path.equals(target, ignoreCase = true) || it.name.equals(target, ignoreCase = true)
                }
                if (file == null) listOf("$ $cmd", "cat: $target: No such file in active project")
                else listOf("$ $cmd") + file.content.lines().take(35)
            }
            cmd.startsWith("touch ") -> {
                val target = cmd.removePrefix("touch ").trim()
                if (project == null) {
                    listOf("$ $cmd", "Error: Select an active project first.")
                } else if (target.isBlank()) {
                    listOf("$ $cmd", "Usage: touch <relative/path>")
                } else {
                    saveFile(target, "", isDirectory = false)
                    listOf("$ $cmd", "✓ Created $target in Firestore workspace.")
                }
            }
            cmd.startsWith("rm ") -> {
                val target = cmd.removePrefix("rm ").trim()
                val file = projectFiles.value.firstOrNull {
                    it.path.equals(target, ignoreCase = true) || it.name.equals(target, ignoreCase = true)
                }
                if (file == null) listOf("$ $cmd", "rm: $target: No such file")
                else {
                    deleteFile(file.id)
                    listOf("$ $cmd", "✓ Removed ${file.path}")
                }
            }
            cmd == "build-cmd" -> listOf(
                "$ $cmd",
                "Recommended command: ${NexoraCatalog.buildCommandFor(project?.framework ?: "HTML, CSS, JavaScript", "APK", "DEBUG")}"
            )
            cmd == "pkg-cmd" -> listOf("$ $cmd") + if (packageJobs.value.isEmpty()) {
                listOf("No package specs queued.")
            } else {
                packageJobs.value.map { "  ${it.command} [${it.status}]" }
            }
            else -> listOf(
                "$ $cmd",
                "Execution blocked: No remote Docker Linux WebSocket endpoint is configured.",
                "Go to Settings -> Cloud Execution Server to attach a remote shell host."
            )
        }
        _uiState.update { it.copy(terminalLines = (currentLines + responseLines).takeLast(120)) }
    }

    // --- Settings, Admin, Support ---

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            preferences.setThemePreference(theme)
            repository.updateProfilePreferences(themeMode = theme.name)
        }
    }

    fun setLanguageCode(code: String) {
        viewModelScope.launch {
            preferences.setLanguageCode(code)
            repository.updateProfilePreferences(language = code)
        }
    }

    fun setEditorPrefs(fontSize: Long, tabSize: Long, autoSave: Boolean) {
        viewModelScope.launch {
            repository.updateProfilePreferences(
                editorFontSize = fontSize,
                tabSize = tabSize,
                autoSave = autoSave
            ).onSuccess { postMessage("Editor settings updated.") }
        }
    }

    fun setCloudServerUrl(url: String) {
        viewModelScope.launch {
            preferences.setCloudServerUrl(url)
            _uiState.update { it.copy(serverCheckStatus = null) }
            postMessage("Cloud endpoint saved.")
        }
    }

    fun testCloudServerConnection(rawUrl: String) {
        val clean = rawUrl.trim()
        val parsed = runCatching { URI(clean) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (parsed == null || (scheme != "https" && scheme != "http") || parsed.host.isNullOrBlank()) {
            _uiState.update { it.copy(serverCheckStatus = "Invalid URL. Enter a valid https:// or http:// endpoint.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingServer = true, serverCheckStatus = "Checking reachability...") }
            val statusText = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val start = System.currentTimeMillis()
                    conn = (parsed.toURL().openConnection() as HttpURLConnection).apply {
                        requestMethod = "HEAD"
                        connectTimeout = 5000
                        readTimeout = 5000
                        instanceFollowRedirects = true
                    }
                    val code = conn.responseCode
                    val elapsed = System.currentTimeMillis() - start
                    if (code in 200..399) {
                        "Online • HTTP $code (${elapsed}ms)"
                    } else {
                        "Reachable • HTTP $code (${elapsed}ms)"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    "Unreachable: ${e.localizedMessage ?: e.javaClass.simpleName}"
                } finally {
                    conn?.disconnect()
                }
            }
            _uiState.update { it.copy(isCheckingServer = false, serverCheckStatus = statusText) }
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            preferences.setOnboardingCompleted(false)
        }
    }

    fun deleteSupportTicket(ticketId: String) {
        viewModelScope.launch {
            repository.deleteSupportTicket(ticketId)
                .onSuccess { postMessage("Ticket removed.") }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun submitTicket(type: String, subject: String, message: String) {
        if (subject.isBlank() || message.isBlank()) {
            postMessage("Please enter both subject and message.")
            return
        }
        viewModelScope.launch {
            repository.submitSupportTicket(type, subject, message)
                .onSuccess { postMessage("Ticket submitted.") }
                .onFailure { postMessage(it.localizedMessage ?: "Submission failed.") }
        }
    }

    fun updateDisplayName(newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) {
            postMessage("Display name cannot be empty.")
            return
        }
        viewModelScope.launch {
            try {
                Firebase.auth.currentUser?.updateProfile(
                    userProfileChangeRequest { displayName = clean }
                )?.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Auth profile name update skipped: ${e.message}")
            }
            repository.updateProfilePreferences(displayName = clean)
                .onSuccess { postMessage("Profile name updated.") }
                .onFailure { postMessage(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun sendAccountPasswordReset() {
        val email = currentUserEmail.trim()
        if (email.isEmpty()) {
            postMessage("No email address linked to this account.")
            return
        }
        viewModelScope.launch {
            try {
                Firebase.auth.sendPasswordResetEmail(email).await()
                postMessage("Password reset link sent to $email.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                postMessage(e.localizedMessage ?: "Could not send reset email.")
            }
        }
    }

    fun toggleAiModelActive(model: AiModelRecord) {
        viewModelScope.launch {
            repository.upsertAiModel(
                id = model.id.ifBlank { model.modelId },
                provider = model.provider,
                modelId = model.modelId,
                displayName = model.displayName,
                capability = model.capability,
                active = !model.active,
                contextWindow = model.contextWindow
            ).onSuccess { postMessage("${model.displayName} updated.") }
                .onFailure { postMessage(it.localizedMessage ?: "Admin access required.") }
        }
    }

    fun addCustomAiModel(
        provider: String,
        modelId: String,
        displayName: String,
        capability: String,
        contextWindow: String
    ) {
        if (modelId.isBlank() || displayName.isBlank()) {
            postMessage("Model ID and Display Name are required.")
            return
        }
        viewModelScope.launch {
            repository.upsertAiModel(
                id = modelId.trim(),
                provider = provider.trim().ifBlank { "Custom Provider" },
                modelId = modelId.trim(),
                displayName = displayName.trim(),
                capability = capability.trim().ifBlank { "Coding & Reasoning" },
                active = true,
                contextWindow = contextWindow.trim().ifBlank { "128K" }
            ).onSuccess { postMessage("Saved $displayName to catalog.") }
                .onFailure { postMessage(it.localizedMessage ?: "Admin access required.") }
        }
    }

    fun deleteAiModel(modelId: String) {
        viewModelScope.launch {
            repository.deleteAiModel(modelId)
                .onSuccess { postMessage("Model removed from catalog.") }
                .onFailure { postMessage(it.localizedMessage ?: "Delete failed.") }
        }
    }

    // --- Admin Control Center & Encrypted API Key Vault ---

    fun loadAdminData(context: Context) {
        val loadedKeys = NexoraKeyVault.loadKeys(context)
        _uiState.update { it.copy(apiKeys = loadedKeys) }
        if (!isAdminUser) return
        viewModelScope.launch {
            _uiState.update { it.copy(adminLoading = true, adminGlobalNote = null) }
            val usersRes = repository.fetchAllUsersForAdmin()
            val ticketsRes = repository.fetchAllTicketsForAdmin()
            val note = buildList {
                if (usersRes.isFailure) add("Verify your admin email in Firebase Auth to list all users.")
                if (ticketsRes.isFailure) add("Global ticket query unavailable; showing your own tickets.")
            }.joinToString(" ").ifBlank { null }
            _uiState.update { state ->
                state.copy(
                    adminUsers = usersRes.getOrDefault(listOfNotNull(profile.value)),
                    adminTickets = ticketsRes.getOrDefault(supportTickets.value),
                    adminLoading = false,
                    adminGlobalNote = note
                )
            }
        }
    }

    fun addOrUpdateApiKey(
        context: Context,
        provider: String,
        label: String,
        rawKey: String,
        baseUrl: String,
        existingId: String? = null
    ) {
        NexoraKeyVault.addOrUpdateKey(context, provider, label, rawKey, baseUrl, existingId)
            .onSuccess { updated ->
                _uiState.update { it.copy(apiKeys = updated) }
                postMessage("Saved $provider API key in encrypted Keystore vault.")
            }
            .onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not save API key.")
            }
    }

    fun toggleApiKey(context: Context, keyId: String, enabled: Boolean) {
        NexoraKeyVault.toggleKey(context, keyId, enabled)
            .onSuccess { updated ->
                _uiState.update { it.copy(apiKeys = updated) }
            }
    }

    fun deleteApiKey(context: Context, keyId: String) {
        NexoraKeyVault.deleteKey(context, keyId)
            .onSuccess { updated ->
                _uiState.update { it.copy(apiKeys = updated) }
                postMessage("API key deleted from device vault.")
            }
    }

    fun testApiKey(context: Context, entry: ProviderApiKey) {
        viewModelScope.launch {
            _uiState.update { it.copy(testingKeyId = entry.id) }
            val result = NexoraKeyVault.testProviderEndpoint(entry)
            NexoraKeyVault.updateTestStatus(context, entry.id, result)
                .onSuccess { updated ->
                    _uiState.update { it.copy(apiKeys = updated, testingKeyId = null) }
                }
                .onFailure {
                    _uiState.update { it.copy(testingKeyId = null) }
                }
            postMessage("${entry.provider}: $result")
        }
    }

    fun updateUserRole(targetUserId: String, newRole: String) {
        viewModelScope.launch {
            repository.updateUserRole(targetUserId, newRole)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            adminUsers = state.adminUsers.map { u ->
                                if (u.id == targetUserId || u.userId == targetUserId) u.copy(role = newRole) else u
                            }
                        )
                    }
                    postMessage("Updated role to $newRole.")
                }
                .onFailure { err -> postMessage(err.localizedMessage ?: "Role update failed.") }
        }
    }

    fun updateTicketStatus(ticket: SupportTicket, newStatus: String) {
        val ownerId = ticket.userId.ifBlank { currentUserId }
        viewModelScope.launch {
            repository.updateTicketStatus(ownerId, ticket.id, newStatus)
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(
                            adminTickets = state.adminTickets.map { t ->
                                if (t.id == ticket.id) t.copy(status = newStatus) else t
                            }
                        )
                    }
                    postMessage("Ticket marked $newStatus.")
                }
                .onFailure { err -> postMessage(err.localizedMessage ?: "Ticket update failed.") }
        }
    }
}
