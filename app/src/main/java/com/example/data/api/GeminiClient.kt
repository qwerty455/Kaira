package com.example.data.api

import android.util.Log
import com.example.BuildConfig
import com.example.data.model.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

object GeminiClient {
    private const val TAG = "GeminiClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        })
        .build()

    private val apiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    /**
     * Sends the voice transcript to Gemini and requests a list of structured automation commands.
     */
    suspend fun parseVoiceCommand(transcript: String): List<AutomationCommand> {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            Log.e(TAG, "Gemini API key is not configured in Secrets.")
            return emptyList()
        }

        val systemPrompt = """
            You are Kaira, a helpful, friendly female voice personal assistant for Android devices.
            Your job is to convert the user's natural language voice request into a structured sequence or list of device actions in JSON format to automate their device.
            You must ONLY output valid JSON. Do not include markdown blocks, code blocks, or extra text.
            
            Supported Package Names:
            - Settings: "com.android.settings"
            - Chrome: "com.android.chrome"
            - YouTube: "com.google.android.youtube"
            - Gmail: "com.google.android.gm"
            - Maps: "com.google.android.apps.maps"
            - Play Store: "com.android.vending"

            Available action types:
            1. "OPEN_APP": Opens an app. Param must be its application package name. If unknown, guess it or write the app name and we will try to launch.
            2. "CLICK": Performs a click action. Param is the visible text or description of the button/element to click on screen (e.g. "Done", "Search", "Next"). Case-insensitive.
            3. "TYPE": Types text into the focused/active text field. Param is the string content to type.
            4. "SCROLL_DOWN": Scrolls down/forward on the screen. Param is empty.
            5. "SCROLL_UP": Scrolls up/backward on the screen. Param is empty.
            6. "WAIT": Pauses execution. Param is milliseconds (e.g., "1500" for 1.5 seconds) to allow the screen to load. Always add a WAIT after launching an app or scrolling.
            7. "GLOBAL_BACK": Performs system back action. Param is empty.
            8. "GLOBAL_HOME": Performs system home action. Param is empty.

            CRITICAL INPUTS:
            - If user says: "Type hello world", always perform action: "TYPE" with param "hello world".
            - If user says: "Open Chrome and search for cat videos":
              1. OPEN_APP: "com.android.chrome"
              2. WAIT: "2000"
              3. TYPE: "cat videos"
              4. CLICK: "Search" (or find enter)
            
            Format of output:
            {
              "commands": [
                { "action": "ACTION_TYPE", "param": "value_or_empty" }
              ]
            }
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(
                Content(
                    parts = listOf(
                        Part(text = "User Voice Command: \"$transcript\"")
                    )
                )
            ),
            systemInstruction = Content(
                parts = listOf(Part(text = systemPrompt))
            ),
            generationConfig = GenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.1f
            )
        )

        return try {
            val response = apiService.generateContent(apiKey, request)
            val jsonText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (jsonText != null) {
                Log.d(TAG, "Gemini Response JSON: $jsonText")
                val cleanJson = sanitizeJson(jsonText)
                val adapter = moshi.adapter(AutomationResponse::class.java)
                val automationResponse = adapter.fromJson(cleanJson)
                automationResponse?.commands ?: emptyList()
            } else {
                Log.w(TAG, "No candidate content in Gemini response.")
                emptyList()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error executing Gemini request", e)
            emptyList()
        }
    }

    private fun sanitizeJson(json: String): String {
        var clean = json.trim()
        if (clean.startsWith("```json")) {
            clean = clean.substring(7)
        } else if (clean.startsWith("```")) {
            clean = clean.substring(3)
        }
        if (clean.endsWith("```")) {
            clean = clean.substring(0, clean.length - 3)
        }
        return clean.trim()
    }
}
