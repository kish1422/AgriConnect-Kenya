package com.example.data.firestore

import androidx.annotation.Keep
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.model.PublicProductListing
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProduceSubmissionStatus {
    SUBMITTED,
    ACCEPTED,
    REJECTED;

    companion object {
        fun safeParse(raw: String?): ProduceSubmissionStatus =
            entries.firstOrNull { it.name == raw } ?: SUBMITTED
    }
}

enum class FarmerPaymentStatus {
    UNPAID,
    PARTIAL,
    PAID;

    companion object {
        fun safeParse(raw: String?): FarmerPaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

@Keep
@IgnoreExtraProperties
data class FarmerSubmissionDoc(
    @DocumentId val id: String = "",
    val farmerUid: String = "",
    val farmerName: String = "",
    val productType: String = "",
    val category: String = ProduceCategory.VEGETABLES.name,
    val grade: String = ProduceGrade.A.name,
    val unit: String = "kg",
    val submittedQuantity: Double = 0.0,
    val askingPriceKsh: Double = 0.0,
    val county: String = "",
    val harvestDateIso: String = "",
    val photoRefs: List<String> = emptyList(),
    val photoStatus: String = DocumentUploadStatus.NOT_UPLOADED.name,
    val imageDataUrl: String? = null,
    val status: String = ProduceSubmissionStatus.SUBMITTED.name,
    val acceptedQuantity: Double? = null,
    val acceptedUnitPriceKsh: Double? = null,
    val owedAmountKsh: Double = 0.0,
    val paidAmountKsh: Double = 0.0,
    val paymentStatus: String = FarmerPaymentStatus.UNPAID.name,
    val lastPaymentRef: String? = null,
    val rejectionReason: String? = null,
    val batchId: String? = null,
    val reviewedByAdminUid: String? = null,
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: ProduceCategory
        get() = ProduceCategory.entries.firstOrNull { it.name == category } ?: ProduceCategory.VEGETABLES
    val parsedGrade: ProduceGrade
        get() = ProduceGrade.entries.firstOrNull { it.name == grade } ?: ProduceGrade.STANDARD
    val parsedStatus: ProduceSubmissionStatus
        get() = ProduceSubmissionStatus.safeParse(status)
    val parsedPaymentStatus: FarmerPaymentStatus
        get() = FarmerPaymentStatus.safeParse(paymentStatus)
    val balanceOwedKsh: Double
        get() = (owedAmountKsh - paidAmountKsh).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class BatchContributionDoc(
    val submissionId: String = "",
    val farmerUid: String = "",
    val farmerName: String = "",
    val quantity: Double = 0.0,
    val unitPriceKsh: Double = 0.0,
)

@Keep
@IgnoreExtraProperties
data class AdminBatchDoc(
    @DocumentId val id: String = "",
    val batchKey: String = "",
    val productType: String = "",
    val category: String = ProduceCategory.VEGETABLES.name,
    val grade: String = ProduceGrade.A.name,
    val unit: String = "kg",
    val contributions: List<BatchContributionDoc> = emptyList(),
    val transportKsh: Double = 0.0,
    val labourKsh: Double = 0.0,
    val packagingKsh: Double = 0.0,
    val storageKsh: Double = 0.0,
    val paymentChargesKsh: Double = 0.0,
    val otherKsh: Double = 0.0,
    val otherDescription: String? = null,
    val spoilagePercent: Double = 0.0,
    val targetMarginPercent: Double = 20.0,
    val totalQuantity: Double = 0.0,
    val sellableQuantity: Double = 0.0,
    val totalCostKsh: Double = 0.0,
    val landedCostPerUnitKsh: Double = 0.0,
    val suggestedPriceKsh: Double = 0.0,
    val approvedPriceKsh: Double = 0.0,
    val estimatedRevenueKsh: Double = 0.0,
    val estimatedProfitKsh: Double = 0.0,
    val published: Boolean = false,
    val updatedByAdminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: ProduceCategory
        get() = ProduceCategory.entries.firstOrNull { it.name == category } ?: ProduceCategory.VEGETABLES
    val parsedGrade: ProduceGrade
        get() = ProduceGrade.entries.firstOrNull { it.name == grade } ?: ProduceGrade.STANDARD
}

/**
 * Public catalog document. For direct farmer listings, only public farm provenance
 * (farmName, farmerCounty, farmerCoversDelivery) is stored — NEVER phone, email, ID, or farm-gate cost.
 */
@Keep
@IgnoreExtraProperties
data class PublicCatalogDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = ProduceCategory.VEGETABLES.name,
    val grade: String = ProduceGrade.A.name,
    val unit: String = "kg",
    val approvedPriceKsh: Long = 0L,
    val availableQuantity: Double = 0.0,
    val initialQuantity: Double = 0.0,
    val shortDescription: String = "",
    val imageDataUrl: String? = null,
    val farmerUid: String? = null,
    val farmName: String? = null,
    val farmerCounty: String? = null,
    val farmerCoversDelivery: Boolean = false,
    val deliveryScope: String = "COUNTRYWIDE",
    val deliveryDestinations: String? = null,
    val pickupOutletId: String? = null,
    val pickupOutletName: String? = null,
    val pickupOutletCounty: String? = null,
    val pickupOutletAddress: String? = null,
    val verificationStatus: String = "VERIFIED",
    val farmerListing: Boolean = false,
    val active: Boolean = false,
    @ServerTimestamp val publishedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toPublicListing(): PublicProductListing {
        val cat = ProduceCategory.entries.firstOrNull { it.name == category } ?: ProduceCategory.VEGETABLES
        val gr = ProduceGrade.entries.firstOrNull { it.name == grade } ?: ProduceGrade.STANDARD
        return PublicProductListing(
            id = id,
            name = name,
            category = cat,
            grade = gr,
            unit = unit,
            approvedPriceKsh = approvedPriceKsh.toInt(),
            availableQuantity = availableQuantity,
            initialQuantity = if (initialQuantity > 0.0) initialQuantity else availableQuantity,
            isDemo = false,
            imageResId = when (cat) {
                ProduceCategory.VEGETABLES -> com.example.R.drawable.img_produce_veg
                ProduceCategory.FRUITS -> com.example.R.drawable.img_produce_fruit
                ProduceCategory.CEREALS_AND_GRAINS,
                ProduceCategory.SEEDS_AND_SEEDLINGS -> com.example.R.drawable.img_produce_grain
                else -> com.example.R.drawable.img_hero_harvest
            },
            imageDataUrl = imageDataUrl,
            shortDescription = shortDescription,
            farmerUid = farmerUid,
            farmName = farmName,
            farmerCounty = farmerCounty,
            farmerCoversDelivery = farmerCoversDelivery,
            deliveryScope = deliveryScope,
            deliveryDestinations = deliveryDestinations,
            pickupOutletId = pickupOutletId,
            pickupOutletName = pickupOutletName,
            pickupOutletCounty = pickupOutletCounty,
            pickupOutletAddress = pickupOutletAddress,
            verificationStatus = verificationStatus,
            farmerListing = farmerListing,
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AdminSettingsDoc(
    @DocumentId val id: String = "",
    val defaultTargetMarginPercent: Double = 20.0,
    val updatedByAdminUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun buildBatchKey(productType: String, grade: ProduceGrade, unit: String): String {
    val cleanProduct = productType.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    val cleanUnit = unit.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
    return "${cleanProduct}__${grade.name.lowercase()}__${cleanUnit}"
}

fun buildBatchDocId(batchKey: String): String =
    batchKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
