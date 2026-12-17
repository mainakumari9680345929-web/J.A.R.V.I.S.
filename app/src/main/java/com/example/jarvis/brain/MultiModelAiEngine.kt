package com.example.jarvis.brain

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Provider-neutral entry point for JARVIS cloud AI.
 *
 * AUTO is a transparent heuristic router, not a claim that it benchmarks model quality.
 * Each request is sent to exactly one provider and must be explicitly approved by the UI.
 */
class MultiModelAiEngine(
    private val context: Context,
    private val openAi: OpenAiCloudBrain = OpenAiCloudBrain(context)
) {
    enum class Provider { AUTO, OPENAI, CLAUDE }

    data class Answer(
        val text: String,
        val provider: Provider,
        val model: String
    )

    companion object {
        const val DEFAULT_OPENAI_MODEL = OpenAiCloudBrain.DEFAULT_MODEL
        const val DEFAULT_CLAUDE_MODEL = "claude-sonnet-4-20250514"
        private const val PREFS = "jarvis_multi_model_secure"
        private const val CLAUDE_ALIAS = "jarvis_claude_key_v1"
    }

    fun hasKey(provider: Provider): Boolean = when (provider) {
        Provider.OPENAI, Provider.AUTO -> openAi.hasApiKey()
        Provider.CLAUDE -> readClaudeKey() != null
    }

    fun saveKey(provider: Provider, value: String) {
        when (provider) {
            Provider.OPENAI -> openAi.saveApiKey(value.trim())
            Provider.CLAUDE -> saveClaudeKey(value.trim())
            Provider.AUTO -> throw IllegalArgumentException("Choose OpenAI or Claude to save a key.")
        }
    }

    fun removeKey(provider: Provider) {
        when (provider) {
            Provider.OPENAI -> openAi.clearApiKey()
            Provider.CLAUDE -> context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .remove("claude_iv").remove("claude_ciphertext").apply()
            Provider.AUTO -> throw IllegalArgumentException("Choose a provider to remove its key.")
        }
    }

    fun availableProviders(): List<Provider> = buildList {
        if (openAi.hasApiKey()) add(Provider.OPENAI)
        if (readClaudeKey() != null) add(Provider.CLAUDE)
    }

    fun generate(
        prompt: String,
        requestedProvider: Provider,
        openAiModel: String = DEFAULT_OPENAI_MODEL,
        claudeModel: String = DEFAULT_CLAUDE_MODEL
    ): Answer {
        require(prompt.isNotBlank()) { "Enter a message first." }
        val chosen = if (requestedProvider == Provider.AUTO) route(prompt) else requestedProvider
        return when (chosen) {
            Provider.OPENAI -> {
                check(openAi.hasApiKey()) { "OpenAI is not configured. Add its API key in AI settings." }
                val model = openAiModel.trim().ifBlank { DEFAULT_OPENAI_MODEL }
                Answer(openAi.generate(prompt, model), Provider.OPENAI, model)
            }
            Provider.CLAUDE -> {
                val model = claudeModel.trim().ifBlank { DEFAULT_CLAUDE_MODEL }
                Answer(callClaude(prompt, model), Provider.CLAUDE, model)
            }
            Provider.AUTO -> error("Automatic routing did not select a provider.")
        }
    }

    private fun route(prompt: String): Provider {
        val available = availableProviders()
        require(available.isNotEmpty()) { "Connect at least one provider in AI settings." }
        val q = prompt.lowercase()
        val analysisSignals = listOf("analyze", "research", "compare", "summarize", "long document", "essay", "explain in depth")
        val codeSignals = listOf("code", "program", "debug", "kotlin", "python", "java", "javascript", "compile", "function")
        val preferred = when {
            analysisSignals.any(q::contains) -> Provider.CLAUDE
            codeSignals.any(q::contains) -> Provider.OPENAI
            else -> Provider.OPENAI
        }
        return if (preferred in available) preferred else available.first()
    }

    private fun callClaude(prompt: String, model: String): String {
        val key = readClaudeKey() ?: throw IllegalStateException(
            "Claude is not configured. Add an Anthropic API key in AI settings."
        )
        val payload = JSONObject()
            .put("model", model)
            .put("max_tokens", 1800)
            .put("system", "You are JARVIS, a helpful, honest and safety-conscious personal AI assistant. Explain clearly, admit uncertainty, and never claim to control the device.")
            .put("messages", JSONArray().put(
                JSONObject().put("role", "user").put("content", prompt)
            ))
        val connection = (URL("https://api.anthropic.com/v1/messages")
            .openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.doOutput = true
            connection.setRequestProperty("x-api-key", key)
            connection.setRequestProperty("anthropic-version", "2023-06-01")
            connection.setRequestProperty("content-type", "application/json")
            connection.setRequestProperty("accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = JSONObject(raw)
            if (status !in 200..299) {
                val message = json.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "Claude returned HTTP $status."
                throw IllegalStateException(message.take(500))
            }
            val blocks = json.optJSONArray("content") ?: JSONArray()
            val text = buildString {
                for (i in 0 until blocks.length()) {
                    val block = blocks.optJSONObject(i) ?: continue
                    if (block.optString("type") == "text") {
                        if (isNotEmpty()) append("\\n")
                        append(block.optString("text"))
                    }
                }
            }
            return text.ifBlank { "Claude returned an empty response." }
        } finally {
            connection.disconnect()
        }
    }

    private fun saveClaudeKey(value: String) {
        require(value.startsWith("sk-ant-") && value.length >= 20) {
            "That does not look like an Anthropic API key."
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateClaudeKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("claude_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("claude_ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    private fun readClaudeKey(): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val iv = prefs.getString("claude_iv", null) ?: return null
        val encrypted = prefs.getString("claude_ciphertext", null) ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateClaudeKey(),
            GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), Charsets.UTF_8)
    }

    private fun getOrCreateClaudeKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(CLAUDE_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(
            CLAUDE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build())
        return generator.generateKey()
    }
}
