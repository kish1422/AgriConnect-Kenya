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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firestore.SupportCategory
import com.example.data.firestore.SupportPriority
import com.example.data.firestore.SupportTicketDoc
import com.example.domain.hub.KnowledgeHubData
import com.example.ui.account.HonestNoticeBox
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.FreshGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportContactSection(
    isSignedIn: Boolean,
    defaultName: String,
    prefillEscalationQuery: String?,
    myTickets: List<SupportTicketDoc>,
    ticketsError: String?,
    isBusy: Boolean,
    feedback: HubFeedback?,
    onDismissFeedback: () -> Unit,
    onSignInPrompt: () -> Unit,
    onSubmitTicket: (
        ownerName: String,
        ownerRole: String,
        phone: String,
        county: String,
        category: SupportCategory,
        subject: String,
        message: String,
        aiSourceQuery: String?,
        onClear: () -> Unit,
    ) -> Unit,
) {
    var category by remember(prefillEscalationQuery) {
        mutableStateOf(
            if (!prefillEscalationQuery.isNullOrBlank()) SupportCategory.DISEASE_CHEMICAL_ESCALATION
            else SupportCategory.GENERAL_SUPPORT
        )
    }
    var catExpanded by remember { mutableStateOf(false) }
    var name by remember(defaultName) { mutableStateOf(defaultName) }
    var phone by remember { mutableStateOf("") }
    var county by remember { mutableStateOf("Nairobi") }
    var subject by remember(prefillEscalationQuery) {
        mutableStateOf(
            if (!prefillEscalationQuery.isNullOrBlank()) "Urgent: Extension Officer Check Needed" else ""
        )
    }
    var message by remember(prefillEscalationQuery) {
        mutableStateOf(prefillEscalationQuery.orEmpty())
    }
    var ticketPage by remember { mutableIntStateOf(1) }
    val pageSize = 5
    val visibleTickets = remember(myTickets, ticketPage) {
        KnowledgeHubData.paginate(myTickets, ticketPage, pageSize)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Honest office contact card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AgriConnect Kenya Support Desk", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("support@agriconnect.co.ke (configure live mailbox before launch)", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Kenya Office Hours: Mon–Sat, 8:00 AM – 6:00 PM EAT", style = MaterialTheme.typography.bodySmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Nairobi Aggregation Desk • County Officer Referral Network", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (feedback != null) {
            androidx.compose.runtime.LaunchedEffect(feedback.message, feedback.isError) {
                com.example.ui.components.PopupNotificationCenter.show(
                    message = feedback.message,
                    isError = feedback.isError,
                    durationMillis = if (feedback.isError) 4500L else 3500L,
                )
            }
        }

        if (!isSignedIn) {
            HonestNoticeBox(
                text = "Sign in or create an account to submit a support ticket or escalate a disease/chemical question to an extension officer.",
                isWarning = false,
            )
            Button(
                onClick = onSignInPrompt,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("support_sign_in_button"),
            ) {
                Text("Sign In to Contact Support")
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Send a Support or Officer Request", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    ExposedDropdownMenuBox(
                        expanded = catExpanded,
                        onExpandedChange = { catExpanded = !catExpanded },
                    ) {
                        OutlinedTextField(
                            value = category.displayLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                        )
                        ExposedDropdownMenu(
                            expanded = catExpanded,
                            onDismissRequest = { catExpanded = false },
                        ) {
                            SupportCategory.entries.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.displayLabel) },
                                    onClick = {
                                        category = item
                                        catExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Your Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Phone (optional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = county,
                            onValueChange = { county = it },
                            label = { Text("County") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("support_subject_input"),
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Describe your question or issue") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("support_message_input"),
                    )
                    Button(
                        onClick = {
                            onDismissFeedback()
                            onSubmitTicket(
                                name,
                                "MEMBER",
                                phone,
                                county,
                                category,
                                subject,
                                message,
                                prefillEscalationQuery,
                            ) {
                                subject = ""
                                message = ""
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("submit_support_ticket_button"),
                    ) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (category == SupportCategory.DISEASE_CHEMICAL_ESCALATION) "Escalate Urgently to Officer"
                            else "Submit Request"
                        )
                    }
                }
            }

            // Paginated ticket history
            if (ticketsError != null) {
                HonestNoticeBox(text = ticketsError, isWarning = true)
            }
            Text("My Requests (${myTickets.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (myTickets.isEmpty()) {
                Text("No support requests submitted yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                visibleTickets.forEach { t ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (t.parsedPriority == SupportPriority.URGENT) BelowCostRed.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(t.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(
                                    text = t.parsedStatus.displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (t.parsedPriority == SupportPriority.URGENT) BelowCostRed else FreshGreen,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Text("${t.parsedCategory.displayLabel} • ${t.county}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(t.message, style = MaterialTheme.typography.bodySmall)
                            if (!t.adminResponse.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "Response: ${t.adminResponse}",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (visibleTickets.size < myTickets.size) {
                    OutlinedButton(
                        onClick = { ticketPage++ },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("load_more_tickets_button"),
                    ) {
                        Text("Load more (${visibleTickets.size} of ${myTickets.size})")
                    }
                }
            }
        }
    }
}
