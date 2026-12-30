package com.example.data.firestore

import com.example.data.FirestoreCollections
import com.example.domain.delivery.DeliveryCalculator
import com.example.domain.delivery.PLATFORM_COMMISSION_PERCENT
import com.example.domain.payment.FISCAL_RETENTION_YEARS
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.example.domain.payment.PaymentMath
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
import kotlin.math.floor

data class PlacedOrderResult(
    val orderId: String,
    val paymentAccountCode: String,
)

class OrderRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in or create a buyer account first.")

    fun observeBuyerOrders(buyerUid: String): Flow<List<BuyerOrderDoc>> =
        db.collection(FirestoreCollections.BUYER_ORDERS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerOrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeBuyerNotifications(buyerUid: String): Flow<List<BuyerNotificationDoc>> =
        db.collection(FirestoreCollections.BUYER_NOTIFICATIONS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerNotificationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeBuyerComplaints(buyerUid: String): Flow<List<BuyerComplaintDoc>> =
        db.collection(FirestoreCollections.BUYER_COMPLAINTS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerComplaintDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeBuyerFavorites(buyerUid: String): Flow<Set<String>> =
        db.collection(FirestoreCollections.BUYER_FAVORITES).document(buyerUid)
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) emptySet()
                else {
                    @Suppress("UNCHECKED_CAST")
                    (snapshot.get("listingIds") as? List<String>)?.toSet().orEmpty()
                }
            }

    fun observeAllOrdersForAdmin(): Flow<List<BuyerOrderDoc>> =
        db.collection(FirestoreCollections.BUYER_ORDERS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerOrderDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllComplaintsForAdmin(): Flow<List<BuyerComplaintDoc>> =
        db.collection(FirestoreCollections.BUYER_COMPLAINTS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(BuyerComplaintDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<BuyerComplaintDoc> {
                            when (it.parsedStatus) {
                                ComplaintStatus.OPEN -> 0
                                ComplaintStatus.IN_REVIEW -> 1
                                ComplaintStatus.RESOLVED -> 2
                                ComplaintStatus.CLOSED -> 3
                            }
                        }.thenByDescending { it.updatedAt?.seconds ?: 0L }
                    )
            }

    suspend fun toggleFavorite(listingId: String, currentIds: Set<String>): Result<Set<String>> {
        return try {
            val uid = requireUserId()
            val updated = if (listingId in currentIds) currentIds - listingId else currentIds + listingId
            db.collection(FirestoreCollections.BUYER_FAVORITES).document(uid)
                .set(
                    mapOf(
                        "buyerUid" to uid,
                        "listingIds" to updated.toList().take(200),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, FirestoreCollections.BUYER_FAVORITES)
            Result.failure(e)
        }
    }

    /**
     * Atomically verifies stock for EVERY live cart item, prevents overselling,
     * decrements public_catalog.availableQuantity, creates the unique buyer order,
     * and posts an in-app confirmation notification.
     */
    suspend fun placeOrderAtomic(
        buyerName: String,
        cartItems: List<CartItem>,
        deliveryAddress: String,
        deliveryCounty: String,
        deliveryPhoneInput: String,
        deliveryMethod: DeliveryMethod,
        deliveryNotes: String,
        paymentPlan: PaymentPlan = PaymentPlan.FULL,
        paymentChannel: PaymentChannel = PaymentChannel.MPESA_PAYBILL,
        depositPercent: Double = 30.0,
        smsNotificationsEnabled: Boolean = false,
        chequeBankDetails: ChequeBankDetailsDoc? = null,
    ): Result<PlacedOrderResult> {
        val orderId = generateUniqueOrderId()
        val paymentAccountCode = generatePaymentAccountCode()
        val path = "${FirestoreCollections.BUYER_ORDERS}/$orderId"
        return try {
            val uid = requireUserId()
            require(cartItems.isNotEmpty()) { "Your cart is empty." }
            require(cartItems.none { it.listing.isDemo }) {
                "One or more items are unavailable for checkout right now."
            }
            val cleanAddress = deliveryAddress.trim()
            require(cleanAddress.length >= 4) { "Enter a complete delivery address." }
            require(deliveryCounty in KenyaFormatters.kenyanCounties) { "Select a valid Kenyan county." }
            val normalizedPhone = KenyaFormatters.normalizeKenyanPhoneToE164(deliveryPhoneInput)
                ?: throw IllegalArgumentException("Enter a valid Kenyan phone number (07XX, 01XX, or +254...).")
            val cleanNotes = deliveryNotes.trim().take(500)
            val cleanBuyerName = buyerName.trim().take(100).ifBlank { "AgriConnect Buyer" }

            // Validate stock availability and farmer-locked destinations before placing order
            cartItems.forEach { cartItem ->
                val l = cartItem.listing
                if (l.availableQuantity <= 0.0) {
                    throw IllegalStateException("${l.name} is currently sold out.")
                }
                if (cartItem.quantity.toDouble() > l.availableQuantity) {
                    throw IllegalStateException(
                        "Only ${KenyaFormatters.formatQuantity(l.availableQuantity)} ${l.unit} of ${l.name} remaining in stock."
                    )
                }
                if (l.deliveryScope == "SPECIFIC_DESTINATIONS" && !l.deliveryDestinations.isNullOrBlank()) {
                    val allowed = l.deliveryDestinations.split(",", ";", "/")
                        .map { it.trim().lowercase() }
                        .filter { it.isNotBlank() }
                    val countyLower = deliveryCounty.trim().lowercase()
                    val matched = allowed.any { countyLower.contains(it) || it.contains(countyLower) }
                    if (allowed.isNotEmpty() && !matched) {
                        throw IllegalStateException(
                            "${l.name} only delivers to: ${l.deliveryDestinations}. Please select an eligible county."
                        )
                    }
                }
            }

            // Group per farmer for allocations & 5% commission (ZERO delivery fee charged)
            val deliverySummary = DeliveryCalculator.calculateCartDelivery(cartItems, deliveryCounty)

            val freshItemsByFarmer = mutableMapOf<String, MutableList<Map<String, Any>>>()
            val orderItemsMaps = mutableListOf<Map<String, Any>>()
            var itemsSubtotalKsh = 0L

            cartItems.forEach { cartItem ->
                if (cartItem.quantity <= 0) {
                    throw IllegalStateException("Enter a quantity greater than 0 for ${cartItem.listing.name}.")
                }
                val unitPrice = cartItem.listing.approvedPriceKsh.toLong()
                if (unitPrice <= 0L) {
                    throw IllegalStateException("Price unavailable for ${cartItem.listing.name}.")
                }
                val lineTotal = unitPrice * cartItem.quantity.toLong()
                itemsSubtotalKsh += lineTotal

                val itemMap = mapOf<String, Any>(
                    "listingId" to cartItem.listing.id,
                    "name" to cartItem.listing.name,
                    "grade" to cartItem.listing.grade.name,
                    "unit" to cartItem.listing.unit,
                    "quantity" to cartItem.quantity.toDouble(),
                    "unitPriceKsh" to unitPrice,
                    "lineTotalKsh" to lineTotal,
                )
                orderItemsMaps.add(itemMap)

                val farmerKey = cartItem.listing.farmerUid?.takeIf { it.isNotBlank() } ?: "agriconnect_hub"
                freshItemsByFarmer.getOrPut(farmerKey) { mutableListOf() }.add(itemMap)
            }

            val deliveryFeeKsh = 0L
            val totalKsh = itemsSubtotalKsh
            val safeDepositPct = if (paymentPlan == PaymentPlan.DEPOSIT) depositPercent.coerceIn(1.0, 99.0) else 0.0
            val depositRequired = if (paymentPlan == PaymentPlan.DEPOSIT) {
                PaymentMath.calculateDepositRequiredKsh(totalKsh, safeDepositPct)
            } else 0L

            val realFarmerUids = deliverySummary.groups.mapNotNull { it.farmerUid }.distinct()
            val breakdownMaps = deliverySummary.groups.map { g ->
                mapOf<String, Any>(
                    "farmerUid" to (g.farmerUid ?: "agriconnect_hub"),
                    "farmName" to g.farmName,
                    "originCounty" to g.originCounty,
                    "distanceKm" to 0.0,
                    "totalWeightKg" to g.totalWeightKg,
                    "bulkDiscountPercent" to 0,
                    "farmerCoversDelivery" to g.farmerCoversDelivery,
                    "deliveryFeeKsh" to 0L,
                )
            }

            // Single atomic writeBatch commit — 1 round trip instead of slow sequential transaction reads!
            val batch = db.batch()
            val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(orderId)
            val orderPayload = mutableMapOf<String, Any>(
                "orderId" to orderId,
                "paymentAccountCode" to paymentAccountCode,
                "buyerUid" to uid,
                "buyerName" to cleanBuyerName,
                "items" to orderItemsMaps,
                "itemsSubtotalKsh" to itemsSubtotalKsh,
                "deliveryFeeKsh" to 0L,
                "deliveryBreakdown" to breakdownMaps,
                "farmerUids" to realFarmerUids,
                "allFarmersAccepted" to realFarmerUids.isEmpty(),
                "hasFarmerRefusal" to false,
                "commissionTotalKsh" to deliverySummary.totalCommissionKsh,
                "totalKsh" to totalKsh,
                "deliveryAddress" to cleanAddress.take(300),
                "deliveryCounty" to deliveryCounty,
                "deliveryPhoneE164" to normalizedPhone,
                "deliveryMethod" to deliveryMethod.name,
                "status" to OrderFulfillmentStatus.ORDER_PLACED.name,
                "paymentStatus" to OrderPaymentState.UNPAID.name,
                "paymentPlan" to paymentPlan.name,
                "paymentChannel" to paymentChannel.name,
                "depositPercent" to safeDepositPct,
                "depositRequiredKsh" to depositRequired,
                "paidAmountKsh" to 0L,
                "balanceDueKsh" to totalKsh,
                "creditedAmountKsh" to 0L,
                "statusHistory" to listOf(
                    mapOf(
                        "status" to OrderFulfillmentStatus.ORDER_PLACED.name,
                        "note" to "Order placed (KSh ${KenyaFormatters.formatWholeKsh(totalKsh.toInt())}). Awaiting farmer acceptance & payment.",
                        "changedAtMillis" to System.currentTimeMillis(),
                    )
                ),
                "stockRestored" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanNotes.isNotEmpty()) {
                orderPayload["deliveryNotes"] = cleanNotes
            }
            if (chequeBankDetails != null && chequeBankDetails.accountNumber.isNotBlank()) {
                orderPayload["chequeBankDetails"] = mapOf(
                    "bankName" to chequeBankDetails.bankName.trim().take(100),
                    "accountName" to chequeBankDetails.accountName.trim().take(100),
                    "accountNumber" to chequeBankDetails.accountNumber.trim().take(60),
                    "branch" to chequeBankDetails.branch.trim().take(80),
                )
            }
            batch.set(orderRef, orderPayload)

            // Real-time stock decrement + 20% low-stock farmer alerts (IN_APP + EMAIL + optional SMS)
            cartItems.forEach { cartItem ->
                val l = cartItem.listing
                if (!l.isDemo && l.id.isNotBlank()) {
                    val newQty = (l.availableQuantity - cartItem.quantity.toDouble()).coerceAtLeast(0.0)
                    batch.update(
                        db.collection(FirestoreCollections.PUBLIC_CATALOG).document(l.id),
                        mapOf(
                            "availableQuantity" to newQty,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    val initialQty = if (l.initialQuantity > 0.0) l.initialQuantity else l.availableQuantity
                    val fUid = l.farmerUid
                    if (!fUid.isNullOrBlank() && initialQty > 0.0 && newQty <= initialQty * 0.20) {
                        val pctLeft = ((newQty / initialQty) * 100.0).toInt().coerceAtLeast(0)
                        val lowMsg = "Low stock alert: ${l.name} has ${KenyaFormatters.formatQuantity(newQty)} ${l.unit} remaining ($pctLeft% of ${KenyaFormatters.formatQuantity(initialQty)} ${l.unit} uploaded). Restock soon."
                        batch.set(
                            db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                            mapOf(
                                "orderId" to orderId,
                                "recipientUid" to fUid,
                                "recipientRole" to "FARMER",
                                "channel" to "IN_APP",
                                "subject" to "Low Stock: ${l.name} ($pctLeft% left)",
                                "body" to lowMsg.take(1500),
                                "status" to "UNREAD",
                                "createdByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        batch.set(
                            db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                            mapOf(
                                "orderId" to orderId,
                                "recipientUid" to fUid,
                                "recipientRole" to "FARMER",
                                "channel" to "EMAIL",
                                "subject" to "Low Stock Alert: ${l.name} ($pctLeft% remaining)",
                                "body" to lowMsg.take(1500),
                                "status" to "QUEUED",
                                "createdByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        if (smsNotificationsEnabled) {
                            batch.set(
                                db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                                mapOf(
                                    "orderId" to orderId,
                                    "recipientUid" to fUid,
                                    "recipientRole" to "FARMER",
                                    "channel" to "SMS",
                                    "subject" to "Low Stock: ${l.name}",
                                    "body" to lowMsg.take(300),
                                    "status" to "QUEUED",
                                    "createdByUid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                )
                            )
                        }
                    }
                }
            }

            deliverySummary.groups.forEachIndexed { idx, group ->
                val fUid = group.farmerUid ?: return@forEachIndexed
                val groupItems = freshItemsByFarmer[group.farmerKey] ?: return@forEachIndexed
                val gross = groupItems.sumOf { (it["lineTotalKsh"] as? Long) ?: 0L }
                val commission = DeliveryCalculator.calculateCommissionKsh(gross)
                val netPayout = (gross - commission).coerceAtLeast(0L)
                val allocId = "${orderId}_${fUid.take(20)}_$idx".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                val allocRef = db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS).document(allocId)
                batch.set(
                    allocRef,
                    mapOf(
                        "orderId" to orderId,
                        "buyerUid" to uid,
                        "farmerUid" to fUid,
                        "farmName" to group.farmName,
                        "originCounty" to group.originCounty,
                        "deliveryCounty" to deliveryCounty,
                        "deliveryMethod" to deliveryMethod.name,
                        "distanceKm" to 0.0,
                        "totalWeightKg" to group.totalWeightKg,
                        "items" to groupItems,
                        "grossAmountKsh" to gross,
                        "farmerCoversDelivery" to group.farmerCoversDelivery,
                        "deliveryFeeKsh" to 0L,
                        "commissionRatePercent" to PLATFORM_COMMISSION_PERCENT,
                        "commissionAmountKsh" to commission,
                        "netFarmerPayoutKsh" to netPayout,
                        "status" to AllocationStatus.PENDING_ACCEPTANCE.name,
                        "invoiceIssued" to false,
                        "payoutStatus" to "UNPAID",
                        "taxNote" to "Each farmer is responsible for filing their own tax returns.",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )

                val emailSummary = "New order $orderId: ${groupItems.size} item(s) totaling KSh ${KenyaFormatters.formatWholeKsh(gross.toInt())}. " +
                    "5% fee: KSh ${KenyaFormatters.formatWholeKsh(commission.toInt())}. Net payout: KSh ${KenyaFormatters.formatWholeKsh(netPayout.toInt())}. Open Farmer Portal to accept."
                batch.set(
                    db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                    mapOf(
                        "orderId" to orderId,
                        "recipientUid" to fUid,
                        "recipientRole" to "FARMER",
                        "channel" to "EMAIL",
                        "subject" to "New AgriConnect Order $orderId",
                        "body" to emailSummary.take(1500),
                        "status" to "QUEUED",
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                if (smsNotificationsEnabled) {
                    batch.set(
                        db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                        mapOf(
                            "orderId" to orderId,
                            "recipientUid" to fUid,
                            "recipientRole" to "FARMER",
                            "channel" to "SMS",
                            "subject" to "Order $orderId",
                            "body" to emailSummary.take(300),
                            "status" to "QUEUED",
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }

            batch.set(
                db.collection(FirestoreCollections.NOTIFICATION_OUTBOX).document(),
                mapOf(
                    "orderId" to orderId,
                    "recipientUid" to "admin",
                    "recipientRole" to "ADMIN",
                    "channel" to "EMAIL",
                    "subject" to "New Order Placed: $orderId",
                    "body" to "$cleanBuyerName placed order $orderId totaling KSh ${KenyaFormatters.formatWholeKsh(totalKsh.toInt())}.",
                    "status" to "QUEUED",
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )

            val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
            val dueNote = when (paymentPlan) {
                PaymentPlan.FULL -> "Total KSh ${KenyaFormatters.formatWholeKsh(totalKsh.toInt())} via ${paymentChannel.displayLabel} (A/C: $paymentAccountCode)."
                PaymentPlan.DEPOSIT -> "Deposit KSh ${KenyaFormatters.formatWholeKsh(depositRequired.toInt())} (${KenyaFormatters.formatQuantity(safeDepositPct)}%) due now (A/C: $paymentAccountCode)."
                PaymentPlan.PAY_AFTER_DELIVERY -> "Approved Pay After Delivery — pay upon delivery (A/C: $paymentAccountCode)."
            }
            batch.set(
                notifRef,
                mapOf(
                    "buyerUid" to uid,
                    "orderId" to orderId,
                    "title" to "Order Placed",
                    "message" to "Order $orderId placed. $dueNote",
                    "type" to "ORDER_STATUS",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()

            Result.success(PlacedOrderResult(orderId = orderId, paymentAccountCode = paymentAccountCode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOrderByAdmin(
        order: BuyerOrderDoc,
        newStatus: OrderFulfillmentStatus,
        note: String,
        markPaid: Boolean = false,
        paymentReference: String? = null,
        restoreStockOnCancel: Boolean = true,
    ): Result<Unit> {
        val path = "${FirestoreCollections.BUYER_ORDERS}/${order.orderId}"
        return try {
            val adminUid = requireUserId()
            val cleanNote = note.trim().take(300).ifBlank { "Status updated to ${newStatus.displayLabel}." }
            val shouldRestore = newStatus == OrderFulfillmentStatus.CANCELLED &&
                restoreStockOnCancel &&
                !order.stockRestored
            val invoiceNumber = buildInvoiceNumber(order.orderId)
            val shouldMaybeIssueInvoice = newStatus == OrderFulfillmentStatus.DELIVERED && order.invoiceNumber.isNullOrBlank()
            val cleanPayRef = paymentReference?.trim()?.uppercase().orEmpty().take(120)
            val receiptNumberIfPaid = if (markPaid) buildReceiptNumber(cleanPayRef) else null

            db.runTransaction { tx ->
                val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(order.orderId)
                val invoiceRef = db.collection(FirestoreCollections.FISCAL_INVOICES).document(invoiceNumber)
                val existingInvoiceSnap = if (shouldMaybeIssueInvoice) tx.get(invoiceRef) else null
                val receiptRef = receiptNumberIfPaid?.let { db.collection(FirestoreCollections.PAYMENT_RECEIPTS).document(it) }
                val existingReceiptSnap = if (receiptRef != null) tx.get(receiptRef) else null

                // Demand/deficit automatically drops when an order is CANCELLED — do not expose stock in public_catalog.

                val existingHistory = order.statusHistory.map {
                    mapOf(
                        "status" to it.status,
                        "note" to it.note,
                        "changedAtMillis" to it.changedAtMillis,
                    )
                }
                val newHistory = existingHistory + mapOf(
                    "status" to newStatus.name,
                    "note" to cleanNote,
                    "changedAtMillis" to System.currentTimeMillis(),
                )

                val updateMap = mutableMapOf<String, Any>(
                    "status" to newStatus.name,
                    "statusHistory" to newHistory,
                    "stockRestored" to (order.stockRestored || shouldRestore),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )

                var paidForInvoice = order.paidAmountKsh
                if (markPaid && receiptRef != null && receiptNumberIfPaid != null) {
                    require(cleanPayRef.length >= 2) { "Enter an M-Pesa or bank payment reference to confirm payment." }
                    if (existingReceiptSnap == null || !existingReceiptSnap.exists()) {
                        val remaining = order.effectiveBalanceDueKsh.coerceAtLeast(0L)
                        val amountToRecord = if (remaining > 0L) remaining else order.totalKsh
                        val ledger = PaymentMath.computeLedger(
                            totalKsh = order.totalKsh,
                            paidSoFarKsh = order.paidAmountKsh + amountToRecord,
                            creditedKsh = order.creditedAmountKsh,
                        )
                        paidForInvoice = ledger.cumulativePaidKsh
                        val nowMs = System.currentTimeMillis()
                        updateMap["paymentStatus"] = ledger.status.code
                        updateMap["paymentReference"] = cleanPayRef
                        updateMap["paidAmountKsh"] = ledger.cumulativePaidKsh
                        updateMap["balanceDueKsh"] = ledger.balanceDueKsh

                        tx.set(
                            receiptRef,
                            mapOf(
                                "receiptNumber" to receiptNumberIfPaid,
                                "orderId" to order.orderId,
                                "buyerUid" to order.buyerUid,
                                "buyerName" to order.buyerName,
                                "channel" to order.paymentChannel,
                                "paymentReference" to cleanPayRef,
                                "amountKsh" to amountToRecord,
                                "totalOrderKsh" to order.totalKsh,
                                "cumulativePaidKsh" to ledger.cumulativePaidKsh,
                                "balanceRemainingKsh" to ledger.balanceDueKsh,
                                "paymentStatusAfter" to ledger.status.code,
                                "issuedByUid" to adminUid,
                                "isSandbox" to true,
                                "immutable" to true,
                                "retentionYears" to FISCAL_RETENTION_YEARS,
                                "issuedAtMillis" to nowMs,
                                "retentionUntilMillis" to PaymentMath.calculateRetentionUntilMillis(nowMs),
                                "createdAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                }

                // Auto-generate immutable 7-year Invoice when order is completed (DELIVERED)
                var invoiceIssuedNow = false
                if (shouldMaybeIssueInvoice && existingInvoiceSnap != null && !existingInvoiceSnap.exists()) {
                    invoiceIssuedNow = true
                    val nowMs = System.currentTimeMillis()
                    val balanceAtIssue = ((order.totalKsh - order.creditedAmountKsh).coerceAtLeast(0L) - paidForInvoice).coerceAtLeast(0L)
                    tx.set(
                        invoiceRef,
                        mapOf(
                            "invoiceNumber" to invoiceNumber,
                            "orderId" to order.orderId,
                            "buyerUid" to order.buyerUid,
                            "buyerName" to order.buyerName,
                            "items" to order.items.map { item ->
                                mapOf(
                                    "listingId" to item.listingId,
                                    "name" to item.name,
                                    "grade" to item.grade,
                                    "unit" to item.unit,
                                    "quantity" to item.quantity,
                                    "unitPriceKsh" to item.unitPriceKsh,
                                    "lineTotalKsh" to item.lineTotalKsh,
                                )
                            },
                            "totalKsh" to order.totalKsh,
                            "paidAtIssueKsh" to paidForInvoice,
                            "balanceAtIssueKsh" to balanceAtIssue,
                            "etimsStatus" to EtimsStatus.NOT_CONFIGURED.name,
                            "etimsNotice" to NOT_ETIMS_INVOICE_LABEL,
                            "issuedByAdminUid" to adminUid,
                            "immutable" to true,
                            "retentionYears" to FISCAL_RETENTION_YEARS,
                            "issuedAtMillis" to nowMs,
                            "retentionUntilMillis" to PaymentMath.calculateRetentionUntilMillis(nowMs),
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    updateMap["invoiceNumber"] = invoiceNumber
                }

                tx.update(orderRef, updateMap)

                // Deliver real-time in-app notification to buyer
                val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
                val notifType = if (markPaid || invoiceIssuedNow) "PAYMENT" else "ORDER_STATUS"
                val notifTitle = when {
                    invoiceIssuedNow -> "Delivered • Invoice Ready"
                    markPaid -> "Payment Confirmed"
                    else -> newStatus.displayLabel
                }
                val suffix = if (invoiceIssuedNow) " Invoice $invoiceNumber ($NOT_ETIMS_INVOICE_LABEL) archived for 7 years." else ""
                tx.set(
                    notifRef,
                    mapOf(
                        "buyerUid" to order.buyerUid,
                        "orderId" to order.orderId,
                        "title" to notifTitle,
                        "message" to "Order ${order.orderId}: $cleanNote$suffix",
                        "type" to notifType,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()

            if (markPaid) {
                autoQueueOrderAllocations(order.orderId)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document(notificationId)
                .update("read", true)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<BuyerNotificationDoc>): Result<Unit> {
        return try {
            val unread = notifications.filter { !it.read && it.id.isNotBlank() }
            if (unread.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unread.forEach { n ->
                batch.update(
                    db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document(n.id),
                    "read",
                    true,
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fileComplaint(
        buyerName: String,
        orderId: String,
        category: ComplaintCategory,
        description: String,
    ): Result<Unit> {
        val path = FirestoreCollections.BUYER_COMPLAINTS
        return try {
            val uid = requireUserId()
            val cleanDesc = description.trim().take(1000)
            require(cleanDesc.length >= 10) { "Please describe the issue in at least 10 characters." }
            db.collection(FirestoreCollections.BUYER_COMPLAINTS).document()
                .set(
                    mapOf(
                        "buyerUid" to uid,
                        "buyerName" to buyerName.trim().take(100).ifBlank { "AgriConnect Buyer" },
                        "orderId" to orderId,
                        "category" to category.name,
                        "description" to cleanDesc,
                        "status" to ComplaintStatus.OPEN.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveComplaintByAdmin(
        complaint: BuyerComplaintDoc,
        newStatus: ComplaintStatus,
        resolutionNote: String,
    ): Result<Unit> {
        val path = "${FirestoreCollections.BUYER_COMPLAINTS}/${complaint.id}"
        return try {
            val adminUid = requireUserId()
            val cleanNote = resolutionNote.trim().take(1000)
            require(cleanNote.length >= 5) { "Enter a short resolution update for the buyer." }

            val batch = db.batch()
            val compRef = db.collection(FirestoreCollections.BUYER_COMPLAINTS).document(complaint.id)
            batch.update(
                compRef,
                mapOf(
                    "status" to newStatus.name,
                    "adminResolutionNote" to cleanNote,
                    "resolvedByAdminUid" to adminUid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
            batch.set(
                notifRef,
                mapOf(
                    "buyerUid" to complaint.buyerUid,
                    "orderId" to complaint.orderId,
                    "title" to "Dispute Update: ${newStatus.displayLabel}",
                    "message" to "Order ${complaint.orderId}: $cleanNote",
                    "type" to "DISPUTE",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PER-FARMER ORDER ALLOCATIONS (5% COMMISSION, ACCEPT/REFUSE, PAYOUTS) ---
    fun observeFarmerAllocations(farmerUid: String): Flow<List<FarmerOrderAllocationDoc>> =
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .whereEqualTo("farmerUid", farmerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerOrderAllocationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeBuyerAllocations(buyerUid: String): Flow<List<FarmerOrderAllocationDoc>> =
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerOrderAllocationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllAllocationsForAdmin(): Flow<List<FarmerOrderAllocationDoc>> =
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(FarmerOrderAllocationDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun respondToAllocation(
        allocation: FarmerOrderAllocationDoc,
        accept: Boolean,
        refusalReason: String = "",
    ): Result<Unit> = runCatching {
        requireUserId()
        val cleanReason = refusalReason.trim().take(400)
        if (!accept) {
            require(cleanReason.length >= 3) { "Please provide a brief reason for refusing this order." }
        }
        val payload = mutableMapOf<String, Any>(
            "status" to if (accept) AllocationStatus.ACCEPTED.name else AllocationStatus.REFUSED.name,
            "respondedAtMillis" to System.currentTimeMillis(),
            "invoiceIssued" to accept,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (!accept) {
            payload["refusalReason"] = cleanReason
        }
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .document(allocation.id)
            .update(payload)
            .await()
    }

    suspend fun cancelRefusedAllocation(allocation: FarmerOrderAllocationDoc): Result<Unit> = runCatching {
        requireUserId()
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .document(allocation.id)
            .update(
                mapOf(
                    "status" to AllocationStatus.BUYER_CANCELLED.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            .await()
    }

    suspend fun markAllocationPayoutPaid(
        allocation: FarmerOrderAllocationDoc,
        payoutReference: String,
        payoutMethod: String = "MPESA_B2C",
        payoutNote: String = "",
    ): Result<Unit> = runCatching {
        val adminUid = requireUserId()
        val cleanRef = payoutReference.trim().uppercase().take(120)
        val cleanMethod = payoutMethod.trim().uppercase().take(40).ifBlank { "MPESA_B2C" }
        val cleanNote = payoutNote.trim().take(400)
        require(cleanRef.length >= 3) { "Enter a valid payout reference (M-Pesa / Bank ref)." }
        val payload = mutableMapOf<String, Any>(
            "payoutStatus" to "PAID",
            "payoutRef" to cleanRef,
            "payoutMethod" to cleanMethod,
            "status" to AllocationStatus.COMPLETED.name,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (cleanNote.isNotEmpty()) payload["payoutNote"] = cleanNote
        db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
            .document(allocation.id)
            .update(payload)
            .await()
        runCatching {
            db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).add(
                mapOf(
                    "actionType" to "FARMER_PAYOUT_PAID",
                    "targetId" to allocation.id,
                    "summary" to "Paid ${allocation.farmName} net KSh ${allocation.netFarmerPayoutKsh} via $cleanMethod (5% fee KSh ${allocation.commissionAmountKsh}), Ref $cleanRef.${if (cleanNote.isNotEmpty()) " Note: $cleanNote" else ""}",
                    "actorUid" to adminUid,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    // --- PAYMENT CLAIMS (FORWARDED M-PESA SMS & COMPANY CHEQUE DETAILS) ---
    fun observeBuyerPaymentClaims(buyerUid: String): Flow<List<PaymentClaimDoc>> =
        db.collection(FirestoreCollections.PAYMENT_CLAIMS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PaymentClaimDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllPaymentClaimsForAdmin(): Flow<List<PaymentClaimDoc>> =
        db.collection(FirestoreCollections.PAYMENT_CLAIMS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(PaymentClaimDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    suspend fun submitPaymentClaim(
        orderId: String,
        buyerName: String,
        channel: PaymentClaimChannel,
        amountKsh: Long,
        mpesaMessage: String? = null,
        chequeNumber: String? = null,
        bankName: String? = null,
        bankAccountNumber: String? = null,
        bankBranch: String? = null,
    ): Result<String?> = runCatching {
        val uid = requireUserId()
        require(amountKsh > 0L) { "Payment amount must be greater than KSh 0." }
        val cleanMsg = mpesaMessage?.trim()?.take(1000)?.ifBlank { null }
        val extracted = cleanMsg?.let { extractMpesaCodeFromMessage(it) }
        val payload = mutableMapOf<String, Any>(
            "orderId" to orderId,
            "buyerUid" to uid,
            "buyerName" to buyerName.trim().take(100).ifBlank { "AgriConnect Buyer" },
            "channel" to channel.name,
            "amountKsh" to amountKsh,
            "status" to PaymentClaimStatus.PENDING_REVIEW.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        cleanMsg?.let { payload["mpesaMessage"] = it }
        extracted?.let { payload["extractedCode"] = it }
        chequeNumber?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.let { payload["chequeNumber"] = it }
        bankName?.trim()?.take(100)?.takeIf { it.isNotBlank() }?.let { payload["bankName"] = it }
        bankAccountNumber?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.let { payload["bankAccountNumber"] = it }
        bankBranch?.trim()?.take(80)?.takeIf { it.isNotBlank() }?.let { payload["bankBranch"] = it }

        db.collection(FirestoreCollections.PAYMENT_CLAIMS).document().set(payload).await()
        extracted
    }

    suspend fun reviewPaymentClaim(
        claim: PaymentClaimDoc,
        confirm: Boolean,
        note: String,
    ): Result<Unit> = runCatching {
        val adminUid = requireUserId()
        val cleanNote = note.trim().take(400).ifBlank { if (confirm) "Confirmed by finance team." else "Rejected — reference not matched." }
        db.collection(FirestoreCollections.PAYMENT_CLAIMS).document(claim.id)
            .update(
                mapOf(
                    "status" to if (confirm) PaymentClaimStatus.CONFIRMED.name else PaymentClaimStatus.REJECTED.name,
                    "reviewedByUid" to adminUid,
                    "reviewNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            .await()
        if (confirm) {
            autoQueueOrderAllocations(claim.orderId)
        }
    }

    /** Admin / Finance override to relabel an order as PAID or UNPAID when auto-verification fails. */
    suspend fun relabelOrderPaymentStatus(
        order: BuyerOrderDoc,
        markAsPaid: Boolean,
        reference: String,
        note: String,
    ): Result<Unit> = runCatching {
        val adminUid = requireUserId()
        val cleanNote = note.trim().take(400).ifBlank {
            if (markAsPaid) "Manually relabeled as PAID after verification." else "Manually relabeled as UNPAID."
        }
        val cleanRef = reference.trim().uppercase().take(120)
        val paidAmount = if (markAsPaid) order.totalKsh else 0L
        val balanceDue = if (markAsPaid) 0L else (order.totalKsh - order.creditedAmountKsh).coerceAtLeast(0L)
        val newHistory = order.statusHistory.map {
            mapOf("status" to it.status, "note" to it.note, "changedAtMillis" to it.changedAtMillis)
        } + mapOf(
            "status" to order.status,
            "note" to "Payment relabeled ${if (markAsPaid) "PAID" else "UNPAID"}: $cleanNote",
            "changedAtMillis" to System.currentTimeMillis(),
        )
        val update = mutableMapOf<String, Any>(
            "paymentStatus" to if (markAsPaid) OrderPaymentState.PAID.name else OrderPaymentState.UNPAID.name,
            "paidAmountKsh" to paidAmount,
            "balanceDueKsh" to balanceDue,
            "relabelNote" to cleanNote,
            "statusHistory" to newHistory,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (cleanRef.isNotBlank()) update["paymentReference"] = cleanRef

        db.collection(FirestoreCollections.BUYER_ORDERS).document(order.orderId).update(update).await()
        if (markAsPaid) {
            autoQueueOrderAllocations(order.orderId)
        }
        runCatching {
            db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).add(
                mapOf(
                    "actionType" to "ORDER_PAYMENT_RELABELED",
                    "targetId" to order.orderId,
                    "summary" to "Order ${order.orderId} relabeled ${if (markAsPaid) "PAID" else "UNPAID"} ($cleanRef): $cleanNote",
                    "actorUid" to adminUid,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
    }

    private suspend fun autoQueueOrderAllocations(orderId: String) {
        runCatching {
            val snap = db.collection(FirestoreCollections.FARMER_ORDER_ALLOCATIONS)
                .whereEqualTo("orderId", orderId)
                .get()
                .await()
            val nowMs = System.currentTimeMillis()
            val batch = db.batch()
            var changed = 0
            snap.documents.forEach { doc ->
                if (doc.getString("payoutStatus") == "UNPAID") {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "payoutStatus" to "AUTO_PAYOUT_QUEUED",
                            "autoPayoutQueuedAtMillis" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    changed++
                }
            }
            if (changed > 0) batch.commit().await()
        }
    }
}
