package com.example.jarvis

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private data class DeviceScanReport(
    val androidVersion: String,
    val securityPatch: String,
    val freeStorage: String,
    val totalStorage: String,
    val freeMemory: String,
    val totalMemory: String,
    val reviewedApps: Int,
    val permissionFindings: List<String>,
    val notes: List<String>
)

private fun formatBytes(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f GB", gb)
}

private fun scanDevice(context: Context): DeviceScanReport {
    val pm = context.packageManager
    val storage = StatFs(Environment.getDataDirectory().path)
    val freeStorage = storage.availableBytes
    val totalStorage = storage.totalBytes

    val memory = ActivityManager.MemoryInfo()
    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)

    val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val launchableApps = pm.queryIntentActivities(launchIntent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .distinct()

    val sensitivePermissions = mapOf(
        "android.permission.CAMERA" to "Camera",
        "android.permission.RECORD_AUDIO" to "Microphone",
        "android.permission.ACCESS_FINE_LOCATION" to "Precise location",
        "android.permission.ACCESS_COARSE_LOCATION" to "Approximate location",
        "android.permission.READ_CONTACTS" to "Contacts",
        "android.permission.WRITE_CONTACTS" to "Modify contacts",
        "android.permission.READ_SMS" to "Read SMS",
        "android.permission.SEND_SMS" to "Send SMS",
        "android.permission.RECEIVE_SMS" to "Receive SMS",
        "android.permission.READ_CALL_LOG" to "Call history",
        "android.permission.CALL_PHONE" to "Place calls"
    )

    val findings = mutableListOf<String>()
    var reviewed = 0
    launchableApps.forEach { packageName ->
        runCatching {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            reviewed++
            val requested = info.requestedPermissions ?: emptyArray()
            val flags = info.requestedPermissionsFlags ?: intArrayOf()
            val granted = requested.mapIndexedNotNull { index, permission ->
                val isGranted = index < flags.size &&
                    (flags[index] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                if (isGranted) sensitivePermissions[permission] else null
            }.distinct()
            if (granted.isNotEmpty()) {
                val label = runCatching {
                    info.applicationInfo?.let { pm.getApplicationLabel(it).toString() } ?: packageName
                }.getOrDefault(packageName)
                findings.add("$label — ${granted.joinToString()}")
            }
        }
    }

    val notes = mutableListOf<String>()
    if (totalStorage > 0 && freeStorage.toDouble() / totalStorage < 0.10) {
        notes.add("Storage is nearly full. Review large downloads and unused apps; do not delete anything you need.")
    } else {
        notes.add("Available storage does not appear critically low.")
    }
    if (memory.lowMemory) {
        notes.add("Android reports low available memory. Close unused apps and restart the phone if it feels slow.")
    } else {
        notes.add("Android is not currently reporting critically low memory.")
    }
    if (Build.VERSION.SDK_INT < 30) {
        notes.add("This Android version is older. Check the phone manufacturer's update settings.")
    }
    notes.add("This scan reviews visible launcher apps and granted sensitive permissions. It cannot detect or confirm malware.")
    notes.add("Some apps are hidden from this scan by Android package-visibility rules. A permission is not proof of a virus.")

    return DeviceScanReport(
        androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
        securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "Not reported by Android" },
        freeStorage = formatBytes(freeStorage),
        totalStorage = formatBytes(totalStorage),
        freeMemory = formatBytes(memory.availMem),
        totalMemory = formatBytes(memory.totalMem),
        reviewedApps = reviewed,
        permissionFindings = findings.sorted().take(30),
        notes = notes
    )
}

@Composable
fun DeviceScanScreen(onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val reportState = remember { mutableStateOf<DeviceScanReport?>(null) }
    val report = reportState.value

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("DEVICE HEALTH & SECURITY", color = Color(0xFF42D9F5), fontSize = 20.sp)
        Text(
            "A local health check for storage, memory, Android security-patch information, and sensitive permissions granted to visible apps. No data is uploaded.",
            color = Color(0xFFAAC1D2), fontSize = 12.sp
        )
        Button(
            onClick = {
                reportState.value = runCatching { scanDevice(context) }.getOrNull()
                onStatus(if (reportState.value != null) "Device scan completed locally" else "Device scan could not complete")
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Scan this device") }

        if (report == null) {
            Text("Tap Scan this device to begin. The scan does not install anything, change settings, or remove apps.", color = Color(0xFFAAC1D2), fontSize = 12.sp)
        } else {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("DEVICE SUMMARY", color = Color(0xFF42D9F5))
                    Text(report.androidVersion, color = Color.White)
                    Text("Security patch: ${report.securityPatch}", color = Color.White)
                    Text("Storage: ${report.freeStorage} free / ${report.totalStorage} total", color = Color.White)
                    Text("Memory: ${report.freeMemory} available / ${report.totalMemory} total", color = Color.White)
                    Text("Visible apps reviewed: ${report.reviewedApps}", color = Color.White)
                }
            }
            Text("HEALTH CHECK", color = Color(0xFF42D9F5), fontSize = 15.sp)
            report.notes.forEach { note ->
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                    Text(note, color = Color(0xFFAAC1D2), modifier = Modifier.padding(10.dp), fontSize = 12.sp)
                }
            }
            Text("SENSITIVE PERMISSIONS TO REVIEW", color = Color(0xFF42D9F5), fontSize = 15.sp)
            if (report.permissionFindings.isEmpty()) {
                Text("No granted sensitive permissions were found in the visible apps reviewed.", color = Color(0xFFAAC1D2), fontSize = 12.sp)
            } else {
                report.permissionFindings.forEach { finding ->
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF10263A))) {
                        Text(finding, color = Color.White, modifier = Modifier.padding(10.dp), fontSize = 12.sp)
                    }
                }
            }
            Text("A listed permission may be normal for that app. Review whether it makes sense for the app's purpose before changing anything.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
        }

        Spacer(Modifier.height(4.dp))
        Text("QUICK TROUBLESHOOTING", color = Color(0xFF42D9F5), fontSize = 15.sp)
        Text("For freezing, unexpected pop-ups, battery drain, overheating, or app crashes: restart the phone, update Android and apps from official settings/stores, check storage, and review recently installed apps. Avoid unknown cleaner or antivirus APKs.", color = Color(0xFFAAC1D2), fontSize = 12.sp)
        OutlinedButton(
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                    .onFailure { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open Android security settings") }
        OutlinedButton(
            onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS)) }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Review installed app settings") }
        Text("For malware protection, use Google Play Protect in the Play Store for a dedicated app scan. JARVIS is a basic checker, not a replacement for Play Protect or a professional security tool.", color = Color(0xFFAAC1D2), fontSize = 11.sp)
    }
}
