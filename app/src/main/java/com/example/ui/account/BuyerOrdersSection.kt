package com.example.ui.account

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.BuyerComplaintDoc
import com.example.data.firestore.BuyerNotificationDoc
import com.example.data.firestore.BuyerOrderDoc
import com.example.data.firestore.CompanyPaymentConfigDoc
import com.example.data.firestore.ComplaintCategory
import com.example.data.firestore.PaymentPlan
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.FreshGreen

@Composable
fun BuyerOrdersContent(
    orders: List<BuyerOrderDoc>,
    paymentConfig: CompanyPaymentConfigDoc = CompanyPaymentConfigDoc(),
    isBusy: Boolean,
    onRequestStkSandbox: (order: BuyerOrderDoc, phone: String, amountKsh: Long) -> Unit = { _, _, _ -> },
    onOpenDocuments: () -> Unit = {},
    onOrderClick: (BuyerOrderDoc) -> Unit = {},
    onFileComplaint: (orderId: String, category: ComplaintCategory, description: String) -> Unit,
) {
    var disputeOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }
    var disputeCategory by remember { mutableStateOf(ComplaintCategory.QUALITY) }
    var disputeDescription by remember { mutableStateOf("") }
    var payOrder by remember { mutableStateOf<BuyerOrderDoc?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (orders.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.buyer_no_orders),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            orders.forEach { order ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOrderClick(order) }
                        .testTag("buyer_order_card_${order.orderId}"),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = order.orderId,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                if (order.paymentAccountCode.isNotBlank()) {
                                    Text(
                                        text = "Paybill A/C: ${order.paymentAccountCode}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = FreshGreen,
                                    )
                                }
                                Text(
                                    text = "${order.parsedDeliveryMethod.displayLabel} • ${order.deliveryCounty}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OrderStatusBadge(order.parsedStatus)
                        }

                        order.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${KenyaFormatters.formatQuantity(item.quantity)} ${item.unit} × ${item.name} (Grade ${item.grade})",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "KSh ${KenyaFormatters.formatWholeKsh(item.lineTotalKsh.toInt())}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Total: KSh ${KenyaFormatters.formatWholeKsh(order.totalKsh.toInt())}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OrderPaymentBadge(order.parsedPaymentStatus)
                        }
                        if (!order.paymentReference.isNullOrBlank()) {
                            Text(
                                text = "Last Ref: ${order.paymentReference}",
                                style = MaterialTheme.typography.labelSmall,
                                color = FreshGreen,
                            )
                        }
                        Text(
                            text = "${order.parsedPaymentPlan.displayLabel} via ${order.parsedPaymentChannel.displayLabel} • Paid: KSh ${KenyaFormatters.formatWholeKsh(order.paidAmountKsh.toInt())} • Balance: KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())}" +
                                if (order.creditedAmountKsh > 0L) " (Credits: -KSh ${KenyaFormatters.formatWholeKsh(order.creditedAmountKsh.toInt())})" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (order.parsedPaymentPlan == PaymentPlan.DEPOSIT && order.depositRequiredKsh > 0L && order.paidAmountKsh < order.depositRequiredKsh) {
                            Text(
                                text = "Deposit required: KSh ${KenyaFormatters.formatWholeKsh(order.depositRequiredKsh.toInt())} (Account Ref: ${order.orderId})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        Text(
                            text = "Delivery: ${order.deliveryAddress} • ${order.deliveryPhoneE164}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!order.deliveryNotes.isNullOrBlank()) {
                            Text(
                                text = "Notes: ${order.deliveryNotes}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        OrderStatusTimeline(order.parsedStatus)

                        if (order.effectiveBalanceDueKsh > 0L) {
                            Button(
                                onClick = { payOrder = order },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("pay_order_button_${order.orderId}"),
                            ) {
                                Text("Pay KSh ${KenyaFormatters.formatWholeKsh(order.effectiveBalanceDueKsh.toInt())} • M-Pesa / Bank")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onOrderClick(order) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("order_details_button_${order.orderId}"),
                            ) {
                                Text("Details & Invoice")
                            }
                            if (!order.invoiceNumber.isNullOrBlank() || order.paidAmountKsh > 0L) {
                                OutlinedButton(
                                    onClick = onOpenDocuments,
                                    modifier = Modifier.weight(0.75f).heightIn(min = 48.dp),
                                ) {
                                    Text("PDFs")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    disputeCategory = ComplaintCategory.QUALITY
                                    disputeDescription = ""
                                    disputeOrder = order
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("report_issue_button_${order.orderId}"),
                            ) {
                                Icon(Icons.Rounded.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_report_issue))
                            }
                        }
                    }
                }
            }
        }
    }

    val targetPay = payOrder
    if (targetPay != null) {
        PayOrderStkDialog(
            order = targetPay,
            paymentConfig = paymentConfig,
            isBusy = isBusy,
            onSubmitStkSandbox = onRequestStkSandbox,
            onDismiss = { payOrder = null },
        )
    }

    val target = disputeOrder
    if (target != null) {
        AlertDialog(
            onDismissRequest = { disputeOrder = null },
            title = { Text("Report Issue • ${target.orderId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ComplaintCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = disputeCategory == cat,
                                onClick = { disputeCategory = cat },
                                label = { Text(cat.displayLabel) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = disputeDescription,
                        onValueChange = { disputeDescription = it },
                        label = { Text("Describe the issue (min 10 characters)") },
                        minLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("complaint_description_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onFileComplaint(target.orderId, disputeCategory, disputeDescription)
                        disputeOrder = null
                    },
                    enabled = disputeDescription.trim().length >= 10 && !isBusy,
                    modifier = Modifier.testTag("submit_complaint_button"),
                ) {
                    Text("Submit Dispute")
                }
            },
            dismissButton = {
                TextButton(onClick = { disputeOrder = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
fun BuyerNotificationsContent(
    notifications: List<BuyerNotificationDoc>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
) {
    val unreadCount = notifications.count { !it.read }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (unreadCount > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$unreadCount unread alert(s)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                TextButton(
                    onClick = onMarkAllRead,
                    modifier = Modifier.testTag("mark_all_notifications_read"),
                ) {
                    Text(stringResource(R.string.action_mark_all_read))
                }
            }
        }

        if (notifications.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.buyer_no_notifications),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            notifications.forEach { n ->
                Surface(
                    color = if (n.read) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (n.read) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (!n.read && n.id.isNotBlank()) onMarkRead(n.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = if (n.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = n.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (n.read) FontWeight.Medium else FontWeight.Bold
                                ),
                            )
                            Text(
                                text = n.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BuyerComplaintsContent(complaints: List<BuyerComplaintDoc>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (complaints.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.buyer_no_complaints),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            complaints.forEach { c ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${c.orderId} • ${c.parsedCategory.displayLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            ComplaintStatusBadge(c.parsedStatus)
                        }
                        Text(text = c.description, style = MaterialTheme.typography.bodySmall)
                        if (!c.adminResolutionNote.isNullOrBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Admin response: ${c.adminResolutionNote}",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
