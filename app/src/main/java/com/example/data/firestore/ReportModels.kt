package com.example.data.firestore

import androidx.annotation.Keep
import com.example.domain.analytics.TaxFilingDateConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class TaxFilingDateDoc(
    val id: String = "",
    val label: String = "",
    val dueDateIso: String = "",
    val notes: String = "",
) {
    fun toConfig(): TaxFilingDateConfig = TaxFilingDateConfig(
        id = id,
        label = label,
        dueDateIso = dueDateIso,
        notes = notes,
    )
}

@Keep
@IgnoreExtraProperties
data class AdminReportSettingsDoc(
    @DocumentId val id: String = "config",
    val ceoEmail: String = "",
    val eveningReportHourEat: Int = 19,
    val monthlyReportDay: Int = 1,
    val autoReportsEnabled: Boolean = true,
    val emailProviderConfigured: Boolean = false, // Stays false until server email secrets are deployed
    val taxFilingDates: List<TaxFilingDateDoc> = emptyList(),
    val updatedByAdminUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLogDoc(
    @DocumentId val id: String = "",
    val actionType: String = "",
    val targetId: String = "",
    val summary: String = "",
    val actorUid: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminReportSnapshotDoc(
    @DocumentId val id: String = "",
    val reportType: String = "EVENING", // EVENING, MONTHLY, TAX_PREP
    val periodKey: String = "", // YYYY-MM-DD, YYYY-MM, or filingDate
    val title: String = "",
    val summaryText: String = "",
    val aiExplanation: String? = null,
    val emailStatus: String = "NOT_CONFIGURED", // NOT_CONFIGURED, QUEUED, SENT, FAILED
    val createdByAdminUid: String = "",
    val generatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminEmailQueueDoc(
    @DocumentId val id: String = "",
    val reportType: String = "EVENING",
    val periodKey: String = "",
    val recipientEmail: String = "",
    val subject: String = "",
    val plainTextBody: String = "",
    val status: String = "NOT_CONFIGURED_ON_SERVER", // Queued honestly until server SMTP/Resend deployed
    val requestedByAdminUid: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
)
