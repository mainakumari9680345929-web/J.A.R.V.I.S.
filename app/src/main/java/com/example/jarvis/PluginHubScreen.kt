package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class JarvisConnector(
    val name: String,
    val category: String,
    val description: String,
    val setupUrl: String,
    val access: String
)

@Composable
fun PluginHubScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("jarvis_plugin_permissions", Context.MODE_PRIVATE) }
    var query by remember { mutableStateOf("") }
    var showEnabledOnly by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Choose a service to review its setup and permissions.") }
    val connectors = remember {
        listOf(
            JarvisConnector("GitHub", "Development", "Repositories, issues and pull requests through GitHub authorization.", "https://docs.github.com/en/apps/oauth-apps/building-oauth-apps", "Repository data"),
            JarvisConnector("Google Drive", "Files", "Access selected Drive files using Google's official OAuth flow.", "https://developers.google.com/drive/api/guides/about-sdk", "Selected files"),
            JarvisConnector("Gmail", "Communication", "Email integration requires Gmail API scopes and explicit account consent.", "https://developers.google.com/gmail/api", "Email metadata/content"),
            JarvisConnector("Google Calendar", "Productivity", "Read or create calendar events only after OAuth authorization.", "https://developers.google.com/calendar/api/guides/overview", "Calendar events"),
            JarvisConnector("Slack", "Communication", "Workspace integration through a Slack app and approved OAuth scopes.", "https://api.slack.com/authentication/oauth-v2", "Approved workspace data"),
            JarvisConnector("Notion", "Productivity", "Connect a Notion integration and explicitly share selected pages.", "https://developers.notion.com/docs/authorization", "Shared pages"),
            JarvisConnector("Discord", "Communication", "Bot or OAuth integration with permissions limited by the Discord app.", "https://discord.com/developers/docs/topics/oauth2", "Approved server data"),
            JarvisConnector("Trello", "Productivity", "Boards and cards through Trello's authorization/API.", "https://developer.atlassian.com/cloud/trello/guides/rest-api/authorization/", "Boards and cards"),
            JarvisConnector("Any website (API)", "Web services", "Custom services can be added when they provide a documented API or OAuth flow.", "https://www.oauth.com/", "Only configured API scopes")
        )
    }
    val filtered = connectors.filter {
        (it.name.contains(query, true) || it.category.contains(query, true) || it.description.contains(query, true)) &&
            (!showEnabledOnly || prefs.getBoolean("allow_${it.name}", false))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("JARVIS PLUGIN HUB", color = Color(0xFF42D9F5), fontSize = 20.sp)
        Text("Discover supported services, review access, and open their official developer setup.", color = Color(0xFFAAC1D2), fontSize = 12.sp)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search apps and websites") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Show permission-enabled only", color = Color.White, fontSize = 12.sp)
            Switch(checked = showEnabledOnly, onCheckedChange = { showEnabledOnly = it })
        }
        if (notice.isNotBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                Text(notice, color = Color(0xFFAAC1D2), fontSize = 11.sp, modifier = Modifier.padding(10.dp))
            }
        }
        if (filtered.isEmpty()) Text("No matching services.", color = Color(0xFFAAC1D2))
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.name }) { connector ->
                val allowed = prefs.getBoolean("allow_${connector.name}", false)
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text(connector.name, color = Color.White, fontSize = 15.sp)
                                Text(connector.category.uppercase(), color = Color(0xFF42D9F5), fontSize = 9.sp)
                            }
                            Text(if (allowed) "LOCAL ALLOW" else "NOT CONNECTED", color = if (allowed) Color(0xFF42D9F5) else Color(0xFFAAC1D2), fontSize = 9.sp)
                        }
                        Text(connector.description, color = Color(0xFFAAC1D2), fontSize = 11.sp)
                        Text("Potential access: ${connector.access}", color = Color(0xFFAAC1D2), fontSize = 10.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Allow this integration in JARVIS", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                            Switch(
                                checked = allowed,
                                onCheckedChange = { enabled ->
                                    prefs.edit().putBoolean("allow_${connector.name}", enabled).apply()
                                    notice = if (enabled) "${connector.name}: local permission preference enabled. Provider login/API connection is still required." else "${connector.name}: local permission preference disabled."
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(connector.setupUrl)))
                                }.onSuccess {
                                    notice = "Opened official ${connector.name} setup information in your browser. This does not connect the account yet."
                                }.onFailure {
                                    notice = "Could not open the browser. Try again when a browser is available."
                                }
                            }) { Text("Open official setup", fontSize = 11.sp) }
                            TextButton(onClick = {
                                prefs.edit().putBoolean("allow_${connector.name}", false).apply()
                                notice = "${connector.name}: local JARVIS permission disabled. Revoke any existing provider authorization separately in that provider's account settings."
                            }) { Text("Disable", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
        Text("Connection status: this first Plugin Hub version is a searchable catalog with local permission controls. It does not yet authenticate accounts or access external app data. Each real connector needs its own secure OAuth/API implementation. Never paste passwords, private tokens, or API keys into chat or public code.", color = Color(0xFFAAC1D2), fontSize = 10.sp)
    }
}
