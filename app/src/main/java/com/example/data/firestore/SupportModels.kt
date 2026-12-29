package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SupportCategory(val displayLabel: String) {
    GENERAL_SUPPORT("General Support"),
    EXTENSION_OFFICER("Extension Officer Advice"),
    DISEASE_CHEMICAL_ESCALATION("Disease / Chemical Escalation"),
    ORDER_HELP("Order & Delivery Help"),
    FARMER_VERIFICATION("Farmer Verification"),
    PAYMENT_HELP("Payment / Receipt Help");

    companion object {
        fun safeParse(raw: String?): SupportCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL_SUPPORT
    }
}

enum class SupportPriority(val displayLabel: String) {
    NORMAL("Normal"),
    URGENT("Urgent — Officer Review");

    companion object {
        fun safeParse(raw: String?): SupportPriority =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class SupportStatus(val displayLabel: String) {
    OPEN("Open"),
    IN_REVIEW("In Review"),
    ESCALATED_TO_OFFICER("Sent to Officer"),
    RESOLVED("Resolved");

    companion object {
        fun safeParse(raw: String?): SupportStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class SupportTicketDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerRole: String = "USER",
    val contactPhoneE164: String? = null,
    val county: String = "",
    val category: String = SupportCategory.GENERAL_SUPPORT.name,
    val priority: String = SupportPriority.NORMAL.name,
    val subject: String = "",
    val message: String = "",
    val aiSourceQuery: String? = null,
    val status: String = SupportStatus.OPEN.name,
    val adminResponse: String? = null,
    val handledByAdminUid: String? = null,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: SupportCategory get() = SupportCategory.safeParse(category)
    val parsedPriority: SupportPriority get() = SupportPriority.safeParse(priority)
    val parsedStatus: SupportStatus get() = SupportStatus.safeParse(status)
}
