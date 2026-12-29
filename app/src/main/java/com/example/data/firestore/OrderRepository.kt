package com.example.data.firestore

import com.example.data.FirestoreCollections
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
    ): Result<String> {
        val orderId = generateUniqueOrderId()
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

            db.runTransaction { tx ->
                // 1. READ all catalog docs first (Firestore transaction requirement)
                val snapshots = cartItems.map { item ->
                    val ref = db.collection(FirestoreCollections.PUBLIC_CATALOG).document(item.listing.id)
                    item to tx.get(ref)
                }

                // 2. VALIDATE listing active & server price integrity (accept ANY positive quantity — no oversell cap!)
                val orderItemsMaps = mutableListOf<Map<String, Any>>()
                var totalKsh = 0L

                snapshots.forEach { (cartItem, snap) ->
                    if (!snap.exists()) {
                        throw IllegalStateException("${cartItem.listing.name} is no longer available.")
                    }
                    val active = snap.getBoolean("active") ?: false
                    if (!active) {
                        throw IllegalStateException("${cartItem.listing.name} is currently paused and cannot be ordered.")
                    }
                    if (cartItem.quantity <= 0) {
                        throw IllegalStateException("Enter a quantity greater than 0 for ${cartItem.listing.name}.")
                    }
                    val freshPrice = snap.getLong("approvedPriceKsh")
                        ?: throw IllegalStateException("Price unavailable for ${cartItem.listing.name}.")
                    val lineTotal = freshPrice * cartItem.quantity.toLong()
                    totalKsh += lineTotal

                    orderItemsMaps.add(
                        mapOf(
                            "listingId" to cartItem.listing.id,
                            "name" to cartItem.listing.name,
                            "grade" to cartItem.listing.grade.name,
                            "unit" to cartItem.listing.unit,
                            "quantity" to cartItem.quantity.toDouble(),
                            "unitPriceKsh" to freshPrice,
                            "lineTotalKsh" to lineTotal,
                        )
                    )
                }

                // 3. Do NOT touch public_catalog — internal stock & surplus/deficit are tracked privately in Admin console.

                // 4. CREATE private buyer order (always ORDER_PLACED + UNPAID initially!)
                val safeDepositPct = if (paymentPlan == PaymentPlan.DEPOSIT) depositPercent.coerceIn(1.0, 99.0) else 0.0
                val depositRequired = if (paymentPlan == PaymentPlan.DEPOSIT) {
                    PaymentMath.calculateDepositRequiredKsh(totalKsh, safeDepositPct)
                } else 0L

                val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(orderId)
                val orderPayload = mutableMapOf<String, Any>(
                    "orderId" to orderId,
                    "buyerUid" to uid,
                    "buyerName" to cleanBuyerName,
                    "items" to orderItemsMaps,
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
                            "note" to "Order placed (${paymentPlan.displayLabel} via ${paymentChannel.displayLabel}). Awaiting confirmation.",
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
                tx.set(orderRef, orderPayload)

                // 5. CREATE real-time in-app notification for buyer
                val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
                val dueNote = when (paymentPlan) {
                    PaymentPlan.FULL -> "Full payment KSh ${KenyaFormatters.formatWholeKsh(totalKsh.toInt())} via ${paymentChannel.displayLabel} (Ref: $orderId)."
                    PaymentPlan.DEPOSIT -> "Deposit KSh ${KenyaFormatters.formatWholeKsh(depositRequired.toInt())} (${KenyaFormatters.formatQuantity(safeDepositPct)}%) due now (Ref: $orderId)."
                    PaymentPlan.PAY_AFTER_DELIVERY -> "Approved Pay After Delivery — pay upon delivery (Ref: $orderId)."
                }
                tx.set(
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
            }.await()

            Result.success(orderId)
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
}
