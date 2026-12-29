package com.example.ui.hub

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.FarmingAiAssistant
import com.example.data.firestore.SupportCategory
import com.example.data.firestore.SupportRepository
import com.example.data.firestore.SupportStatus
import com.example.data.firestore.SupportTicketDoc
import com.example.domain.hub.EscalationCheck
import com.example.domain.hub.FarmingSafetyGuard
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

data class AssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isAiLabeled: Boolean = !isUser,
    val escalation: EscalationCheck? = null,
)

sealed interface AssistantUiState {
    data object Idle : AssistantUiState
    data object Streaming : AssistantUiState
    data class Error(val message: String) : AssistantUiState
}

data class HubFeedback(
    val message: String,
    val isError: Boolean,
)

class KnowledgeHubViewModel(
    private val supportRepository: SupportRepository?,
    private val farmingAiAssistant: FarmingAiAssistant = FarmingAiAssistant(),
) : ViewModel() {

    private val _messages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    val messages: StateFlow<List<AssistantMessage>> = _messages.asStateFlow()

    private val _assistantState = MutableStateFlow<AssistantUiState>(AssistantUiState.Idle)
    val assistantState: StateFlow<AssistantUiState> = _assistantState.asStateFlow()

    private val _myTickets = MutableStateFlow<List<SupportTicketDoc>>(emptyList())
    val myTickets: StateFlow<List<SupportTicketDoc>> = _myTickets.asStateFlow()

    private val _ticketsError = MutableStateFlow<String?>(null)
    val ticketsError: StateFlow<String?> = _ticketsError.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableStateFlow<HubFeedback?>(null)
    val feedback: StateFlow<HubFeedback?> = _feedback.asStateFlow()

    private var ticketsJob: Job? = null

    fun attachUser(uid: String?) {
        ticketsJob?.cancel()
        if (uid.isNullOrBlank() || supportRepository == null) {
            _myTickets.value = emptyList()
            _ticketsError.value = null
            return
        }
        ticketsJob = viewModelScope.launch {
            supportRepository.observeMyTickets(uid)
                .catch { err ->
                    if (err is CancellationException) throw err
                    Log.w(TAG, "Failed to observe support tickets", err)
                    _ticketsError.value = "Could not load your support tickets right now. Check your connection and try again."
                }
                .collect { list ->
                    _ticketsError.value = null
                    _myTickets.value = list
                }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun askAssistant(rawQuestion: String) {
        val question = rawQuestion.trim()
        if (question.length < 3) {
            _assistantState.value = AssistantUiState.Error("Please enter a clearer farming question (at least 3 characters).")
            return
        }

        val escalation = FarmingSafetyGuard.inspectQuery(question)
        val liveCheck = FarmingSafetyGuard.isLivePriceOrWeatherQuestion(question)

        val userMsg = AssistantMessage(
            id = "u_${System.currentTimeMillis()}",
            isUser = true,
            text = question,
        )
        val aiMsgId = "ai_${System.currentTimeMillis() + 1}"
        val initialNote = if (liveCheck) {
            "Note: I do not have live weather forecasts or today's market prices.\n\n"
        } else {
            ""
        }
        _messages.value = _messages.value + userMsg
        _assistantState.value = AssistantUiState.Streaming

        viewModelScope.launch {
            try {
                var emittedAny = false
                farmingAiAssistant.streamAnswer(question, shouldEscalateFlag = escalation.shouldEscalate)
                    .collect { partial ->
                        emittedAny = true
                        val fullText = initialNote + partial
                        val current = _messages.value
                        val exists = current.any { it.id == aiMsgId }
                        val aiMsg = AssistantMessage(
                            id = aiMsgId,
                            isUser = false,
                            text = fullText,
                            isAiLabeled = true,
                            escalation = escalation.takeIf { it.shouldEscalate },
                        )
                        _messages.value = if (exists) {
                            current.map { if (it.id == aiMsgId) aiMsg else it }
                        } else {
                            current + aiMsg
                        }
                    }
                if (!emittedAny) {
                    _assistantState.value = AssistantUiState.Error("AI returned no response. Please try again.")
                } else {
                    _assistantState.value = AssistantUiState.Idle
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Farming AI assistant failed", e)
                // Keep escalation CTA visible even if AI call fails
                if (escalation.shouldEscalate) {
                    _messages.value = _messages.value + AssistantMessage(
                        id = aiMsgId,
                        isUser = false,
                        text = escalation.reason ?: "Please escalate this question to a certified extension officer.",
                        isAiLabeled = false,
                        escalation = escalation,
                    )
                }
                _assistantState.value = AssistantUiState.Error(
                    e.localizedMessage ?: "AI assistant is unavailable right now. Please try again or contact support."
                )
            }
        }
    }

    fun submitSupportTicket(
        ownerName: String,
        ownerRole: String,
        phoneInput: String,
        county: String,
        category: SupportCategory,
        subject: String,
        message: String,
        aiSourceQuery: String? = null,
        onSuccess: () -> Unit = {},
    ) {
        val repo = supportRepository
        if (repo == null || Firebase.auth.currentUser == null) {
            _feedback.value = HubFeedback("Please sign in or create an account first to submit a support ticket.", isError = true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = repo.createTicket(
                ownerName = ownerName,
                ownerRole = ownerRole,
                phoneInput = phoneInput,
                county = county,
                category = category,
                subject = subject,
                message = message,
                aiSourceQuery = aiSourceQuery,
            )
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    onSuccess()
                    val msg = if (category == SupportCategory.DISEASE_CHEMICAL_ESCALATION) {
                        "Escalated urgently to extension officer queue. An admin will respond."
                    } else {
                        "Support request submitted. Track replies below."
                    }
                    _feedback.value = HubFeedback(msg, isError = false)
                },
                onFailure = { err ->
                    _feedback.value = HubFeedback(
                        err.message ?: "Could not submit your request. Please try again.",
                        isError = true,
                    )
                },
            )
        }
    }

    fun respondToTicket(ticketId: String, status: SupportStatus, responseNote: String) {
        val repo = supportRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _feedback.value = null
            val res = repo.respondToTicketAsAdmin(ticketId, status, responseNote)
            _isBusy.value = false
            _feedback.value = res.fold(
                onSuccess = { HubFeedback("Ticket updated to ${status.displayLabel}.", isError = false) },
                onFailure = { err -> HubFeedback(err.message ?: "Could not update ticket.", isError = true) },
            )
        }
    }

    private companion object {
        const val TAG = "KnowledgeHubVM"
    }
}
