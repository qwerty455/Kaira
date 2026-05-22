package com.example

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.HistoryLog
import com.example.service.MyAccessibilityService
import com.example.service.VoiceState
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.AssistantViewModel
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    AssistantDashboard(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun rememberFluidGradientBrush(): Brush {
    val infiniteTransition = rememberInfiniteTransition(label = "fluid_gradient")

    // Dynamic phase shift for deep, fluid color cycling
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    // Vibrant cosmic fluid dynamic colors (shifting across deep blues, magentas, indigos, and dark surfaces)
    val color1 = Color(
        red = (0.08f + 0.06f * kotlin.math.sin(phase)).coerceIn(0f, 1f),
        green = (0.04f + 0.03f * kotlin.math.cos(phase)).coerceIn(0f, 1f),
        blue = (0.22f + 0.08f * kotlin.math.sin(phase + 1f)).coerceIn(0f, 1f)
    )
    val color2 = Color(
        red = (0.03f + 0.03f * kotlin.math.cos(phase + 2f)).coerceIn(0f, 1f),
        green = (0.08f + 0.05f * kotlin.math.sin(phase + 3f)).coerceIn(0f, 1f),
        blue = (0.26f + 0.08f * kotlin.math.cos(phase)).coerceIn(0f, 1f)
    )
    val color3 = Color(
        red = (0.14f + 0.06f * kotlin.math.sin(phase + 4f)).coerceIn(0f, 1f),
        green = (0.02f + 0.02f * kotlin.math.cos(phase + 1.5f)).coerceIn(0f, 1f),
        blue = (0.18f + 0.06f * kotlin.math.sin(phase)).coerceIn(0f, 1f)
    )

    // Fluid coordination shifts across screen boundaries
    val xOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 800f,
        animationSpec = infiniteRepeatable(
            animation = tween(24000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "x_offset"
    )
    val yOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(28000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "y_offset"
    )

    return Brush.linearGradient(
        colors = listOf(color1, color2, color3),
        start = androidx.compose.ui.geometry.Offset(xOffset, yOffset),
        end = androidx.compose.ui.geometry.Offset(xOffset + 1200f, yOffset + 1200f)
    )
}

@Composable
fun AssistantDashboard(
    modifier: Modifier = Modifier,
    viewModel: AssistantViewModel = viewModel()
) {
    val context = LocalContext.current
    val micPermissionGranted by viewModel.isMicPermissionGranted.collectAsState()
    val overlayPermissionGranted by viewModel.isOverlayPermissionGranted.collectAsState()
    val isAccessibilityConnected by viewModel.isAccessibilityServiceConnected.collectAsState()
    
    val voiceState by viewModel.voiceState.collectAsState()
    val automationProgress by viewModel.automationProgress.collectAsState()
    val isAutomationRunning by viewModel.isAutomationRunning.collectAsState()
    
    val historyLogs by viewModel.historyLogs.collectAsState()
    val liveLogs by viewModel.liveConsoleLogs.collectAsState(initial = emptyList())

    // Tabs for organizing content
    var selectedTab by remember { mutableStateOf(0) }

    // On-demand Permission Launcher
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.checkPermissions()
        if (granted) {
            MyAccessibilityService.addLog("Microphone access granted by user.")
        } else {
            MyAccessibilityService.addLog("Microphone access declined!")
        }
    }

    // Refresh permission flags on resume
    DisposableEffect(Unit) {
        viewModel.checkPermissions()
        onDispose {}
    }

    Column(
        modifier = modifier
            .background(rememberFluidGradientBrush())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // App Header
        AppHeaderSection()

        Spacer(modifier = Modifier.height(16.dp))

        // System Permissions Check Card
        PermissionsStatusCard(
            micGranted = micPermissionGranted,
            overlayGranted = overlayPermissionGranted,
            accessibilityConnected = isAccessibilityConnected,
            onRequestMic = { micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO) },
            onRequestOverlay = { viewModel.openOverlaySettings() },
            onRequestAccessibility = { viewModel.openAccessibilitySettings() }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Center Voice Controller widget
        VoiceControllerWidget(
            voiceState = voiceState,
            isActive = micPermissionGranted && isAccessibilityConnected,
            isAutomationRunning = isAutomationRunning,
            automationProgress = automationProgress,
            onMicClick = {
                if (voiceState is VoiceState.Listening) {
                    viewModel.stopVoiceListening()
                } else {
                    viewModel.startVoiceListening()
                }
            }
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Tab Navigation
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Console", fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Audit Logs", fontWeight = FontWeight.Bold) }
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = { Text("Setup Guide", fontWeight = FontWeight.Bold) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Content Area depending on selected Tab
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                .padding(12.dp)
        ) {
            when (selectedTab) {
                0 -> LiveConsoleTab(liveLogs)
                1 -> AuditHistoryTab(
                    historyLogs = historyLogs,
                    onClearLogs = { viewModel.clearAuditLogs() }
                )
                2 -> SetupGuideTab()
            }
        }
    }
}

