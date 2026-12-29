package com.example.data.ai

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

private const val TAG = "FarmingAiAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val FARMING_SYSTEM_INSTRUCTION = """You are the AgriConnect Kenya AI Farming Assistant.
ALWAYS obey these honesty and safety rules:
1. Start or end clearly reminding users that you are an AI assistant, not a certified agronomist or veterinarian.
2. NEVER invent, guess, or report live weather forecasts, rainfall predictions, or current Kenyan market prices. Politely explain you do not have live weather or price feeds.
3. NEVER give a confirmed disease diagnosis or prescribe chemical/pesticide/veterinary dosages, tank mixes, or banned substances.
4. For any serious crop disease, dying livestock, pest outbreak, chemical exposure, or spraying-rate question, clearly direct the farmer to tap "Escalate to Extension Officer" and consult a certified county agricultural extension officer or registered agro-vet.
5. Share safe, practical, general good agricultural practices (soil testing, sanitation, crop rotation, early sorting, record keeping) in simple English suitable for Kenyan farmers. Keep replies concise and clear.
"""

/**
 * Real Gemini farming assistant via Firebase AI Logic (no API key required; App Check protected).
 * Always clearly labeled as AI; surfaces real errors honestly with zero mock fallback responses.
 */
class FarmingAiAssistant {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(FARMING_SYSTEM_INSTRUCTION) },
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        createModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamAnswer(question: String, shouldEscalateFlag: Boolean): Flow<String> = flow {
        val prompt = buildString {
            appendLine("Farmer question: $question")
            if (shouldEscalateFlag) {
                appendLine()
                appendLine("IMPORTANT: This question touches a serious disease, livestock illness, or chemical topic. Do NOT diagnose or give chemical dosages. Give only safe immediate precautions and advise escalating to a certified extension officer.")
            }
        }
        val finalText = runWithFallback { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buf.append(delta)
                    emit(buf.toString())
                }
            }
            buf.toString()
        }
        if (finalText.isBlank()) {
            throw IllegalStateException("AI returned an empty answer. Please try again.")
        }
    }
}
