package com.example.jarvis

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import com.example.jarvis.brain.LocalBrain
import com.example.jarvis.brain.OpenAiCloudBrain
import com.example.jarvis.brain.MultiModelAiEngine
import com.example.jarvis.tools.ToolRouter
import com.example.jarvis.tools.ToolRoute
import java.util.Locale

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF10263A)
private val Cyan = Color(0xFF42D9F5)
private val Muted = Color(0xFFAAC1D2)

class MainActivity : FragmentActivity() {
    private var authenticated by mutableStateOf(false)
    private var pinConfigured by mutableStateOf(false)
    private var authenticationMessage by mutableStateOf("Create a private JARVIS PIN to protect this app.")
    private lateinit var pinAuth: JarvisPinAuth
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                authenticated = false
                authenticationMessage = "Phone locked • unlock JARVIS with your PIN after unlocking the phone."
            }
        }
    }
    private var screenOffReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots and task-switcher previews from exposing private JARVIS screens.
        window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE,
            android.view.WindowManager.LayoutParams.FLAG_SECURE)
        pinAuth = JarvisPinAuth(EncryptedLocalStore(this))
        pinConfigured = pinAuth.isConfigured()
        val screenOffFilter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenOffReceiver, screenOffFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenOffReceiver, screenOffFilter)
        }
        screenOffReceiverRegistered = true
        setContent {
            JarvisApp(
                authenticated = authenticated,
                pinConfigured = pinConfigured,
                authenticationMessage = authenticationMessage,
                onSetupPin = { pin, confirmation ->
                    if (pin.length < 6 || pin.length > 12 || pin.any { !it.isDigit() }) {
                        authenticationMessage = "Use a PIN containing 6–12 digits."
                    } else if (pin != confirmation) {
                        authenticationMessage = "The PIN entries do not match. Try again."
                    } else {
                        runCatching { pinAuth.setPin(pin) }
                            .onSuccess {
                                pinConfigured = true
                                authenticated = true
                                authenticationMessage = "Private JARVIS PIN created."
                            }
                            .onFailure {
                                authenticationMessage = "Could not securely save the JARVIS PIN. Try again."
                            }
                    }
                },
                onAuthenticate = { pin ->
                    val valid = runCatching { pinAuth.verify(pin) }.getOrDefault(false)
                    if (valid) {
                        authenticated = true
                        authenticationMessage = "JARVIS PIN accepted."
                    } else {
                        authenticated = false
                        authenticationMessage = "Incorrect JARVIS PIN. Try again."
                    }
                },
                onLock = { authenticated = false }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        // If Android is currently showing the secure lock screen, keep JARVIS locked.
        val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if (keyguard.isKeyguardLocked) {
            authenticated = false
        }
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            unregisterReceiver(screenOffReceiver)
            screenOffReceiverRegistered = false
        }
        super.onDestroy()
    }
}

