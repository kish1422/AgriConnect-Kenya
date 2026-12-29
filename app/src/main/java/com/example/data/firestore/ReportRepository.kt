package com.example.data.firestore

import com.example.data.FirestoreCollections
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
 * Strictly admin-only repository for analytics settings, tax filing dates,
 * immutable audit trails, report snapshots, and CEO email dispatch queue.
 * Zero farmer or buyer access enforced in firestore.rules.
 */
class ReportRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireAdminUid(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in as an admin first.")

    fun observeReportSettings(): Flow<AdminReportSettingsDoc> =
        db.collection(FirestoreCollections.ADMIN_REPORT_SETTINGS).document("config")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) AdminReportSettingsDoc()
                else snap.toObject(
                    AdminReportSettingsDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: AdminReportSettingsDoc()
            }

    fun observeAuditLogs(): Flow<List<AdminAuditLogDoc>> =
        db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AdminAuditLogDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAtMillis }
            }

    fun observeSavedReports(): Flow<List<AdminReportSnapshotDoc>> =
        db.collection(FirestoreCollections.ADMIN_REPORTS)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AdminReportSnapshotDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.generatedAtMillis }
            }

    fun observeEmailQueue(): Flow<List<AdminEmailQueueDoc>> =
        db.collection(FirestoreCollections.ADMIN_EMAIL_QUEUE)
            .snapshots()
            .map { snap ->
                snap.toObjects(
                    AdminEmailQueueDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAtMillis }
            }

    suspend fun saveReportSettings(
        ceoEmail: String,
        eveningReportHourEat: Int,
        monthlyReportDay: Int,
        autoReportsEnabled: Boolean,
        taxFilingDates: List<TaxFilingDateDoc>,
    ): Result<Unit> {
        val path = "${FirestoreCollections.ADMIN_REPORT_SETTINGS}/config"
        return try {
            val adminUid = requireAdminUid()
            val cleanEmail = ceoEmail.trim()
            require(cleanEmail.contains("@") && cleanEmail.contains(".")) {
                "Enter a valid CEO email address."
            }
            require(eveningReportHourEat in 0..23) { "Evening hour must be between 0 and 23 (Kenya time)." }
            require(monthlyReportDay in 1..28) { "Monthly report day must be between 1 and 28." }
            val cleanedDates = taxFilingDates.map { item ->
                require(item.label.trim().length in 2..80) { "Each tax filing needs a short label." }
                require(Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(item.dueDateIso.trim())) {
                    "Use YYYY-MM-DD format for tax filing dates (e.g., 2027-01-20)."
                }
                mapOf(
                    "id" to item.id.ifBlank { "tax_${System.currentTimeMillis()}" }.take(64),
                    "label" to item.label.trim().take(80),
                    "dueDateIso" to item.dueDateIso.trim(),
                    "notes" to item.notes.trim().take(200),
                )
            }
            db.collection(FirestoreCollections.ADMIN_REPORT_SETTINGS).document("config")
                .set(
                    mapOf(
                        "ceoEmail" to cleanEmail.take(120),
                        "eveningReportHourEat" to eveningReportHourEat,
                        "monthlyReportDay" to monthlyReportDay,
                        "autoReportsEnabled" to autoReportsEnabled,
                        "emailProviderConfigured" to false, // Updated only by server once SMTP/Resend env is live
                        "taxFilingDates" to cleanedDates,
                        "updatedByAdminUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            logAuditEvent(
                actionType = "REPORT_SETTINGS_UPDATED",
                targetId = "config",
                summary = "Updated CEO report email ($cleanEmail), schedule (${eveningReportHourEat}:00 EAT), and ${cleanedDates.size} tax date(s).",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun logAuditEvent(
        actionType: String,
        targetId: String,
        summary: String,
    ) {
        runCatching {
            val actorUid = auth.currentUser?.uid ?: return
            db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).document()
                .set(
                    mapOf(
                        "actionType" to actionType.take(60),
                        "targetId" to targetId.take(120),
                        "summary" to summary.take(400),
                        "actorUid" to actorUid,
                        "createdAtMillis" to System.currentTimeMillis(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
        }
    }

    suspend fun saveReportSnapshot(
        reportType: String,
        periodKey: String,
        title: String,
        summaryText: String,
        aiExplanation: String?,
        emailStatus: String,
    ): Result<String> {
        val path = FirestoreCollections.ADMIN_REPORTS
        return try {
            val adminUid = requireAdminUid()
            val ref = db.collection(FirestoreCollections.ADMIN_REPORTS).document()
            ref.set(
                mapOf(
                    "reportType" to reportType,
                    "periodKey" to periodKey.take(40),
                    "title" to title.take(140),
                    "summaryText" to summaryText.take(4000),
                    "aiExplanation" to aiExplanation?.take(3000),
                    "emailStatus" to emailStatus,
                    "createdByAdminUid" to adminUid,
                    "generatedAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun queueCeoReportEmail(
        reportType: String,
        periodKey: String,
        recipientEmail: String,
        subject: String,
        plainTextBody: String,
    ): Result<String> {
        val path = FirestoreCollections.ADMIN_EMAIL_QUEUE
        return try {
            val adminUid = requireAdminUid()
            val cleanRecipient = recipientEmail.trim()
            require(cleanRecipient.contains("@") && cleanRecipient.contains(".")) {
                "Set a valid CEO email address in Reports → Settings first."
            }
            val ref = db.collection(FirestoreCollections.ADMIN_EMAIL_QUEUE).document()
            ref.set(
                mapOf(
                    "reportType" to reportType,
                    "periodKey" to periodKey.take(40),
                    "recipientEmail" to cleanRecipient.take(120),
                    "subject" to subject.take(160),
                    "plainTextBody" to plainTextBody.take(6000),
                    "status" to "NOT_CONFIGURED_ON_SERVER",
                    "requestedByAdminUid" to adminUid,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
