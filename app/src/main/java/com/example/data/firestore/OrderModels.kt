package com.example.data.firestore

import androidx.annotation.Keep
import com.example.domain.model.PublicProductListing
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class OrderFulfillmentStatus(val displayLabel: String) {
    ORDER_PLACED("Order Placed"),
    ORDER_RECEIVED("Order Received"),
    CONFIRMED("Confirmed"),
    PREPARING("Preparing"),
    READY_FOR_DISPATCH("Ready for Dispatch"),
    OUT_FOR_DELIVERY("Out for Delivery"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    companion object {
        fun safeParse(raw: String?): OrderFulfillmentStatus =
            entries.firstOrNull { it.name == raw } ?: ORDER_PLACED

        val activePipeline: List<OrderFulfillmentStatus> = listOf(
            ORDER_PLACED,
            ORDER_RECEIVED,
            CONFIRMED,
            PREPARING,
            READY_FOR_DISPATCH,
            OUT_FOR_DELIVERY,
            DELIVERED,
        )
    }
}

enum class DeliveryMethod(val displayLabel: String) {
    DELIVERY("AgriConnect Delivery"),
    PICKUP("Pickup Station"),
    COURIER("County Courier");

    companion object {
        fun safeParse(raw: String?): DeliveryMethod =
            entries.firstOrNull { it.name == raw } ?: DELIVERY
    }
}

enum class OrderPaymentState(val displayLabel: String) {
    UNPAID("Unpaid"),
    PARTIAL("Part Paid"),
    PAID("Paid"),
    OVERPAID("Overpaid"),
    REFUNDED("Refunded");

    companion object {
        fun safeParse(raw: String?): OrderPaymentState =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class ComplaintCategory(val displayLabel: String) {
    QUALITY("Quality Issue"),
    QUANTITY("Wrong Quantity"),
    LATE_DELIVERY("Late Delivery"),
    PAYMENT("Payment Dispute"),
    DAMAGED("Damaged Packaging"),
    OTHER("Other");

    companion object {
        fun safeParse(raw: String?): ComplaintCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ComplaintStatus(val displayLabel: String) {
    OPEN("Open"),
    IN_REVIEW("In Review"),
    RESOLVED("Resolved"),
    CLOSED("Closed");

    companion object {
        fun safeParse(raw: String?): ComplaintStatus =
            entries.firstOrNull { it.name == raw } ?: OPEN
    }
}

data class CartItem(
    val listing: PublicProductListing,
    val quantity: Int,
) {
    val lineTotalKsh: Int
        get() = listing.approvedPriceKsh * quantity
}

@Keep
@IgnoreExtraProperties
data class OrderItemDoc(
    val listingId: String = "",
    val name: String = "",
    val grade: String = "A",
    val unit: String = "kg",
    val quantity: Double = 0.0,
    val unitPriceKsh: Long = 0L,
    val lineTotalKsh: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class OrderStatusHistoryDoc(
    val status: String = OrderFulfillmentStatus.ORDER_PLACED.name,
    val note: String = "",
    val changedAtMillis: Long = 0L,
)

@Keep
@IgnoreExtraProperties
data class BuyerOrderDoc(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val items: List<OrderItemDoc> = emptyList(),
    val totalKsh: Long = 0L,
    val deliveryAddress: String = "",
    val deliveryCounty: String = "",
    val deliveryPhoneE164: String = "",
    val deliveryMethod: String = DeliveryMethod.DELIVERY.name,
    val deliveryNotes: String? = null,
    val status: String = OrderFulfillmentStatus.ORDER_PLACED.name,
    val paymentStatus: String = OrderPaymentState.UNPAID.name,
    val paymentPlan: String = PaymentPlan.FULL.name,
    val paymentChannel: String = PaymentChannel.MPESA_PAYBILL.name,
    val depositPercent: Double = 0.0,
    val depositRequiredKsh: Long = 0L,
    val paidAmountKsh: Long = 0L,
    val balanceDueKsh: Long = 0L,
    val creditedAmountKsh: Long = 0L,
    val invoiceNumber: String? = null,
    val paymentReference: String? = null,
    val statusHistory: List<OrderStatusHistoryDoc> = emptyList(),
    val stockRestored: Boolean = false,
    val itemsSubtotalKsh: Long = 0L,
    val deliveryFeeKsh: Long = 0L,
    val deliveryBreakdown: List<DeliveryBreakdownDoc> = emptyList(),
    val farmerUids: List<String> = emptyList(),
    val allFarmersAccepted: Boolean = false,
    val hasFarmerRefusal: Boolean = false,
    val commissionTotalKsh: Long = 0L,
    val chequeBankDetails: ChequeBankDetailsDoc? = null,
    val relabelNote: String? = null,
    val paymentAccountCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedStatus: OrderFulfillmentStatus
        get() = OrderFulfillmentStatus.safeParse(status)
    val parsedDeliveryMethod: DeliveryMethod
        get() = DeliveryMethod.safeParse(deliveryMethod)
    val parsedPaymentStatus: OrderPaymentState
        get() = OrderPaymentState.safeParse(paymentStatus)
    val parsedPaymentPlan: PaymentPlan
        get() = PaymentPlan.safeParse(paymentPlan)
    val parsedPaymentChannel: PaymentChannel
        get() = PaymentChannel.safeParse(paymentChannel)
    val effectiveBalanceDueKsh: Long
        get() = ((totalKsh - creditedAmountKsh).coerceAtLeast(0L) - paidAmountKsh).coerceAtLeast(0L)
    val effectiveSubtotalKsh: Long
        get() = if (itemsSubtotalKsh > 0L) itemsSubtotalKsh else (totalKsh - deliveryFeeKsh).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class BuyerNotificationDoc(
    @DocumentId val id: String = "",
    val buyerUid: String = "",
    val orderId: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "ORDER_STATUS",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BuyerComplaintDoc(
    @DocumentId val id: String = "",
    val buyerUid: String = "",
    val buyerName: String = "",
    val orderId: String = "",
    val category: String = ComplaintCategory.OTHER.name,
    val description: String = "",
    val status: String = ComplaintStatus.OPEN.name,
    val adminResolutionNote: String? = null,
    val resolvedByAdminUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: ComplaintCategory
        get() = ComplaintCategory.safeParse(category)
    val parsedStatus: ComplaintStatus
        get() = ComplaintStatus.safeParse(status)
}

@Keep
@IgnoreExtraProperties
data class BuyerFavoritesDoc(
    @DocumentId val id: String = "",
    val buyerUid: String = "",
    val listingIds: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

private val ORDER_ID_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
private val orderRandom = SecureRandom()

fun generateUniqueOrderId(): String {
    val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val suffix = buildString(5) {
        repeat(5) { append(ORDER_ID_CHARS[orderRandom.nextInt(ORDER_ID_CHARS.length)]) }
    }
    return "AC-$datePart-$suffix"
}

/** Unique 7-character M-Pesa Paybill account code (e.g. AC7K4M9, no 0/O/1/I). */
fun generatePaymentAccountCode(): String {
    val suffix = buildString(5) {
        repeat(5) { append(ORDER_ID_CHARS[orderRandom.nextInt(ORDER_ID_CHARS.length)]) }
    }
    return "AC$suffix"
}
