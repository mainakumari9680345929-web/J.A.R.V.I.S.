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
 * OpenAI Chat Completions integration.
 * The API key is encrypted with an Android Keystore AES-GCM key and never logged.
 * Requests are made only after the user explicitly confirms each message.
 */
class OpenAiCloudBrain(private val context: Context) {
    companion object {
        private const val PREFS = "jarvis_ai_secure"
        private const val KEY_ALIAS = "jarvis_openai_key_v1"
        private const val CIPHER = "AES/GCM/NoPadding"
        private const val KEYSTORE = "AndroidKeyStore"
        const val DEFAULT_MODEL = "gpt-4o-mini"
    }

    fun hasApiKey(): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .contains("key_ciphertext")

    fun saveApiKey(apiKey: String) {
        require(apiKey.startsWith("sk-") && apiKey.length >= 20) {
            "That does not look like a valid API key."
        }
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(apiKey.toByteArray(Charsets.UTF_8))
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("key_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("key_ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    fun clearApiKey() {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("key_iv").remove("key_ciphertext").apply()
    }

    fun generate(prompt: String, model: String): String {
        require(prompt.isNotBlank()) { "Enter a message first." }
        val apiKey = readApiKey() ?: throw IllegalStateException(
            "Add your API key in AI Setup before using cloud AI."
        )
        val cleanModel = model.trim().ifBlank { DEFAULT_MODEL }
        val payload = JSONObject()
            .put("model", cleanModel)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put(
                    "content",
                    "You are JARVIS, a helpful, honest, safety-conscious personal AI assistant. " +
                        "Explain clearly, admit uncertainty, and never claim to control the device."
                ))
                .put(JSONObject().put("role", "user").put("content", prompt)))
            .put("temperature", 0.7)

        val connection = (URL("https://api.openai.com/v1/chat/completions")
            .openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 45_000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = JSONObject(responseText)
            if (status !in 200..299) {
                val message = response.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "AI service returned HTTP $status."
                throw IllegalStateException(message.take(500))
            }
            return response.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: "The AI service returned an empty response."
        } finally {
            connection.disconnect()
        }
    }


    /**
     * Sends one user-selected image to cloud vision only after the UI obtains explicit consent.
     * imageDataUrl must be a data:image/jpeg;base64,... URL created from the selected image.
     */
    fun analyzeImage(imageDataUrl: String, prompt: String, model: String): String {
        require(imageDataUrl.startsWith("data:image/")) { "The selected image could not be prepared." }
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt.ifBlank {
                "Describe this image carefully. Identify visible objects and text, and state uncertainty."
            }))
            .put(JSONObject().put("type", "image_url")
                .put("image_url", JSONObject().put("url", imageDataUrl).put("detail", "high")))
        return sendMultimodal(content, model)
    }

    /**
     * Treats a video as a small set of sampled frames. The original video file is not uploaded.
     */
    fun analyzeVideoFrames(frameDataUrls: List<String>, prompt: String, model: String): String {
        require(frameDataUrls.isNotEmpty()) { "No video frames could be extracted." }
        require(frameDataUrls.size <= 4) { "Too many video frames were selected for analysis." }
        val content = JSONArray().put(JSONObject().put("type", "text").put("text",
            (prompt.ifBlank { "Summarize this video based on the supplied frames." }) +
                "\\nThese are sampled frames from a video in chronological order. Describe only what the frames support; mention that events between frames may be missed."
        ))
        frameDataUrls.forEachIndexed { index, dataUrl ->
            require(dataUrl.startsWith("data:image/")) { "A video frame could not be prepared." }
            content.put(JSONObject().put("type", "text").put("text", "Video frame ${index + 1}"))
            content.put(JSONObject().put("type", "image_url")
                .put("image_url", JSONObject().put("url", dataUrl).put("detail", "low")))
        }
        return sendMultimodal(content, model)
    }

    private fun sendMultimodal(content: JSONArray, model: String): String {
        val apiKey = readApiKey() ?: throw IllegalStateException(
            "Add your API key in AI Setup before using cloud AI."
        )
        val cleanModel = model.trim().ifBlank { DEFAULT_MODEL }
        val payload = JSONObject()
            .put("model", cleanModel)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content",
                    "You are JARVIS, a careful visual assistant. Describe only visible evidence, do not identify private people, do not infer sensitive traits, and clearly state uncertainty."))
                .put(JSONObject().put("role", "user").put("content", content)))
            .put("max_tokens", 1200)

        val connection = (URL("https://api.openai.com/v1/chat/completions")
            .openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 20_000
            connection.readTimeout = 90_000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Accept", "application/json")
            connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val response = JSONObject(responseText)
            if (status !in 200..299) {
                val message = response.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "AI service returned HTTP $status."
                throw IllegalStateException(message.take(500))
            }
            return response.optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: "The AI service returned an empty response."
        } finally {
            connection.disconnect()
        }
    }

    private fun readApiKey(): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ivText = prefs.getString("key_iv", null) ?: return null
        val cipherText = prefs.getString("key_ciphertext", null) ?: return null
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP))
        )
        return String(
            cipher.doFinal(Base64.decode(cipherText, Base64.NO_WRAP)),
            Charsets.UTF_8
        )
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