@Composable
fun JarvisApp(
    authenticated: Boolean,
    pinConfigured: Boolean,
    authenticationMessage: String,
    onSetupPin: (String, String) -> Unit,
    onAuthenticate: (String) -> Unit,
    onLock: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_preferences", android.content.Context.MODE_PRIVATE) }
    var assistantName by remember { mutableStateOf(prefs.getString("assistant_name", "JARVIS") ?: "JARVIS") }
    var voiceLanguageTag by remember { mutableStateOf(prefs.getString("voice_language", "system") ?: "system") }
    var speechRate by remember { mutableFloatStateOf(prefs.getFloat("speech_rate", 1.0f)) }
    var speakReplies by remember { mutableStateOf(prefs.getBoolean("speak_replies", true)) }
    var page by remember { mutableStateOf("Home") }
    var status by remember { mutableStateOf("Systems ready • Local assistant") }
    var message by remember { mutableStateOf("") }
    var assistantCloudMode by remember { mutableStateOf(prefs.getBoolean("assistant_cloud_mode", false)) }
    var webQuery by remember { mutableStateOf("") }
    var pendingAiPrompt by remember { mutableStateOf("") }
    var pendingAiProvider by remember { mutableStateOf(MultiModelAiEngine.Provider.AUTO) }
    var reply by remember { mutableStateOf("I am ready. Ask me for the time, date, or local help.") }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        TextToSpeech(context) { result -> ttsReady = result == TextToSpeech.SUCCESS }
    }
    DisposableEffect(tts) {
        onDispose { tts.stop(); tts.shutdown() }
    }

    fun speakReply(text: String) {
        if (!ttsReady || text.isBlank()) return
        val locale = if (voiceLanguageTag == "system") Locale.getDefault() else Locale.forLanguageTag(voiceLanguageTag)
        val languageResult = tts.setLanguage(locale)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.getDefault())
        }
        tts.setSpeechRate(speechRate)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    val brain = remember { LocalBrain() }
    val toolRouter = remember { ToolRouter() }

    fun respondTo(input: String): String {
        val normalizedCommand = input.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (normalizedCommand.contains("unlock my phone") ||
            normalizedCommand == "unlock phone" ||
            normalizedCommand.endsWith(" unlock phone")) {
            status = "Android screen-lock authentication required"
            return "I cannot bypass or disable your Android screen lock. Please unlock your phone using its normal PIN, pattern, password, or biometric method."
        }
        when (val route = toolRouter.route(input)) {
            is ToolRoute.Navigate -> {
                page = route.destination
                when (route.toolId) {
                    "cloud_ai_openai", "cloud_ai_claude", "cloud_ai_auto" -> {
                        pendingAiPrompt = route.query.orEmpty()
                        pendingAiProvider = when (route.toolId) {
                            "cloud_ai_openai" -> MultiModelAiEngine.Provider.OPENAI
                            "cloud_ai_claude" -> MultiModelAiEngine.Provider.CLAUDE
                            else -> MultiModelAiEngine.Provider.AUTO
                        }
                    }
                    "web_search" -> route.query?.let { webQuery = it }
                }
                status = "Voice command routed • ${route.toolId}"
                return when (route.toolId) {
                    "cloud_ai_openai", "cloud_ai_claude", "cloud_ai_auto" ->
                        "Opening online AI. Review the prompt and confirm before it is sent."
                    else -> "Opening ${route.destination}."
                }
            }
            is ToolRoute.NeedsConfirmation -> {
                status = "Confirmation required • ${route.action}"
                return route.message
            }
            is ToolRoute.NotMatched -> Unit
        }
        val result = brain.respond(input, assistantName)
        status = "Offline brain • ${result.intent} • confidence ${(result.confidence * 100).toInt()}%"
        return result.text
    }

    fun sendAssistantInput(input: String) {
        if (assistantCloudMode) {
            pendingAiPrompt = input
            pendingAiProvider = MultiModelAiEngine.Provider.AUTO
            page = "AI Brain"
            reply = "Opening optional cloud AI. Review the prompt and confirm before anything is sent."
            status = "Cloud AI selected • confirmation required"
        } else {
            reply = respondTo(input)
        }
        if (speakReplies) speakReply(reply)
    }

    val speechResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                message = spoken
                sendAssistantInput(spoken)
            }
        }
    }
    fun startVoiceRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (voiceLanguageTag == "system") Locale.getDefault().toLanguageTag() else voiceLanguageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, if (voiceLanguageTag == "system") Locale.getDefault().toLanguageTag() else voiceLanguageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to $assistantName")
        }
        runCatching { speechResult.launch(intent) }
            .onFailure { status = "Speech recognition service is unavailable on this device" }
    }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startVoiceRecognition()
        else status = "Microphone permission was not granted"
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, background = Navy, surface = Panel,
        onBackground = Color.White, onSurface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = Navy) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(assistantName.uppercase(), color = Cyan, fontSize = 27.sp)
                        Text("PERSONAL ASSISTANT • LOCAL MODE", color = Muted, fontSize = 10.sp)
                    }
                    Icon(Icons.Default.Security, contentDescription = "Security", tint = Cyan)
                }
                Spacer(Modifier.height(14.dp))
                if (!authenticated) {
                    var pinInput by remember { mutableStateOf("") }
                    var pinConfirmation by remember { mutableStateOf("") }
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("$assistantName LOCKED", color = Cyan, fontSize = 20.sp)
                            Text(
                                if (pinConfigured) "Enter your separate JARVIS PIN. Your phone's screen-lock PIN will not unlock this app."
                                else "Create a separate 6–12 digit JARVIS PIN. Do not reuse your phone's screen-lock PIN.",
                                color = Muted
                            )
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it.filter(Char::isDigit).take(12) },
                                label = { Text(if (pinConfigured) "JARVIS PIN" else "Create JARVIS PIN") },
                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!pinConfigured) {
                                OutlinedTextField(
                                    value = pinConfirmation,
                                    onValueChange = { pinConfirmation = it.filter(Char::isDigit).take(12) },
                                    label = { Text("Confirm JARVIS PIN") },
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.NumberPassword),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(authenticationMessage, color = Muted, fontSize = 12.sp)
                            Button(
                                onClick = {
                                    if (pinConfigured) onAuthenticate(pinInput)
                                    else onSetupPin(pinInput, pinConfirmation)
                                    pinInput = ""
                                    pinConfirmation = ""
                                },
                                enabled = pinInput.length >= 6 && (pinConfigured || pinConfirmation.length >= 6),
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(if (pinConfigured) "Unlock JARVIS" else "Create private PIN") }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        listOf("Home", "Assistant", "AI Brain", "Notes", "Code", "App Intelligence", "External AI", "Device Scan", "Media AI", "Media Editor", "Web Search", "Plugins", "Settings").forEach { item ->
                            FilterChip(selected = page == item, onClick = { page = item },
                                label = { Text(item, fontSize = 11.sp) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                        when (page) {
                            "App Intelligence" -> AppIntelligenceScreen(onStatus = { status = it })
                            "External AI" -> ExternalAiAppIntelligenceScreen(onStatus = { status = it })
                            "Device Scan" -> DeviceScanScreen(onStatus = { status = it })
                            "Media AI" -> MediaUnderstandingScreen(onStatus = { status = it })
                            "Media Editor" -> PhotoVideoEditingScreen(onStatus = { status = it })
                            "AI Brain" -> AiBrainScreen(
                                cloudBrain = remember { OpenAiCloudBrain(context) },
                                initialPrompt = pendingAiPrompt,
                                initialProvider = pendingAiProvider,
                                onStatus = { status = it }
                            )
                            "Assistant" -> AssistantScreen(
                                message, { message = it }, reply,
                                cloudMode = assistantCloudMode,
                                onCloudModeChange = {
                                    assistantCloudMode = it
                                    prefs.edit().putBoolean("assistant_cloud_mode", it).apply()
                                    status = if (it) "Optional cloud AI selected" else "Free offline AI selected"
                                },
                                onSend = { sendAssistantInput(message) },
                                onSpeak = {
                                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                                        android.content.pm.PackageManager.PERMISSION_GRANTED) startVoiceRecognition()
                                    else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                onSpeakReply = { speakReply(reply) },
                                onStopSpeaking = { tts.stop() },
                                voiceLanguageTag = voiceLanguageTag,
                                onVoiceLanguageChange = { voiceLanguageTag = it; prefs.edit().putString("voice_language", it).apply() },
                                speechRate = speechRate,
                                onSpeechRateChange = { speechRate = it; prefs.edit().putFloat("speech_rate", it).apply() },
                                speakReplies = speakReplies,
                                onSpeakRepliesChange = { speakReplies = it; prefs.edit().putBoolean("speak_replies", it).apply() }
                            )
                            "Notes" -> NotesScreen(prefs, EncryptedLocalStore(context), onStatus = { status = it })
                            "Code" -> CodeLabScreen { status = it }
                            "Web Search" -> WebSearchScreen(
                                query = webQuery,
                                onQueryChange = { webQuery = it },
                                onSearch = { rawQuery ->
                                    val cleanQuery = rawQuery.trim()
                                    if (cleanQuery.isNotEmpty()) {
                                        val searchUri = Uri.parse("https://www.google.com/search?q=${Uri.encode(cleanQuery)}")
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, searchUri)) }
                                            .onSuccess { status = "Search opened in your browser • Query sent to Google" }
                                            .onFailure { status = "Could not open a browser. Install or enable a browser and try again." }
                                    }
                                }
                            )
                            "Plugins" -> PluginHubScreen()
                            "Settings" -> SettingsScreen(assistantName) { newName ->
                                assistantName = newName
                                prefs.edit().putString("assistant_name", newName).apply()
                                status = "Assistant name updated"
                            }
                            else -> HomeScreen(status)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(status, color = Muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onLock(); brain.clearSessionMemory(); status = "JARVIS locked • session memory cleared" }) {
                                Icon(Icons.Default.Lock, null, tint = Cyan)
                                Text(" Lock", color = Cyan)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantScreen(
    message: String,
    onMessageChange: (String) -> Unit,
    reply: String,
    cloudMode: Boolean,
    onCloudModeChange: (Boolean) -> Unit,
    onSend: () -> Unit,
    onSpeak: () -> Unit,
    onSpeakReply: () -> Unit,
    onStopSpeaking: () -> Unit,
    voiceLanguageTag: String,
    onVoiceLanguageChange: (String) -> Unit,
    speechRate: Float,
    onSpeechRateChange: (Float) -> Unit,
    speakReplies: Boolean,
    onSpeakRepliesChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("VOICE & CHAT", color = Cyan, fontSize = 20.sp)
        Text("Choose how JARVIS answers. Free Offline works without an API key; Cloud AI is optional and may require paid provider access.", color = Muted, fontSize = 12.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI MODE", color = Cyan, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !cloudMode, onClick = { onCloudModeChange(false) }, label = { Text("Free Offline") })
                    FilterChip(selected = cloudMode, onClick = { onCloudModeChange(true) }, label = { Text("Cloud AI") })
                }
                Text(if (cloudMode) "Cloud mode opens AI Brain; review and confirm each request before sending." else "Runs LocalBrain on this phone. No API key or internet is needed, but answers are limited.", color = Muted, fontSize = 11.sp)
            }
        }
        Text("Tap to speak. Choose recognition language and reply settings below. Speech recognition may use the speech service configured on your phone.",
            color = Muted, fontSize = 12.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("VOICE LANGUAGE", color = Cyan, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("system" to "Device", "en-IN" to "English", "hi-IN" to "Hindi").forEach { (tag, label) ->
                        FilterChip(selected = voiceLanguageTag == tag, onClick = { onVoiceLanguageChange(tag) }, label = { Text(label) })
                    }
                }
                Text("SPEAKING SPEED • ${String.format(Locale.getDefault(), "%.1fx", speechRate)}", color = Cyan, fontSize = 12.sp)
                Slider(value = speechRate, onValueChange = onSpeechRateChange, valueRange = 0.8f..1.2f, steps = 3)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speak replies automatically", color = Color.White, fontSize = 12.sp)
                    Switch(checked = speakReplies, onCheckedChange = onSpeakRepliesChange)
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(14.dp)) {
                Text("ASSISTANT", color = Cyan, fontSize = 11.sp)
                Text(reply, color = Color.White)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onSpeakReply) { Text("Speak reply") }
                    TextButton(onClick = onStopSpeaking) { Text("Stop") }
                }
            }
        }
        OutlinedTextField(value = message, onValueChange = onMessageChange,
            label = { Text("Type a command") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSend, enabled = message.isNotBlank()) { Text("Send") }
            OutlinedButton(onClick = onSpeak) {
                Icon(Icons.Default.Mic, contentDescription = null)
                Text(" Voice")
            }
        }
        Text("Try: “What time is it?”, “What is today's date?”, “Open notes”, “Ask ChatGPT …”, or “Search the web for …”.",
            color = Muted, fontSize = 12.sp)
        Text("Privacy: voice recognition is started only when you tap Voice and grant microphone permission. The selected speech service may process audio under its own privacy policy.",
            color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun NotesScreen(
    prefs: android.content.SharedPreferences,
    secureStore: EncryptedLocalStore,
    onStatus: (String) -> Unit
) {
    val notes = remember {
        mutableStateListOf<String>().apply {
            // One-time migration: encrypt existing legacy notes, then remove plaintext preference.
            val legacy = prefs.getStringSet("private_notes", emptySet())?.toList().orEmpty()
            val saved = runCatching { secureStore.getString("private_notes") }.getOrNull()
            if (saved == null && legacy.isNotEmpty()) {
                secureStore.putString("private_notes", org.json.JSONArray(legacy).toString())
            }
            val encryptedNotes = runCatching {
                org.json.JSONArray(secureStore.getString("private_notes") ?: "[]")
            }.getOrNull()
            if (encryptedNotes != null) {
                for (i in 0 until encryptedNotes.length()) {
                    encryptedNotes.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            } else addAll(legacy)
            if (legacy.isNotEmpty() && saved == null) {
                prefs.edit().remove("private_notes").apply()
            }
        }
    }
    var draft by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("PRIVATE NOTES", color = Cyan, fontSize = 20.sp)
        Text("Notes are encrypted at rest with an Android Keystore key. They stay on this device and are not synced.",
            color = Muted, fontSize = 12.sp)
        OutlinedTextField(value = draft, onValueChange = { draft = it.take(500) },
            label = { Text("Write a note") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val note = draft.trim()
            if (note.isNotEmpty()) {
                notes.add(0, note)
                secureStore.putString("private_notes", org.json.JSONArray(notes).toString())
                draft = ""
                onStatus("Note saved locally")
            }
        }, enabled = draft.isNotBlank()) { Text("Save note") }
        if (notes.isEmpty()) Text("No saved notes yet.", color = Muted)
        notes.forEachIndexed { index, note ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(note, color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        notes.removeAt(index)
                        secureStore.putString("private_notes", org.json.JSONArray(notes).toString())
                        onStatus("Note deleted")
                    }) { Text("Delete") }
                }
            }
        }
    }
}



