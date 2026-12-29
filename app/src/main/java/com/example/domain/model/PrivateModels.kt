package com.example.domain.model

import java.math.BigDecimal

/**
 * Private records stored in separate Firestore collections in Stage 2.
 * Farmers and buyers must NEVER read each other's documents.
 */

// Collection: farmer_profiles/{farmerUid} (readable by owner + admin only)
data class FarmerProfile(
    val uid: String,
    val fullName: String,
    val phoneE164: String,
    val email: String,
    val county: String,
    val farmDescription: String,
    val idDocumentStoragePath: String?,
    val verificationStatus: FarmerVerificationStatus = FarmerVerificationStatus.PENDING_REVIEW,
)

// Collection: farmer_submissions/{submissionId} (readable by farmerUid owner + admin only)
data class FarmerSubmission(
    val id: String,
    val farmerUid: String,
    val productType: String,
    val category: ProduceCategory,
    val grade: ProduceGrade,
    val unit: String,
    val submittedQuantity: Double,
    val askingPriceKsh: BigDecimal,
    val county: String,
    val harvestDateIso: String,
    val photoStoragePaths: List<String> = emptyList(),
    val status: SubmissionStatus = SubmissionStatus.SUBMITTED,
    val acceptedQuantity: Double? = null,
    val acceptedUnitPriceKsh: BigDecimal? = null,
    val paidAmountKsh: BigDecimal = BigDecimal.ZERO,
)

// Collection: admin_batches/{batchId} (ADMIN ONLY — strictly forbidden for farmers & buyers)
data class BatchContribution(
    val submissionId: String,
    val farmerUid: String,
    val quantity: BigDecimal,
    val unitPriceKsh: BigDecimal,
)

data class BatchExpenses(
    val transportKsh: BigDecimal = BigDecimal.ZERO,
    val labourKsh: BigDecimal = BigDecimal.ZERO,
    val packagingKsh: BigDecimal = BigDecimal.ZERO,
    val storageKsh: BigDecimal = BigDecimal.ZERO,
    val paymentChargesKsh: BigDecimal = BigDecimal.ZERO,
    val otherKsh: BigDecimal = BigDecimal.ZERO,
    val otherDescription: String = "",
) {
    val totalKsh: BigDecimal
        get() = transportKsh +
            labourKsh +
            packagingKsh +
            storageKsh +
            paymentChargesKsh +
            otherKsh
}

data class AggregatedBatch(
    val id: String,
    val productType: String,
    val category: ProduceCategory,
    val grade: ProduceGrade,
    val unit: String,
    val contributions: List<BatchContribution>,
    val expenses: BatchExpenses,
    val spoilagePercent: BigDecimal,
    val targetMarginPercent: BigDecimal,
    val adminApprovedPriceKsh: BigDecimal? = null,
    val isPublished: Boolean = false,
)

// Collection: buyer_profiles/{buyerUid} (owner + admin only)
data class BuyerProfile(
    val uid: String,
    val displayName: String,
    val buyerType: BuyerType,
    val phoneE164: String,
    val email: String,
    val county: String,
)

// Collection: buyer_orders/{orderId} (buyerUid owner + admin only; NEVER visible to farmers)
data class BuyerOrder(
    val id: String,
    val buyerUid: String,
    val listingId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitPriceKsh: Int,
    val totalKsh: BigDecimal,
    val paymentStatus: OrderPaymentStatus = OrderPaymentStatus.UNPAID,
    val paymentReference: String? = null,
)
