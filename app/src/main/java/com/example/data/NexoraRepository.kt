package com.example.data

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class NexoraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to sync with Nexora Cloud.")

    private fun newId(prefix: String): String =
        "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(16)}"

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(80).ifBlank { newId("doc") }

    // --- Profile ---

    fun observeProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else null
            }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        photoUrl: String
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val existing = ref.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().ifBlank { "Nexora Developer" }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to email.take(160),
                    "photoUrl" to photoUrl.take(600),
                    "role" to "USER",
                    "themeMode" to "SYSTEM",
                    "language" to "EN",
                    "defaultModel" to "auto",
                    "agentMode" to "AGENT",
                    "editorFontSize" to 13L,
                    "tabSize" to 4L,
                    "autoSave" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(
        displayName: String? = null,
        themeMode: String? = null,
        language: String? = null,
        defaultModel: String? = null,
        agentMode: String? = null,
        editorFontSize: Long? = null,
        tabSize: Long? = null,
        autoSave: Boolean? = null
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.take(100)?.takeIf { it.isNotEmpty() }?.let { updates["displayName"] = it }
            themeMode?.let { updates["themeMode"] = it }
            language?.let { updates["language"] = it }
            defaultModel?.let { updates["defaultModel"] = it.take(80) }
            agentMode?.let { updates["agentMode"] = it.take(32) }
            editorFontSize?.let { updates["editorFontSize"] = it.coerceIn(10L, 24L) }
            tabSize?.let { updates["tabSize"] = it.coerceIn(2L, 8L) }
            autoSave?.let { updates["autoSave"] = it }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Projects ---

    fun observeProjects(userId: String): Flow<List<IdeProject>> =
        db.collection("users").document(userId).collection("projects")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    IdeProject::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    suspend fun createProject(
        name: String,
        category: ProjectCategory,
        framework: String,
        packageName: String,
        initialPrompt: String,
        modelId: String
    ): Result<String> {
        var path = "users/unknown/projects"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Project name is required." }
            val projectId = newId("proj")
            val ref = db.collection("users").document(uid).collection("projects").document(projectId)
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "category" to category.name,
                "framework" to framework.take(60),
                "packageName" to packageName.trim().take(120),
                "initialPrompt" to initialPrompt.trim().take(4000),
                "modelId" to modelId.ifBlank { "gemini-4-hydrogen" }.take(80),
                "status" to "READY",
                "archived" to false,
                "fileCount" to 0L,
                "sizeBytes" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProjectMeta(
        projectId: String,
        name: String? = null,
        status: String? = null,
        archived: Boolean? = null,
        fileCount: Long? = null,
        sizeBytes: Long? = null
    ): Result<Unit> {
        var path = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("projects").document(projectId)
            path = ref.path
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            name?.trim()?.take(100)?.takeIf { it.isNotEmpty() }?.let { updates["name"] = it }
            status?.let { updates["status"] = it }
            archived?.let { updates["archived"] = it }
            fileCount?.let { updates["fileCount"] = it.coerceIn(0L, 5000L) }
            sizeBytes?.let { updates["sizeBytes"] = it.coerceIn(0L, 1_000_000_000L) }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("projects").document(projectId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Files ---

    fun observeProjectFiles(userId: String, projectId: String): Flow<List<ProjectFile>> =
        db.collection("users").document(userId)
            .collection("projects").document(projectId)
            .collection("files")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ProjectFile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(compareByDescending<ProjectFile> { it.directory }.thenBy { it.path.lowercase() })
            }

    suspend fun saveProjectFile(
        projectId: String,
        filePath: String,
        content: String,
        gitStatus: String = "MODIFIED",
        isDirectory: Boolean = false,
        existingFileId: String? = null
    ): Result<String> {
        var docPath = "users/unknown/projects/$projectId/files"
        return try {
            val uid = requireUserId()
            val cleanPath = filePath.trim().trimStart('/').take(240)
            require(cleanPath.isNotEmpty()) { "File path cannot be empty." }
            val fileName = cleanPath.substringAfterLast('/').take(100)
            val safeContent = content.take(195_000)
            val language = if (isDirectory) "folder" else NexoraCatalog.languageForFileName(fileName)
            val filesCol = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("files")
            val fileId = existingFileId?.takeIf { it.isNotBlank() } ?: sanitizeId("f_$cleanPath")
            val ref = filesCol.document(fileId)
            docPath = ref.path
            val snapshot = ref.get().await()
            if (snapshot.exists()) {
                ref.update(
                    mapOf(
                        "path" to cleanPath,
                        "name" to fileName,
                        "language" to language,
                        "content" to safeContent,
                        "gitStatus" to gitStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "path" to cleanPath,
                        "name" to fileName,
                        "language" to language,
                        "content" to safeContent,
                        "gitStatus" to "ADDED",
                        "directory" to isDirectory,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            syncProjectStats(projectId)
            Result.success(fileId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProjectFile(projectId: String, fileId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/files/$fileId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("files").document(fileId)
            docPath = ref.path
            ref.delete().await()
            syncProjectStats(projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun syncProjectStats(projectId: String) {
        try {
            val uid = requireUserId()
            val filesSnap = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("files")
                .get()
                .await()
            val files = filesSnap.toObjects(ProjectFile::class.java)
            val fileCount = files.count { !it.directory }.toLong()
            val sizeBytes = files.filterNot { it.directory }
                .sumOf { it.content.toByteArray(Charsets.UTF_8).size.toLong() }
            updateProjectMeta(
                projectId = projectId,
                fileCount = fileCount,
                sizeBytes = sizeBytes
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal stats refresh
        }
    }

    suspend fun saveGeneratedFilesBatch(
        projectId: String,
        files: List<GeneratedFileSpec>
    ): Result<Int> {
        return try {
            var count = 0
            var totalBytes = 0L
            for (spec in files) {
                val res = saveProjectFile(
                    projectId = projectId,
                    filePath = spec.path,
                    content = spec.content,
                    gitStatus = "ADDED"
                )
                if (res.isSuccess) {
                    count++
                    totalBytes += spec.content.toByteArray(Charsets.UTF_8).size.toLong()
                }
            }
            updateProjectMeta(
                projectId = projectId,
                status = "READY",
                fileCount = count.toLong(),
                sizeBytes = totalBytes
            )
            Result.success(count)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Checkpoints ---

    fun observeCheckpoints(userId: String, projectId: String): Flow<List<ProjectCheckpoint>> =
        db.collection("users").document(userId)
            .collection("projects").document(projectId)
            .collection("checkpoints")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ProjectCheckpoint::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun createCheckpoint(
        projectId: String,
        label: String,
        summary: String,
        fileCount: Long
    ): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/checkpoints"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("checkpoints").document(newId("chk"))
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "label" to label.trim().ifBlank { "Checkpoint" }.take(120),
                    "summary" to summary.trim().take(500),
                    "fileCount" to fileCount.coerceIn(0L, 5000L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCheckpoint(projectId: String, checkpointId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/checkpoints/$checkpointId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("checkpoints").document(checkpointId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Build Jobs ---

    fun observeBuildJobs(userId: String, projectId: String): Flow<List<BuildJob>> =
        db.collection("users").document(userId)
            .collection("projects").document(projectId)
            .collection("buildJobs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    BuildJob::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun saveBuildJob(
        projectId: String,
        format: String,
        buildMode: String,
        status: String,
        command: String,
        versionName: String,
        versionCode: Long,
        checksum: String = "",
        logs: String = ""
    ): Result<String> {
        var docPath = "users/unknown/projects/$projectId/buildJobs"
        return try {
            val uid = requireUserId()
            val jobId = newId("bld")
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("buildJobs").document(jobId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "format" to format,
                    "buildMode" to buildMode,
                    "status" to status,
                    "command" to command.take(500),
                    "versionName" to versionName.trim().ifBlank { "1.0.0" }.take(32),
                    "versionCode" to versionCode.coerceIn(1L, 999_999L),
                    "checksum" to checksum.take(128),
                    "logs" to logs.take(9_500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(jobId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBuildJob(projectId: String, jobId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/buildJobs/$jobId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("buildJobs").document(jobId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Package Jobs ---

    fun observePackageJobs(userId: String, projectId: String): Flow<List<PackageJob>> =
        db.collection("users").document(userId)
            .collection("projects").document(projectId)
            .collection("packageJobs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    PackageJob::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    suspend fun addPackageSpec(
        projectId: String,
        manager: String,
        packageName: String,
        version: String,
        command: String
    ): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/packageJobs"
        return try {
            val uid = requireUserId()
            val docId = sanitizeId("pkg_${manager}_$packageName")
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("packageJobs").document(docId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "manager" to manager,
                    "packageName" to packageName.trim().take(120),
                    "version" to version.trim().ifBlank { "latest" }.take(40),
                    "command" to command.trim().take(300),
                    "status" to "PENDING_SERVER",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removePackageSpec(projectId: String, pkgId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/packageJobs/$pkgId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("packageJobs").document(pkgId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Conversations & Messages ---

    fun observeConversations(userId: String): Flow<List<Conversation>> =
        db.collection("users").document(userId).collection("conversations")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Conversation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> =
        db.collection("users").document(userId)
            .collection("conversations").document(conversationId)
            .collection("messages")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ChatMessage::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createConversation(
        title: String,
        projectId: String,
        mode: String,
        modelId: String,
        permissionMode: String
    ): Result<String> {
        var docPath = "users/unknown/conversations"
        return try {
            val uid = requireUserId()
            val convId = newId("conv")
            val ref = db.collection("users").document(uid).collection("conversations").document(convId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "projectId" to projectId.take(128),
                    "title" to title.trim().ifBlank { "New Coding Task" }.take(140),
                    "mode" to mode.take(32),
                    "modelId" to modelId.take(80),
                    "permissionMode" to permissionMode.take(32),
                    "messageCount" to 0L,
                    "lastMessagePreview" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendMessage(
        conversationId: String,
        senderRole: String,
        content: String,
        mode: String,
        modelId: String,
        planSteps: List<String> = emptyList()
    ): Result<Unit> {
        var docPath = "users/unknown/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document(newId("msg"))
            docPath = msgRef.path
            val safeContent = content.trim().take(48_000).ifEmpty { "(Empty response)" }
            val safeSteps = planSteps.take(20).map { it.take(160) }
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "senderRole" to senderRole,
                    "content" to safeContent,
                    "mode" to mode.take(32),
                    "modelId" to modelId.take(80),
                    "planSteps" to safeSteps,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            convRef.update(
                mapOf(
                    "messageCount" to FieldValue.increment(1L),
                    "lastMessagePreview" to safeContent.take(220),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var docPath = "users/unknown/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Runtime Configs ---

    fun observeRuntimeConfigs(userId: String): Flow<List<RuntimeConfig>> =
        db.collection("users").document(userId).collection("runtimeConfigs")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    RuntimeConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }

    suspend fun saveRuntimeConfig(
        id: String,
        name: String,
        version: String,
        enabled: Boolean
    ): Result<Unit> {
        var docPath = "users/unknown/runtimeConfigs/$id"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeId(id)
            val ref = db.collection("users").document(uid).collection("runtimeConfigs").document(safeId)
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.take(60),
                    "version" to version.take(40),
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- Support Tickets ---

    fun observeSupportTickets(userId: String): Flow<List<SupportTicket>> =
        db.collection("users").document(userId)
            .collection("supportTickets")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SupportTicket::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun submitSupportTicket(
        ticketType: String,
        subject: String,
        message: String
    ): Result<Unit> {
        var docPath = "users/unknown/supportTickets"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("supportTickets").document(newId("tkt"))
            docPath = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "ticketType" to ticketType,
                    "subject" to subject.trim().take(160),
                    "message" to message.trim().take(4000),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSupportTicket(ticketId: String): Result<Unit> {
        var docPath = "users/unknown/supportTickets/$ticketId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid)
                .collection("supportTickets").document(ticketId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- AI Models Catalog (Admin Managed) ---

    fun observeAiModels(): Flow<List<AiModelRecord>> = flow {
        requireUserId()
        emitAll(
            db.collection("ai_models")
                .snapshots()
                .map { snapshot ->
                    val remote = snapshot.toObjects(
                        AiModelRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    // Merge remote overrides with built-in catalog so toggling one default never hides others
                    val merged = LinkedHashMap<String, AiModelRecord>()
                    NexoraCatalog.defaultModels.forEach { merged[it.modelId] = it }
                    remote.forEach { item ->
                        if (item.modelId.isNotBlank()) merged[item.modelId] = item
                    }
                    merged.values.toList()
                }
        )
    }

    suspend fun upsertAiModel(
        id: String,
        provider: String,
        modelId: String,
        displayName: String,
        capability: String,
        active: Boolean,
        contextWindow: String = "1M"
    ): Result<Unit> {
        val docId = sanitizeId(id)
        val path = "ai_models/$docId"
        return try {
            db.collection("ai_models").document(docId).set(
                mapOf(
                    "provider" to provider.take(60),
                    "modelId" to modelId.take(80),
                    "displayName" to displayName.take(100),
                    "capability" to capability.take(120),
                    "active" to active,
                    "contextWindow" to contextWindow.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAiModel(id: String): Result<Unit> {
        val docId = sanitizeId(id)
        val path = "ai_models/$docId"
        return try {
            db.collection("ai_models").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllUsersForAdmin(): Result<List<UserProfile>> {
        val path = "users"
        return try {
            val snap = db.collection("users").get().await()
            val users = snap.toObjects(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
            Result.success(users)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserRole(targetUserId: String, newRole: String): Result<Unit> {
        val safeRole = newRole.uppercase().takeIf { it in listOf("USER", "ADMIN", "SUPER_ADMIN") } ?: "USER"
        val path = "users/$targetUserId"
        return try {
            db.collection("users").document(targetUserId).update(
                mapOf(
                    "role" to safeRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fetchAllTicketsForAdmin(): Result<List<SupportTicket>> {
        val path = "supportTickets"
        return try {
            val snap = db.collectionGroup("supportTickets").get().await()
            val tickets = snap.toObjects(
                SupportTicket::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.createdAt?.seconds ?: 0L }
            Result.success(tickets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun updateTicketStatus(
        ownerUserId: String,
        ticketId: String,
        newStatus: String
    ): Result<Unit> {
        val safeStatus = newStatus.uppercase().takeIf { it in listOf("OPEN", "IN_REVIEW", "CLOSED") } ?: "OPEN"
        val path = "users/$ownerUserId/supportTickets/$ticketId"
        return try {
            db.collection("users").document(ownerUserId)
                .collection("supportTickets").document(ticketId)
                .update(
                    mapOf(
                        "status" to safeStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Real Local ZIP Export & Import + SHA-256 ---

    suspend fun exportProjectToZip(
        context: Context,
        projectName: String,
        files: List<ProjectFile>
    ): Result<LocalExportArtifact> = withContext(Dispatchers.IO) {
        try {
            val exportDir = File(context.filesDir, "nexora_exports").apply { mkdirs() }
            val safeName = projectName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "nexora_project" }
            val zipFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.zip")
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                for (f in files) {
                    if (!f.directory) {
                        val entry = ZipEntry(f.path.trimStart('/'))
                        zos.putNextEntry(entry)
                        zos.write(f.content.toByteArray(Charsets.UTF_8))
                        zos.closeEntry()
                    }
                }
            }
            val digest = MessageDigest.getInstance("SHA-256")
            zipFile.inputStream().use { input ->
                val buf = ByteArray(8192)
                var read = input.read(buf)
                while (read > 0) {
                    digest.update(buf, 0, read)
                    read = input.read(buf)
                }
            }
            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            Result.success(
                LocalExportArtifact(
                    fileName = zipFile.name,
                    filePath = zipFile.absolutePath,
                    sizeBytes = zipFile.length(),
                    sha256 = sha256,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun listLocalExports(context: Context): List<LocalExportArtifact> {
        val exportDir = File(context.filesDir, "nexora_exports")
        if (!exportDir.exists()) return emptyList()
        return exportDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("zip", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                LocalExportArtifact(
                    fileName = file.name,
                    filePath = file.absolutePath,
                    sizeBytes = file.length(),
                    sha256 = "",
                    createdAtMillis = file.lastModified()
                )
            } ?: emptyList()
    }

    fun deleteLocalExport(filePath: String): Boolean {
        val file = File(filePath)
        return file.exists() && file.delete()
    }

    suspend fun readZipEntriesFromUri(
        context: Context,
        uri: Uri,
        maxFiles: Int = 30
    ): Result<List<GeneratedFileSpec>> = withContext(Dispatchers.IO) {
        try {
            val extracted = mutableListOf<GeneratedFileSpec>()
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && extracted.size < maxFiles) {
                        val name = entry.name.trimStart('/')
                        if (!entry.isDirectory &&
                            !name.contains("..") &&
                            !name.startsWith("__MACOSX") &&
                            !name.contains("node_modules/")
                        ) {
                            val bytes = zis.readBytes()
                            if (bytes.size <= 150_000) {
                                extracted.add(
                                    GeneratedFileSpec(
                                        path = name,
                                        content = bytes.toString(Charsets.UTF_8)
                                    )
                                )
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected ZIP file."))
            Result.success(extracted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
