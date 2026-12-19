package com.example.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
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

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF10263A)
private val Cyan = Color(0xFF42D9F5)
private val Muted = Color(0xFFAAC1D2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

@Composable
fun JarvisApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_preferences", android.content.Context.MODE_PRIVATE) }
    var assistantName by remember { mutableStateOf(prefs.getString("assistant_name", "JARVIS") ?: "JARVIS") }
    var page by remember { mutableStateOf("Home") }
    var locked by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Systems ready • v0.4.0 foundation") }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, background = Navy, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Navy) {
            Column(Modifier.fillMaxSize().padding(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(assistantName.upper(), color = Cyan, fontSize = 27.sp)
                        Text("PERSONAL ASSISTANT", color = Muted, fontSize = 11.sp)
                    }
                    Icon(Icons.Default.Security, contentDescription = "Security", tint = Cyan)
                }
                Spacer(Modifier.height(18.dp))
                if (locked) {
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Column(Modifier.padding(20.dp)) {
                            Text("JARVIS LOCKED", color = Cyan, fontSize = 20.sp)
                            Text("Personal features are paused. Owner authentication will be added before private features are enabled.", color = Muted)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { locked = false; status = "Prototype lock released" }) {
                                Text("Return to workspace")
                            }
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = page == "Home", onClick = { page = "Home" },
                            label = { Text("Home") }, leadingIcon = { Icon(Icons.Default.Home, null) })
                        FilterChip(selected = page == "Code Lab", onClick = { page = "Code Lab" },
                            label = { Text("Code Lab") }, leadingIcon = { Icon(Icons.Default.Code, null) })
                        FilterChip(selected = page == "Settings", onClick = { page = "Settings" },
                            label = { Text("Settings") }, leadingIcon = { Icon(Icons.Default.Settings, null) })
                    }
                    Spacer(Modifier.height(14.dp))
                    when (page) {
                        "Code Lab" -> CodeLabScreen { status = it }
                        "Settings" -> SettingsScreen(
                            currentName = assistantName,
                            onSaveName = { newName ->
                                assistantName = newName
                                prefs.edit().putString("assistant_name", newName).apply()
                                status = "Assistant name updated"
                            }
                        )
                        else -> HomeScreen()
                    }
                    Spacer(Modifier.weight(1f))
                    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                        Row(Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(status, color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { locked = true; status = "JARVIS safely paused" }) {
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
private fun SettingsScreen(currentName: String, onSaveName: (String) -> Unit) {
    var draftName by remember(currentName) { mutableStateOf(currentName) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("ASSISTANT SETTINGS", color = Cyan, fontSize = 20.sp)
        Text("Change the assistant's display name. This setting is stored locally on this device.",
            color = Muted, fontSize = 13.sp)
        OutlinedTextField(
            value = draftName,
            onValueChange = { draftName = it.take(32) },
            label = { Text("Assistant name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val clean = draftName.trim()
                if (clean.isNotBlank()) onSaveName(clean)
            },
            enabled = draftName.trim().isNotBlank()
        ) { Text("Save assistant name") }
        Text("Voice, AI, memory and automation modules are being added in later milestones.",
            color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun HomeScreen() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(18.dp)) {
                Text("JARVIS v0.4.0", color = Color.White, fontSize = 22.sp)
                Text("Foundation build • development branch", color = Muted)
                Spacer(Modifier.height(12.dp))
                Text("OFFLINE WORKSPACE  •  AVAILABLE", color = Cyan, fontSize = 12.sp)
                Text("ONLINE AI  •  NOT CONNECTED", color = Cyan, fontSize = 12.sp)
            }
        }
        Text("PROJECT MODULES", color = Muted, fontSize = 12.sp)
        listOf(
            "Code Lab" to "Write, edit and save code locally. Generated code is not executed.",
            "Owner security" to "Production biometric owner authentication is not enabled yet.",
            "AI and voice" to "Provider-neutral AI and voice modules are planned.",
            "Automation" to "Only owner-approved apps and visible sessions will be supported.",
            "Learning and memory" to "Local, user-manageable memory is planned."
        ).forEach { (title, detail) ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(14.dp)) {
                    Text(title, color = Cyan)
                    Text(detail, color = Muted, fontSize = 13.sp)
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
    var note by remember { mutableStateOf("Your code stays in this app's private storage.") }
    val languages = listOf("Kotlin", "Python", "Java", "JavaScript", "C++", "HTML", "CSS")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("CODE LAB", color = Cyan, fontSize = 20.sp)
        Text("Write, edit and save code locally. Code execution and cloud AI are not enabled in this foundation build.",
            color = Muted, fontSize = 13.sp)
        OutlinedTextField(value = filename, onValueChange = { filename = it },
            label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("LANGUAGE", color = Muted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            languages.take(4).forEach { lang ->
                FilterChip(selected = language == lang, onClick = {
                    language = lang
                    filename = when(lang) {
                        "Python" -> "main.py"; "Java" -> "Main.java"
                        "JavaScript" -> "main.js"; else -> "MyCode.kt"
                    }
                }, label = { Text(lang) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            languages.drop(4).forEach { lang ->
                FilterChip(selected = language == lang, onClick = {
                    language = lang
                    filename = when(lang) {
                        "C++" -> "main.cpp"; "HTML" -> "index.html"; else -> "style.css"
                    }
                }, label = { Text(lang) })
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF06101B))) {
            BasicTextField(
                value = code,
                onValueChange = { code = it },
                modifier = Modifier.fillMaxWidth().height(290.dp).padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                textStyle = TextStyle(color = Color(0xFFD8F4FF), fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                decorationBox = { inner ->
                    Box {
                        if (code.isEmpty()) Text("Write your code here…", color = Muted)
                        inner()
                    }
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val safeName = filename.substringAfterLast('/').substringAfterLast('\\')
                    .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
                    .take(64).ifBlank { "code.txt" }
                File(context.filesDir, safeName).writeText(code)
                note = "Saved locally as $safeName"
                onStatus(note)
            }) {
                Icon(Icons.Default.Save, null); Text(" Save locally")
            }
            OutlinedButton(onClick = {
                code = when(language) {
                    "Python" -> "def main():\n    print('Hello from JARVIS')\n\nif __name__ == '__main__':\n    main()"
                    "Java" -> "public class Main {\n    public static void main(String[] args) {\n        System.out.println(\"Hello from JARVIS\");\n    }\n}"
                    "JavaScript" -> "function main() {\n  console.log('Hello from JARVIS');\n}\nmain();"
                    "C++" -> "#include <iostream>\nint main() {\n    std::cout << \"Hello from JARVIS\\n\";\n    return 0;\n}"
                    "HTML" -> "<!doctype html>\n<html>\n<head><title>My page</title></head>\n<body><h1>Hello from JARVIS</h1></body>\n</html>"
                    "CSS" -> "body {\n  font-family: sans-serif;\n}\n"
                    else -> "fun main() {\n    println(\"Hello from JARVIS\")\n}"
                }
                note = "Inserted a safe starter template."
            }) { Text("Starter template") }
        }
        Text(note, color = Muted, fontSize = 12.sp)
        Text("Safety: this editor does not run code. Review code before using it in another environment.",
            color = Muted, fontSize = 11.sp)
    }
}
