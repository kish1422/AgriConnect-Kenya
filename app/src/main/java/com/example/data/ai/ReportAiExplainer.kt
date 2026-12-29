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

private const val TAG = "ReportAiExplainer"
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

private const val SYSTEM_RULES = """You are the executive briefing assistant for AgriConnect Kenya.
STRICT RULES:
1. ALL numbers are already calculated accurately in code. NEVER recalculate, round differently, invent, or alter any KSh figure or count.
2. Only EXPLAIN what the provided JSON figures mean in clear, simple English for the CEO.
3. Highlight unusual activity, unpaid cash risks, reconciliation variances, and practical next steps.
4. Keep your response concise (4-6 short bullet points plus a 1-sentence summary).
5. Remind the reader briefly if tax/eTIMS items are drafts and never say anything was filed with KRA.
"""

/**
 * Streams plain-English explanations of deterministic report figures via Firebase AI Logic.
 * No API key required (App Check protected). Surfaces real errors honestly — never mocks responses.
 */
class ReportAiExplainer {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(SYSTEM_RULES) },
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

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamExplanation(reportTitle: String, calculatedFactsJson: String): Flow<String> = flow {
        val prompt = """Explain this pre-calculated AgriConnect Kenya report ($reportTitle). Remember: do NOT invent or change any number.

CALCULATED FIGURES (JSON):
$calculatedFactsJson"""

        val result = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (result.isBlank()) {
            throw IllegalStateException("AI returned an empty explanation. Please try again.")
        }
    }
}
