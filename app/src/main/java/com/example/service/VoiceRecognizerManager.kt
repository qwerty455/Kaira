package com.example.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

sealed class VoiceState {
    object Idle : VoiceState()
    object Initializing : VoiceState()
    object Listening : VoiceState()
    object Processing : VoiceState()
    data class Success(val text: String) : VoiceState()
    data class Error(val message: String) : VoiceState()
}

class VoiceRecognizerManager(private val context: Context) : RecognitionListener {

    private val speechRecognizer: SpeechRecognizer by lazy {
        SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(this@VoiceRecognizerManager)
        }
    }

    private val _state = MutableStateFlow<VoiceState>(VoiceState.Idle)
    val state = _state.asStateFlow()

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = VoiceState.Error("Speech recognition is not available on this device.")
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }

        try {
            _state.value = VoiceState.Initializing
            speechRecognizer.startListening(intent)
            Log.d(TAG, "Started listening to voice input...")
        } catch (e: Exception) {
            _state.value = VoiceState.Error("Failed to start voice recognizer: ${e.message}")
            Log.e(TAG, "Error starting voice recognition", e)
        }
    }

    fun stopListening() {
        try {
            speechRecognizer.stopListening()
            _state.value = VoiceState.Idle
            Log.d(TAG, "Stopped listening to voice input.")
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping recognizer", e)
        }
    }

    fun destroy() {
        try {
            speechRecognizer.destroy()
        } catch (e: Exception) {
            Log.e(TAG, "Error destroying recognizer", e)
        }
    }

    // --- RecognitionListener Implementation ---

    override fun onReadyForSpeech(params: Bundle?) {
        _state.value = VoiceState.Listening
        Log.d(TAG, "Voice recording starts: Ready for speech.")
    }

    override fun onBeginningOfSpeech() {
        _state.value = VoiceState.Listening
    }

    override fun onRmsChanged(rmsdB: Float) {
        // Can be used to drive a UI decibel indicator
    }

    override fun onBufferReceived(buffer: ByteArray?) {
    }

    override fun onEndOfSpeech() {
        _state.value = VoiceState.Processing
        Log.d(TAG, "Voice recording completed: Speech ended.")
    }

    override fun onError(error: Int) {
        val message = when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
            SpeechRecognizer.ERROR_CLIENT -> "Client-side error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions. Please grant Microphone access."
            SpeechRecognizer.ERROR_NETWORK -> "Network issue."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout."
            SpeechRecognizer.ERROR_NO_MATCH -> "No speech match found. Try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice processor is busy. Try again shortly."
            SpeechRecognizer.ERROR_SERVER -> "Voice engine server error."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected."
            else -> "Speech recognition error: Code $error"
        }
        _state.value = VoiceState.Error(message)
        Log.e(TAG, "SpeechRecognizer Error: $message (Code $error)")
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()
        if (text != null) {
            _state.value = VoiceState.Success(text)
            Log.d(TAG, "Final speech transcript: '$text'")
        } else {
            _state.value = VoiceState.Error("Could not retrieve a valid voice transcript.")
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull()
        if (text != null) {
            // Can be used for live caption UI
            Log.d(TAG, "Partial speech: '$text'")
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {
    }

    companion object {
        private const val TAG = "VoiceRecognizerManager"
    }
}
