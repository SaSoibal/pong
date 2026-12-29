package com.pixo.companion.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.pixo.companion.PixoApplication
import com.pixo.companion.capture.PixoAccessibilityService
import com.pixo.companion.capture.ProcessTextActivity
import com.pixo.companion.core.model.MascotVisualState
import com.pixo.companion.overlay.OverlayForegroundService
import com.pixo.companion.overlay.PixoMascotView
import kotlinx.coroutines.launch

private val PixoColorScheme = lightColorScheme(
    primary = Color(0xFF0EA5E9),
    onPrimary = Color.White,
    secondary = Color(0xFF38BDF8),
    background = Color(0xFFF4FAFC),
    surface = Color.White,
    onSurface = Color(0xFF0F172A)
)

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val incomingText = intent?.getStringExtra(ProcessTextActivity.EXTRA_SHARED_TEXT)

        setContent {
            MaterialTheme(colorScheme = PixoColorScheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PixoRootScreen(
                        app = application as PixoApplication,
                        initialSharedText = incomingText,
                        onOpenOverlaySettings = {
                            startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:$packageName")
                                )
                            )
                        },
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onOpenBatterySettings = {
                            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    )
                }
            }
        }
    }
}

private enum class AppTab(val label: String) {
    HOME("Home"),
    HUD("HUD"),
    PRIVACY("Privacy")
}

