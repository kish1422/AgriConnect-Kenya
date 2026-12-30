package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.FirestoreCollections
import com.example.domain.model.BatchContribution
import com.example.domain.model.BatchExpenses
import com.example.domain.model.ProduceCategory
import com.example.domain.model.ProduceGrade
import com.example.domain.model.PublicProductListing
import com.example.domain.pricing.BatchPricingBreakdown
import com.example.domain.pricing.PricingEngine
import com.example.domain.util.ImageCompressor
import com.example.domain.util.KenyaFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.math.BigDecimal
import java.math.RoundingMode

class TradeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in or create an account first.")

    // Farmer: strictly filtered by own farmerUid (matches firestore.rules allow list!)
    fun observeMySubmissions(farmerUid: String): Flow<List<FarmerSubmissionDoc>> =
        db.collection(FirestoreCollections.FARMER_SUBMISSIONS)
            .whereEqualTo("farmerUid", farmerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerSubmissionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    // Admin only
    fun observeAllSubmissionsForAdmin(): Flow<List<FarmerSubmissionDoc>> =
        db.collection(FirestoreCollections.FARMER_SUBMISSIONS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerSubmissionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<FarmerSubmissionDoc> {
                            when (it.parsedStatus) {
                                ProduceSubmissionStatus.SUBMITTED -> 0
                                ProduceSubmissionStatus.ACCEPTED -> 1
                                ProduceSubmissionStatus.REJECTED -> 2
                            }
                        }.thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
            }

    // Admin only
    fun observeAdminBatches(): Flow<List<AdminBatchDoc>> =
        db.collection(FirestoreCollections.ADMIN_BATCHES)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(AdminBatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    // Admin only
    fun observeTargetMarginSetting(): Flow<Double> =
        db.collection(FirestoreCollections.ADMIN_SETTINGS).document("pricing")
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.getDouble("defaultTargetMarginPercent") ?: 20.0
                } else {
                    20.0
                }
            }

    // Public read-only (ZERO farmer data ever written here)
    fun observeLivePublicCatalog(): Flow<List<PublicProductListing>> =
        db.collection(FirestoreCollections.PUBLIC_CATALOG)
            .whereEqualTo("active", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PublicCatalogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .map { it.toPublicListing() }
            }

    // Admin & STOCK_AND_PRICING staff: observe ALL catalog items (active & paused) for easy CRUD
    fun observeAllCatalogForAdmin(): Flow<List<PublicCatalogDoc>> =
        db.collection(FirestoreCollections.PUBLIC_CATALOG)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PublicCatalogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }

    suspend fun submitProduce(
        farmerName: String,
        productType: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        submittedQuantity: Double,
        askingPriceKsh: Double,
        county: String,
        harvestDateIso: String,
        photoRefs: List<String>,
        imageDataUrl: String? = null,
    ): Result<Unit> {
        val path = FirestoreCollections.FARMER_SUBMISSIONS
        return try {
            val uid = requireUserId()
            val cleanProduct = productType.trim()
            require(cleanProduct.length in 2..80) { "Produce name must be 2–80 characters." }
            val cleanUnit = unit.trim()
            require(cleanUnit.length in 1..40) { "Unit is required (e.g. kg, 90 kg bag)." }
            require(submittedQuantity > 0.0 && submittedQuantity <= 1_000_000.0) { "Enter a valid quantity > 0." }
            require(askingPriceKsh > 0.0 && askingPriceKsh <= 1_000_000.0) { "Enter a valid asking price in KSh > 0." }
            require(county in KenyaFormatters.kenyanCounties) { "Select a valid Kenyan county." }
            require(harvestDateIso.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) {
                "Use YYYY-MM-DD for harvest date (e.g. 2026-12-27)."
            }
            val safeImageUrl = ImageCompressor.sanitizeJpegDataUrl(imageDataUrl)
            val cleanPhotos = photoRefs.map { it.trim().take(200) }.filter { it.isNotBlank() }.take(8)
            val photoStatus = when {
                safeImageUrl != null -> DocumentUploadStatus.UPLOADED.name
                cleanPhotos.isNotEmpty() -> DocumentUploadStatus.PENDING_STORAGE_SETUP.name
                else -> DocumentUploadStatus.NOT_UPLOADED.name
            }

            val docRef = db.collection(FirestoreCollections.FARMER_SUBMISSIONS).document()
            val payload = mutableMapOf<String, Any?>(
                "farmerUid" to uid,
                "farmerName" to farmerName.trim().take(100).ifBlank { "Verified Farmer" },
                "productType" to cleanProduct,
                "category" to category.name,
                "grade" to grade.name,
                "unit" to cleanUnit,
                "submittedQuantity" to submittedQuantity,
                "askingPriceKsh" to askingPriceKsh,
                "county" to county,
                "harvestDateIso" to harvestDateIso,
                "photoRefs" to cleanPhotos,
                "photoStatus" to photoStatus,
                "status" to ProduceSubmissionStatus.SUBMITTED.name,
                "owedAmountKsh" to 0.0,
                "paidAmountKsh" to 0.0,
                "paymentStatus" to FarmerPaymentStatus.UNPAID.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (safeImageUrl != null) {
                payload["imageDataUrl"] = safeImageUrl
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptSubmission(
        submission: FarmerSubmissionDoc,
        acceptedQuantity: Double,
        acceptedUnitPriceKsh: Double,
    ): Result<Unit> {
        val path = "${FirestoreCollections.FARMER_SUBMISSIONS}/${submission.id}"
        return try {
            val adminUid = requireUserId()
            require(submission.id.isNotBlank()) { "Submission ID is missing." }
            require(acceptedQuantity > 0.0 && acceptedQuantity <= 1_000_000.0) { "Enter accepted quantity > 0." }
            require(acceptedUnitPriceKsh > 0.0 && acceptedUnitPriceKsh <= 1_000_000.0) { "Enter accepted unit price > 0." }

            val owed = BigDecimal.valueOf(acceptedQuantity)
                .multiply(BigDecimal.valueOf(acceptedUnitPriceKsh))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
            val paid = submission.paidAmountKsh.coerceAtMost(owed)
            val paymentStatus = when {
                paid <= 0.0 -> FarmerPaymentStatus.UNPAID
                paid + 0.009 >= owed -> FarmerPaymentStatus.PAID
                else -> FarmerPaymentStatus.PARTIAL
            }

            db.collection(FirestoreCollections.FARMER_SUBMISSIONS).document(submission.id)
                .update(
                    mapOf(
                        "status" to ProduceSubmissionStatus.ACCEPTED.name,
                        "acceptedQuantity" to acceptedQuantity,
                        "acceptedUnitPriceKsh" to acceptedUnitPriceKsh,
                        "owedAmountKsh" to owed,
                        "paidAmountKsh" to paid,
                        "paymentStatus" to paymentStatus.name,
                        "rejectionReason" to null,
                        "reviewedByAdminUid" to adminUid,
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rejectSubmission(
        submissionId: String,
        reason: String,
    ): Result<Unit> {
        val path = "${FirestoreCollections.FARMER_SUBMISSIONS}/$submissionId"
        return try {
            val adminUid = requireUserId()
            val cleanReason = reason.trim().take(500)
            require(cleanReason.length >= 3) { "Enter a clear reason for rejecting this submission." }

            db.collection(FirestoreCollections.FARMER_SUBMISSIONS).document(submissionId)
                .update(
                    mapOf(
                        "status" to ProduceSubmissionStatus.REJECTED.name,
                        "rejectionReason" to cleanReason,
                        "owedAmountKsh" to 0.0,
                        "paidAmountKsh" to 0.0,
                        "paymentStatus" to FarmerPaymentStatus.UNPAID.name,
                        "reviewedByAdminUid" to adminUid,
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordFarmerPayment(
        submission: FarmerSubmissionDoc,
        paymentAmountKsh: Double,
        paymentReference: String,
    ): Result<Unit> {
        val path = "${FirestoreCollections.FARMER_SUBMISSIONS}/${submission.id}"
        return try {
            requireUserId()
            require(submission.parsedStatus == ProduceSubmissionStatus.ACCEPTED) {
                "Only accepted submissions can be paid."
            }
            require(paymentAmountKsh > 0.0) { "Enter a payment amount greater than 0." }
            val newPaid = BigDecimal.valueOf(submission.paidAmountKsh)
                .add(BigDecimal.valueOf(paymentAmountKsh))
                .setScale(2, RoundingMode.HALF_UP)
                .toDouble()
            require(newPaid <= submission.owedAmountKsh + 0.009) {
                "Payment exceeds remaining balance owed (KSh ${KenyaFormatters.formatQuantity(submission.balanceOwedKsh)})."
            }
            val safePaid = newPaid.coerceAtMost(submission.owedAmountKsh)
            val status = if (safePaid + 0.009 >= submission.owedAmountKsh) {
                FarmerPaymentStatus.PAID
            } else {
                FarmerPaymentStatus.PARTIAL
            }
            val cleanRef = paymentReference.trim().take(120)
            require(cleanRef.length >= 2) { "Enter an M-Pesa or bank payment reference." }

            db.collection(FirestoreCollections.FARMER_SUBMISSIONS).document(submission.id)
                .update(
                    mapOf(
                        "paidAmountKsh" to safePaid,
                        "paymentStatus" to status.name,
                        "lastPaymentRef" to cleanRef,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveDefaultTargetMargin(marginPercent: Double): Result<Unit> {
        val path = "${FirestoreCollections.ADMIN_SETTINGS}/pricing"
        return try {
            val adminUid = requireUserId()
            require(marginPercent >= 0.0 && marginPercent < 100.0) {
                "Target margin must be between 0 and 99.9%."
            }
            db.collection(FirestoreCollections.ADMIN_SETTINGS).document("pricing")
                .set(
                    mapOf(
                        "defaultTargetMarginPercent" to marginPercent,
                        "updatedByAdminUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Saves aggregated batch + expenses privately to admin_batches.
     * ONLY writes to public_catalog when [publishToCatalog] is explicitly true.
     * Public listing strips ALL farmer names, UIDs, counties, phones, and farm-gate prices.
     */
    suspend fun saveBatchPricing(
        existingBatch: AdminBatchDoc?,
        productType: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        contributions: List<BatchContributionDoc>,
        expenses: BatchExpenses,
        spoilagePercent: Double,
        targetMarginPercent: Double,
        approvedPriceKsh: Int,
        breakdown: BatchPricingBreakdown,
        publishToCatalog: Boolean,
        publicDescription: String,
    ): Result<Unit> {
        val batchKey = buildBatchKey(productType, grade, unit)
        val batchId = existingBatch?.id?.takeIf { it.isNotBlank() } ?: buildBatchDocId(batchKey)
        val batchPath = "${FirestoreCollections.ADMIN_BATCHES}/$batchId"
        return try {
            val adminUid = requireUserId()
            require(contributions.isNotEmpty()) { "Add at least one accepted submission." }
            require(approvedPriceKsh > 0) { "Approved selling price must be greater than KSh 0." }

            val contribMaps = contributions.map { entry ->
                mapOf(
                    "submissionId" to entry.submissionId,
                    "farmerUid" to entry.farmerUid,
                    "farmerName" to entry.farmerName,
                    "quantity" to entry.quantity,
                    "unitPriceKsh" to entry.unitPriceKsh,
                )
            }

            val batchRef = db.collection(FirestoreCollections.ADMIN_BATCHES).document(batchId)
            if (existingBatch == null) {
                val createMap = mapOf(
                    "batchKey" to batchKey,
                    "productType" to productType.trim(),
                    "category" to category.name,
                    "grade" to grade.name,
                    "unit" to unit.trim(),
                    "contributions" to contribMaps,
                    "transportKsh" to expenses.transportKsh.toDouble(),
                    "labourKsh" to expenses.labourKsh.toDouble(),
                    "packagingKsh" to expenses.packagingKsh.toDouble(),
                    "storageKsh" to expenses.storageKsh.toDouble(),
                    "paymentChargesKsh" to expenses.paymentChargesKsh.toDouble(),
                    "otherKsh" to expenses.otherKsh.toDouble(),
                    "otherDescription" to expenses.otherDescription.trim().take(300),
                    "spoilagePercent" to spoilagePercent,
                    "targetMarginPercent" to targetMarginPercent,
                    "totalQuantity" to breakdown.totalQuantity.toDouble(),
                    "sellableQuantity" to breakdown.sellableQuantity.toDouble(),
                    "totalCostKsh" to breakdown.totalCostKsh.toDouble(),
                    "landedCostPerUnitKsh" to breakdown.landedCostPerUnitDisplay.toDouble(),
                    "suggestedPriceKsh" to breakdown.suggestedPriceKsh.toDouble(),
                    "approvedPriceKsh" to approvedPriceKsh.toDouble(),
                    "estimatedRevenueKsh" to breakdown.estimatedRevenueKsh.toDouble(),
                    "estimatedProfitKsh" to breakdown.estimatedProfitKsh.toDouble(),
                    "published" to publishToCatalog,
                    "updatedByAdminUid" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batchRef.set(createMap).await()
            } else {
                val updateMap = mapOf(
                    "contributions" to contribMaps,
                    "transportKsh" to expenses.transportKsh.toDouble(),
                    "labourKsh" to expenses.labourKsh.toDouble(),
                    "packagingKsh" to expenses.packagingKsh.toDouble(),
                    "storageKsh" to expenses.storageKsh.toDouble(),
                    "paymentChargesKsh" to expenses.paymentChargesKsh.toDouble(),
                    "otherKsh" to expenses.otherKsh.toDouble(),
                    "otherDescription" to expenses.otherDescription.trim().take(300),
                    "spoilagePercent" to spoilagePercent,
                    "targetMarginPercent" to targetMarginPercent,
                    "totalQuantity" to breakdown.totalQuantity.toDouble(),
                    "sellableQuantity" to breakdown.sellableQuantity.toDouble(),
                    "totalCostKsh" to breakdown.totalCostKsh.toDouble(),
                    "landedCostPerUnitKsh" to breakdown.landedCostPerUnitDisplay.toDouble(),
                    "suggestedPriceKsh" to breakdown.suggestedPriceKsh.toDouble(),
                    "approvedPriceKsh" to approvedPriceKsh.toDouble(),
                    "estimatedRevenueKsh" to breakdown.estimatedRevenueKsh.toDouble(),
                    "estimatedProfitKsh" to breakdown.estimatedProfitKsh.toDouble(),
                    "published" to publishToCatalog,
                    "updatedByAdminUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                batchRef.update(updateMap).await()
            }

            // Link accepted submissions to this batch (skip synthetic test-case IDs)
            contributions
                .map { it.submissionId }
                .filter { it.isNotBlank() && !it.startsWith("test_") }
                .forEach { subId ->
                    db.collection(FirestoreCollections.FARMER_SUBMISSIONS).document(subId)
                        .update(mapOf("batchId" to batchId, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }

            // Privacy-scrubbed public catalog write ONLY when admin explicitly publishes
            if (publishToCatalog) {
                val cleanDesc = publicDescription.trim().take(400).ifBlank {
                    "Quality-graded Grade ${grade.label} ${productType.trim()} supplied directly by AgriConnect Kenya."
                }
                val publicPayload = mapOf(
                    "name" to productType.trim().take(80),
                    "category" to category.name,
                    "grade" to grade.name,
                    "unit" to unit.trim().take(40),
                    "approvedPriceKsh" to approvedPriceKsh.toLong(),
                    "shortDescription" to cleanDesc,
                    "active" to true,
                    "publishedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                db.collection(FirestoreCollections.PUBLIC_CATALOG).document(batchId)
                    .set(publicPayload)
                    .await()
            } else if (existingBatch?.published == true) {
                db.collection(FirestoreCollections.PUBLIC_CATALOG).document(batchId)
                    .update(
                        mapOf(
                            "active" to false,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    .await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, batchPath)
            Result.failure(e)
        }
    }

    /**
     * Direct Admin / STOCK_AND_PRICING staff product manager CRUD.
     * Saves all expenses occurred, spoilage, margin, and recommended selling price privately in
     * `admin_batches/{listingId}` and writes the clean buyer-facing listing to `public_catalog/{listingId}`.
     */
    suspend fun upsertManagedProduct(
        existingListingId: String?,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        stockQuantity: Double,
        buyingUnitCostKsh: Double,
        expenses: BatchExpenses,
        spoilagePercent: Double,
        targetMarginPercent: Double,
        finalSellingPriceKsh: Int,
        shortDescription: String,
        active: Boolean,
        imageDataUrl: String? = null,
    ): Result<String> {
        val cleanName = name.trim()
        val cleanUnit = unit.trim()
        val batchKey = buildBatchKey(cleanName, grade, cleanUnit)
        val listingId = existingListingId?.trim()?.takeIf { it.isNotBlank() }
            ?: "prod-${buildBatchDocId(batchKey).take(48)}-${System.currentTimeMillis() % 10000}"
        val catalogPath = "${FirestoreCollections.PUBLIC_CATALOG}/$listingId"
        return try {
            val adminUid = requireUserId()
            require(cleanName.length in 2..80) { "Product name must be 2–80 characters." }
            require(cleanUnit.length in 1..40) { "Unit is required (e.g. kg, 90 kg bag)." }
            require(stockQuantity > 0.0 && stockQuantity <= 1_000_000.0) { "Stock quantity must be greater than 0." }
            require(buyingUnitCostKsh >= 0.0 && buyingUnitCostKsh <= 10_000_000.0) { "Buying cost per unit cannot be negative." }
            require(spoilagePercent >= 0.0 && spoilagePercent < 100.0) { "Spoilage must be between 0 and 99.9%." }
            require(targetMarginPercent >= 0.0 && targetMarginPercent < 100.0) { "Target margin must be between 0 and 99.9%." }
            require(finalSellingPriceKsh > 0 && finalSellingPriceKsh <= 10_000_000) {
                "Selling price must be greater than KSh 0."
            }
            val cleanDesc = shortDescription.trim().take(400).ifBlank {
                "Quality-graded Grade ${grade.label} $cleanName supplied directly by AgriConnect Kenya."
            }
            require(cleanDesc.length >= 2) { "Enter a short product description." }

            val breakdown = PricingEngine.calculate(
                contributions = listOf(
                    BatchContribution(
                        submissionId = "managed_$listingId",
                        farmerUid = adminUid,
                        quantity = BigDecimal.valueOf(stockQuantity),
                        unitPriceKsh = BigDecimal.valueOf(buyingUnitCostKsh),
                    )
                ),
                expenses = expenses,
                spoilagePercent = BigDecimal.valueOf(spoilagePercent),
                targetMarginPercent = BigDecimal.valueOf(targetMarginPercent),
                overridePriceKsh = BigDecimal.valueOf(finalSellingPriceKsh.toLong()),
            )
            // Firestore rules require suggestedPriceKsh > 0 in admin_batches
            val safeSuggested = breakdown.suggestedPriceKsh.toDouble().coerceAtLeast(1.0)

            val contribMaps = listOf(
                mapOf(
                    "submissionId" to "managed_$listingId",
                    "farmerUid" to adminUid,
                    "farmerName" to "Direct Listing",
                    "quantity" to stockQuantity,
                    "unitPriceKsh" to buyingUnitCostKsh,
                )
            )

            // 1. Save private cost/expense/margin sheet in admin_batches/{listingId}
            val batchRef = db.collection(FirestoreCollections.ADMIN_BATCHES).document(listingId)
            val batchExists = batchRef.get().await().exists()
            if (!batchExists) {
                batchRef.set(
                    mapOf(
                        "batchKey" to batchKey,
                        "productType" to cleanName,
                        "category" to category.name,
                        "grade" to grade.name,
                        "unit" to cleanUnit,
                        "contributions" to contribMaps,
                        "transportKsh" to expenses.transportKsh.toDouble(),
                        "labourKsh" to expenses.labourKsh.toDouble(),
                        "packagingKsh" to expenses.packagingKsh.toDouble(),
                        "storageKsh" to expenses.storageKsh.toDouble(),
                        "paymentChargesKsh" to expenses.paymentChargesKsh.toDouble(),
                        "otherKsh" to expenses.otherKsh.toDouble(),
                        "otherDescription" to expenses.otherDescription.trim().take(300),
                        "spoilagePercent" to spoilagePercent,
                        "targetMarginPercent" to targetMarginPercent,
                        "totalQuantity" to breakdown.totalQuantity.toDouble(),
                        "sellableQuantity" to breakdown.sellableQuantity.toDouble(),
                        "totalCostKsh" to breakdown.totalCostKsh.toDouble(),
                        "landedCostPerUnitKsh" to breakdown.landedCostPerUnitDisplay.toDouble(),
                        "suggestedPriceKsh" to safeSuggested,
                        "approvedPriceKsh" to finalSellingPriceKsh.toDouble(),
                        "estimatedRevenueKsh" to breakdown.estimatedRevenueKsh.toDouble(),
                        "estimatedProfitKsh" to breakdown.estimatedProfitKsh.toDouble(),
                        "published" to active,
                        "updatedByAdminUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                batchRef.update(
                    mapOf(
                        "contributions" to contribMaps,
                        "transportKsh" to expenses.transportKsh.toDouble(),
                        "labourKsh" to expenses.labourKsh.toDouble(),
                        "packagingKsh" to expenses.packagingKsh.toDouble(),
                        "storageKsh" to expenses.storageKsh.toDouble(),
                        "paymentChargesKsh" to expenses.paymentChargesKsh.toDouble(),
                        "otherKsh" to expenses.otherKsh.toDouble(),
                        "otherDescription" to expenses.otherDescription.trim().take(300),
                        "spoilagePercent" to spoilagePercent,
                        "targetMarginPercent" to targetMarginPercent,
                        "totalQuantity" to breakdown.totalQuantity.toDouble(),
                        "sellableQuantity" to breakdown.sellableQuantity.toDouble(),
                        "totalCostKsh" to breakdown.totalCostKsh.toDouble(),
                        "landedCostPerUnitKsh" to breakdown.landedCostPerUnitDisplay.toDouble(),
                        "suggestedPriceKsh" to safeSuggested,
                        "approvedPriceKsh" to finalSellingPriceKsh.toDouble(),
                        "estimatedRevenueKsh" to breakdown.estimatedRevenueKsh.toDouble(),
                        "estimatedProfitKsh" to breakdown.estimatedProfitKsh.toDouble(),
                        "published" to active,
                        "updatedByAdminUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            // 2. Save clean buyer-facing listing in public_catalog/{listingId}
            val catalogRef = db.collection(FirestoreCollections.PUBLIC_CATALOG).document(listingId)
            val existingCatalog = catalogRef.get().await()
            val publishedAtValue: Any = existingCatalog.getTimestamp("publishedAt") ?: FieldValue.serverTimestamp()
            val safeImageUrl = ImageCompressor.sanitizeJpegDataUrl(imageDataUrl)
            val publicPayload = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "category" to category.name,
                "grade" to grade.name,
                "unit" to cleanUnit,
                "approvedPriceKsh" to finalSellingPriceKsh.toLong(),
                "availableQuantity" to stockQuantity,
                "shortDescription" to cleanDesc,
                "active" to active,
                "publishedAt" to publishedAtValue,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (safeImageUrl != null) {
                publicPayload["imageDataUrl"] = safeImageUrl
            }
            catalogRef.set(publicPayload).await()

            Result.success(listingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, catalogPath)
            Result.failure(e)
        }
    }

    suspend fun deleteManagedProduct(listingId: String): Result<Unit> {
        val cleanId = listingId.trim()
        val catalogPath = "${FirestoreCollections.PUBLIC_CATALOG}/$cleanId"
        return try {
            requireUserId()
            require(cleanId.isNotBlank()) { "Product ID is missing." }
            db.collection(FirestoreCollections.PUBLIC_CATALOG).document(cleanId).delete().await()
            // Remove companion private cost/expense sheet if present
            val batchRef = db.collection(FirestoreCollections.ADMIN_BATCHES).document(cleanId)
            runCatching {
                if (batchRef.get().await().exists()) {
                    batchRef.delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, catalogPath)
            Result.failure(e)
        }
    }

    // Farmer: observe their own direct marketplace listings
    fun observeMyCatalogListings(farmerUid: String): Flow<List<PublicCatalogDoc>> =
        db.collection(FirestoreCollections.PUBLIC_CATALOG)
            .whereEqualTo("farmerUid", farmerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PublicCatalogDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }

    /**
     * Direct farmer product publishing straight to the live catalog.
     * Picture upload is MANDATORY. Private phone/email/ID are NEVER written here.
     */
    suspend fun publishFarmerProduct(
        existingListingId: String? = null,
        existingInitialQuantity: Double = 0.0,
        farmName: String,
        farmerCounty: String,
        name: String,
        category: ProduceCategory,
        grade: ProduceGrade,
        unit: String,
        priceKsh: Int,
        availableQuantity: Double,
        shortDescription: String,
        farmerCoversDelivery: Boolean,
        deliveryScope: String = if (farmerCoversDelivery) "COUNTRYWIDE" else "PICKUP_ONLY",
        deliveryDestinations: String? = null,
        pickupOutletId: String? = null,
        pickupOutletName: String? = null,
        pickupOutletCounty: String? = null,
        pickupOutletAddress: String? = null,
        imageDataUrl: String?,
    ): Result<String> {
        val cleanName = name.trim()
        val cleanUnit = unit.trim()
        val cleanFarm = farmName.trim().take(100)
        val cleanCounty = farmerCounty.trim().take(40)
        val safeScope = deliveryScope.takeIf { it in setOf("COUNTRYWIDE", "SPECIFIC_DESTINATIONS", "PICKUP_ONLY") } ?: "COUNTRYWIDE"
        val safeDestinations = if (safeScope == "SPECIFIC_DESTINATIONS") deliveryDestinations?.trim()?.take(250) else null
        val listingId = existingListingId?.trim()?.takeIf { it.isNotBlank() }
            ?: "farm-${buildBatchDocId(buildBatchKey(cleanName, grade, cleanUnit)).take(36)}-${System.currentTimeMillis() % 100000}"
        val catalogPath = "${FirestoreCollections.PUBLIC_CATALOG}/$listingId"
        return try {
            val farmerUid = requireUserId()
            require(cleanName.length in 2..80) { "Product name must be 2–80 characters." }
            require(cleanUnit.length in 1..40) { "Unit is required (e.g. kg, 90 kg bag)." }
            require(cleanFarm.length >= 2) { "Farm name is required on your farmer profile." }
            require(cleanCounty in KenyaFormatters.kenyanCounties) { "Select a valid Kenyan county." }
            require(priceKsh > 0 && priceKsh <= 10_000_000) { "Enter a valid price in KSh > 0." }
            require(availableQuantity > 0.0 && availableQuantity <= 1_000_000.0) { "Available quantity must be greater than 0." }
            if (safeScope == "SPECIFIC_DESTINATIONS") {
                require(!safeDestinations.isNullOrBlank() && safeDestinations.length >= 2) {
                    "Enter the towns or counties you deliver to."
                }
            }
            if (safeScope == "PICKUP_ONLY") {
                require(!pickupOutletId.isNullOrBlank() && !pickupOutletName.isNullOrBlank()) {
                    "Select a designated AgriConnect pickup outlet for buyer collection."
                }
            }
            val safeImageUrl = ImageCompressor.sanitizeJpegDataUrl(imageDataUrl)
                ?: throw IllegalArgumentException("Product photo is mandatory. Please select or take a picture first.")
            val cleanDesc = shortDescription.trim().take(400).ifBlank {
                "Fresh Grade ${grade.label} $cleanName directly from $cleanFarm in $cleanCounty."
            }

            val ref = db.collection(FirestoreCollections.PUBLIC_CATALOG).document(listingId)
            if (existingListingId.isNullOrBlank()) {
                val payload = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "category" to category.name,
                    "grade" to grade.name,
                    "unit" to cleanUnit,
                    "approvedPriceKsh" to priceKsh.toLong(),
                    "availableQuantity" to availableQuantity,
                    "initialQuantity" to availableQuantity,
                    "shortDescription" to cleanDesc,
                    "imageDataUrl" to safeImageUrl,
                    "farmerUid" to farmerUid,
                    "farmName" to cleanFarm,
                    "farmerCounty" to cleanCounty,
                    "farmerCoversDelivery" to (safeScope != "PICKUP_ONLY"),
                    "deliveryScope" to safeScope,
                    "verificationStatus" to "VERIFIED",
                    "farmerListing" to true,
                    "active" to true,
                    "publishedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!safeDestinations.isNullOrBlank()) {
                    payload["deliveryDestinations"] = safeDestinations
                }
                if (safeScope == "PICKUP_ONLY") {
                    payload["pickupOutletId"] = pickupOutletId!!.trim().take(100)
                    payload["pickupOutletName"] = pickupOutletName!!.trim().take(120)
                    payload["pickupOutletCounty"] = pickupOutletCounty.orEmpty().trim().take(40)
                    payload["pickupOutletAddress"] = pickupOutletAddress.orEmpty().trim().take(250)
                }
                ref.set(payload).await()
            } else {
                val nextInitial = maxOf(existingInitialQuantity, availableQuantity)
                val payload = mutableMapOf<String, Any>(
                    "name" to cleanName,
                    "category" to category.name,
                    "grade" to grade.name,
                    "unit" to cleanUnit,
                    "approvedPriceKsh" to priceKsh.toLong(),
                    "availableQuantity" to availableQuantity,
                    "initialQuantity" to nextInitial,
                    "shortDescription" to cleanDesc,
                    "imageDataUrl" to safeImageUrl,
                    "farmerCoversDelivery" to (safeScope != "PICKUP_ONLY"),
                    "deliveryScope" to safeScope,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (!safeDestinations.isNullOrBlank()) {
                    payload["deliveryDestinations"] = safeDestinations
                }
                if (safeScope == "PICKUP_ONLY") {
                    payload["pickupOutletId"] = pickupOutletId!!.trim().take(100)
                    payload["pickupOutletName"] = pickupOutletName!!.trim().take(120)
                    payload["pickupOutletCounty"] = pickupOutletCounty.orEmpty().trim().take(40)
                    payload["pickupOutletAddress"] = pickupOutletAddress.orEmpty().trim().take(250)
                }
                ref.update(payload).await()
            }
            Result.success(listingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, catalogPath)
            Result.failure(e)
        }
    }

    suspend fun deleteFarmerProduct(listingId: String): Result<Unit> {
        val cleanId = listingId.trim()
        val catalogPath = "${FirestoreCollections.PUBLIC_CATALOG}/$cleanId"
        return try {
            requireUserId()
            require(cleanId.isNotBlank()) { "Listing ID is missing." }
            db.collection(FirestoreCollections.PUBLIC_CATALOG).document(cleanId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, catalogPath)
            Result.failure(e)
        }
    }

    /** Admin / STOCK_AND_PRICING staff action: Verify, Suspend, or Unsuspend any product listing. */
    suspend fun setProductVerificationStatus(
        listingId: String,
        newStatus: String,
        active: Boolean,
    ): Result<Unit> {
        val cleanId = listingId.trim()
        val catalogPath = "${FirestoreCollections.PUBLIC_CATALOG}/$cleanId"
        return try {
            val adminUid = requireUserId()
            require(newStatus in setOf("VERIFIED", "SUSPENDED", "PENDING_VERIFICATION")) {
                "Invalid verification status."
            }
            db.collection(FirestoreCollections.PUBLIC_CATALOG).document(cleanId)
                .update(
                    mapOf(
                        "verificationStatus" to newStatus,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            runCatching {
                db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).add(
                    mapOf(
                        "actionType" to "PRODUCT_STATUS_CHANGED",
                        "targetId" to cleanId,
                        "summary" to "Product $cleanId set to $newStatus (active=$active).",
                        "actorUid" to adminUid,
                        "createdAtMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, catalogPath)
            Result.failure(e)
        }
    }
}

fun calculateFromDocs(
    contributions: List<BatchContributionDoc>,
    expenses: BatchExpenses,
    spoilagePercent: BigDecimal,
    targetMarginPercent: BigDecimal,
    overridePriceKsh: BigDecimal?,
): BatchPricingBreakdown? {
    if (contributions.isEmpty()) return null
    return try {
        PricingEngine.calculate(
            contributions = contributions.map {
                BatchContribution(
                    submissionId = it.submissionId,
                    farmerUid = it.farmerUid,
                    quantity = BigDecimal.valueOf(it.quantity),
                    unitPriceKsh = BigDecimal.valueOf(it.unitPriceKsh),
                )
            },
            expenses = expenses,
            spoilagePercent = spoilagePercent,
            targetMarginPercent = targetMarginPercent,
            overridePriceKsh = overridePriceKsh,
        )
    } catch (_: Exception) {
        null
    }
}
