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
import android.media.MediaMetadataRetriever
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
import java.io.File
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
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
    var musicUri by remember { mutableStateOf<Uri?>(null) }
    var videoDurationMs by remember { mutableStateOf(0L) }
    var trimStartMs by remember { mutableStateOf(0L) }
    var trimEndMs by remember { mutableStateOf(0L) }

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
            busy = true
            videoUri = uri
            musicUri = null
            Thread {
                val duration = runCatching {
                    MediaMetadataRetriever().use { retriever ->
                        retriever.setDataSource(context, uri)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    }
                }.getOrDefault(0L)
                handler.post {
                    busy = false
                    videoDurationMs = duration
                    trimStartMs = 0L
                    trimEndMs = duration
                    if (duration > 0L) onStatus("Video loaded • Set trim points and export an MP4 copy")
                    else onStatus("Could not read video duration or format")
                }
            }.start()
        }
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        musicUri = uri
        if (uri != null) onStatus("Background audio selected • It will be mixed into the exported video")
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

    fun exportVideo() {
        val source = videoUri ?: return
        val duration = videoDurationMs
        val start = trimStartMs
        val end = trimEndMs
        if (duration <= 0L || start < 0L || end > duration || end - start < 500L) {
            onStatus("Choose a valid clip range of at least half a second")
            return
        }
        busy = true
        val outputFile = File(context.cacheDir, "jarvis_video_${System.currentTimeMillis()}.mp4")
        val clip = MediaItem.Builder()
            .setUri(source)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(start)
                    .setEndPositionMs(end)
                    .build()
            ).build()
        val editedClip = EditedMediaItem.Builder(clip).build()
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                Thread {
                    val saved = runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val name = "JARVIS_VIDEO_${System.currentTimeMillis()}.mp4"
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                                put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/JARVIS")
                                put(MediaStore.Video.Media.IS_PENDING, 1)
                            }
                            val resolver = context.contentResolver
                            val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                                ?: error("Could not create output video in Movies.")
                            try {
                                val output = resolver.openOutputStream(target) ?: error("Could not open output video.")
                                output.use { stream -> outputFile.inputStream().use { it.copyTo(stream) } }
                                val complete = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                                resolver.update(target, complete, null, null)
                                target
                            } catch (error: Throwable) {
                                resolver.delete(target, null, null)
                                throw error
                            }
                        } else {
                            val folder = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                                ?: error("App movie folder is unavailable.")
                            val target = File(folder, "JARVIS_VIDEO_${System.currentTimeMillis()}.mp4")
                            outputFile.copyTo(target, overwrite = false)
                            target
                        }
                    }
                    outputFile.delete()
                    handler.post {
                        busy = false
                        saved.onSuccess {
                            onStatus(if (it is Uri) "Trimmed video exported to Movies/JARVIS" else "Trimmed video saved in JARVIS app Movies storage")
                        }.onFailure {
                            onStatus("Video export finished, but saving failed: ${it.message ?: "unknown error"}")
                        }
                    }
                }.start()
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                outputFile.delete()
                handler.post {
                    busy = false
                    onStatus("Video export failed: ${exportException.message ?: "unsupported video or codec"}")
                }
            }
        }
        runCatching {
            val transformer = Transformer.Builder(context).addListener(listener).build()
            val backgroundMusic = musicUri
            if (backgroundMusic == null) {
                transformer.start(editedClip, outputFile.absolutePath)
            } else {
                val videoSequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedClip))
                val musicItem = EditedMediaItem.Builder(MediaItem.fromUri(backgroundMusic)).build()
                val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(musicItem))
                    .buildUpon().setIsLooping(true).build()
                transformer.start(Composition.Builder(videoSequence, audioSequence).build(), outputFile.absolutePath)
            }
            onStatus("Video export started • Keep JARVIS open until it finishes")
        }.onFailure {
            outputFile.delete()
            busy = false
            onStatus("Could not start video export: ${it.message ?: "unsupported media"}")
        }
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
                Text("Trim a selected video and export a new MP4 on your phone. Optionally add a music/audio track.", style = MaterialTheme.typography.bodySmall)
                Button(onClick = { videoPicker.launch("video/*") }, enabled = !busy) { Text("Choose video") }
                if (busy) Text("Loading or exporting video…")
                if (videoUri != null && videoDurationMs > 0L) {
                    Text("Video duration: ${videoDurationMs / 1000}s")
                    Text("Trim start: ${trimStartMs / 1000}s")
                    Slider(
                        value = trimStartMs.toFloat(),
                        onValueChange = { trimStartMs = it.toLong().coerceAtMost(trimEndMs - 500L) },
                        valueRange = 0f..(videoDurationMs - 500L).coerceAtLeast(0L).toFloat(),
                        enabled = !busy
                    )
                    Text("Trim end: ${trimEndMs / 1000}s")
                    Slider(
                        value = trimEndMs.toFloat(),
                        onValueChange = { trimEndMs = it.toLong().coerceAtLeast(trimStartMs + 500L) },
                        valueRange = (trimStartMs + 500L).coerceAtMost(videoDurationMs).toFloat()..videoDurationMs.toFloat(),
                        enabled = !busy
                    )
                    OutlinedButton(onClick = { musicPicker.launch("audio/*") }, enabled = !busy) {
                        Text(if (musicUri == null) "Add background audio" else "Change background audio")
                    }
                    if (musicUri != null) Text("Background audio selected • loops to fill the clip", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = ::exportVideo, enabled = !busy && trimEndMs - trimStartMs >= 500L, modifier = Modifier.fillMaxWidth()) {
                        Text("Export edited MP4")
                    }
                }
                Text("Export creates a separate MP4. The source video and selected audio are not overwritten or uploaded. Export time depends on video length, resolution and phone performance.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

}
