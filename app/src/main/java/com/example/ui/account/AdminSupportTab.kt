package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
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
import com.example.data.firestore.SupportPriority
import com.example.data.firestore.SupportStatus
import com.example.data.firestore.SupportTicketDoc
import com.example.domain.hub.KnowledgeHubData
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen

@Composable
fun AdminSupportContent(
    tickets: List<SupportTicketDoc>,
    isBusy: Boolean,
    onRespondTicket: (ticketId: String, status: SupportStatus, response: String) -> Unit,
) {
    var page by remember { mutableIntStateOf(1) }
    var urgentOnly by remember { mutableStateOf(false) }

    val filtered = remember(tickets, urgentOnly) {
        if (!urgentOnly) tickets else tickets.filter { it.parsedPriority == SupportPriority.URGENT }
    }
    val visible = remember(filtered, page) {
        KnowledgeHubData.paginate(filtered, page, pageSize = 8)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Support & Officer Queue (${filtered.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            FilterChip(
                selected = urgentOnly,
                onClick = { urgentOnly = !urgentOnly },
                label = { Text("Urgent Only") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("admin_support_urgent_chip"),
            )
        }

        if (filtered.isEmpty()) {
            HonestNoticeBox(
                text = if (urgentOnly) "No urgent disease/chemical escalations right now." else "No support or extension officer tickets submitted yet.",
                isWarning = false,
            )
        } else {
            visible.forEach { ticket ->
                AdminSupportTicketCard(ticket, isBusy, onRespondTicket)
            }
            if (visible.size < filtered.size) {
                OutlinedButton(
                    onClick = { page++ },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("admin_support_load_more"),
                ) {
                    Text("Load more (${visible.size} of ${filtered.size})")
                }
            }
        }
    }
}

@Composable
private fun AdminSupportTicketCard(
    ticket: SupportTicketDoc,
    isBusy: Boolean,
    onRespondTicket: (ticketId: String, status: SupportStatus, response: String) -> Unit,
) {
    var reply by remember(ticket.id, ticket.adminResponse) {
        mutableStateOf(ticket.adminResponse.orEmpty())
    }
    var selectedStatus by remember(ticket.id, ticket.status) {
        mutableStateOf(ticket.parsedStatus)
    }

    val isUrgent = ticket.parsedPriority == SupportPriority.URGENT
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isUrgent) BelowCostRed else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(ticket.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${ticket.ownerName} • ${ticket.county} • ${ticket.parsedCategory.displayLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (isUrgent) "URGENT" else ticket.parsedStatus.displayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isUrgent) BelowCostRed else if (ticket.parsedStatus == SupportStatus.RESOLVED) FreshGreen else DemoAmberText,
                )
            }
            if (!ticket.contactPhoneE164.isNullOrBlank()) {
                Text("Phone: ${ticket.contactPhoneE164}", style = MaterialTheme.typography.labelSmall)
            }
            Text(ticket.message, style = MaterialTheme.typography.bodySmall)
            if (!ticket.aiSourceQuery.isNullOrBlank()) {
                Text(
                    text = "Escalated from AI query: \"${ticket.aiSourceQuery}\"",
                    style = MaterialTheme.typography.labelSmall,
                    color = BelowCostRed,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(SupportStatus.IN_REVIEW, SupportStatus.ESCALATED_TO_OFFICER, SupportStatus.RESOLVED).forEach { st ->
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st },
                        label = { Text(st.displayLabel, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            OutlinedTextField(
                value = reply,
                onValueChange = { reply = it },
                label = { Text("Admin / Extension Officer Response") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onRespondTicket(ticket.id, selectedStatus, reply) },
                enabled = !isBusy && reply.trim().length >= 3,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text("Save Response (${selectedStatus.displayLabel})")
            }
        }
    }
}
