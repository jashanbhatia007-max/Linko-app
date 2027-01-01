package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LinkoAiAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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

data class ChatTranscriptLine(
    val senderLabel: String,
    val text: String
)

data class ChatSummaryResult(
    val headline: String,
    val highlights: List<String>,
    val actionItems: List<String>
)

sealed interface SmartReplyUiState {
    data object Idle : SmartReplyUiState
    data object Loading : SmartReplyUiState
    data class Ready(val suggestions: List<String>) : SmartReplyUiState
    data class Error(val message: String) : SmartReplyUiState
}

sealed interface ChatSummaryUiState {
    data object Idle : ChatSummaryUiState
    data object Loading : ChatSummaryUiState
    data class Ready(val summary: ChatSummaryResult) : ChatSummaryUiState
    data class Error(val message: String) : ChatSummaryUiState
}

/**
 * On-demand Firebase AI Logic assistant powering Smart Reply chips and structured
 * Chat Summaries. Uses lazy gemini-4-hydrogen (LOW) with automatic failover to
 * gemini-3.5-flash-lite (MINIMAL) only on transient availability errors.
 */
object LinkoAiAssistant {

    private val smartReplySchema = Schema.obj(
        properties = mapOf(
            "replies" to Schema.array(
                items = Schema.string(description = "Short natural reply under 10 words"),
                description = "Exactly 3 distinct, natural, helpful reply options"
            )
        )
    )

    private val summarySchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "One-sentence TL;DR headline"),
            "highlights" to Schema.array(
                items = Schema.string(description = "Concise key point"),
                description = "3 to 5 bullet highlights from the chat"
            ),
            "actionItems" to Schema.array(
                items = Schema.string(description = "Task, plan, or open question"),
                description = "Any follow-ups, decisions, or unanswered questions (empty if none)"
            )
        )
    )

    private fun replyConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = smartReplySchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun summaryConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = summarySchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryReplyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = replyConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackReplyModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = replyConfig(ThinkingLevel.MINIMAL)
        )
    }

    private val primarySummaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = summaryConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackSummaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = summaryConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun userFacingError(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        val lower = raw.lowercase()
        return if ("app check" in lower || "token is invalid" in lower || "attestation" in lower) {
            "App verification (Firebase App Check) failed on this build. Please update to the latest APK signed with the registered key."
        } else {
            raw.ifBlank { "AI request failed. Please try again." }
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun suggestReplies(
        lines: List<ChatTranscriptLine>,
        chatTitle: String
    ): Result<List<String>> {
        if (lines.isEmpty()) {
            return Result.failure(IllegalStateException("Send or receive a message first."))
        }
        val transcript = lines.takeLast(12).joinToString("\n") { "${it.senderLabel}: ${it.text}" }
        val prompt = """
            You are helping a user reply inside a private messenger chat titled "$chatTitle".
            Based on the recent conversation below, suggest exactly 3 concise, natural, human-sounding replies
            from the perspective of "Me". Keep each reply under 10 words, varied in tone (e.g. warm, direct, playful).

            Recent conversation:
            $transcript
        """.trimIndent()

        return try {
            val rawJson = runWithFallback(primaryReplyModel, fallbackReplyModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response."))
            }
            val arr = JSONObject(rawJson).optJSONArray("replies")
                ?: return Result.failure(IllegalStateException("AI response missing reply list."))
            val suggestions = (0 until arr.length())
                .mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
                .distinct()
                .take(3)
            if (suggestions.isEmpty()) {
                Result.failure(IllegalStateException("No reply suggestions generated."))
            } else {
                Result.success(suggestions)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Smart reply timed out", e)
            Result.failure(IllegalStateException("AI took too long to respond. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart reply failed", e)
            Result.failure(IllegalStateException(userFacingError(e), e))
        }
    }

    suspend fun summarizeChat(
        lines: List<ChatTranscriptLine>,
        chatTitle: String
    ): Result<ChatSummaryResult> {
        if (lines.isEmpty()) {
            return Result.failure(IllegalStateException("No messages available to summarize."))
        }
        val transcript = lines.takeLast(45).joinToString("\n") { "${it.senderLabel}: ${it.text}" }
        val prompt = """
            Summarize the following chat conversation titled "$chatTitle" clearly and concisely.
            Return:
            - headline: a crisp one-sentence TL;DR
            - highlights: 3 to 5 brief bullet points capturing key facts or topics
            - actionItems: concrete tasks, plans, dates, or unanswered questions (empty array if none)

            Conversation:
            $transcript
        """.trimIndent()

        return try {
            val rawJson = runWithFallback(primarySummaryModel, fallbackSummaryModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty summary."))
            }
            val obj = JSONObject(rawJson)
            val headline = obj.optString("headline").trim().ifBlank { "Conversation Summary" }
            val highlightsArr = obj.optJSONArray("highlights")
            val highlights = if (highlightsArr != null) {
                (0 until highlightsArr.length()).mapNotNull { highlightsArr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
            } else emptyList()
            val actionsArr = obj.optJSONArray("actionItems")
            val actions = if (actionsArr != null) {
                (0 until actionsArr.length()).mapNotNull { actionsArr.optString(it).trim().takeIf { s -> s.isNotBlank() } }
            } else emptyList()
            Result.success(ChatSummaryResult(headline, highlights, actions))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat summary timed out", e)
            Result.failure(IllegalStateException("Summary timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Chat summary failed", e)
            Result.failure(IllegalStateException(userFacingError(e), e))
        }
    }
}
