package com.example.jarvis

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.jarvis.brain.OpenAiCloudBrain
import java.io.ByteArrayOutputStream

@Composable
fun MediaUnderstandingScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val cloudBrain = remember { OpenAiCloudBrain(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedKind by remember { mutableStateOf("image") }
    var prompt by remember { mutableStateOf("Describe the visible content and explain anything important.") }
    var model by remember { mutableStateOf(OpenAiCloudBrain.DEFAULT_MODEL) }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var consent by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedKind = "image"
            result = ""
            onStatus("Photo selected • Waiting for your approval")
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedKind = "video"
            result = ""
            onStatus("Video selected • Waiting for your approval")
        }
    }

    fun encodeBitmap(bitmap: Bitmap): String {
        val maxSide = 1024
        val scale = minOf(1f, maxSide.toFloat() / maxOf(bitmap.width, bitmap.height))
        val resized = if (scale < 1f) Bitmap.createScaledBitmap(
            bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1), true
        ) else bitmap
        val output = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, 72, output)
        if (resized !== bitmap) resized.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    }

    fun runAnalysis(uri: Uri, kind: String, userPrompt: String, chosenModel: String) {
        busy = true
        result = "Preparing selected media and contacting the approved AI provider…"
        Thread {
            val outcome = runCatching {
                if (kind == "image") {
                    val bitmap = context.contentResolver.openInputStream(uri).use { stream ->
                        requireNotNull(stream) { "Could not open the selected photo." }
                        BitmapFactory.decodeStream(stream)
                    } ?: error("The selected photo could not be decoded.")
                    val data = try { encodeBitmap(bitmap) } finally { bitmap.recycle() }
                    cloudBrain.analyzeImage(data, userPrompt, chosenModel)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val durationMs = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION
                        )?.toLongOrNull() ?: 0L
                        require(durationMs > 0L) { "Could not read the selected video's duration." }
                        val sampleTimes = listOf(0L, durationMs / 2, (durationMs - 1).coerceAtLeast(0))
                            .distinct()
                        val frames = sampleTimes.mapNotNull { timeMs ->
                            retriever.getFrameAtTime(timeMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?.let { bitmap -> try { encodeBitmap(bitmap) } finally { bitmap.recycle() } }
                        }
                        require(frames.isNotEmpty()) { "Could not extract frames from this video." }
                        cloudBrain.analyzeVideoFrames(frames, userPrompt, chosenModel)
                    } finally {
                        retriever.release()
                    }
                }
            }
            mainHandler.post {
                busy = false
                outcome.onSuccess {
                    result = it
                    onStatus("Media analysis completed • Selected content was sent to the configured AI provider")
                }.onFailure {
                    result = "Analysis failed: ${it.message ?: "Unknown error"}"
                    onStatus("Media analysis failed")
                }
            }
        }.start()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PHOTO & VIDEO UNDERSTANDING", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Choose a photo or video yourself. JARVIS will prepare it locally and ask before sending it to your configured cloud AI provider.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { imagePicker.launch("image/*") }, enabled = !busy) { Text("Choose photo") }
            Button(onClick = { videoPicker.launch("video/*") }, enabled = !busy) { Text("Choose video") }
        }
        Text(
            selectedUri?.let { "Selected: ${it.lastPathSegment ?: "media"} ($selectedKind)" }
                ?: "No media selected yet.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it.take(1500) },
            modifier = Modifier.fillMaxWidth(), label = { Text("What should JARVIS analyze?") },
            minLines = 2
        )
        OutlinedTextField(
            value = model, onValueChange = { model = it.take(100) },
            modifier = Modifier.fillMaxWidth(), label = { Text("AI model ID") }, singleLine = true
        )
        Button(
            onClick = { consent = true },
            enabled = selectedUri != null && !busy && prompt.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Analyzing…" else "Analyze selected media") }
        if (result.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(result, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Privacy details", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Photos are resized before upload. Videos are represented by up to three sampled still frames; original video and audio are not uploaded by this screen. No automatic gallery scanning or background upload. The receiving AI provider processes approved content under its own terms.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Set up your API key in AI Brain first. Never send passwords, API keys, private tokens, or sensitive personal information.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (consent) {
        AlertDialog(
            onDismissRequest = { consent = false },
            title = { Text("Send selected media to cloud AI?") },
            text = { Text(
                if (selectedKind == "image")
                    "The selected photo, compressed locally, and your prompt will be sent to the configured AI provider. Continue only if you trust the provider and have permission to share the image."
                else
                    "Up to three sampled still frames from the selected video and your prompt will be sent to the configured AI provider. The original video and audio are not uploaded. Continue only if you have permission to share this content."
            ) },
            confirmButton = {
                TextButton(onClick = {
                    val uri = selectedUri
                    consent = false
                    if (uri != null) runAnalysis(uri, selectedKind, prompt, model)
                }) { Text("Approve and analyze") }
            },
            dismissButton = { TextButton(onClick = { consent = false }) { Text("Cancel") } }
        )
    }
}
