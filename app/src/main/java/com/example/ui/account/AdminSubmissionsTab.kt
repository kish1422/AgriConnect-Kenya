package com.example.ui.account

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.firestore.FarmerSubmissionDoc
import com.example.data.firestore.ProduceSubmissionStatus
import com.example.domain.util.ImageCompressor
import com.example.domain.util.KenyaFormatters
import com.example.ui.theme.BelowCostBg
import com.example.ui.theme.BelowCostRed
import com.example.ui.theme.DemoAmberBg
import com.example.ui.theme.DemoAmberBorder
import com.example.ui.theme.DemoAmberText
import com.example.ui.theme.FreshGreen
import com.example.ui.theme.FreshGreenContainer
import com.example.ui.theme.OnFreshGreenContainer

@Composable
fun AdminSubmissionsContent(
    submissions: List<FarmerSubmissionDoc>,
    isBusy: Boolean,
    onAcceptSubmission: (FarmerSubmissionDoc, String, String) -> Unit,
    onRejectSubmission: (String, String) -> Unit,
    onRecordPayment: (FarmerSubmissionDoc, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by remember { mutableStateOf<ProduceSubmissionStatus?>(null) }
    var targetAccept by remember { mutableStateOf<FarmerSubmissionDoc?>(null) }
    var acceptQty by remember { mutableStateOf("") }
    var acceptPrice by remember { mutableStateOf("") }

    var targetReject by remember { mutableStateOf<FarmerSubmissionDoc?>(null) }
    var rejectReason by remember { mutableStateOf("") }

    var targetPay by remember { mutableStateOf<FarmerSubmissionDoc?>(null) }
    var payAmount by remember { mutableStateOf("") }
    var payRef by remember { mutableStateOf("") }

    val accepted = remember(submissions) {
        submissions.filter { it.parsedStatus == ProduceSubmissionStatus.ACCEPTED }
    }
    val totalOwed = accepted.sumOf { it.owedAmountKsh }
    val totalPaid = accepted.sumOf { it.paidAmountKsh }
    val totalBalance = (totalOwed - totalPaid).coerceAtLeast(0.0)

    val filtered = remember(submissions, filter) {
        if (filter == null) submissions else submissions.filter { it.parsedStatus == filter }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Farmer Payout Summary KPI Card
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.admin_payout_summary_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AdminMoneyTile("Total Owed", totalOwed, Modifier.weight(1f))
                    AdminMoneyTile("Total Paid", totalPaid, Modifier.weight(1f))
                    AdminMoneyTile("Balance", totalBalance, Modifier.weight(1f))
                }
            }
        }

        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = filter == null,
                onClick = { filter = null },
                label = { Text(stringResource(R.string.admin_filter_all)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = filter == ProduceSubmissionStatus.SUBMITTED,
                onClick = { filter = ProduceSubmissionStatus.SUBMITTED },
                label = { Text("Pending") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = filter == ProduceSubmissionStatus.ACCEPTED,
                onClick = { filter = ProduceSubmissionStatus.ACCEPTED },
                label = { Text("Accepted") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = filter == ProduceSubmissionStatus.REJECTED,
                onClick = { filter = ProduceSubmissionStatus.REJECTED },
                label = { Text("Rejected") },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }

        if (filtered.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.admin_empty_submissions),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
        } else {
            filtered.forEach { sub ->
                AdminSubmissionCard(
                    submission = sub,
                    isBusy = isBusy,
                    onAcceptClick = {
                        acceptQty = KenyaFormatters.formatQuantity(sub.acceptedQuantity ?: sub.submittedQuantity).replace(",", "")
                        acceptPrice = KenyaFormatters.formatQuantity(sub.acceptedUnitPriceKsh ?: sub.askingPriceKsh).replace(",", "")
                        targetAccept = sub
                    },
                    onRejectClick = {
                        rejectReason = sub.rejectionReason.orEmpty()
                        targetReject = sub
                    },
                    onPayClick = {
                        payAmount = KenyaFormatters.formatQuantity(sub.balanceOwedKsh).replace(",", "")
                        payRef = ""
                        targetPay = sub
                    },
                )
            }
        }
    }

    // Accept Submission Dialog
    val accepting = targetAccept
    if (accepting != null) {
        val qtyPreview = acceptQty.trim().toDoubleOrNull() ?: 0.0
        val pricePreview = acceptPrice.trim().toDoubleOrNull() ?: 0.0
        val owedPreview = (qtyPreview * pricePreview).coerceAtLeast(0.0)
        AlertDialog(
            onDismissRequest = { targetAccept = null },
            title = { Text(stringResource(R.string.admin_accept_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${accepting.farmerName} • ${accepting.productType} (Grade ${accepting.parsedGrade.label})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = acceptQty,
                        onValueChange = { acceptQty = it },
                        label = { Text("${stringResource(R.string.admin_accepted_qty_label)} (${accepting.unit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_accept_qty_input"),
                    )
                    OutlinedTextField(
                        value = acceptPrice,
                        onValueChange = { acceptPrice = it },
                        label = { Text(stringResource(R.string.admin_accepted_price_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_accept_price_input"),
                    )
                    Text(
                        text = "Amount owed to farmer: KSh ${KenyaFormatters.formatQuantity(owedPreview)}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAcceptSubmission(accepting, acceptQty, acceptPrice)
                        targetAccept = null
                    },
                    enabled = qtyPreview > 0.0 && pricePreview > 0.0 && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = FreshGreen),
                    modifier = Modifier.testTag("admin_confirm_accept_submission_button"),
                ) {
                    Text(stringResource(R.string.action_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { targetAccept = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Reject Submission Dialog
    val rejecting = targetReject
    if (rejecting != null) {
        AlertDialog(
            onDismissRequest = { targetReject = null },
            title = { Text(stringResource(R.string.admin_reject_submission_title)) },
            text = {
                OutlinedTextField(
                    value = rejectReason,
                    onValueChange = { rejectReason = it },
                    placeholder = { Text("Explain why this submission cannot be accepted.") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_reject_submission_reason_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRejectSubmission(rejecting.id, rejectReason)
                        targetReject = null
                    },
                    enabled = rejectReason.trim().length >= 3 && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BelowCostRed),
                    modifier = Modifier.testTag("admin_confirm_reject_submission_button"),
                ) {
                    Text(stringResource(R.string.admin_confirm_reject))
                }
            },
            dismissButton = {
                TextButton(onClick = { targetReject = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    // Record Payment Dialog
    val paying = targetPay
    if (paying != null) {
        val amountDouble = payAmount.trim().toDoubleOrNull() ?: 0.0
        val withinBalance = amountDouble > 0.0 && amountDouble <= paying.balanceOwedKsh + 0.01
        AlertDialog(
            onDismissRequest = { targetPay = null },
            title = { Text(stringResource(R.string.admin_record_payment_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${paying.farmerName} • Balance owed: KSh ${KenyaFormatters.formatQuantity(paying.balanceOwedKsh)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = payAmount,
                        onValueChange = { payAmount = it },
                        label = { Text(stringResource(R.string.admin_payment_amount_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = payAmount.isNotBlank() && !withinBalance,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_payment_amount_input"),
                    )
                    OutlinedTextField(
                        value = payRef,
                        onValueChange = { payRef = it },
                        label = { Text(stringResource(R.string.admin_payment_ref_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_payment_ref_input"),
                    )
                    HonestNoticeBox(
                        text = "Only record payments that have actually been confirmed by M-Pesa or bank transfer.",
                        isWarning = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecordPayment(paying, payAmount, payRef)
                        targetPay = null
                    },
                    enabled = withinBalance && payRef.trim().length >= 2 && !isBusy,
                    modifier = Modifier.testTag("admin_confirm_payment_button"),
                ) {
                    Text(stringResource(R.string.action_record_payment))
                }
            },
            dismissButton = {
                TextButton(onClick = { targetPay = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun AdminMoneyTile(label: String, amountKsh: Double, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = "KSh ${KenyaFormatters.formatQuantity(amountKsh)}",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun AdminSubmissionCard(
    submission: FarmerSubmissionDoc,
    isBusy: Boolean,
    onAcceptClick: () -> Unit,
    onRejectClick: () -> Unit,
    onPayClick: () -> Unit,
) {
    val (bg, border, fg, labelRes) = when (submission.parsedStatus) {
        ProduceSubmissionStatus.SUBMITTED -> QuadStyle(DemoAmberBg, DemoAmberBorder, DemoAmberText, R.string.submission_status_submitted)
        ProduceSubmissionStatus.ACCEPTED -> QuadStyle(FreshGreenContainer, FreshGreen, OnFreshGreenContainer, R.string.submission_status_accepted)
        ProduceSubmissionStatus.REJECTED -> QuadStyle(BelowCostBg, BelowCostRed, BelowCostRed, R.string.submission_status_rejected)
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_submission_card_${submission.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val subPhotoBytes = remember(submission.imageDataUrl) {
                    ImageCompressor.decodeJpegDataUrl(submission.imageDataUrl)
                }
                if (subPhotoBytes != null) {
                    AsyncImage(
                        model = subPhotoBytes,
                        contentDescription = submission.productType,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${submission.productType} • Grade ${submission.parsedGrade.label}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Farmer: ${submission.farmerName} • ${submission.county} • ${submission.harvestDateIso}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(color = bg, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, border)) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        color = fg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = "Asking: ${KenyaFormatters.formatQuantity(submission.submittedQuantity)} ${submission.unit} @ KSh ${KenyaFormatters.formatQuantity(submission.askingPriceKsh)}/${submission.unit}",
                style = MaterialTheme.typography.bodySmall,
            )

            if (submission.photoRefs.isNotEmpty()) {
                Text(
                    text = "Photos (${submission.photoRefs.size}): ${submission.photoRefs.joinToString(", ")} (${submission.photoStatus})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (submission.parsedStatus == ProduceSubmissionStatus.ACCEPTED) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Accepted: ${KenyaFormatters.formatQuantity(submission.acceptedQuantity ?: 0.0)} ${submission.unit} @ KSh ${KenyaFormatters.formatQuantity(submission.acceptedUnitPriceKsh ?: 0.0)}/${submission.unit}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Owed: KSh ${KenyaFormatters.formatQuantity(submission.owedAmountKsh)} | Paid: KSh ${KenyaFormatters.formatQuantity(submission.paidAmountKsh)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PaymentStatusBadge(submission.parsedPaymentStatus)
                }
                if (!submission.lastPaymentRef.isNullOrBlank()) {
                    Text(
                        text = "Last ref: ${submission.lastPaymentRef}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!submission.rejectionReason.isNullOrBlank()) {
                Text(
                    text = "Reason: ${submission.rejectionReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = BelowCostRed,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (submission.parsedStatus != ProduceSubmissionStatus.ACCEPTED) {
                    Button(
                        onClick = onAcceptClick,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = FreshGreen),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_accept_submission_${submission.id}"),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_accept))
                    }
                }
                if (submission.parsedStatus == ProduceSubmissionStatus.SUBMITTED) {
                    OutlinedButton(
                        onClick = onRejectClick,
                        enabled = !isBusy,
                        border = BorderStroke(1.dp, BelowCostRed),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = BelowCostRed),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_reject_submission_${submission.id}"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_reject))
                    }
                }
                if (submission.parsedStatus == ProduceSubmissionStatus.ACCEPTED && submission.balanceOwedKsh > 0.01) {
                    Button(
                        onClick = onPayClick,
                        enabled = !isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_record_payment_${submission.id}"),
                    ) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_record_payment))
                    }
                }
            }
        }
    }
}

private data class QuadStyle(
    val bg: androidx.compose.ui.graphics.Color,
    val border: androidx.compose.ui.graphics.Color,
    val fg: androidx.compose.ui.graphics.Color,
    val labelRes: Int,
)
