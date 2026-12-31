package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val SUPER_ADMIN_EMAIL = "itionlineexampro@gmail.com"

enum class AppDestination {
    HOME,
    NEW_PROJECT,
    MY_PROJECTS,
    WORKSPACE,
    IMPORT_PROJECT,
    CODE_EDITOR,
    TERMINAL,
    PACKAGES,
    RUNTIMES,
    PREVIEW,
    BUILD_MANAGER,
    GIT_CONTROL,
    DOWNLOADS,
    HISTORY,
    ADMIN_DASHBOARD,
    SETTINGS,
    ACCOUNT
}

enum class WorkspaceTab(val label: String) {
    AGENT("Agent"),
    FILES("Files"),
    TERMINAL("Terminal"),
    PREVIEW("Preview")
}

enum class AgentMode(val label: String, val description: String) {
    AGENT("Agent", "Full multi-file generation & project scaffolding"),
    PLANNING("Planning", "Create detailed implementation plan before coding"),
    ASK("Ask", "Answer coding, architecture, and SDK questions"),
    EDIT("Edit", "Modify and refactor existing project files"),
    DEBUG("Debug", "Diagnose errors, crashes, and apply targeted fixes"),
    REVIEW("Review", "Audit code quality, performance, and security"),
    BUILD("Build", "Generate build configs, Gradle/Expo commands & fixes")
}

enum class PermissionMode(val label: String, val description: String) {
    ASK("Ask First", "Confirm file writes and commands"),
    AUTO_FILES("Auto Files", "Apply file edits automatically"),
    READ_ONLY("Read Only", "Analyze and explain without editing")
}

enum class ProjectCategory(val label: String) {
    ANDROID_APP("Android App"),
    WEBSITE("Website"),
    BACKEND("Backend")
}

object NexoraCatalog {
    val frameworksByCategory = mapOf(
        ProjectCategory.ANDROID_APP to listOf(
            "React Native Expo",
            "Flutter Dart",
            "Kotlin Compose",
            "Java Android"
        ),
        ProjectCategory.WEBSITE to listOf(
            "HTML, CSS, JavaScript",
            "React Vite",
            "Next.js",
            "Vue.js",
            "Angular"
        ),
        ProjectCategory.BACKEND to listOf(
            "Node.js Express",
            "Python FastAPI",
            "Python Flask"
        )
    )

    val defaultModels = listOf(
        AiModelRecord(
            id = "auto",
            provider = "Nexora Auto",
            modelId = "auto",
            displayName = "Auto Model",
            capability = "Automatically selects Gemini 4 Hydrogen with fast failover",
            active = true,
            contextWindow = "1M"
        ),
        AiModelRecord(
            id = "gemini-4-hydrogen",
            provider = "Google Gemini",
            modelId = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            capability = "Flagship coding, architecture & multi-file generation",
            active = true,
            contextWindow = "1M"
        ),
        AiModelRecord(
            id = "gemini-3-8-flash",
            provider = "Google Gemini",
            modelId = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            capability = "Balanced general coding & debugging",
            active = true,
            contextWindow = "1M"
        ),
        AiModelRecord(
            id = "gemini-3-5-flash-lite",
            provider = "Google Gemini",
            modelId = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            capability = "Ultra-fast Q&A, quick edits & code review",
            active = true,
            contextWindow = "1M"
        )
    )

    val runtimes = listOf(
        RuntimeSpec("node", "Node.js", "JavaScript & Expo Runtime", "22.14.0 LTS", "Cloud Server"),
        RuntimeSpec("flutter", "Flutter SDK", "Flutter & Dart Development", "3.29.0", "Cloud Server"),
        RuntimeSpec("android-sdk", "Android SDK", "Android API 35 Build Tools", "35.0.1", "Cloud Server"),
        RuntimeSpec("java-jdk", "Java JDK", "OpenJDK for Gradle Builds", "17.0.14", "Cloud Server"),
        RuntimeSpec("gradle", "Gradle", "Android Build Automation", "8.12", "Cloud Server"),
        RuntimeSpec("python", "Python", "Python Backend & Scripting", "3.13.2", "Cloud Server"),
        RuntimeSpec("git", "Git", "Distributed Version Control", "2.48.1", "Cloud Server"),
        RuntimeSpec("openvscode", "OpenVSCode Server", "Browser-based VS Code IDE", "1.98.0", "External Endpoint")
    )

    val packages = listOf(
        PackageSpec("NPM", "expo", "React Native development framework", "~52.0.0", "npx expo install expo"),
        PackageSpec("NPM", "firebase", "Firebase JavaScript SDK", "^11.4.0", "npm install firebase"),
        PackageSpec("NPM", "react-native", "Native application framework", "0.76.7", "npm install react-native"),
        PackageSpec("NPM", "axios", "Promise-based HTTP client", "^1.8.2", "npm install axios"),
        PackageSpec("NPM", "lucide-react", "Clean icon library for web apps", "^0.475.0", "npm install lucide-react"),
        PackageSpec("FLUTTER", "firebase_core", "Flutter Firebase core initialization", "^3.12.0", "flutter pub add firebase_core"),
        PackageSpec("FLUTTER", "cloud_firestore", "Flutter Cloud Firestore plugin", "^5.6.5", "flutter pub add cloud_firestore"),
        PackageSpec("FLUTTER", "provider", "State management wrapper", "^6.1.2", "flutter pub add provider"),
        PackageSpec("GRADLE", "material3", "Jetpack Compose Material 3", "1.3.1", "implementation(\"androidx.compose.material3:material3:1.3.1\")"),
        PackageSpec("GRADLE", "navigation-compose", "Compose navigation library", "2.8.9", "implementation(\"androidx.navigation:navigation-compose:2.8.9\")"),
        PackageSpec("PIP", "fastapi", "Modern high-performance Python API framework", "0.115.11", "pip install fastapi uvicorn"),
        PackageSpec("PIP", "requests", "HTTP library for Python", "2.32.3", "pip install requests")
    )

