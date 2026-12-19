package com.example.jarvis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.jarvis.brain.OpenAiCloudBrain
import java.io.ByteArrayOutputStream

private enum class SelectedMediaKind { IMAGE, VIDEO }

private fun bitmapToDataUrl(bitmap: Bitmap): String {
    val output = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 78, output)
    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
    return "data:image/jpeg;base64,$encoded"
}

private fun decodeSelectedImage(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        ?: throw IllegalStateException("Could not open the selected image.")
    var sample = 1
    while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 1400) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: throw IllegalStateException("Could not read the selected image.")
    return try { bitmapToDataUrl(bitmap) } finally { bitmap.recycle() }
}

private fun extractVideoFrames(context: Context, uri: Uri): List<String> {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: throw IllegalStateException("Could not read video duration.")
        require(durationMs > 0) { "The selected video has no readable duration." }
        val timesMs = listOf(0L, durationMs / 2, (durationMs - 500L).coerceAtLeast(0L)).distinct()
        return timesMs.mapNotNull { timeMs ->
            retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?.let { frame ->
                    try { bitmapToDataUrl(frame) } finally { frame.recycle() }
                }
        }.take(3).also {
            require(it.isNotEmpty()) { "Could not extract frames from this video." }
        }
    } finally {
        retriever.release()
    }
}

@Composable
fun MediaUnderstandingScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val cloudBrain = remember { OpenAiCloudBrain(context) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var mediaKind by remember { mutableStateOf(SelectedMediaKind.IMAGE) }
    var instruction by remember { mutableStateOf("Describe what is visible and explain anything important.") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            mediaKind = SelectedMediaKind.IMAGE
            result = ""
        }
    }
    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedUri = uri
            mediaKind = SelectedMediaKind.VIDEO
            result = ""
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("PHOTO & VIDEO UNDERSTANDING", color = Color(0xFF42D9F5), fontSize = 20.sp)
        Text(
            "Choose a photo or video, ask a question, and JARVIS can describe visible content using optional cloud AI.",
            color = Color(0xFFAAC1D2), fontSize = 12.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Choose photo") }
            OutlinedButton(onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            }) { Text("Choose video") }
        }
        Text(
            selectedUri?.let { if (mediaKind == SelectedMediaKind.IMAGE) "Photo selected" else "Video selected" }
                ?: "No media selected yet",
            color = Color.White, fontSize = 13.sp
        )
        OutlinedTextField(
            value = instruction,
            onValueChange = { instruction = it },
            label = { Text("What should JARVIS explain?") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )
        Button(
            onClick = { showConsent = true },
            enabled = selectedUri != null && cloudBrain.hasApiKey() && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Analysing…" else "Analyse with AI — approve first") }

        if (!cloudBrain.hasApiKey()) {
            Text("Connect your API key in AI Brain first. Media is not analysed until you approve a request.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
        }
        if (result.isNotBlank()) {
            Text("JARVIS ANALYSIS", color = Color(0xFF42D9F5), fontSize = 15.sp)
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                Text(result, color = Color.White, modifier = Modifier.padding(12.dp))
            }
        }
        Spacer(Modifier.height(3.dp))
        Text("VIDEO LIMIT: JARVIS extracts up to three representative frames and analyses those still images. It does not understand every moment, play the audio, or create a complete transcript.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
        Text("PRIVACY: After you approve, the selected photo or extracted video frames and your question are sent to OpenAI. The original video file is not uploaded by this feature. Avoid private, sensitive, or identifying content. You can cancel before sending.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("Send selected media to cloud AI?") },
            text = {
                Text(
                    if (mediaKind == SelectedMediaKind.IMAGE)
                        "The selected photo, resized and compressed, plus your question will be sent to OpenAI for analysis. Do not send private or sensitive images. Continue?"
                    else
                        "JARVIS will extract up to three frames from the selected video and send those frames plus your question to OpenAI. The full video and its audio are not uploaded by this feature. Continue?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    val uri = selectedUri
                    if (uri != null) {
                        busy = true
                        val prompt = instruction.trim()
                        Thread {
                            val response = runCatching {
                                if (mediaKind == SelectedMediaKind.IMAGE) {
                                    cloudBrain.analyzeImage(
                                        decodeSelectedImage(context, uri),
                                        prompt,
                                        OpenAiCloudBrain.DEFAULT_MODEL
                                    )
                                } else {
                                    cloudBrain.analyzeVideoFrames(
                                        extractVideoFrames(context, uri),
                                        prompt,
                                        OpenAiCloudBrain.DEFAULT_MODEL
                                    )
                                }
                            }
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                result = response.getOrElse { "Media analysis failed: ${it.message ?: "Unknown error"}" }
                                busy = false
                                onStatus(if (response.isSuccess) "Media analysis ready" else "Media analysis failed")
                            }
                        }.start()
                    }
                }) { Text("Send and analyse") }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("Cancel") } }
        )
    }
}
