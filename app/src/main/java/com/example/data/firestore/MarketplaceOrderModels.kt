package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AllocationStatus(val displayLabel: String) {
    PENDING_ACCEPTANCE("Awaiting Farmer"),
    ACCEPTED("Accepted"),
    REFUSED("Refused by Farmer"),
    BUYER_CANCELLED("Cancelled by Buyer"),
    COMPLETED("Completed");

    companion object {
        fun safeParse(raw: String?): AllocationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_ACCEPTANCE
    }
}

enum class PaymentClaimChannel(val displayLabel: String) {
    MPESA_PAYBILL("M-Pesa Paybill"),
    MPESA_FORWARDED_SMS("Forwarded M-Pesa SMS"),
    COMPANY_CHEQUE("Company Cheque"),
    BANK_TRANSFER("Bank Transfer");

    companion object {
        fun safeParse(raw: String?): PaymentClaimChannel =
            entries.firstOrNull { it.name == raw } ?: MPESA_FORWARDED_SMS
    }
}

enum class PaymentClaimStatus(val displayLabel: String) {
    PENDING_REVIEW("Pending Review"),
    CONFIRMED("Confirmed"),
    REJECTED("Rejected");

    companion object {
        fun safeParse(raw: String?): PaymentClaimStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_REVIEW
    }
}

@Keep
@IgnoreExtraProperties
data class FarmerOrderAllocationDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val farmerUid: String = "",
    val farmName: String = "",
    val originCounty: String = "",
    val deliveryCounty: String = "",
    val deliveryMethod: String = DeliveryMethod.DELIVERY.name,
    val distanceKm: Double = 0.0,
    val totalWeightKg: Double = 0.0,
    val items: List<OrderItemDoc> = emptyList(),
    val grossAmountKsh: Long = 0L,
    val farmerCoversDelivery: Boolean = false,
    val deliveryFeeKsh: Long = 0L,
    val commissionRatePercent: Double = 5.0,
    val commissionAmountKsh: Long = 0L,
    val netFarmerPayoutKsh: Long = 0L,
    val status: String = AllocationStatus.PENDING_ACCEPTANCE.name,
    val refusalReason: String? = null,
    val respondedAtMillis: Long? = null,
    val invoiceIssued: Boolean = false,
    val payoutStatus: String = "UNPAID",
    val payoutRef: String? = null,
    val payoutMethod: String? = null,
    val payoutNote: String? = null,
    val autoPayoutQueuedAtMillis: Long? = null,
    val taxNote: String = "Each farmer is responsible for filing their own tax returns.",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: AllocationStatus
        get() = AllocationStatus.safeParse(status)
    val isPaidOut: Boolean
        get() = payoutStatus == "PAID"
    val isAutoPayoutQueued: Boolean
        get() = payoutStatus == "AUTO_PAYOUT_QUEUED"
}

@Keep
@IgnoreExtraProperties
data class PaymentClaimDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val channel: String = PaymentClaimChannel.MPESA_FORWARDED_SMS.name,
    val amountKsh: Long = 0L,
    val mpesaMessage: String? = null,
    val extractedCode: String? = null,
    val chequeNumber: String? = null,
    val bankName: String? = null,
    val bankAccountNumber: String? = null,
    val bankBranch: String? = null,
    val status: String = PaymentClaimStatus.PENDING_REVIEW.name,
    val reviewedByUid: String? = null,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedChannel: PaymentClaimChannel
        get() = PaymentClaimChannel.safeParse(channel)
    val parsedStatus: PaymentClaimStatus
        get() = PaymentClaimStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class NotificationOutboxDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val recipientUid: String = "",
    val recipientRole: String = "FARMER",
    val channel: String = "EMAIL",
    val subject: String = "",
    val body: String = "",
    val status: String = "QUEUED",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DeliveryBreakdownDoc(
    val farmerUid: String = "",
    val farmName: String = "",
    val originCounty: String = "",
    val distanceKm: Double = 0.0,
    val totalWeightKg: Double = 0.0,
    val bulkDiscountPercent: Int = 0,
    val farmerCoversDelivery: Boolean = false,
    val deliveryFeeKsh: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class ChequeBankDetailsDoc(
    val bankName: String = "",
    val accountName: String = "",
    val accountNumber: String = "",
    val branch: String = "",
)

/** Extracts standard 10-character M-Pesa confirmation codes (e.g. QJK8X4P2AB / SGH3K9L1MN). */
fun extractMpesaCodeFromMessage(raw: String): String? {
    val upper = raw.uppercase()
    val regex = Regex("""\b([A-Z0-9]{10})\b""")
    return regex.findAll(upper)
        .map { it.groupValues[1] }
        .firstOrNull { token -> token.any(Char::isDigit) && token.any(Char::isLetter) }
}
