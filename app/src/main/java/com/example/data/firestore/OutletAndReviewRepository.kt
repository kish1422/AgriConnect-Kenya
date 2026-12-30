package com.example.data.firestore

import androidx.annotation.Keep
import com.example.data.FirestoreCollections
import com.example.domain.util.KenyaFormatters
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class PickupOutletDoc(
    @DocumentId val id: String = "",
    val name: String = "",
    val county: String = "Nairobi",
    val address: String = "",
    val hours: String = "Mon–Sat, 8:00 AM – 6:00 PM",
    val phone: String? = null,
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ReviewDoc(
    @DocumentId val id: String = "",
    val type: String = "PLATFORM", // PLATFORM or PRODUCT
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = "BUYER",
    val rating: Int = 5,
    val comment: String = "",
    val listingId: String? = null,
    val listingName: String? = null,
    val orderId: String? = null,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class ProductRatingSummary(
    val average: Double,
    val count: Int,
)

fun computeProductRatingMap(reviews: List<ReviewDoc>): Map<String, ProductRatingSummary> {
    return reviews
        .filter { it.type == "PRODUCT" && !it.listingId.isNullOrBlank() && it.rating in 1..5 }
        .groupBy { it.listingId!! }
        .mapValues { (_, list) ->
            ProductRatingSummary(
                average = list.map { it.rating }.average(),
                count = list.size,
            )
        }
}

class OutletAndReviewRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in first.")

    // --- DESIGNATED PICKUP OUTLETS ---
    fun observePickupOutlets(): Flow<List<PickupOutletDoc>> =
        db.collection(FirestoreCollections.PICKUP_OUTLETS)
            .snapshots()
            .map { snap ->
                snap.toObjects(PickupOutletDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }

    suspend fun savePickupOutlet(
        existingId: String? = null,
        name: String,
        county: String,
        address: String,
        hours: String,
        phone: String?,
        active: Boolean = true,
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            val cleanCounty = county.trim()
            val cleanAddress = address.trim().take(250)
            val cleanHours = hours.trim().take(120).ifBlank { "Mon–Sat, 8:00 AM – 6:00 PM" }
            val cleanPhone = phone?.trim()?.take(30)?.ifBlank { null }
            require(cleanName.length >= 2) { "Enter a valid outlet/shop name." }
            require(cleanCounty in KenyaFormatters.kenyanCounties) { "Select a valid Kenyan county." }
            require(cleanAddress.length >= 3) { "Enter the outlet street address or landmark." }

            val col = db.collection(FirestoreCollections.PICKUP_OUTLETS)
            val ref = if (!existingId.isNullOrBlank()) col.document(existingId.trim()) else col.document()
            val payload = mutableMapOf<String, Any>(
                "name" to cleanName,
                "county" to cleanCounty,
                "address" to cleanAddress,
                "hours" to cleanHours,
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanPhone != null) payload["phone"] = cleanPhone
            if (existingId.isNullOrBlank()) {
                payload["createdByUid"] = uid
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, FirestoreCollections.PICKUP_OUTLETS)
            Result.failure(e)
        }
    }

    suspend fun deletePickupOutlet(outletId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection(FirestoreCollections.PICKUP_OUTLETS).document(outletId.trim()).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "${FirestoreCollections.PICKUP_OUTLETS}/$outletId")
            Result.failure(e)
        }
    }

    // --- REVIEWS (PLATFORM & VERIFIED BUYER PRODUCT RATINGS) ---
    fun observeReviews(): Flow<List<ReviewDoc>> =
        db.collection(FirestoreCollections.REVIEWS)
            .snapshots()
            .map { snap ->
                snap.toObjects(ReviewDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAtMillis.takeIf { ms -> ms > 0L } ?: (it.createdAt?.seconds?.times(1000L) ?: 0L) }
            }

    suspend fun submitPlatformReview(
        authorName: String,
        authorRole: String,
        rating: Int,
        comment: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(rating in 1..5) { "Select a rating from 1 to 5 stars." }
            val cleanComment = comment.trim().take(800)
            require(cleanComment.length >= 5) { "Please write a short review (at least 5 characters)." }
            val cleanRole = authorRole.uppercase().takeIf { it in setOf("FARMER", "BUYER", "ADMIN") } ?: "BUYER"
            db.collection(FirestoreCollections.REVIEWS).document().set(
                mapOf(
                    "type" to "PLATFORM",
                    "authorUid" to uid,
                    "authorName" to authorName.trim().take(80).ifBlank { if (cleanRole == "FARMER") "AgriConnect Farmer" else "AgriConnect Buyer" },
                    "authorRole" to cleanRole,
                    "rating" to rating,
                    "comment" to cleanComment,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, FirestoreCollections.REVIEWS)
            Result.failure(e)
        }
    }

    suspend fun submitProductReview(
        authorName: String,
        listingId: String,
        listingName: String,
        orderId: String,
        rating: Int,
        comment: String,
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(rating in 1..5) { "Select a rating from 1 to 5 stars." }
            require(listingId.isNotBlank() && orderId.isNotBlank()) { "Only verified ordered items can be rated." }
            val cleanComment = comment.trim().take(800)
            require(cleanComment.length >= 3) { "Write a short comment about this item." }
            db.collection(FirestoreCollections.REVIEWS).document().set(
                mapOf(
                    "type" to "PRODUCT",
                    "authorUid" to uid,
                    "authorName" to authorName.trim().take(80).ifBlank { "Verified Buyer" },
                    "authorRole" to "BUYER",
                    "rating" to rating,
                    "comment" to cleanComment,
                    "listingId" to listingId.trim(),
                    "listingName" to listingName.trim().take(120),
                    "orderId" to orderId.trim(),
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, FirestoreCollections.REVIEWS)
            Result.failure(e)
        }
    }

    suspend fun deleteReview(reviewId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection(FirestoreCollections.REVIEWS).document(reviewId.trim()).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "${FirestoreCollections.REVIEWS}/$reviewId")
            Result.failure(e)
        }
    }

    // --- FARMER IN-APP NOTIFICATIONS (LOW STOCK <=20% & ORDER ALERTS) ---
    fun observeFarmerNotifications(farmerUid: String): Flow<List<NotificationOutboxDoc>> =
        db.collection(FirestoreCollections.NOTIFICATION_OUTBOX)
            .whereEqualTo("recipientUid", farmerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(NotificationOutboxDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.channel == "IN_APP" }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun markOutboxNotificationRead(notificationId: String): Result<Unit> = runCatching {
        db.collection(FirestoreCollections.NOTIFICATION_OUTBOX)
            .document(notificationId.trim())
            .update("status", "READ")
            .await()
    }
}
