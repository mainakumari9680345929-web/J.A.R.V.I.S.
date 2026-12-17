package com.example.jarvis

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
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
    val secureStore = remember { EncryptedLocalStore(context) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var query by remember { mutableStateOf("") }
    var showEnabledOnly by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("Choose a service to review its setup and permissions.") }
    var githubClientId by remember { mutableStateOf(prefs.getString("github_oauth_client_id", "") ?: "") }
    var githubUser by remember { mutableStateOf(prefs.getString("github_connected_user", "") ?: "") }
    var githubBusy by remember { mutableStateOf(false) }
    var githubUserCode by remember { mutableStateOf("") }
    var githubVerificationUrl by remember { mutableStateOf("") }

    val connectors = remember {
        listOf(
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
        Text("Discover supported services, review access, and connect accounts through official authorization.", color = Color(0xFFAAC1D2), fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("GitHub • Official sign-in", color = Color.White, fontSize = 16.sp)
                if (githubUser.isNotBlank()) {
                    Text("Connected as @${githubUser}", color = Color(0xFF42D9F5))
                    Text("Granted scope: read:user (basic profile only). Private repository access is not requested.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
                    OutlinedButton(onClick = {
                        secureStore.remove("github_access_token")
                        prefs.edit().remove("github_connected_user").putBoolean("allow_GitHub", false).apply()
                        githubUser = ""
                        githubUserCode = ""
                        notice = "GitHub token removed from this device. You can also revoke JARVIS in GitHub Settings → Applications."
                    }) { Text("Disconnect GitHub") }
                } else {
                    Text("Create a GitHub OAuth App and enable Device Flow. Enter its public Client ID below. Never enter a client secret or password.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
                    OutlinedTextField(
                        value = githubClientId,
                        onValueChange = {
                            githubClientId = it.trim()
                            prefs.edit().putString("github_oauth_client_id", it.trim()).apply()
                        },
                        label = { Text("GitHub OAuth App Client ID") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        enabled = !githubBusy && githubClientId.isNotBlank(),
                        onClick = {
                            githubBusy = true
                            githubUserCode = ""
                            notice = "Requesting a GitHub device sign-in code…"
                            Thread {
                                try {
                                    val device = GitHubDeviceAuth.requestDeviceCode(githubClientId.trim())
                                    mainHandler.post {
                                        githubUserCode = device.userCode
                                        githubVerificationUrl = device.verificationUri
                                        notice = "On GitHub, enter the displayed code and approve JARVIS. Waiting for approval…"
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(device.verificationUri)))
                                        }
                                    }
                                    val deadline = System.currentTimeMillis() + device.expiresInSeconds * 1000L
                                    var interval = device.intervalSeconds
                                    var finished = false
                                    while (System.currentTimeMillis() < deadline && !finished) {
                                        Thread.sleep(interval * 1000L)
                                        val result = GitHubDeviceAuth.pollForToken(githubClientId.trim(), device.deviceCode)
                                        if (result.token != null) {
                                            val username = GitHubDeviceAuth.fetchUsername(result.token)
                                            secureStore.putString("github_access_token", result.token)
                                            prefs.edit().putString("github_connected_user", username)
                                                .putBoolean("allow_GitHub", true).apply()
                                            mainHandler.post {
                                                githubUser = username
                                                githubUserCode = ""
                                                notice = "GitHub connected successfully as @${username}."
                                                githubBusy = false
                                            }
                                            finished = true
                                        } else {
                                            when (result.error) {
                                                "authorization_pending" -> Unit
                                                "slow_down" -> interval += 5
                                                "access_denied" -> throw IllegalStateException("GitHub authorization was denied.")
                                                "expired_token" -> throw IllegalStateException("The device code expired. Start again to get a new code.")
                                                else -> if (!result.error.isNullOrBlank()) throw IllegalStateException("GitHub sign-in error: ${result.error}")
                                            }
                                        }
                                    }
                                    if (!finished) throw IllegalStateException("The GitHub device code expired. Start again.")
                                } catch (error: Exception) {
                                    mainHandler.post {
                                        notice = error.message ?: "GitHub connection failed. Please try again."
                                        githubBusy = false
                                        githubUserCode = ""
                                    }
                                }
                            }.start()
                        }
                    ) { Text(if (githubBusy) "Waiting for GitHub…" else "Connect GitHub") }
                    if (githubUserCode.isNotBlank()) {
                        Text("Your one-time code", color = Color(0xFFAAC1D2), fontSize = 11.sp)
                        Text(githubUserCode, color = Color.White, fontSize = 26.sp)
                        TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(githubVerificationUrl))) }
                        }) { Text("Open GitHub device page") }
                    }
                }
                Text(notice, color = Color(0xFFAAC1D2), fontSize = 11.sp)
                Text("JARVIS stores the access token encrypted with Android Keystore. The initial connection only verifies your GitHub profile; it does not read or change repositories.", color = Color(0xFFAAC1D2), fontSize = 10.sp)
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/settings/developers"))) }
                }) { Text("Open GitHub OAuth App settings") }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Search other apps and websites") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Show permission-enabled only", color = Color.White, fontSize = 12.sp)
            Switch(checked = showEnabledOnly, onCheckedChange = { showEnabledOnly = it })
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
                                    notice = "Opened official ${connector.name} setup information. Account connection is not complete yet."
                                }.onFailure {
                                    notice = "Could not open the browser. Try again when a browser is available."
                                }
                            }) { Text("Official setup", fontSize = 11.sp) }
                            TextButton(onClick = {
                                prefs.edit().putBoolean("allow_${connector.name}", false).apply()
                                notice = "${connector.name}: local JARVIS permission disabled. Revoke provider authorization separately in that provider's account settings."
                            }) { Text("Disable", fontSize = 11.sp) }
                        }
                    }
                }
            }
        }
        Text("Other connectors are catalog entries only until their own secure OAuth/API integration is implemented. Permission switches alone do not connect accounts or grant access.", color = Color(0xFFAAC1D2), fontSize = 10.sp)
    }
}