    val externalProviders = listOf(
        "Google Gemini (Active via Firebase AI Logic)",
        "OpenRouter (Requires Cloud Backend)",
        "Groq AI (Requires Cloud Backend)",
        "NVIDIA NIM (Requires Cloud Backend)",
        "OpenAI (Requires Cloud Backend)",
        "Anthropic Claude (Requires Cloud Backend)",
        "Custom OpenAI-Compatible API (Requires Cloud Backend)"
    )

    fun languageForFileName(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "kt", "kts" -> "kotlin"
            "java" -> "java"
            "ts" -> "typescript"
            "tsx" -> "tsx"
            "js" -> "javascript"
            "jsx" -> "jsx"
            "dart" -> "dart"
            "py" -> "python"
            "html", "htm" -> "html"
            "css" -> "css"
            "json" -> "json"
            "xml" -> "xml"
            "yaml", "yml" -> "yaml"
            "sql" -> "sql"
            "md" -> "markdown"
            "sh" -> "bash"
            else -> "text"
        }
    }

    fun buildCommandFor(framework: String, format: String, mode: String): String {
        if (format == "ZIP") return "zip -r project-source.zip . -x 'node_modules/*' '.gradle/*'"
        val isRelease = mode == "RELEASE"
        return when {
            framework.contains("Expo", ignoreCase = true) ->
                if (isRelease) "eas build --platform android --profile production"
                else "eas build --platform android --profile preview"
            framework.contains("Flutter", ignoreCase = true) ->
                if (format == "AAB") "flutter build appbundle ${if (isRelease) "--release" else "--debug"}"
                else "flutter build apk ${if (isRelease) "--release" else "--debug"}"
            framework.contains("Kotlin", ignoreCase = true) || framework.contains("Java", ignoreCase = true) ->
                when {
                    format == "AAB" && isRelease -> "./gradlew bundleRelease"
                    format == "AAB" -> "./gradlew bundleDebug"
                    isRelease -> "./gradlew assembleRelease"
                    else -> "./gradlew assembleDebug"
                }
            else -> "npm run build"
        }
    }
}

data class RuntimeSpec(
    val id: String,
    val name: String,
    val description: String,
    val latestVersion: String,
    val executionTarget: String
)

data class PackageSpec(
    val manager: String,
    val name: String,
    val description: String,
    val version: String,
    val command: String
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Developer",
    val email: String = "",
    val photoUrl: String = "",
    val role: String = "USER",
    val themeMode: String = "SYSTEM",
    val language: String = "EN",
    val defaultModel: String = "auto",
    val agentMode: String = "AGENT",
    val editorFontSize: Long = 13L,
    val tabSize: Long = 4L,
    val autoSave: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IdeProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "WEBSITE",
    val framework: String = "HTML, CSS, JavaScript",
    val packageName: String = "",
    val initialPrompt: String = "",
    val modelId: String = "gemini-4-hydrogen",
    val status: String = "DRAFT",
    val archived: Boolean = false,
    val fileCount: Long = 0L,
    val sizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectFile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val path: String = "",
    val name: String = "",
    val language: String = "text",
    val content: String = "",
    val gitStatus: String = "UNMODIFIED",
    val directory: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProjectCheckpoint(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val summary: String = "",
    val fileCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BuildJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val format: String = "APK",
    val buildMode: String = "DEBUG",
    val status: String = "CONFIGURED",
    val command: String = "",
    val versionName: String = "1.0.0",
    val versionCode: Long = 1L,
    val checksum: String = "",
    val logs: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PackageJob(
    @DocumentId val id: String = "",
    val userId: String = "",
    val manager: String = "NPM",
    val packageName: String = "",
    val version: String = "latest",
    val command: String = "",
    val status: String = "SPEC_ADDED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val mode: String = "AGENT",
    val modelId: String = "gemini-4-hydrogen",
    val permissionMode: String = "ASK",
    val messageCount: Long = 0L,
    val lastMessagePreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderRole: String = "USER",
    val content: String = "",
    val mode: String = "AGENT",
    val modelId: String = "gemini-4-hydrogen",
    val planSteps: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RuntimeConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val version: String = "",
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ticketType: String = "SUPPORT",
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AiModelRecord(
    @DocumentId val id: String = "",
    val provider: String = "Google Gemini",
    val modelId: String = "gemini-4-hydrogen",
    val displayName: String = "Gemini 4 Hydrogen",
    val capability: String = "Coding & Reasoning",
    val active: Boolean = true,
    val contextWindow: String = "1M",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedFileSpec(
    val path: String,
    val content: String
)

data class GeneratedProjectPlan(
    val summary: String,
    val planSteps: List<String>,
    val files: List<GeneratedFileSpec>
)

data class LocalExportArtifact(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val createdAtMillis: Long
)
