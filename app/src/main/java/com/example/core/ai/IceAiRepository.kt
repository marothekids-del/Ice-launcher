package com.example.core.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

/**
 * Firebase AI Logic repository implementing:
 * - gemini-4-hydrogen (ThinkingLevel.HIGH, no maxOutputTokens) for complex crash & stacktrace diagnosis
 * - gemini-4-hydrogen (ThinkingLevel.LOW) for multimodal crash screenshot & shader glitch analysis
 * - gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) for low-latency Q&A and automatic transient failover
 */
class IceAiRepository {

    private companion object {
        const val TAG = "IceAiRepository"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        const val HIGH_THINKING_TIMEOUT_MS = 45_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    // 1. High-Thinking Deep Crash & Optimization Model (gemini-4-hydrogen, ThinkingLevel.HIGH, NO maxOutputTokens)
    private val deepDiagnosisModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            },
            systemInstruction = content {
                text(
                    "You are ICE Core Diagnostics, an Android Minecraft Java Edition, JVM, LWJGL, OpenGL ES, Vulkan, and mod compatibility analyzer. " +
                        "Analyze stack traces, runtime versions, graphics backends (MobileGlues, GL4ES, Zink+Turnip, ANGLE), and mod lists accurately. " +
                        "Give clear root-cause analysis and concrete safe repair steps. Never mention AI, Gemini, LLMs, or language models."
                )
            }
        )
    }

    // 2. Multimodal Image Understanding Model (gemini-4-hydrogen, ThinkingLevel.LOW)
    private val visionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = content {
                text(
                    "You are ICE Core Visual Inspector. Inspect Minecraft Java Edition crash screenshots, shader renders, " +
                        "F3 debug overlays, or mod error screens on Android. Identify the likely cause (shader/driver mismatch, OpenGL error, mod conflict, Java version) and suggest safe fixes. " +
                        "Never mention AI, Gemini, LLMs, or language models."
                )
            }
        )
    }

    // 3. Low-Latency Fast Assistant & Failover Model (gemini-3.5-flash-lite, ThinkingLevel.MINIMAL)
    private val fastLiteModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    "You are ICE Core Compatibility Guide. Give concise, accurate Android Minecraft Java Edition advice " +
                        "on Java runtime versions (8/17/21), Sodium/Iris/OptiFine/Fabric/Forge mods, graphics backends (MobileGlues/GL4ES/Zink), and safe RAM allocation. " +
                        "Never mention AI, Gemini, LLMs, or language models."
                )
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): Pair<T, String> {
        try {
            val res = withTimeout(primaryTimeoutMs) { block(primary) }
            val modelLabel = if (primary == fastLiteModel) "gemini-3.5-flash-lite" else "gemini-4-hydrogen"
            return res to modelLabel
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary AI model hit transient error; failing over to gemini-3.5-flash-lite", e)
        }
        val fallbackRes = withTimeout(FALLBACK_TIMEOUT_MS) { block(fastLiteModel) }
        return fallbackRes to "gemini-3.5-flash-lite"
    }

    fun streamDeepCrashDiagnosis(
        instanceName: String,
        mcVersion: String,
        javaVersion: Int,
        backendName: String,
        gpuRenderer: String,
        logs: String
    ): Flow<Pair<String, String>> = flow {
        val prompt = """
            Analyze this Android Minecraft Java Edition failure:
            - Instance: $instanceName
            - Minecraft Version: $mcVersion
            - Java Runtime: $javaVersion
            - Graphics Backend: $backendName
            - Device GPU: $gpuRenderer
            
            Logs / Stacktrace:
            ${logs.take(10_000)}
            
            Provide:
            1. Root Cause
            2. Affected Subsystem (JVM / Graphics / Mod / Memory / Storage)
            3. Step-by-step Safe Fixes
        """.trimIndent()

        try {
            withTimeout(HIGH_THINKING_TIMEOUT_MS) {
                val acc = StringBuilder()
                deepDiagnosisModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString() to "gemini-4-hydrogen")
                    }
                }
                if (acc.isBlank()) error("Empty response from gemini-4-hydrogen")
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Deep diagnosis timed out; falling back to gemini-3.5-flash-lite", e)
            val acc = StringBuilder()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fastLiteModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString() to "gemini-3.5-flash-lite")
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Deep diagnosis transient error; falling back to gemini-3.5-flash-lite", e)
            val acc = StringBuilder()
            withTimeout(FALLBACK_TIMEOUT_MS) {
                fastLiteModel.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        emit(acc.toString() to "gemini-3.5-flash-lite")
                    }
                }
            }
        }
    }

    suspend fun analyzeCrashScreenshot(
        bitmap: Bitmap,
        userContext: String,
        mcVersion: String,
        backendName: String
    ): Pair<String, String> {
        val scaled = scaleBitmapForAi(bitmap, maxDim = 1280)
        val prompt = content {
            image(scaled)
            text(
                "Inspect this Minecraft Java Edition on Android screenshot (MC $mcVersion, Backend: $backendName). " +
                    "User note: ${userContext.ifBlank { "Analyze any visual glitches, shader artifacts, F3 FPS/memory stats, or crash text." }}"
            )
        }
        return runWithFallback(visionModel) { model ->
            val response = model.generateContent(prompt)
            response.text?.takeIf { it.isNotBlank() } ?: error("Model returned an empty image analysis.")
        }
    }

    fun streamQuickCompatibilityAnswer(question: String, hardwareSummary: String): Flow<String> = flow {
        val prompt = "Hardware context: $hardwareSummary\n\nQuestion: $question"
        val acc = StringBuilder()
        withTimeout(PRIMARY_TIMEOUT_MS) {
            fastLiteModel.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    acc.append(delta)
                    emit(acc.toString())
                }
            }
        }
        if (acc.isBlank()) error("Assistant returned an empty response.")
    }

    private fun scaleBitmapForAi(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (w * scale).toInt().coerceAtLeast(1),
            (h * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