@Composable
fun AppHeaderSection() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.secondary
                        )
                    ),
                    shape = RoundedCornerShape(12.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Face,
                contentDescription = "Robot icon",
                tint = Color.Black,
                modifier = Modifier.size(24.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column {
            Text(
                text = "Kaira AI",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Your Female Voice Assistant AI",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
fun PermissionsStatusCard(
    micGranted: Boolean,
    overlayGranted: Boolean,
    accessibilityConnected: Boolean,
    onRequestMic: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestAccessibility: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.70f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "System Permissions Check",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Spacer(modifier = Modifier.height(12.dp))

            // Microphone Permission row
            PermissionRow(
                title = "1. Microphone (Voice Input)",
                isGranted = micGranted,
                btnText = "Grant",
                onAction = onRequestMic
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // Accessibility Status row
            PermissionRow(
                title = "2. Accessibility (Automation)",
                isGranted = accessibilityConnected,
                btnText = "Connect",
                onAction = onRequestAccessibility,
                helpText = "Enables script actions, scrolling, text typing, clicking on screen elements."
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // Overlay Status row
            PermissionRow(
                title = "3. Overlay (Draw UI over apps)",
                isGranted = overlayGranted,
                btnText = "Configure",
                onAction = onRequestOverlay,
                isOptional = true
            )
        }
    }
}

@Composable
fun PermissionRow(
    title: String,
    isGranted: Boolean,
    btnText: String,
    onAction: () -> Unit,
    helpText: String? = null,
    isOptional: Boolean = false
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (helpText != null && !isGranted) {
                    Text(
                        text = helpText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        lineHeight = 14.sp
                    )
                }
            }

            if (!isGranted) {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isOptional) MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary,
                        contentColor = if (isOptional) MaterialTheme.colorScheme.primary else Color.Black
                    ),
                    modifier = Modifier
                        .testTag("request_${title.lowercase().replace(" ", "_")}")
                        .height(32.dp)
                ) {
                    Text(btnText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text(
                    text = if (isOptional) "Permitted" else "Active",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
fun VoiceControllerWidget(
    voiceState: VoiceState,
    isActive: Boolean,
    isAutomationRunning: Boolean,
    automationProgress: String?,
    onMicClick: () -> Unit
) {
    // Waveform scale animation when listening
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (voiceState is VoiceState.Listening) 1.25f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.70f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Voice Command Activator",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Animated Mic Button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(
                        if (voiceState is VoiceState.Listening) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.15f * pulseScale)
                        } else {
                            Color.Transparent
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .testTag("voice_trigger_button")
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = when (voiceState) {
                                    is VoiceState.Listening -> listOf(Color(0xFF00FFCC), Color(0xFF00E5FF))
                                    is VoiceState.Processing -> listOf(Color(0xFFFFB300), Color(0xFFFF8F00))
                                    else -> if (isActive) {
                                        listOf(Color(0xFF4FACFE), Color(0xFF00F2FE))
                                    } else {
                                        listOf(Color(0xFF536E7A), Color(0xFF37474F))
                                    }
                                }
                            )
                        )
                        .clickable(enabled = isActive && !isAutomationRunning) { onMicClick() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceState is VoiceState.Listening) Icons.Default.Close else Icons.Default.PlayArrow,
                        contentDescription = "Trigger Voice Listening",
                        tint = if (isActive) Color.Black else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Dynamic Voice State Description Title
            val stateTitle = when (voiceState) {
                is VoiceState.Idle -> if (isActive) "Kaira is ready! Tap play to speak to her" else "Configure permissions above to unlock Kaira's actions"
                is VoiceState.Initializing -> "Kaira is activating her microphone..."
                is VoiceState.Listening -> "Kaira is listening... Speak your command clearly!"
                is VoiceState.Processing -> "Kaira is processing with Gemini..."
                is VoiceState.Success -> "Kaira is analyzing the response..."
                is VoiceState.Error -> "Error: ${voiceState.message}"
            }

            Text(
                text = stateTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = if (voiceState is VoiceState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
            )

            // Automation Progress Block
            if (isAutomationRunning || !automationProgress.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = automationProgress ?: "Running visual automation...",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveConsoleTab(logs: List<String>) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live Automation Output",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Console Trace",
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No automation logs yet.\nTry triggering a voice command to see active output.",
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    lineHeight = 16.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(logs) { log ->
                    Text(
                        text = log,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = when {
                            log.contains("[1/") || log.contains("[2/") -> MaterialTheme.colorScheme.primary
                            log.contains("Error") || log.contains("failed") -> MaterialTheme.colorScheme.error
                            log.contains("successfully") || log.contains("complete") -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                        },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AuditHistoryTab(
    historyLogs: List<HistoryLog>,
    onClearLogs: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Audit Logs (${historyLogs.size})",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            
            if (historyLogs.isNotEmpty()) {
                Text(
                    text = "Clear History",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.clickable { onClearLogs() }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (historyLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Audit trail database is empty.\nCompleted sessions compile here.",
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(historyLogs) { log ->
                    HistoryLogItem(log)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
fun HistoryLogItem(log: HistoryLog) {
    val dateString = remember(log.timestamp) {
        val sdf = SimpleDateFormat("HH:mm:ss, dd MMM", Locale.getDefault())
        sdf.format(Date(log.timestamp))
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateString,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )

                // Status Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when (log.status) {
                                "SUCCESS" -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                                "FAILED" -> MaterialTheme.colorScheme.error.copy(alpha = 0.15f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = log.status,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (log.status) {
                            "SUCCESS" -> MaterialTheme.colorScheme.tertiary
                            "FAILED" -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "\"${log.voiceQuery}\"",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (!log.details.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = log.details,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
fun SetupGuideTab() {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                text = "Android Studio Setup Guide",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            
            SetupSection(
                step = "Step 1: Open project",
                desc = "Import this project in Android Studio (Jellyfish or newer recommended). Ensure you have Gradle JDK 17 or higher configured."
            )
            SetupSection(
                step = "Step 2: Setup Gemini Key in secrets",
                desc = "We use the Secrets Gradle Plugin. Instead of hardcoding keys, create a file named '.env' in your root directory and put:\nGEMINI_API_KEY=YOUR_ACTUAL_KEY\nThis is ignored by Git and securely compiled via BuildConfig."
            )
            SetupSection(
                step = "Step 3: Enable Accessibility Service",
                desc = "Compile and run on your physical test device/active emulator. Go to Settings -> Accessibility -> AI Assistant. Turn the switch ON. This binds system events so the AI can scroll/click buttons."
            )
            SetupSection(
                step = "Step 4: Grant Mic Permission",
                desc = "Tap 'Grant Microphone' permission right in the main dashboard so the speech recognition listener can record vocal command transcripts."
            )
            SetupSection(
                step = "Step 5: Voice Commands Action",
                desc = "Click the play button and say prompts such as:\n• 'Open Chrome and click Search'\n• 'Open Settings and click Display'\n• 'Type AI Assistant here'\nWatch the AI translate vocal intent into physical, sequential actions!"
            )
        }
    }
}

@Composable
fun SetupSection(step: String, desc: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = step,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary,
            fontSize = 12.sp
        )
        Text(
            text = desc,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
            lineHeight = 14.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
    }
}
