package com.example.jarvis

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

@Composable
fun ExternalAiAppIntelligenceScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    var shareText by remember { mutableStateOf("") }
    var showConsent by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("EXTERNAL AI & APP INTELLIGENCE", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Connect with other apps through Android's visible share flow. You choose the exact text and the destination app each time.",
            style = MaterialTheme.typography.bodySmall
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What JARVIS can do", style = MaterialTheme.typography.titleMedium)
                Text("• Share text you enter with an AI or app you select.\n• Open installed apps from App Intelligence.\n• Use the existing OpenAI API connection in AI Brain after its per-request confirmation.", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedTextField(
            value = shareText,
            onValueChange = { shareText = it.take(8000) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Text to share") },
            minLines = 4
        )
        Button(
            onClick = { showConsent = true },
            enabled = shareText.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Choose an app to share this text") }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Important privacy boundary", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Android opens its share chooser. You select the receiving app and complete the share there. JARVIS cannot secretly read that app's private chats, account data, screens, or replies. To bring a reply back, copy it or share it back to JARVIS yourself.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Automatic multi-AI comparison needs each provider's official API and a separate approved connection. This screen does not claim those connections are already configured.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showConsent) {
        AlertDialog(
            onDismissRequest = { showConsent = false },
            title = { Text("Share selected text?") },
            text = { Text("The text you entered will be offered to another app through Android's share chooser. The receiving app may process it under its own privacy policy. Do not share passwords, API keys, or private information.") },
            confirmButton = {
                TextButton(onClick = {
                    showConsent = false
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(sendIntent, "Share with an app"))
                    }.onSuccess {
                        onStatus("Android share chooser opened • You choose the receiving app")
                    }.onFailure {
                        onStatus("Could not open Android share chooser")
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showConsent = false }) { Text("Cancel") }
            }
        )
    }
}
