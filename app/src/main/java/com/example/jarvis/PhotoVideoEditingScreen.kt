package com.example.jarvis

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.OutputStream
import kotlin.math.max

@Composable
fun PhotoVideoEditingScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val handler = remember { Handler(Looper.getMainLooper()) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var brightness by remember { mutableStateOf(0f) }
    var contrast by remember { mutableStateOf(1f) }
    var saturation by remember { mutableStateOf(1f) }
    var rotation by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var showVideoHandoff by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true
            photoUri = uri
            Thread {
                val decoded = runCatching {
                    context.contentResolver.openInputStream(uri).use { stream ->
                        requireNotNull(stream) { "Could not open the selected photo." }
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri).use { it?.let { input -> BitmapFactory.decodeStream(input, null, bounds) } }
                        val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
                        val sample = (longest / 1600).coerceAtLeast(1)
                        val options = BitmapFactory.Options().apply { inSampleSize = sample }
                        context.contentResolver.openInputStream(uri).use { input ->
                            requireNotNull(input) { "Could not read the photo." }
                            BitmapFactory.decodeStream(input, null, options)
                        } ?: error("Unsupported image format.")
                    }
                }
                handler.post {
                    busy = false
                    decoded.onSuccess {
                        sourceBitmap?.recycle()
                        sourceBitmap = it
                        brightness = 0f
                        contrast = 1f
                        saturation = 1f
                        rotation = 0
                        onStatus("Photo loaded locally • Original remains unchanged")
                    }.onFailure {
                        onStatus("Could not load photo: ${it.message ?: "unknown error"}")
                    }
                }
            }.start()
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            videoUri = uri
            showVideoHandoff = true
            onStatus("Video selected • Choose a compatible editor to continue")
        }
    }

    val preview = remember(sourceBitmap, brightness, contrast, saturation, rotation) {
        sourceBitmap?.let { original ->
            val color = ColorMatrix().apply {
                setSaturation(saturation)
                val scale = contrast
                val offset = brightness
                val adjustment = ColorMatrix(floatArrayOf(
                    scale, 0f, 0f, 0f, offset,
                    0f, scale, 0f, 0f, offset,
                    0f, 0f, scale, 0f, offset,
                    0f, 0f, 0f, 1f, 0f
                ))
                postConcat(adjustment)
            }
            val transformed = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
            Canvas(transformed).drawBitmap(original, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(color)
            })
            if (rotation == 0) transformed else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(transformed, 0, 0, transformed.width, transformed.height, matrix, true)
                if (rotated !== transformed) transformed.recycle()
                rotated
            }
        }
    }

    fun savePhoto() {
        val bitmap = preview ?: return
        busy = true
        Thread {
            val saved = runCatching {
                val name = "JARVIS_EDIT_${System.currentTimeMillis()}.jpg"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/JARVIS")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create an image in Photos.")
                try {
                    val stream: OutputStream = resolver.openOutputStream(uri) ?: error("Could not open the output image.")
                    stream.use { output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)) error("Could not encode edited photo.")
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val complete = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                        resolver.update(uri, complete, null, null)
                    }
                    uri
                } catch (error: Throwable) {
                    resolver.delete(uri, null, null)
                    throw error
                }
            }
            handler.post {
                busy = false
                saved.onSuccess {
                    onStatus("Edited copy saved to Pictures/JARVIS • Original unchanged")
                }.onFailure {
                    onStatus("Save failed: ${it.message ?: "unknown error"}")
                }
            }
        }.start()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("PHOTO & VIDEO EDITOR", style = MaterialTheme.typography.headlineSmall)
        Text("Basic photo adjustments run on your phone. Video editing opens a compatible editor app you choose.", style = MaterialTheme.typography.bodySmall)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PHOTO EDITING", style = MaterialTheme.typography.titleMedium)
                Button(onClick = { photoPicker.launch("image/*") }, enabled = !busy) { Text("Choose photo") }
                if (busy) Text("Loading or saving…")
                preview?.let { edited ->
                    Image(
                        bitmap = edited.asImageBitmap(),
                        contentDescription = "Edited photo preview",
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                    )
                    Text("Brightness: ${brightness.toInt()}")
                    Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -80f..80f)
                    Text("Contrast: ${String.format("%.2f", contrast)}")
                    Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..1.8f)
                    Text("Colour saturation: ${String.format("%.2f", saturation)}")
                    Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }) { Text("Rotate 90°") }
                        OutlinedButton(onClick = {
                            brightness = 0f; contrast = 1f; saturation = 1f; rotation = 0
                        }) { Text("Reset") }
                    }
                    Button(onClick = ::savePhoto, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text("Save edited copy")
                    }
                }
                Text("Edits: brightness, contrast, colour saturation and 90° rotation. Saving creates a new JPEG in Pictures/JARVIS; the source photo is never overwritten.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VIDEO EDITING", style = MaterialTheme.typography.titleMedium)
                Text("Choose a video, then hand it to an installed editor through Android's app chooser. The editor controls trimming, music, titles, transitions and export.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { videoPicker.launch("video/*") }) { Text("Choose video to edit") }
                videoUri?.let { Text("Selected video: ${it.lastPathSegment ?: "video"}", style = MaterialTheme.typography.bodySmall) }
                Text("JARVIS does not upload the video or edit it in the background. Availability of editing tools depends on the editor app you select.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showVideoHandoff) {
        AlertDialog(
            onDismissRequest = { showVideoHandoff = false },
            title = { Text("Open video in an editor?") },
            text = { Text("Android will show compatible apps. You choose which app receives access to this selected video. JARVIS does not send it to an AI service.") },
            confirmButton = {
                TextButton(onClick = {
                    showVideoHandoff = false
                    val uri = videoUri
                    if (uri != null) {
                        val editIntent = Intent(Intent.ACTION_EDIT).apply {
                            setDataAndType(uri, "video/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(editIntent, "Choose video editor"))
                        }.onFailure {
                            onStatus("No compatible video editor was found. Install a trusted editor and try again.")
                        }
                    }
                }) { Text("Choose editor") }
            },
            dismissButton = { TextButton(onClick = { showVideoHandoff = false }) { Text("Cancel") } }
        )
    }
}
