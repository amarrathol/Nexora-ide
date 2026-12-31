package com.example.ai

import android.util.Log
import com.example.data.AgentMode
import com.example.data.GeneratedFileSpec
import com.example.data.GeneratedProjectPlan
import com.example.data.PermissionMode
import com.example.data.ProjectFile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "NexoraAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val SYSTEM_PROMPT_AGENT = """
You are Nexora Agent, the senior AI software engineering assistant inside Nexora IDE.
Provide crisp, production-grade code and clear architecture explanations.
Respect the user's selected mode (Agent, Planning, Ask, Edit, Debug, Review, Build).
Never claim you ran Docker builds, remote npm/flutter/pip installs, or compiled APKs locally on the phone.
Instead, provide exact files, code, and runnable CLI commands for their cloud build environment.
"""

class NexoraAiService {

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(SYSTEM_PROMPT_AGENT) }
        )

    private val primaryTextModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val flashAlternativeModel by lazy {
        createTextModel("gemini-3.8-flash", ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val projectSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Brief overview of what was generated"),
            "planSteps" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 concise implementation steps"
            ),
            "files" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "path" to Schema.string(description = "Relative file path such as index.html or src/App.tsx"),
                        "content" to Schema.string(description = "Complete production-quality file source code")
                    )
                ),
                description = "3 to 5 complete starter files for the requested project"
            )
        )
    )

    private fun projectConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = projectSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryProjectModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = projectConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(SYSTEM_PROMPT_AGENT) }
        )
    }

    private val fallbackProjectModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = projectConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(SYSTEM_PROMPT_AGENT) }
        )
    }

    private fun selectPrimaryModel(selectedModelId: String): GenerativeModel = when (selectedModelId) {
        "gemini-3.5-flash-lite" -> fallbackTextModel
        "gemini-3.8-flash" -> flashAlternativeModel
        else -> primaryTextModel
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamAgentResponse(
        userPrompt: String,
        mode: AgentMode,
        permissionMode: PermissionMode = PermissionMode.ASK,
        selectedModelId: String,
        projectContextName: String,
        projectFramework: String,
        existingFiles: List<ProjectFile>,
        attachedFileName: String = "",
        attachedFileContent: String = "",
        onChunk: (String) -> Unit
    ): Result<String> {
        return try {
            val nonDirs = existingFiles.filterNot { it.directory }
            val filesSummary = if (nonDirs.isEmpty()) {
                "No project files yet."
            } else {
                val budgetChars = 12_000
                var used = 0
                buildString {
                    nonDirs.take(12).forEach { file ->
                        appendLine("- ${file.path} (${file.language}, ${file.content.length} chars)")
                    }
                    if (mode in listOf(AgentMode.EDIT, AgentMode.DEBUG, AgentMode.REVIEW, AgentMode.AGENT, AgentMode.BUILD)) {
                        appendLine()
                        appendLine("Key File Contents (trimmed to fit context):")
                        for (file in nonDirs) {
                            if (used >= budgetChars || file.content.isBlank()) continue
                            val snippet = file.content.take((budgetChars - used).coerceAtMost(3500))
                            used += snippet.length
                            appendLine("--- FILE: ${file.path} ---")
                            appendLine("```${file.language}")
                            appendLine(snippet)
                            appendLine("```")
                        }
                    }
                }
            }
            val contextualPrompt = buildString {
                appendLine("Mode: ${mode.label} (${mode.description})")
                appendLine("Permission Policy: ${permissionMode.label} (${permissionMode.description})")
                if (permissionMode == PermissionMode.READ_ONLY) {
                    appendLine("IMPORTANT: User selected Read Only mode. Explain findings clearly without requesting file overwrites.")
                } else {
                    appendLine("When providing complete file code, label each fenced code block with its relative path comment on line 1 (e.g. // index.html) so Nexora IDE can save it cleanly.")
                }
                if (projectContextName.isNotBlank()) {
                    appendLine("Active Project: $projectContextName ($projectFramework)")
                    appendLine("Project Files:\n$filesSummary")
                }
                if (attachedFileName.isNotBlank() && attachedFileContent.isNotBlank()) {
                    appendLine()
                    appendLine("User Attached File: $attachedFileName")
                    appendLine("```")
                    appendLine(attachedFileContent.take(6000))
                    appendLine("```")
                }
                appendLine()
                appendLine("User Request:")
                append(userPrompt)
            }

            val primary = selectPrimaryModel(selectedModelId)
            val fullText = runWithFallback(primary, fallbackTextModel) { model ->
                val acc = StringBuilder()
                model.generateContentStream(contextualPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onChunk(acc.toString())
                    }
                }
                acc.toString()
            }
            if (fullText.isBlank()) {
                Result.failure(IllegalStateException("AI model returned an empty response."))
            } else {
                Result.success(fullText)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming timed out after fallback", e)
            Result.failure(IllegalStateException("AI request timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Streaming generation failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateProjectScaffold(
        projectName: String,
        framework: String,
        prompt: String
    ): Result<GeneratedProjectPlan> {
        return try {
            val instruction = buildString {
                appendLine("Generate a clean starter project scaffold for Nexora IDE.")
                appendLine("Project Name: $projectName")
                appendLine("Framework: $framework")
                appendLine("User Goal: $prompt")
                appendLine("For website projects (HTML/CSS/JS, React Vite), include a self-contained runnable index.html with modern embedded CSS/JS so Nexora IDE WebView Preview works immediately.")
                appendLine("Include 3 to 5 concise, complete, realistic files including README.md.")
            }
            val jsonText = runWithFallback(primaryProjectModel, fallbackProjectModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(instruction).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("Model returned empty project JSON."))
            }
            val root = JSONObject(jsonText)
            val summary = root.optString("summary", "Generated project files for $projectName.")
            val stepsJson = root.optJSONArray("planSteps")
            val steps = mutableListOf<String>()
            if (stepsJson != null) {
                for (i in 0 until stepsJson.length()) {
                    steps.add(stepsJson.optString(i))
                }
            }
            val filesJson = root.optJSONArray("files")
            val files = mutableListOf<GeneratedFileSpec>()
            if (filesJson != null) {
                for (i in 0 until filesJson.length()) {
                    val obj = filesJson.optJSONObject(i) ?: continue
                    val path = obj.optString("path").trim()
                    val content = obj.optString("content")
                    if (path.isNotEmpty() && content.isNotEmpty()) {
                        files.add(GeneratedFileSpec(path = path, content = content))
                    }
                }
            }
            if (files.isEmpty()) {
                return Result.failure(IllegalStateException("No valid files were generated."))
            }
            Result.success(GeneratedProjectPlan(summary, steps, files))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Project scaffold generation timed out", e)
            Result.failure(IllegalStateException("Project generation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Project scaffold generation failed", e)
            Result.failure(e)
        }
    }
}
