package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class ProviderApiKey(
    val id: String,
    val provider: String,
    val label: String,
    val baseUrl: String,
    val apiKey: String,
    val enabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastTestStatus: String = ""
) {
    val maskedKey: String
        get() = NexoraKeyVault.maskKey(apiKey)
}

object NexoraKeyVault {
    private const val PREFS_NAME = "nexora_admin_key_vault"
    private const val PREF_BLOB = "encrypted_keys_v1"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "nexora_admin_api_vault_v1"
    private const val CIPHER_MODE = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    val supportedProviders = listOf(
        "OpenRouter",
        "Groq AI",
        "NVIDIA NIM",
        "OpenAI",
        "Anthropic Claude",
        "Google Gemini (Custom Proxy)",
        "Custom API"
    )

    fun defaultBaseUrlFor(provider: String): String = when (provider) {
        "OpenRouter" -> "https://openrouter.ai/api/v1"
        "Groq AI" -> "https://api.groq.com/openai/v1"
        "NVIDIA NIM" -> "https://integrate.api.nvidia.com/v1"
        "OpenAI" -> "https://api.openai.com/v1"
        "Anthropic Claude" -> "https://api.anthropic.com/v1"
        "Google Gemini (Custom Proxy)" -> "https://generativelanguage.googleapis.com/v1beta"
        else -> "https://"
    }

    fun maskKey(raw: String): String {
        val clean = raw.trim()
        if (clean.length <= 8) return "••••••••"
        val prefix = clean.take(6)
        val suffix = clean.takeLast(4)
        return "$prefix••••••$suffix"
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): String {
        val cipher = Cipher.getInstance(CIPHER_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decrypt(encoded: String): String {
        val parts = encoded.split(':', limit = 2)
        if (parts.size != 2) return "[]"
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(CIPHER_MODE)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    fun loadKeys(context: Context): List<ProviderApiKey> {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val blob = prefs.getString(PREF_BLOB, null) ?: return emptyList()
            val json = decrypt(blob)
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ProviderApiKey(
                            id = obj.optString("id"),
                            provider = obj.optString("provider", "Custom API"),
                            label = obj.optString("label", "API Key"),
                            baseUrl = obj.optString("baseUrl"),
                            apiKey = obj.optString("apiKey"),
                            enabled = obj.optBoolean("enabled", true),
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                            lastTestStatus = obj.optString("lastTestStatus", "")
                        )
                    )
                }
            }.sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())
    }

    private fun persistKeys(context: Context, keys: List<ProviderApiKey>): Result<Unit> {
        return runCatching {
            val arr = JSONArray()
            keys.forEach { k ->
                arr.put(
                    JSONObject().apply {
                        put("id", k.id)
                        put("provider", k.provider)
                        put("label", k.label)
                        put("baseUrl", k.baseUrl)
                        put("apiKey", k.apiKey)
                        put("enabled", k.enabled)
                        put("createdAtMillis", k.createdAtMillis)
                        put("lastTestStatus", k.lastTestStatus)
                    }
                )
            }
            val encrypted = encrypt(arr.toString())
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(PREF_BLOB, encrypted).apply()
        }
    }

    fun addOrUpdateKey(
        context: Context,
        provider: String,
        label: String,
        rawKey: String,
        baseUrl: String,
        existingId: String? = null
    ): Result<List<ProviderApiKey>> {
        val cleanKey = rawKey.trim()
        val cleanLabel = label.trim().ifBlank { "$provider Key" }.take(60)
        val cleanUrl = baseUrl.trim().ifBlank { defaultBaseUrlFor(provider) }.trimEnd('/')
        if (cleanKey.length < 6) {
            return Result.failure(IllegalArgumentException("Enter a valid API key (minimum 6 characters)."))
        }
        val current = loadKeys(context).toMutableList()
        val id = existingId?.takeIf { it.isNotBlank() } ?: "key_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val existingIdx = current.indexOfFirst { it.id == id }
        val entry = ProviderApiKey(
            id = id,
            provider = provider.trim().ifBlank { "Custom API" },
            label = cleanLabel,
            baseUrl = cleanUrl,
            apiKey = cleanKey,
            enabled = if (existingIdx >= 0) current[existingIdx].enabled else true,
            createdAtMillis = if (existingIdx >= 0) current[existingIdx].createdAtMillis else System.currentTimeMillis(),
            lastTestStatus = if (existingIdx >= 0) current[existingIdx].lastTestStatus else ""
        )
        if (existingIdx >= 0) current[existingIdx] = entry else current.add(0, entry)
        return persistKeys(context, current).map { current.toList() }
    }

    fun toggleKey(context: Context, id: String, enabled: Boolean): Result<List<ProviderApiKey>> {
        val updated = loadKeys(context).map { if (it.id == id) it.copy(enabled = enabled) else it }
        return persistKeys(context, updated).map { updated }
    }

    fun updateTestStatus(context: Context, id: String, status: String): Result<List<ProviderApiKey>> {
        val updated = loadKeys(context).map { if (it.id == id) it.copy(lastTestStatus = status) else it }
        return persistKeys(context, updated).map { updated }
    }

    fun deleteKey(context: Context, id: String): Result<List<ProviderApiKey>> {
        val updated = loadKeys(context).filterNot { it.id == id }
        return persistKeys(context, updated).map { updated }
    }

    suspend fun testProviderEndpoint(entry: ProviderApiKey): String = withContext(Dispatchers.IO) {
        val rawUrl = entry.baseUrl.trim().trimEnd('/')
        val probeUrl = when {
            entry.provider == "Anthropic Claude" -> "$rawUrl/models"
            entry.provider == "Google Gemini (Custom Proxy)" -> "$rawUrl/models"
            rawUrl.endsWith("/models") -> rawUrl
            else -> "$rawUrl/models"
        }
        val parsed = runCatching { URI(probeUrl) }.getOrNull()
        val scheme = parsed?.scheme?.lowercase()
        if (parsed == null || (scheme != "https" && scheme != "http") || parsed.host.isNullOrBlank()) {
            return@withContext "Invalid base URL"
        }
        var conn: HttpURLConnection? = null
        try {
            val start = System.currentTimeMillis()
            conn = (parsed.toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                instanceFollowRedirects = true
                if (entry.provider == "Anthropic Claude") {
                    setRequestProperty("x-api-key", entry.apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                } else if (entry.provider == "Google Gemini (Custom Proxy)") {
                    setRequestProperty("x-goog-api-key", entry.apiKey)
                } else {
                    setRequestProperty("Authorization", "Bearer ${entry.apiKey}")
                }
            }
            val code = conn.responseCode
            val elapsed = System.currentTimeMillis() - start
            when (code) {
                in 200..299 -> "Verified • HTTP $code (${elapsed}ms)"
                401, 403 -> "Auth rejected • HTTP $code (${elapsed}ms)"
                404 -> "Endpoint reachable • HTTP 404 (${elapsed}ms)"
                else -> "Response • HTTP $code (${elapsed}ms)"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "Unreachable: ${e.javaClass.simpleName}"
        } finally {
            conn?.disconnect()
        }
    }
}