@Composable
private fun WebSearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("WEB SEARCH", color = Cyan, fontSize = 20.sp)
        Text("Search the internet using your phone's browser. JARVIS does not read browser pages or upload your notes automatically.",
            color = Muted, fontSize = 12.sp)
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text("What do you want to search?") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false
        )
        Button(
            onClick = { onSearch(query) },
            enabled = query.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Search the web") }
        Text("Privacy: when you tap Search, your search words are sent to Google over HTTPS and opened in an external browser. Do not search for passwords or private personal information.",
            color = Muted, fontSize = 11.sp)
        Text("Voice shortcut: say “search web for …” to open this screen with your query filled in. You still choose when to send it.",
            color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun PluginsScreen() {
    val plugins = listOf(
        Triple("Offline Brain", "Built-in • Basic intent recognition and offline replies.", "ACTIVE"),
        Triple("Tool Router", "Built-in • Approved navigation commands inside JARVIS.", "ACTIVE"),
        Triple("Voice Input & Speech", "Built-in • Tap-to-start speech recognition and spoken replies.", "ACTIVE"),
        Triple("Web Search", "Built-in • Opens your query in the phone browser after you tap Search.", "ACTIVE"),
        Triple("OpenAI Cloud Brain", "Available • Requires your own API key and approval for each request.", "SETUP REQUIRED"),
        Triple("Photo Understanding", "Available • User-selected photo analysis after explicit upload approval.", "SETUP REQUIRED"),
        Triple("Video Understanding", "Available • Analyzes up to three sampled still frames after approval; no audio upload.", "SETUP REQUIRED"),
        Triple("Photo Editor", "Built-in • Local brightness, contrast, saturation and rotation; saves a separate edited photo copy.", "ACTIVE"),
        Triple("Video Editor", "Built-in • Trim clips, optionally add a looping background audio track, and export a separate MP4 using Media3.", "ACTIVE"),
        Triple("External AI & App Sharing", "Available • Android share chooser; you choose the receiving app and content.", "ACTIVE")
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("PLUGIN CENTER", color = Cyan, fontSize = 20.sp)
        Text("View built-in modules and available integrations. Cloud AI and media analysis require your own provider setup and explicit approval. Web Search opens your browser.",
            color = Muted, fontSize = 12.sp)
        plugins.forEach { (name, detail, state) ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(13.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, color = Color.White, modifier = Modifier.weight(1f))
                        Text(state, color = if (state == "ACTIVE") Cyan else Muted, fontSize = 10.sp)
                    }
                    Text(detail, color = Muted, fontSize = 12.sp)
                }
            }
        }
        Text("Safety: this screen does not download plugin code or connect accounts. Web searches leave JARVIS only after you tap Search and are sent to Google in your browser. External app sharing always uses Android’s visible chooser. JARVIS cannot secretly read other apps or access their accounts. Automatic multi-provider comparison and built-in video timeline editing are not implemented. Photo adjustments run locally; video editing depends on a compatible editor app you choose.",
            color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingsScreen(currentName: String, onSaveName: (String) -> Unit) {
    var draftName by remember(currentName) { mutableStateOf(currentName) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ASSISTANT SETTINGS", color = Cyan, fontSize = 20.sp)
        Text("Change the display name. This setting is stored locally on this device.",
            color = Muted, fontSize = 13.sp)
        OutlinedTextField(value = draftName, onValueChange = { draftName = it.take(32) },
            label = { Text("Assistant name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            val clean = draftName.trim()
            if (clean.isNotBlank()) onSaveName(clean)
        }, enabled = draftName.trim().isNotBlank()) { Text("Save assistant name") }
        Text("Wake-word detection is not included. Voice starts only after you tap the microphone.",
            color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun HomeScreen(status: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(18.dp)) {
                Text("Good day.", color = Color.White, fontSize = 22.sp)
                Text("Your private, on-device workspace is ready.", color = Muted)
                Spacer(Modifier.height(10.dp))
                Text("LOCAL COMMANDS • AVAILABLE", color = Cyan, fontSize = 12.sp)
                Text("VOICE INPUT • TAP TO START", color = Cyan, fontSize = 12.sp)
                Text("CLOUD AI • OPTIONAL OWNER SETUP", color = Muted, fontSize = 12.sp)
            }
        }
        listOf(
            "Voice and chat" to "Use typed commands or tap-to-start speech recognition with spoken replies.",
            "Private notes" to "Create and delete notes stored in this app's private preferences.",
            "AI coding assistant" to "Generate, debug, explain and improve code with explicit cloud approval; execution is disabled.",
            "Privacy-first" to "Cloud AI sends only the prompt or code you explicitly approve; no automatic file upload.",
            "Safe lock" to "Pauses this app only; it does not secure the phone or erase data."
        ).forEach { (title, detail) ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(13.dp)) {
                    Text(title, color = Cyan)
                    Text(detail, color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun CodeLabScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    var language by remember { mutableStateOf("Kotlin") }
    var filename by remember { mutableStateOf("MyCode.kt") }
    var code by remember { mutableStateOf("fun main() {\n    println(\"Hello from JARVIS\")\n}") }
    var note by remember { mutableStateOf("Your code stays on this device.") }
    val cloudBrain = remember { OpenAiCloudBrain(context) }
    var aiTask by remember { mutableStateOf("Debug") }
    var aiInstruction by remember { mutableStateOf("") }
    var aiResult by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var showCodeConsent by remember { mutableStateOf(false) }
    val languages = listOf("Kotlin", "Python", "Java", "JavaScript", "C++", "HTML", "CSS")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("CODE LAB", color = Cyan, fontSize = 20.sp)
        Text("Write and save code locally, or use optional cloud AI to generate, debug, explain and improve code.",
            color = Muted, fontSize = 12.sp)
        OutlinedTextField(value = filename, onValueChange = { filename = it },
            label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        languages.chunked(4).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                group.forEach { lang ->
                    FilterChip(selected = language == lang, onClick = {
                        language = lang
                        filename = when (lang) {
                            "Python" -> "main.py"; "Java" -> "Main.java"; "JavaScript" -> "main.js"
                            "C++" -> "main.cpp"; "HTML" -> "index.html"; "CSS" -> "style.css"
                            else -> "MyCode.kt"
                        }
                    }, label = { Text(lang, fontSize = 11.sp) })
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF06101B))) {
            BasicTextField(value = code, onValueChange = { code = it },
                modifier = Modifier.fillMaxWidth().height(260.dp).padding(12.dp)
                    .verticalScroll(rememberScrollState()),
                textStyle = TextStyle(color = Color(0xFFD8F4FF), fontFamily = FontFamily.Monospace, fontSize = 13.sp))
        }
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AI CODING ASSISTANT", color = Cyan, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Generate", "Debug", "Explain", "Improve").forEach { task ->
                        FilterChip(
                            selected = aiTask == task,
                            onClick = { aiTask = task },
                            label = { Text(task, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = aiInstruction,
                    onValueChange = { aiInstruction = it },
                    label = { Text(if (aiTask == "Generate") "Describe what you want to build" else "Extra details or error message (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Button(
                    onClick = { showCodeConsent = true },
                    enabled = cloudBrain.hasApiKey() && !aiBusy &&
                        (aiTask == "Generate" && aiInstruction.isNotBlank() || code.isNotBlank()),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (aiBusy) "AI is working…" else "$aiTask with AI — review & approve") }
                if (!cloudBrain.hasApiKey()) {
                    Text("Connect an API key in AI Brain first. No code is sent until you approve a request.", color = Muted, fontSize = 11.sp)
                }
                if (aiResult.isNotBlank()) {
                    Text("AI RESULT", color = Cyan, fontSize = 12.sp)
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF06101B))) {
                        Text(aiResult, color = Color.White, modifier = Modifier.fillMaxWidth().padding(10.dp))
                    }
                    val suggestedCode = Regex("(?s)\u0060\u0060\u0060[\\w+#.-]*\\s*([\\s\\S]*?)\u0060\u0060\u0060")
                        .find(aiResult)?.groupValues?.getOrNull(1)?.trim()
                    if (!suggestedCode.isNullOrBlank()) {
                        OutlinedButton(onClick = {
                            code = suggestedCode
                            note = "AI suggestion inserted. Review it before saving or using it."
                            onStatus("AI code suggestion inserted for review")
                        }) { Text("Insert suggested code into editor") }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val safeName = filename.substringAfterLast('/').substringAfterLast('\\')
                    .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
                    .take(64).ifBlank { "code.txt" }
                EncryptedLocalStore(context).putString("code_$safeName", code)
                note = "Saved encrypted locally as $safeName"
                onStatus(note)
            }) { Icon(Icons.Default.Save, null); Text(" Save locally") }
            OutlinedButton(onClick = {
                code = when (language) {
                    "Python" -> "def main():\n    print('Hello from JARVIS')\n\nif __name__ == '__main__':\n    main()"
                    "Java" -> "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello from JARVIS\");\n    }\n}"
                    "JavaScript" -> "function main() {\n  console.log('Hello from JARVIS');\n}\nmain();"
                    "C++" -> "#include <iostream>\nint main() {\n    std::cout << \"Hello from JARVIS\\n\";\n    return 0;\n}"
                    "HTML" -> "<!doctype html>\n<html>\n<head><title>My page</title></head>\n<body><h1>Hello from JARVIS</h1></body>\n</html>"
                    "CSS" -> "body {\n  font-family: sans-serif;\n}\n"
                    else -> "fun main() {\n    println(\"Hello from JARVIS\")\n}"
                }
                note = "Inserted a starter template."
            }) { Text("Starter template") }
        }
        Text(note, color = Muted, fontSize = 12.sp)
        Text("Safety: JARVIS does not execute generated code. Review suggestions carefully before saving or running them elsewhere.", color = Muted, fontSize = 11.sp)
    }
    if (showCodeConsent) {
        val taskPrompt = when (aiTask) {
            "Generate" -> "Write a complete $language solution for this request: ${aiInstruction.trim()}. Return the complete source code in a fenced code block, then briefly explain it."
            "Debug" -> "Debug this $language code. Identify likely errors, explain why they occur, and provide a corrected complete version in a fenced code block. Extra error details: ${aiInstruction.trim()}\n\nCode:\n$code"
            "Explain" -> "Explain this $language code clearly, step by step. Do not execute it.\n\nCode:\n$code\n\nExtra focus: ${aiInstruction.trim()}"
            else -> "Review and improve this $language code for correctness, readability and maintainability. Explain changes and provide the improved complete code in a fenced code block. Extra requirements: ${aiInstruction.trim()}\n\nCode:\n$code"
        }
        AlertDialog(
            onDismissRequest = { showCodeConsent = false },
            title = { Text("Send code to cloud AI?") },
            text = { Text("This will send your current editor code and the instruction shown in this request to OpenAI. Do not include passwords, API keys, private tokens or personal data. Continue?") },
            confirmButton = {
                TextButton(onClick = {
                    showCodeConsent = false
                    aiBusy = true
                    Thread {
                        val result = runCatching { cloudBrain.generate(taskPrompt, OpenAiCloudBrain.DEFAULT_MODEL) }
                        Handler(Looper.getMainLooper()).post {
                            aiResult = result.getOrElse { "AI coding request failed: ${it.message ?: "Unknown error"}" }
                            aiBusy = false
                            onStatus(if (result.isSuccess) "AI coding result ready for review" else "AI coding request failed")
                        }
                    }.start()
                }) { Text("Send and continue") }
            },
            dismissButton = { TextButton(onClick = { showCodeConsent = false }) { Text("Cancel") } }
        )
    }
}


@Composable
private fun AiBrainScreen(
    cloudBrain: OpenAiCloudBrain,
    initialPrompt: String = "",
    initialProvider: MultiModelAiEngine.Provider = MultiModelAiEngine.Provider.AUTO,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_preferences", android.content.Context.MODE_PRIVATE) }
    val engine = remember { MultiModelAiEngine(context, cloudBrain) }
    val localBrain = remember { LocalBrain() }
    var provider by remember(initialProvider) { mutableStateOf(initialProvider) }
    var apiKeyDraft by remember { mutableStateOf("") }
    var openAiModel by remember { mutableStateOf(prefs.getString("ai_model", MultiModelAiEngine.DEFAULT_OPENAI_MODEL) ?: MultiModelAiEngine.DEFAULT_OPENAI_MODEL) }
    var claudeModel by remember { mutableStateOf(prefs.getString("claude_model", MultiModelAiEngine.DEFAULT_CLAUDE_MODEL) ?: MultiModelAiEngine.DEFAULT_CLAUDE_MODEL) }
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var answer by remember { mutableStateOf("Connect one or both providers, choose a model or AUTO, then ask JARVIS.") }
    var answerMeta by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(engine.availableProviders()) }
    var busy by remember { mutableStateOf(false) }
    var showConsent by remember { mutableStateOf(false) }
    var setupMessage by remember { mutableStateOf("") }

    val selectedProviderConfigured = when (provider) {
        MultiModelAiEngine.Provider.AUTO -> configured.isNotEmpty()
        else -> provider in configured
    }
    val selectedModel = when (provider) {
        MultiModelAiEngine.Provider.CLAUDE -> claudeModel
        else -> openAiModel
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("JARVIS MULTI-MODEL AI BRAIN", color = Cyan, fontSize = 20.sp)
        Text("Use OpenAI, Claude, or AUTO routing. AUTO chooses one available provider using simple task keywords; it does not benchmark models or send your prompt to both.", color = Muted, fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PROVIDER SETUP", color = Cyan, fontSize = 14.sp)
                Text("Choose which provider's key you are adding or removing.", color = Muted, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MultiModelAiEngine.Provider.OPENAI, MultiModelAiEngine.Provider.CLAUDE).forEach { item ->
                        FilterChip(
                            selected = provider == item,
                            onClick = { provider = item; apiKeyDraft = "" },
                            label = { Text(item.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text(if (provider == MultiModelAiEngine.Provider.CLAUDE) "Anthropic API key (hidden)" else "OpenAI API key (hidden)") },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        runCatching { engine.saveKey(provider, apiKeyDraft.trim()) }
                            .onSuccess {
                                apiKeyDraft = ""
                                configured = engine.availableProviders()
                                setupMessage = "${provider.name} key encrypted and saved on this device."
                                onStatus("${provider.name} API key saved")
                            }
                            .onFailure { setupMessage = it.message ?: "Could not save provider key." }
                    }, enabled = apiKeyDraft.isNotBlank()) { Text("Save key") }
                    OutlinedButton(onClick = {
                        runCatching { engine.removeKey(provider) }
                            .onSuccess {
                                configured = engine.availableProviders()
                                apiKeyDraft = ""
                                setupMessage = "${provider.name} key removed from this device."
                                onStatus("${provider.name} API key removed")
                            }
                            .onFailure { setupMessage = it.message ?: "Could not remove key." }
                    }, enabled = provider in configured) { Text("Remove key") }
                }
                if (setupMessage.isNotBlank()) Text(setupMessage, color = Muted, fontSize = 11.sp)
                Text("Configured: ${configured.joinToString { it.name }.ifBlank { "none" }}", color = Muted, fontSize = 11.sp)
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("MODEL SELECTION", color = Cyan, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MultiModelAiEngine.Provider.values().forEach { item ->
                        FilterChip(selected = provider == item, onClick = { provider = item },
                            label = { Text(item.name) })
                    }
                }
                OutlinedTextField(
                    value = openAiModel,
                    onValueChange = { openAiModel = it; prefs.edit().putString("ai_model", it).apply() },
                    label = { Text("OpenAI model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = claudeModel,
                    onValueChange = { claudeModel = it; prefs.edit().putString("claude_model", it).apply() },
                    label = { Text("Claude model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("AUTO selects one configured provider. You can override model IDs; availability depends on your provider account.", color = Muted, fontSize = 11.sp)
            }
        }

        Text("CHAT WITH JARVIS AI", color = Cyan, fontSize = 15.sp)
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                if (answerMeta.isNotBlank()) Text(answerMeta, color = Cyan, fontSize = 11.sp)
                Text(answer, color = Color.White)
            }
        }
        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            label = { Text("Ask JARVIS AI") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 3
        )
        Button(
            onClick = { showConsent = true },
            enabled = selectedProviderConfigured && prompt.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Thinking…" else "Ask ${provider.name} (confirm first)") }
        OutlinedButton(
            onClick = {
                val localReply = localBrain.respond(prompt.trim(), "JARVIS")
                answer = localReply.text
                answerMeta = "OFFLINE • FREE • ON THIS DEVICE • ${localReply.intent}"
                onStatus("Offline AI Brain • ${localReply.intent}")
            },
            enabled = prompt.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Ask Offline — Free, no API key") }
        if (!selectedProviderConfigured) {
            Text("Cloud AI is optional. Use Ask Offline for supported questions without an API key or internet connection.", color = Muted, fontSize = 11.sp)
        }
        Text("Offline answers use a small built-in knowledge set and may not know every question. Cloud requests send only the prompt you approve. Never enter passwords, API keys, or private notes.", color = Muted, fontSize = 11.sp)
        Text("Cloud providers process submitted prompts under their own terms. API usage may cost money; review pricing with a parent/guardian before use.", color = Muted, fontSize = 11.sp)
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("Send this message to cloud AI?") },
            text = { Text("Your typed message will be sent over the internet to ${provider.name} (AUTO may select one configured provider). Only this prompt is sent. Continue?") },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    busy = true
                    val question = prompt.trim()
                    val selectedProvider = provider
                    val openModel = openAiModel.trim().ifBlank { MultiModelAiEngine.DEFAULT_OPENAI_MODEL }
                    val claudeModelId = claudeModel.trim().ifBlank { MultiModelAiEngine.DEFAULT_CLAUDE_MODEL }
                    Thread {
                        val result = runCatching {
                            engine.generate(question, selectedProvider, openModel, claudeModelId)
                        }
                        Handler(Looper.getMainLooper()).post {
                            result.onSuccess {
                                answer = it.text
                                answerMeta = "Provider: ${it.provider.name} • Model: ${it.model}"
                            }.onFailure {
                                answer = "AI request failed: ${it.message ?: "Unknown error"}"
                                answerMeta = ""
                            }
                            busy = false
                            onStatus(if (result.isSuccess) "AI response received from ${result.getOrNull()?.provider?.name}" else "AI request failed")
                        }
                    }.start()
                }) { Text("Send message") }
            },
            dismissButton = { TextButton(onClick = { showConsent = false }) { Text("Cancel") } }
        )
    }
}