package com.example.jarvis

import android.content.Intent
import android.content.pm.ResolveInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private data class LaunchableApp(val label: String, val packageName: String)

@Composable
fun AppIntelligenceScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val packageManager = context.packageManager
    var search by remember { mutableStateOf("") }
    var refreshKey by remember { mutableStateOf(0) }
    val apps = remember(refreshKey) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        packageManager.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { info: ResolveInfo ->
                val activity = info.activityInfo ?: return@mapNotNull null
                if (activity.packageName == context.packageName) return@mapNotNull null
                LaunchableApp(
                    label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty()
                        .ifBlank { activity.packageName },
                    packageName = activity.packageName
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }
    val filtered = apps.filter {
        it.label.contains(search.trim(), ignoreCase = true) ||
            it.packageName.contains(search.trim(), ignoreCase = true)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("APP INTELLIGENCE", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Find apps installed on this device and open them on your command. JARVIS only checks apps Android makes visible through the launcher list.",
            style = MaterialTheme.typography.bodySmall
        )
        OutlinedTextField(
            value = search, onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Search installed apps") },
            singleLine = true
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { refreshKey++ }) { Text("Refresh app list") }
            Text("${filtered.size} apps", modifier = Modifier.padding(top = 12.dp))
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Privacy and permissions", style = MaterialTheme.typography.titleSmall)
                Text(
                    "This screen does not read other apps' private data, capture their screens, or control them. Deeper assistance requires an app-supported share/integration flow or a separately approved Android permission. JARVIS will ask before cloud AI receives content.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (filtered.isEmpty()) {
            Text(if (apps.isEmpty()) "No launcher apps were found." else "No matching apps.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.packageName }) { app ->
                    Card {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.titleMedium)
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall)
                            }
                            Button(onClick = {
                                val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
                                if (launchIntent != null) {
                                    runCatching { context.startActivity(launchIntent) }
                                        .onSuccess { onStatus("Opened ${app.label}") }
                                        .onFailure { onStatus("Android could not open ${app.label}") }
                                } else onStatus("${app.label} does not provide a launch activity")
                            }) { Text("Open") }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
