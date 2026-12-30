package com.example.data.firestore

import androidx.annotation.Keep
import com.example.domain.model.BuyerType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SelectableRole {
    FARMER,
    BUYER;

    companion object {
        fun safeParse(raw: String?): SelectableRole? = entries.firstOrNull { it.name == raw }
    }
}

enum class FarmerApprovalStatus {
    PENDING,
    APPROVED,
    REJECTED;

    companion object {
        fun safeParse(raw: String?): FarmerApprovalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class DocumentUploadStatus {
    NOT_UPLOADED,
    PENDING_STORAGE_SETUP,
    UPLOADED;

    companion object {
        fun safeParse(raw: String?): DocumentUploadStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_UPLOADED
    }
}

@Keep
@IgnoreExtraProperties
data class UserAccountDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "",
    val email: String = "",
    val displayName: String = "",
    val emailVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedRole: SelectableRole? get() = SelectableRole.safeParse(role)
}

@Keep
@IgnoreExtraProperties
data class FarmerProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phoneE164: String = "",
    val county: String = "",
    val farmName: String = "",
    val farmSizeAcres: Double = 0.0,
    val primaryProduce: String = "",
    val idDocumentRef: String? = null,
    val farmPhotoRef: String? = null,
    val idDocumentStatus: String = DocumentUploadStatus.NOT_UPLOADED.name,
    val farmPhotoStatus: String = DocumentUploadStatus.NOT_UPLOADED.name,
    val emailVerified: Boolean = false,
    val phoneVerified: Boolean = false,
    val verificationStatus: String = FarmerApprovalStatus.PENDING.name,
    val rejectionReason: String? = null,
    val reviewedByAdminUid: String? = null,
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val approvalStatus: FarmerApprovalStatus
        get() = FarmerApprovalStatus.safeParse(verificationStatus)
    val idDocStatusEnum: DocumentUploadStatus
        get() = DocumentUploadStatus.safeParse(idDocumentStatus)
    val farmPhotoStatusEnum: DocumentUploadStatus
        get() = DocumentUploadStatus.safeParse(farmPhotoStatus)
}

@Keep
@IgnoreExtraProperties
data class BuyerProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val organizationName: String? = null,
    val buyerType: String = BuyerType.INDIVIDUAL.name,
    val email: String = "",
    val phoneE164: String = "",
    val county: String = "",
    val emailVerified: Boolean = false,
    val allowPayAfterDelivery: Boolean = false,
    val companyBankName: String? = null,
    val companyBankAccountName: String? = null,
    val companyBankAccountNumber: String? = null,
    val companyBankBranch: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedBuyerType: BuyerType
        get() = BuyerType.entries.firstOrNull { it.name == buyerType } ?: BuyerType.OTHER
}
