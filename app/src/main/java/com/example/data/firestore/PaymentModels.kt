package com.example.data.firestore

import androidx.annotation.Keep
import com.example.domain.payment.FISCAL_RETENTION_YEARS
import com.example.domain.payment.NOT_ETIMS_CREDIT_NOTE_LABEL
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PaymentPlan(val displayLabel: String, val shortDesc: String) {
    FULL("Full Payment", "Pay 100% upfront"),
    DEPOSIT("Deposit", "Pay a percentage now, balance later"),
    PAY_AFTER_DELIVERY("Pay After Delivery", "For admin-approved buyers only");

    companion object {
        fun safeParse(raw: String?): PaymentPlan =
            entries.firstOrNull { it.name == raw } ?: FULL
    }
}

enum class PaymentChannel(val displayLabel: String) {
    MPESA_PAYBILL("M-Pesa Paybill"),
    BANK_TRANSFER("Bank Transfer");

    companion object {
        fun safeParse(raw: String?): PaymentChannel =
            entries.firstOrNull { it.name == raw } ?: MPESA_PAYBILL
    }
}

enum class PaymentTxStatus(val displayLabel: String) {
    PENDING_SERVER_DISPATCH("Queued (Sandbox)"),
    AWAITING_CALLBACK("Awaiting M-Pesa PIN"),
    CONFIRMED("Confirmed"),
    FAILED("Failed"),
    DUPLICATE_IGNORED("Duplicate Ignored");

    companion object {
        fun safeParse(raw: String?): PaymentTxStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_SERVER_DISPATCH
    }
}

enum class EtimsStatus(val displayLabel: String) {
    NOT_CONFIGURED("Not Configured"),
    PENDING_SUBMISSION("Pending Submission"),
    SUBMITTED("Submitted"),
    FAILED("Failed");

    companion object {
        fun safeParse(raw: String?): EtimsStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_CONFIGURED
    }
}

@Keep
@IgnoreExtraProperties
data class CompanyPaymentConfigDoc(
    @DocumentId val id: String = "company",
    val paybillNumber: String = "174379",
    val paybillAccountName: String = "AgriConnect Kenya Ltd",
    val bankName: String = "Configure Bank Name",
    val bankAccountName: String = "AgriConnect Kenya Ltd",
    val bankAccountNumber: String = "0000000000",
    val bankBranch: String = "Nairobi",
    val defaultDepositPercent: Double = 30.0,
    val darajaSandboxMode: Boolean = true,
    val etimsEnabled: Boolean = false,
    val bankWebhookProvider: String = "UNCONFIGURED",
    val bankWebhookEnabled: Boolean = false,
    val updatedByAdminUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PaymentTransactionDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val channel: String = PaymentChannel.MPESA_PAYBILL.name,
    val amountKsh: Long = 0L,
    val accountReference: String = "",
    val phoneE164: String? = null,
    val status: String = PaymentTxStatus.PENDING_SERVER_DISPATCH.name,
    val isSandbox: Boolean = true,
    val providerReference: String? = null,
    val receiptNumber: String? = null,
    val checkoutRequestId: String? = null,
    val resultCode: Int? = null,
    val failureReason: String? = null,
    val recordedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedChannel: PaymentChannel get() = PaymentChannel.safeParse(channel)
    val parsedStatus: PaymentTxStatus get() = PaymentTxStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class FiscalInvoiceDoc(
    @DocumentId val id: String = "",
    val invoiceNumber: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val items: List<OrderItemDoc> = emptyList(),
    val totalKsh: Long = 0L,
    val paidAtIssueKsh: Long = 0L,
    val balanceAtIssueKsh: Long = 0L,
    val etimsStatus: String = EtimsStatus.NOT_CONFIGURED.name,
    val etimsNotice: String = NOT_ETIMS_INVOICE_LABEL,
    val issuedByAdminUid: String = "",
    val immutable: Boolean = true,
    val retentionYears: Int = FISCAL_RETENTION_YEARS,
    val issuedAtMillis: Long = 0L,
    val retentionUntilMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedEtimsStatus: EtimsStatus get() = EtimsStatus.safeParse(etimsStatus)
}

@Keep
@IgnoreExtraProperties
data class PaymentReceiptDoc(
    @DocumentId val id: String = "",
    val receiptNumber: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val channel: String = PaymentChannel.MPESA_PAYBILL.name,
    val paymentReference: String = "",
    val amountKsh: Long = 0L,
    val totalOrderKsh: Long = 0L,
    val cumulativePaidKsh: Long = 0L,
    val balanceRemainingKsh: Long = 0L,
    val paymentStatusAfter: String = "PARTIAL",
    val issuedByUid: String = "",
    val isSandbox: Boolean = true,
    val immutable: Boolean = true,
    val retentionYears: Int = FISCAL_RETENTION_YEARS,
    val issuedAtMillis: Long = 0L,
    val retentionUntilMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedChannel: PaymentChannel get() = PaymentChannel.safeParse(channel)
}

@Keep
@IgnoreExtraProperties
data class CreditNoteDoc(
    @DocumentId val id: String = "",
    val creditNoteNumber: String = "",
    val invoiceNumber: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val amountKsh: Long = 0L,
    val reason: String = "",
    val etimsNotice: String = NOT_ETIMS_CREDIT_NOTE_LABEL,
    val issuedByAdminUid: String = "",
    val immutable: Boolean = true,
    val retentionYears: Int = FISCAL_RETENTION_YEARS,
    val issuedAtMillis: Long = 0L,
    val retentionUntilMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

fun buildInvoiceNumber(orderId: String): String =
    "INV-${orderId.replace(Regex("[^a-zA-Z0-9\\-]"), "")}"

fun buildReceiptNumber(paymentRef: String): String {
    val clean = paymentRef.replace(Regex("[^a-zA-Z0-9]"), "").uppercase().take(16)
    return "RCT-$clean"
}

fun buildCreditNoteNumber(orderId: String, existingCount: Int): String =
    "CN-${orderId.replace(Regex("[^a-zA-Z0-9\\-]"), "")}-${existingCount + 1}"

enum class BankWebhookStatus(val displayLabel: String) {
    MATCHED("Auto-Matched"),
    UNMATCHED("Unmatched — Needs Review"),
    DUPLICATE_IGNORED("Duplicate Ignored");

    companion object {
        fun safeParse(raw: String?): BankWebhookStatus =
            entries.firstOrNull { it.name == raw } ?: UNMATCHED
    }
}

@Keep
@IgnoreExtraProperties
data class BankWebhookEventDoc(
    @DocumentId val id: String = "",
    val provider: String = "",
    val bankName: String = "",
    val transactionRef: String = "",
    val amountKsh: Long = 0L,
    val accountReference: String = "",
    val narration: String = "",
    val payerName: String = "",
    val payerAccountMasked: String = "",
    val status: String = BankWebhookStatus.UNMATCHED.name,
    val matchedOrderId: String? = null,
    val receiptNumber: String? = null,
    val receivedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: BankWebhookStatus get() = BankWebhookStatus.safeParse(status)
}

