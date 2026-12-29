package com.example.ui.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.account.HonestNoticeBox
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberText

@Composable
fun FarmingAssistantSection(
    messages: List<AssistantMessage>,
    assistantState: AssistantUiState,
    onAskQuestion: (String) -> Unit,
    onEscalateToOfficer: (sourceQuery: String) -> Unit,
) {
    var input by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Explicit AI disclosure & safety rules banner
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = DemoAmberBg,
            border = BorderStroke(1.dp, DemoAmberText.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = DemoAmberText,
                    modifier = Modifier.size(20.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "AI Farming Assistant (Powered by Gemini)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = DemoAmberText,
                    )
                    Text(
                        text = "This is an AI — NOT a human agronomist or vet. It never invents live weather, market prices, or diagnoses. Serious disease or chemical questions are sent to certified extension officers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DemoAmberText,
                    )
                }
            }
        }

        // Quick safe starter prompts
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Try asking:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val quickPrompts = listOf(
                "How do I reduce tomato spoilage after harvest?",
                "How should I prepare soil before planting beans?",
                "My maize has fall armyworm — what chemical dosage?",
            )
            quickPrompts.forEach { sample ->
                OutlinedButton(
                    onClick = { onAskQuestion(sample) },
                    enabled = assistantState !is AssistantUiState.Streaming,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(sample, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Message bubbles
        messages.forEach { msg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (msg.isUser) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = if (msg.isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (msg.isAiLabeled) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "AI RESPONSE • Not a certified diagnosis",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else if (msg.isUser) {
                        Text(
                            text = "You",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Text(
                        text = msg.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (msg.isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    )
                    val esc = msg.escalation
                    if (esc != null && esc.shouldEscalate) {
                        Spacer(Modifier.size(4.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = BelowCostRed.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, BelowCostRed.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Rounded.Warning, contentDescription = null, tint = BelowCostRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Extension Officer Escalation Recommended",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = BelowCostRed,
                                    )
                                }
                                Text(
                                    text = esc.reason.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Button(
                                    onClick = {
                                        val lastUser = messages.lastOrNull { it.isUser }?.text.orEmpty()
                                        onEscalateToOfficer(lastUser)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BelowCostRed),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("escalate_to_officer_button"),
                                ) {
                                    Icon(Icons.Rounded.MedicalServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Escalate to Extension Officer")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (assistantState is AssistantUiState.Error) {
            androidx.compose.runtime.LaunchedEffect(assistantState.message) {
                com.example.ui.components.PopupNotificationCenter.showError(assistantState.message)
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text("Ask a general farming question") },
            placeholder = { Text("e.g. How to sort Grade A tomatoes…") },
            minLines = 2,
            modifier = Modifier.fillMaxWidth().testTag("farming_ai_input"),
        )
        Button(
            onClick = {
                onAskQuestion(input)
                input = ""
            },
            enabled = input.trim().length >= 3 && assistantState !is AssistantUiState.Streaming,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("farming_ai_send_button"),
        ) {
            if (assistantState is AssistantUiState.Streaming) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
                Text("AI thinking…")
            } else {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ask AI Assistant")
            }
        }
    }
}