@Composable
private fun PixoRootScreen(
    app: PixoApplication,
    initialSharedText: String?,
    onOpenOverlaySettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenBatterySettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var showDisclosureDialog by remember { mutableStateOf(false) }
    var quickInput by remember { mutableStateOf(initialSharedText.orEmpty()) }
    var quickResult by remember { mutableStateOf<String?>(null) }

    val overlayRunning by OverlayForegroundService.isRunning.collectAsState()
    val a11yConnected by PixoAccessibilityService.isConnected.collectAsState()
    val disclosureAccepted by app.container.disclosureAccepted.collectAsState()
    val hudPrefs by app.container.hudPreferences.collectAsState()
    val customKeywords by app.container.customKeywords.collectAsState()

    if (showDisclosureDialog) {
        AlertDialog(
            onDismissRequest = { showDisclosureDialog = false },
            title = { Text("Accessibility Screen-Capture Disclosure") },
            text = {
                Text(
                    "Pixo Companion is NOT an accessibility tool for disabilities.\n\n" +
                        "Why Pixo requests Accessibility access:\n" +
                        "• To capture the current screen ONLY when you explicitly tap the floating Pixo button.\n" +
                        "• To read the active app package name so Pixo can auto-hide on banking and password apps.\n\n" +
                        "What Pixo NEVER does:\n" +
                        "• Never scans silently in the background.\n" +
                        "• Never clicks, swipes, or types on your behalf.\n\n" +
                        "Privacy: Sensitive items (OTP, cards, phones, API keys, custom words) are masked on-device before sending to Pixo's backend proxy and Google Gemini API."
                )
            },
            confirmButton = {
                Button(onClick = {
                    app.container.setDisclosureAccepted(true)
                    showDisclosureDialog = false
                    onOpenAccessibilitySettings()
                }) {
                    Text("I Agree & Enable")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisclosureDialog = false }) {
                    Text("Not Now")
                }
            }
        )
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        label = { Text(tab.label) },
                        icon = { Text(tab.label.take(1), fontWeight = FontWeight.Bold) }
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (currentTab) {
                AppTab.HOME -> {
                    Text(
                        "Pixo Companion",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "One-tap floating AI screen helper • Android Play-compliant",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF475569)
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            AndroidView(
                                factory = { ctx -> PixoMascotView(ctx) },
                                update = { view ->
                                    view.visualState = if (overlayRunning) MascotVisualState.IDLE else MascotVisualState.THINKING
                                    view.isFullBodyMode = hudPrefs.sizeDp >= 96
                                },
                                modifier = Modifier.size(72.dp)
                            )
                            Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(
                                    if (overlayRunning) "Floating Button ON" else "Floating Button OFF",
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    if (a11yConnected) "1-tap capture ready" else "Tap setup below for 1-tap capture",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                            Switch(
                                checked = overlayRunning,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        if (!Settings.canDrawOverlays(context)) {
                                            onOpenOverlaySettings()
                                        } else {
                                            OverlayForegroundService.start(context)
                                        }
                                    } else {
                                        OverlayForegroundService.stop(context)
                                    }
                                }
                            )
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Permission Setup", fontWeight = FontWeight.SemiBold)
                            OutlinedButton(
                                onClick = onOpenOverlaySettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (Settings.canDrawOverlays(context)) "Overlay Permission: Enabled" else "1. Enable Draw Over Other Apps")
                            }
                            Button(
                                onClick = {
                                    if (disclosureAccepted) {
                                        onOpenAccessibilitySettings()
                                    } else {
                                        showDisclosureDialog = true
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (a11yConnected) "One-Tap Capture: Enabled" else "2. Enable One-Tap Capture (Disclosure)")
                            }
                            OutlinedButton(
                                onClick = onOpenBatterySettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("3. Keep Alive (OEM Battery Unrestricted)")
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Zero-Permission Test / Shared Text", fontWeight = FontWeight.SemiBold)
                            OutlinedTextField(
                                value = quickInput,
                                onValueChange = { quickInput = it },
                                placeholder = { Text("Paste text, receipt, or message to test redaction + AI") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3
                            )
                            Button(
                                onClick = {
                                    if (quickInput.isBlank()) return@Button
                                    val redacted = app.container.piiRedactor.redact(quickInput, customKeywords)
                                    quickResult = "Redacted (${redacted.stats.maskedCount} masked: ${redacted.stats.types}):\n${redacted.redactedText}\n\nContacting backend..."
                                    scope.launch {
                                        try {
                                            val res = app.container.apiClient.analyzeScreen(
                                                sourceAppPackage = context.packageName,
                                                userLocale = hudPrefs.preferredLocale,
                                                redactedText = redacted.redactedText,
                                                webpBase64 = null,
                                                redactionStats = redacted.stats,
                                                backendUrlOverride = hudPrefs.backendUrl,
                                                allowLocalDemo = hudPrefs.allowLocalDemo
                                            )
                                            quickResult = "${res.summary}\n\nActivity: ${res.detectedActivity} | Model: ${res.modelUsed}\n${res.privacyNote}"
                                        } catch (e: Exception) {
                                            quickResult = "On-device redaction succeeded (${redacted.stats.maskedCount} masked).\nPreview sent:\n${redacted.redactedText}\n\n(Backend offline: ${e.message})"
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Redact Locally & Analyze")
                            }
                            quickResult?.let { text ->
                                Text(
                                    text = text,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFE0F2FE), RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = {
                                    val cm = context.getSystemService(ClipboardManager::class.java)
                                    cm.setPrimaryClip(ClipData.newPlainText("Pixo", text))
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Copy Result")
                                }
                            }
                        }
                    }
                }

                AppTab.HUD -> {
                    Text("Floating HUD Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Size: ${hudPrefs.sizeDp} dp (${hudPrefs.sizeMode.name})")
                            Slider(
                                value = hudPrefs.sizeDp.toFloat(),
                                onValueChange = { app.container.updateHudPreferences(hudPrefs.copy(sizeDp = it.toInt())) },
                                valueRange = 48f..128f
                            )
                            Text("Opacity: ${(hudPrefs.opacity * 100).toInt()}%")
                            Slider(
                                value = hudPrefs.opacity,
                                onValueChange = { app.container.updateHudPreferences(hudPrefs.copy(opacity = it)) },
                                valueRange = 0.4f..1.0f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto edge-dock on drag")
                                Switch(
                                    checked = hudPrefs.autoDockEdge,
                                    onCheckedChange = { app.container.updateHudPreferences(hudPrefs.copy(autoDockEdge = it)) }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Bangla response chips (bn-BD)")
                                Switch(
                                    checked = hudPrefs.preferredLocale.startsWith("bn"),
                                    onCheckedChange = {
                                        app.container.updateHudPreferences(
                                            hudPrefs.copy(preferredLocale = if (it) "bn-BD" else "en-US")
                                        )
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("On-device Demo fallback (if offline)")
                                Switch(
                                    checked = hudPrefs.allowLocalDemo,
                                    onCheckedChange = {
                                        app.container.updateHudPreferences(hudPrefs.copy(allowLocalDemo = it))
                                    }
                                )
                            }
                            OutlinedTextField(
                                value = hudPrefs.backendUrl,
                                onValueChange = {
                                    app.container.updateHudPreferences(hudPrefs.copy(backendUrl = it))
                                },
                                label = { Text("Backend Proxy URL (optional)") },
                                placeholder = { Text("https://your-pixo-backend.example.com") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                        }
                    }
                }

                AppTab.PRIVACY -> {
                    var newKeyword by remember { mutableStateOf("") }
                    Text("Privacy & Redaction Shield", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "On-device masking runs before any image/text leaves your phone. Best-effort shield: always review sensitive documents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF475569)
                    )

                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Custom Mask Keywords", fontWeight = FontWeight.SemiBold)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newKeyword,
                                    onValueChange = { newKeyword = it },
                                    placeholder = { Text("e.g. client name or secret") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(onClick = {
                                    app.container.addCustomKeyword(newKeyword)
                                    newKeyword = ""
                                }) {
                                    Text("Add")
                                }
                            }
                            customKeywords.forEach { kw ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(kw)
                                    TextButton(onClick = { app.container.removeCustomKeyword(kw) }) {
                                        Text("Remove")
                                    }
                                }
                            }
                        }
                    }

                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Auto-Hidden Excluded Apps", fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(4.dp))
                            app.container.blacklistManager.getAllExcluded().sorted().forEach { pkg ->
                                Text("• $pkg", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                            }
                        }
                    }
                }
            }
        }
    }
}
