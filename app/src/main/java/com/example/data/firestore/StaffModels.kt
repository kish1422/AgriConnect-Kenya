package com.example.data.firestore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Granular staff duties assigned ONLY by the Super Admin / CEO.
 * Staff accounts are strictly duty-locked in BOTH the UI and /firestore.rules.
 */
enum class StaffDuty(
    val displayLabel: String,
    val shortLabel: String,
    val description: String,
) {
    FARMER_VERIFICATION(
        displayLabel = "Farmers & Verification",
        shortLabel = "Farmers",
        description = "Review, approve, or reject farmer accounts and farm details.",
    ),
    STOCK_AND_PRICING(
        displayLabel = "Stock, Pricing & Demand",
        shortLabel = "Stock/Pricing",
        description = "Accept/reject produce, expenses, pricing, surplus/deficit tracking, and farmer payouts.",
    ),
    ORDERS_AND_DISPATCH(
        displayLabel = "Orders & Disputes",
        shortLabel = "Orders",
        description = "Track buyer orders, update dispatch statuses, and resolve disputes.",
    ),
    PAYMENTS_AND_BILLING(
        displayLabel = "Payments & Bank Sync",
        shortLabel = "Payments",
        description = "Verify M-Pesa/bank payments, match deposits, issue credit notes, and manage Pay-After-Delivery.",
    ),
    ANALYTICS_AND_REPORTS(
        displayLabel = "Reports & Analytics",
        shortLabel = "Reports",
        description = "View evening, monthly, and tax-prep reports, audit logs, and AI explanations.",
    ),
    SUPPORT_AND_EXTENSION(
        displayLabel = "Support & Extension",
        shortLabel = "Support",
        description = "Respond to customer tickets and urgent crop/livestock escalations.",
    );

    companion object {
        fun safeParse(raw: String?): StaffDuty? = entries.firstOrNull { it.name == raw }
        val allNames: Set<String> get() = entries.map { it.name }.toSet()
    }
}

@Keep
@IgnoreExtraProperties
data class StaffMemberDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val jobTitle: String = "Operations Staff",
    val duties: List<String> = emptyList(),
    val active: Boolean = true,
    val assignedBySuperAdminUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedDuties: Set<StaffDuty>
        get() = duties.mapNotNull { StaffDuty.safeParse(it) }.toSet()

    fun hasDuty(duty: StaffDuty): Boolean = active && duties.contains(duty.name)
}

/**
 * Resolved access identity for the signed-in user.
 * Super Admin / CEO holds every duty plus exclusive STAFF_MANAGEMENT.
 */
data class AdminAccessProfile(
    val isSuperAdmin: Boolean = false,
    val staffMember: StaffMemberDoc? = null,
) {
    val isAnyStaffOrAdmin: Boolean get() = isSuperAdmin || (staffMember != null)
    val isActiveStaffOrAdmin: Boolean get() = isSuperAdmin || (staffMember?.active == true)

    val effectiveDuties: Set<StaffDuty>
        get() = when {
            isSuperAdmin -> StaffDuty.entries.toSet()
            staffMember?.active == true -> staffMember.parsedDuties
            else -> emptySet()
        }

    fun hasDuty(duty: StaffDuty): Boolean = isSuperAdmin || (staffMember?.hasDuty(duty) == true)

    val isLockedNoDuties: Boolean
        get() = !isSuperAdmin && staffMember != null && (!staffMember.active || staffMember.parsedDuties.isEmpty())
}
