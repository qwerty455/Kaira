package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.api.GeminiClient
import com.example.data.local.AppDatabase
import com.example.data.local.HistoryLog
import com.example.service.MyAccessibilityService
import com.example.service.VoiceRecognizerManager
import com.example.service.VoiceState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication()
    private val database = AppDatabase.getDatabase(application)
    private val historyDao = database.historyDao()

    // Permissions & Service Status States
    private val _isMicPermissionGranted = MutableStateFlow(false)
    val isMicPermissionGranted = _isMicPermissionGranted.asStateFlow()

    private val _isOverlayPermissionGranted = MutableStateFlow(false)
    val isOverlayPermissionGranted = _isOverlayPermissionGranted.asStateFlow()

    val isAccessibilityServiceConnected: StateFlow<Boolean> = MyAccessibilityService.isServiceConnected

    // Voice & Parsing States
    private val voiceRecognizerManager = VoiceRecognizerManager(context)
    val voiceState: StateFlow<VoiceState> = voiceRecognizerManager.state

    // Automation Executing Stats
    private val _automationProgress = MutableStateFlow<String?>(null)
    val automationProgress = _automationProgress.asStateFlow()

    private val _isAutomationRunning = MutableStateFlow(false)
    val isAutomationRunning = _isAutomationRunning.asStateFlow()

    // History logs from database
    val historyLogs: StateFlow<List<HistoryLog>> = historyDao.getAllLogs()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Internal execution log list
    val liveConsoleLogs: Flow<List<String>> = MyAccessibilityService.logFlow
        .scan(emptyList<String>()) { acc, value -> (listOf(value) + acc).take(50) }

    init {
        checkPermissions()
        observeVoiceState()
    }

    fun checkPermissions() {
        _isMicPermissionGranted.value = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        _isOverlayPermissionGranted.value = Settings.canDrawOverlays(context)
    }

    private fun observeVoiceState() {
        viewModelScope.launch {
            voiceState.collect { state ->
                when (state) {
                    is VoiceState.Success -> {
                        processVoiceTranscript(state.text)
                    }
                    is VoiceState.Error -> {
                        MyAccessibilityService.addLog("Voice Recon Error: ${state.message}")
                    }
                    else -> {}
                }
            }
        }
    }

    fun startVoiceListening() {
        MyAccessibilityService.addLog("Command requested: Starting Speech Recognition...")
        voiceRecognizerManager.startListening()
    }

    fun stopVoiceListening() {
        voiceRecognizerManager.stopListening()
    }

    private fun processVoiceTranscript(transcript: String) {
        viewModelScope.launch {
            _automationProgress.value = "Kaira is translating: \"$transcript\""
            _isAutomationRunning.value = true

            MyAccessibilityService.addLog("Kaira processing voice query with Gemini: '$transcript'")

            // Call Gemini API to parse voice transcript into automation commands
            val commands = GeminiClient.parseVoiceCommand(transcript)
            
            // Serialize commands payload to save in database
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            val adapter = moshi.adapter(List::class.java)
            val stringifiedCmds = try {
                adapter.toJson(commands)
            } catch (e: Exception) {
                commands.toString()
            }

            // Write initial Log to Room database
            val logId = historyDao.insertLog(
                HistoryLog(
                    timestamp = System.currentTimeMillis(),
                    voiceQuery = transcript,
                    geminiResponse = stringifiedCmds,
                    status = "RUNNING",
                    details = "Parsing complete, extracted ${commands.size} actions"
                )
            ).toInt()

            if (commands.isEmpty()) {
                MyAccessibilityService.addLog("Kaira couldn't map query to any app instructions.")
                historyDao.updateStatus(logId, "FAILED", "Zero device commands generated.")
                _automationProgress.value = "Kaira generated no instructions. Double-check your query structure."
                _isAutomationRunning.value = false
                return@launch
            }

            MyAccessibilityService.addLog("Generated ${commands.size} automation steps. Ready to execute...")

            val serviceInstance = MyAccessibilityService.instance
            if (serviceInstance == null) {
                MyAccessibilityService.addLog("Accessibility service not connected! Turn it on in system settings.")
                historyDao.updateStatus(logId, "FAILED", "Accessibility Service disconnected.")
                _automationProgress.value = "Failed: Accessibility Service is disabled."
                _isAutomationRunning.value = false
                return@launch
            }

            // Direct execution on MyAccessibilityService
            serviceInstance.executeCommands(
                commands = commands,
                onProgressUpdate = { progressMsg ->
                    _automationProgress.value = progressMsg
                },
                onFinished = { success, errorMsg ->
                    viewModelScope.launch(Dispatchers.IO) {
                        if (success) {
                            historyDao.updateStatus(logId, "SUCCESS", "All actions complete.")
                        } else {
                            historyDao.updateStatus(logId, "FAILED", errorMsg)
                        }
                    }
                    _isAutomationRunning.value = false
                    _automationProgress.value = if (success) "Completed successfully!" else "Execution error: $errorMsg"
                }
            )
        }
    }

    // --- Helper Action launchers for permission panels ---

    fun openAccessibilitySettings() {
        try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("AssistantViewModel", "Could not open Accessibility settings", e)
        }
    }

    fun openOverlaySettings() {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("AssistantViewModel", "Could not open Overlay settings", e)
        }
    }

    fun clearAuditLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.clearLogs()
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceRecognizerManager.destroy()
    }
}
