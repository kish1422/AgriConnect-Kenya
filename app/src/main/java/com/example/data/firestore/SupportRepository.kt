package com.example.data.firestore

import com.example.data.FirestoreCollections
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

/**
 * Contact, support & extension officer escalation repository.
 * Rules strictly guarantee users only read/create their OWN tickets; admins manage all.
 */
class SupportRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in or create an account to submit a support request.")

    fun observeMyTickets(ownerUid: String): Flow<List<SupportTicketDoc>> =
        db.collection(FirestoreCollections.SUPPORT_TICKETS)
            .whereEqualTo("ownerUid", ownerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(SupportTicketDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAtMillis }
            }

    fun observeAllTicketsForAdmin(): Flow<List<SupportTicketDoc>> =
        db.collection(FirestoreCollections.SUPPORT_TICKETS)
            .snapshots()
            .map { snap ->
                snap.toObjects(SupportTicketDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAtMillis }
            }

    suspend fun createTicket(
        ownerName: String,
        ownerRole: String,
        phoneInput: String,
        county: String,
        category: SupportCategory,
        subject: String,
        message: String,
        aiSourceQuery: String? = null,
    ): Result<String> {
        val path = FirestoreCollections.SUPPORT_TICKETS
        return try {
            val uid = requireUid()
            val cleanName = ownerName.trim().ifBlank { auth.currentUser?.displayName.orEmpty().ifBlank { "Member" } }.take(100)
            val cleanSubject = subject.trim().take(120)
            val cleanMsg = message.trim().take(1500)
            require(cleanSubject.length >= 4) { "Enter a short subject (at least 4 characters)." }
            require(cleanMsg.length >= 10) { "Describe your question or issue (at least 10 characters)." }

            val normalizedPhone = phoneInput.trim().takeIf { it.isNotBlank() }?.let {
                KenyaFormatters.normalizeKenyanPhoneToE164(it)
                    ?: throw IllegalArgumentException("Enter a valid Kenyan phone number (07XX, 01XX, or +254...) or leave blank.")
            }

            val isUrgent = category == SupportCategory.DISEASE_CHEMICAL_ESCALATION
            val ref = db.collection(FirestoreCollections.SUPPORT_TICKETS).document()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to uid,
                "ownerName" to cleanName,
                "ownerRole" to ownerRole.take(20),
                "county" to county.trim().ifBlank { "Nairobi" }.take(60),
                "category" to category.name,
                "priority" to (if (isUrgent) SupportPriority.URGENT.name else SupportPriority.NORMAL.name),
                "subject" to cleanSubject,
                "message" to cleanMsg,
                "status" to (if (isUrgent) SupportStatus.ESCALATED_TO_OFFICER.name else SupportStatus.OPEN.name),
                "createdAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (normalizedPhone != null) payload["contactPhoneE164"] = normalizedPhone
            if (!aiSourceQuery.isNullOrBlank()) payload["aiSourceQuery"] = aiSourceQuery.trim().take(600)

            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun respondToTicketAsAdmin(
        ticketId: String,
        newStatus: SupportStatus,
        responseNote: String,
    ): Result<Unit> {
        val path = "${FirestoreCollections.SUPPORT_TICKETS}/$ticketId"
        return try {
            val adminUid = requireUid()
            val cleanNote = responseNote.trim().take(1000)
            require(cleanNote.length >= 3) { "Enter a response note before updating this ticket." }
            db.collection(FirestoreCollections.SUPPORT_TICKETS).document(ticketId)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "adminResponse" to cleanNote,
                        "handledByAdminUid" to adminUid,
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
}
