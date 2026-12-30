package com.example.data.firestore

import com.example.data.FirestoreCollections
import com.example.domain.payment.FISCAL_RETENTION_YEARS
import com.example.domain.payment.NOT_ETIMS_CREDIT_NOTE_LABEL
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

class PaymentRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in or create an account first.")

    // Public non-secret company Paybill, bank instructions, and deposit percentage
    fun observeCompanyPaymentConfig(): Flow<CompanyPaymentConfigDoc> =
        db.collection(FirestoreCollections.PUBLIC_PAYMENT_CONFIG).document("company")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) CompanyPaymentConfigDoc()
                else snap.toObject(CompanyPaymentConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: CompanyPaymentConfigDoc()
            }

    fun observeBuyerTransactions(buyerUid: String): Flow<List<PaymentTransactionDoc>> =
        db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(PaymentTransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeBuyerInvoices(buyerUid: String): Flow<List<FiscalInvoiceDoc>> =
        db.collection(FirestoreCollections.FISCAL_INVOICES)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(FiscalInvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeBuyerReceipts(buyerUid: String): Flow<List<PaymentReceiptDoc>> =
        db.collection(FirestoreCollections.PAYMENT_RECEIPTS)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(PaymentReceiptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeBuyerCreditNotes(buyerUid: String): Flow<List<CreditNoteDoc>> =
        db.collection(FirestoreCollections.CREDIT_NOTES)
            .whereEqualTo("buyerUid", buyerUid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CreditNoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeAllTransactionsForAdmin(): Flow<List<PaymentTransactionDoc>> =
        db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS)
            .snapshots()
            .map { snap ->
                snap.toObjects(PaymentTransactionDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }

    fun observeAllInvoicesForAdmin(): Flow<List<FiscalInvoiceDoc>> =
        db.collection(FirestoreCollections.FISCAL_INVOICES)
            .snapshots()
            .map { snap ->
                snap.toObjects(FiscalInvoiceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeAllReceiptsForAdmin(): Flow<List<PaymentReceiptDoc>> =
        db.collection(FirestoreCollections.PAYMENT_RECEIPTS)
            .snapshots()
            .map { snap ->
                snap.toObjects(PaymentReceiptDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeAllCreditNotesForAdmin(): Flow<List<CreditNoteDoc>> =
        db.collection(FirestoreCollections.CREDIT_NOTES)
            .snapshots()
            .map { snap ->
                snap.toObjects(CreditNoteDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.issuedAtMillis }
            }

    fun observeBankWebhookEventsForAdmin(): Flow<List<BankWebhookEventDoc>> =
        db.collection(FirestoreCollections.BANK_WEBHOOK_EVENTS)
            .snapshots()
            .map { snap ->
                snap.toObjects(BankWebhookEventDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.receivedAtMillis }
            }

    suspend fun saveCompanyPaymentConfig(
        paybillNumber: String,
        paybillAccountName: String,
        bankName: String,
        bankAccountName: String,
        bankAccountNumber: String,
        bankBranch: String,
        defaultDepositPercent: Double,
        darajaSandboxMode: Boolean,
    ): Result<Unit> {
        val path = "${FirestoreCollections.PUBLIC_PAYMENT_CONFIG}/company"
        return try {
            val adminUid = requireUserId()
            val cleanPaybill = paybillNumber.trim().take(20)
            val cleanBankName = bankName.trim().take(100)
            val cleanBankAcc = bankAccountNumber.trim().take(40)
            if (cleanPaybill.isNotEmpty()) {
                require(cleanPaybill.length in 3..20) { "Paybill number must be 3–20 characters or left blank." }
            }
            if (cleanBankAcc.isNotEmpty()) {
                require(cleanBankAcc.length >= 4) { "Bank account number must be at least 4 characters or left blank." }
            }
            require(defaultDepositPercent in 1.0..99.0) { "Deposit percentage must be between 1% and 99%." }

            db.collection(FirestoreCollections.PUBLIC_PAYMENT_CONFIG).document("company")
                .set(
                    mapOf(
                        "paybillNumber" to cleanPaybill,
                        "paybillAccountName" to paybillAccountName.trim().take(100),
                        "bankName" to cleanBankName,
                        "bankAccountName" to bankAccountName.trim().take(100),
                        "bankAccountNumber" to cleanBankAcc,
                        "bankBranch" to bankBranch.trim().take(80),
                        "defaultDepositPercent" to defaultDepositPercent,
                        "darajaSandboxMode" to darajaSandboxMode,
                        "etimsEnabled" to false, // Remains false until live KRA eTIMS integration is configured
                        "bankWebhookProvider" to "GENERIC_KENYA_BANK",
                        "bankWebhookEnabled" to false, // Turns true only once server HMAC webhook secret is deployed
                        "updatedByAdminUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Queues a Safaricom Daraja STK Push request (sandbox mode) using the orderId as AccountReference.
     * Client NEVER marks the order paid — server callback or admin verification confirms payment.
     */
    suspend fun requestStkPushSandbox(
        order: BuyerOrderDoc,
        phoneInput: String,
        amountKsh: Long,
    ): Result<String> {
        val path = FirestoreCollections.PAYMENT_TRANSACTIONS
        return try {
            val uid = requireUserId()
            val normalizedPhone = KenyaFormatters.normalizeKenyanPhoneToE164(phoneInput)
                ?: throw IllegalArgumentException("Enter a valid Kenyan M-Pesa phone number (07XX, 01XX, or +254...).")
            require(amountKsh > 0L) { "Enter a payment amount greater than KSh 0." }
            val ref = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document()
            ref.set(
                mapOf(
                    "orderId" to order.orderId,
                    "buyerUid" to uid,
                    "channel" to PaymentChannel.MPESA_PAYBILL.name,
                    "amountKsh" to amountKsh,
                    "accountReference" to order.orderId,
                    "phoneE164" to normalizedPhone,
                    "status" to PaymentTxStatus.PENDING_SERVER_DISPATCH.name,
                    "isSandbox" to true,
                    "recordedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    /**
     * Records a confirmed M-Pesa Paybill or Bank Transfer payment (supports full & part payments).
     * Atomically:
     * 1. Checks duplicate reference (receipt doc ID) so duplicate callbacks can NEVER double-credit.
     * 2. Updates buyer_orders paidAmountKsh, balanceDueKsh, paymentStatus (PARTIAL / PAID / OVERPAID).
     * 3. Writes an immutable 7-year PaymentReceiptDoc.
     * 4. Writes a PaymentTransactionDoc audit record.
     * 5. Sends a real-time in-app notification to the buyer.
     */
    suspend fun recordConfirmedPaymentAtomic(
        order: BuyerOrderDoc,
        channel: PaymentChannel,
        amountKsh: Long,
        providerReference: String,
        isSandbox: Boolean = true,
    ): Result<String> {
        val path = "${FirestoreCollections.PAYMENT_RECEIPTS}/${order.orderId}"
        return try {
            val adminUid = requireUserId()
            require(amountKsh > 0L) { "Payment amount must be greater than KSh 0." }
            val cleanRef = providerReference.trim().uppercase().take(120)
            require(cleanRef.length >= 3) { "Enter a valid M-Pesa or bank payment reference." }
            val receiptNumber = buildReceiptNumber(cleanRef)

            var duplicateIgnored = false
            db.runTransaction { tx ->
                val receiptRef = db.collection(FirestoreCollections.PAYMENT_RECEIPTS).document(receiptNumber)
                val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(order.orderId)
                val existingReceipt = tx.get(receiptRef)
                val orderSnap = tx.get(orderRef)
                if (!orderSnap.exists()) {
                    throw IllegalStateException("Order ${order.orderId} not found.")
                }

                // Idempotent duplicate callback guard!
                if (existingReceipt.exists()) {
                    duplicateIgnored = true
                    val dupTxRef = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document()
                    tx.set(
                        dupTxRef,
                        mapOf(
                            "orderId" to order.orderId,
                            "buyerUid" to order.buyerUid,
                            "channel" to channel.name,
                            "amountKsh" to amountKsh,
                            "accountReference" to order.orderId,
                            "status" to PaymentTxStatus.DUPLICATE_IGNORED.name,
                            "isSandbox" to isSandbox,
                            "providerReference" to cleanRef,
                            "receiptNumber" to receiptNumber,
                            "failureReason" to "Duplicate reference $cleanRef safely ignored — balance unchanged.",
                            "recordedByUid" to adminUid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    return@runTransaction
                }

                val totalKsh = orderSnap.getLong("totalKsh") ?: order.totalKsh
                val prevPaid = orderSnap.getLong("paidAmountKsh") ?: 0L
                val creditedKsh = orderSnap.getLong("creditedAmountKsh") ?: 0L
                val ledger = PaymentMath.computeLedger(
                    totalKsh = totalKsh,
                    paidSoFarKsh = prevPaid + amountKsh,
                    creditedKsh = creditedKsh,
                )
                val nowMs = System.currentTimeMillis()

                tx.update(
                    orderRef,
                    mapOf(
                        "paidAmountKsh" to ledger.cumulativePaidKsh,
                        "balanceDueKsh" to ledger.balanceDueKsh,
                        "paymentStatus" to ledger.status.code,
                        "paymentReference" to cleanRef,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )

                // Immutable 7-year receipt
                tx.set(
                    receiptRef,
                    mapOf(
                        "receiptNumber" to receiptNumber,
                        "orderId" to order.orderId,
                        "buyerUid" to order.buyerUid,
                        "buyerName" to order.buyerName,
                        "channel" to channel.name,
                        "paymentReference" to cleanRef,
                        "amountKsh" to amountKsh,
                        "totalOrderKsh" to totalKsh,
                        "cumulativePaidKsh" to ledger.cumulativePaidKsh,
                        "balanceRemainingKsh" to ledger.balanceDueKsh,
                        "paymentStatusAfter" to ledger.status.code,
                        "issuedByUid" to adminUid,
                        "isSandbox" to isSandbox,
                        "immutable" to true,
                        "retentionYears" to FISCAL_RETENTION_YEARS,
                        "issuedAtMillis" to nowMs,
                        "retentionUntilMillis" to PaymentMath.calculateRetentionUntilMillis(nowMs),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )

                // Transaction audit record
                val txRef = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document()
                tx.set(
                    txRef,
                    mapOf(
                        "orderId" to order.orderId,
                        "buyerUid" to order.buyerUid,
                        "channel" to channel.name,
                        "amountKsh" to amountKsh,
                        "accountReference" to order.orderId,
                        "status" to PaymentTxStatus.CONFIRMED.name,
                        "isSandbox" to isSandbox,
                        "providerReference" to cleanRef,
                        "receiptNumber" to receiptNumber,
                        "resultCode" to 0,
                        "recordedByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )

                // Real-time buyer alert
                val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
                val title = if (ledger.status.code == "PARTIAL") "Part Payment Confirmed" else "Payment Confirmed"
                tx.set(
                    notifRef,
                    mapOf(
                        "buyerUid" to order.buyerUid,
                        "orderId" to order.orderId,
                        "title" to title,
                        "message" to "Received KSh ${KenyaFormatters.formatWholeKsh(amountKsh.toInt())} ($cleanRef) via ${channel.displayLabel}. Balance: KSh ${KenyaFormatters.formatWholeKsh(ledger.balanceDueKsh.toInt())}. Receipt $receiptNumber ready.",
                        "type" to "PAYMENT",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()

            if (!duplicateIgnored) {
                autoQueueOrderAllocations(order.orderId)
            }
            Result.success(
                if (duplicateIgnored) "DUPLICATE:$receiptNumber" else receiptNumber
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Records a failed Daraja sandbox callback (e.g. ResultCode 1032 cancelled by user)
     * without changing order balance or marking anything paid.
     */
    suspend fun recordFailedCallbackAudit(
        order: BuyerOrderDoc,
        amountKsh: Long,
        resultCode: Int,
        reason: String,
    ): Result<Unit> {
        val path = FirestoreCollections.PAYMENT_TRANSACTIONS
        return try {
            val adminUid = requireUserId()
            val cleanReason = reason.trim().take(300).ifBlank { "Request cancelled by user (ResultCode $resultCode)." }
            val batch = db.batch()
            val txRef = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document()
            batch.set(
                txRef,
                mapOf(
                    "orderId" to order.orderId,
                    "buyerUid" to order.buyerUid,
                    "channel" to PaymentChannel.MPESA_PAYBILL.name,
                    "amountKsh" to amountKsh.coerceAtLeast(1L),
                    "accountReference" to order.orderId,
                    "status" to PaymentTxStatus.FAILED.name,
                    "isSandbox" to true,
                    "resultCode" to resultCode,
                    "failureReason" to cleanReason,
                    "recordedByUid" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
            val notifRef = db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document()
            batch.set(
                notifRef,
                mapOf(
                    "buyerUid" to order.buyerUid,
                    "orderId" to order.orderId,
                    "title" to "M-Pesa Payment Failed",
                    "message" to "Order ${order.orderId}: $cleanReason No payment was recorded.",
                    "type" to "PAYMENT",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Issues an immutable 7-year Credit Note to adjust an invoice without EVER editing or deleting the invoice.
     */
    suspend fun issueCreditNoteAtomic(
        invoice: FiscalInvoiceDoc,
        amountKsh: Long,
        reason: String,
        existingNotesCountForOrder: Int,
    ): Result<String> {
        val creditNoteNumber = buildCreditNoteNumber(invoice.orderId, existingNotesCountForOrder)
        val path = "${FirestoreCollections.CREDIT_NOTES}/$creditNoteNumber"
        return try {
            val adminUid = requireUserId()
            require(amountKsh > 0L && amountKsh <= invoice.totalKsh) {
                "Credit note amount must be between KSh 1 and KSh ${KenyaFormatters.formatWholeKsh(invoice.totalKsh.toInt())}."
            }
            val cleanReason = reason.trim().take(500)
            require(cleanReason.length >= 5) { "Enter a clear reason (at least 5 characters) for this credit note." }

            db.runTransaction { tx ->
                val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(invoice.orderId)
                val orderSnap = tx.get(orderRef)
                val prevCredited = orderSnap.getLong("creditedAmountKsh") ?: 0L
                val prevPaid = orderSnap.getLong("paidAmountKsh") ?: 0L
                val totalKsh = orderSnap.getLong("totalKsh") ?: invoice.totalKsh
                val newCredited = (prevCredited + amountKsh).coerceAtMost(totalKsh)
                val ledger = PaymentMath.computeLedger(totalKsh, prevPaid, newCredited)
                val nowMs = System.currentTimeMillis()

                tx.set(
                    db.collection(FirestoreCollections.CREDIT_NOTES).document(creditNoteNumber),
                    mapOf(
                        "creditNoteNumber" to creditNoteNumber,
                        "invoiceNumber" to invoice.invoiceNumber,
                        "orderId" to invoice.orderId,
                        "buyerUid" to invoice.buyerUid,
                        "buyerName" to invoice.buyerName,
                        "amountKsh" to amountKsh,
                        "reason" to cleanReason,
                        "etimsNotice" to NOT_ETIMS_CREDIT_NOTE_LABEL,
                        "issuedByAdminUid" to adminUid,
                        "immutable" to true,
                        "retentionYears" to FISCAL_RETENTION_YEARS,
                        "issuedAtMillis" to nowMs,
                        "retentionUntilMillis" to PaymentMath.calculateRetentionUntilMillis(nowMs),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )

                if (orderSnap.exists()) {
                    tx.update(
                        orderRef,
                        mapOf(
                            "creditedAmountKsh" to newCredited,
                            "balanceDueKsh" to ledger.balanceDueKsh,
                            "paymentStatus" to ledger.status.code,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }

                tx.set(
                    db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document(),
                    mapOf(
                        "buyerUid" to invoice.buyerUid,
                        "orderId" to invoice.orderId,
                        "title" to "Credit Note Issued",
                        "message" to "$creditNoteNumber (-KSh ${KenyaFormatters.formatWholeKsh(amountKsh.toInt())}) issued against ${invoice.invoiceNumber}: $cleanReason",
                        "type" to "PAYMENT",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()

            Result.success(creditNoteNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Logs a KRA eTIMS integration check honestly stating NOT_CONFIGURED until live credentials exist.
     */
    suspend fun logEtimsStatusCheck(invoiceNumber: String): Result<Unit> {
        return try {
            val adminUid = requireUserId()
            db.collection(FirestoreCollections.ETIMS_LOGS).document()
                .set(
                    mapOf(
                        "invoiceNumber" to invoiceNumber,
                        "status" to EtimsStatus.NOT_CONFIGURED.name,
                        "message" to "$NOT_ETIMS_INVOICE_LABEL — KRA OSCU/VSCU server credentials not yet configured.",
                        "checkedByAdminUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Finance staff / Super Admin matches an UNMATCHED bank webhook deposit (any amount)
     * to a buyer order atomically, issuing an immutable 7-year receipt and updating the order live.
     */
    suspend fun matchUnmatchedBankDeposit(
        event: BankWebhookEventDoc,
        order: BuyerOrderDoc,
    ): Result<String> {
        val eventPath = "${FirestoreCollections.BANK_WEBHOOK_EVENTS}/${event.id}"
        return try {
            val adminUid = requireUserId()
            require(event.amountKsh > 0L) { "Invalid deposit amount." }
            require(event.parsedStatus == BankWebhookStatus.UNMATCHED) { "This bank deposit is already matched." }
            val txRef = event.transactionRef.trim().uppercase()
            val receiptNumber = buildReceiptNumber(txRef)

            db.runTransaction { tx ->
                val eventRef = db.collection(FirestoreCollections.BANK_WEBHOOK_EVENTS).document(event.id)
                val orderRef = db.collection(FirestoreCollections.BUYER_ORDERS).document(order.orderId)
                val receiptRef = db.collection(FirestoreCollections.PAYMENT_RECEIPTS).document(receiptNumber)
                val freshEvent = tx.get(eventRef)
                val freshOrder = tx.get(orderRef)
                val existingReceipt = tx.get(receiptRef)

                if (!freshEvent.exists()) throw IllegalStateException("Bank deposit record not found.")
                if (freshEvent.getString("status") != BankWebhookStatus.UNMATCHED.name) {
                    throw IllegalStateException("This bank deposit was already matched.")
                }
                if (!freshOrder.exists()) throw IllegalStateException("Target order ${order.orderId} not found.")
                if (existingReceipt.exists()) throw IllegalStateException("Receipt $receiptNumber already exists (duplicate ref).")

                val prevPaid = freshOrder.getLong("paidAmountKsh") ?: order.paidAmountKsh
                val totalKsh = freshOrder.getLong("totalKsh") ?: order.totalKsh
                val creditedKsh = freshOrder.getLong("creditedAmountKsh") ?: order.creditedAmountKsh
                val ledger = PaymentMath.computeLedger(
                    totalKsh = totalKsh,
                    paidSoFarKsh = prevPaid + event.amountKsh,
                    creditedKsh = creditedKsh,
                )
                val nowMs = System.currentTimeMillis()
                val existingHistory = order.statusHistory.map {
                    mapOf("status" to it.status, "note" to it.note, "changedAtMillis" to it.changedAtMillis)
                }
                val newHistory = existingHistory + mapOf(
                    "status" to order.status,
                    "note" to "Unmatched bank deposit matched: KSh ${KenyaFormatters.formatWholeKsh(event.amountKsh)} (${event.bankName}, Ref: $txRef). Balance: KSh ${KenyaFormatters.formatWholeKsh(ledger.balanceDueKsh)}.",
                    "changedAtMillis" to nowMs,
                )

                tx.update(
                    orderRef,
                    mapOf(
                        "paidAmountKsh" to ledger.cumulativePaidKsh,
                        "balanceDueKsh" to ledger.balanceDueKsh,
                        "paymentStatus" to ledger.status.code,
                        "paymentReference" to txRef,
                        "statusHistory" to newHistory,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.update(
                    eventRef,
                    mapOf(
                        "status" to BankWebhookStatus.MATCHED.name,
                        "matchedOrderId" to order.orderId,
                        "receiptNumber" to receiptNumber,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.set(
                    db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document("bank_${event.id}"),
                    mapOf(
                        "orderId" to order.orderId,
                        "buyerUid" to order.buyerUid,
                        "channel" to PaymentChannel.BANK_TRANSFER.name,
                        "amountKsh" to event.amountKsh,
                        "accountReference" to event.accountReference.ifBlank { order.orderId },
                        "status" to PaymentTxStatus.CONFIRMED.name,
                        "isSandbox" to false,
                        "providerReference" to txRef,
                        "receiptNumber" to receiptNumber,
                        "recordedByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.set(
                    receiptRef,
                    mapOf(
                        "receiptNumber" to receiptNumber,
                        "orderId" to order.orderId,
                        "buyerUid" to order.buyerUid,
                        "buyerName" to order.buyerName,
                        "channel" to PaymentChannel.BANK_TRANSFER.name,
                        "paymentReference" to txRef,
                        "amountKsh" to event.amountKsh,
                        "totalOrderKsh" to totalKsh,
                        "cumulativePaidKsh" to ledger.cumulativePaidKsh,
                        "balanceRemainingKsh" to ledger.balanceDueKsh,
                        "paymentStatusAfter" to ledger.status.code,
                        "issuedByUid" to adminUid,
                        "isSandbox" to false,
                        "immutable" to true,
                        "retentionYears" to FISCAL_RETENTION_YEARS,
                        "issuedAtMillis" to nowMs,
                        "retentionUntilMillis" to PaymentMath.calculateRetentionUntilMillis(nowMs),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.set(
                    db.collection(FirestoreCollections.BUYER_NOTIFICATIONS).document(),
                    mapOf(
                        "buyerUid" to order.buyerUid,
                        "orderId" to order.orderId,
                        "title" to "Bank Deposit Confirmed",
                        "message" to "KSh ${KenyaFormatters.formatWholeKsh(event.amountKsh)} received via ${event.bankName} (Ref: $txRef). Balance remaining: KSh ${KenyaFormatters.formatWholeKsh(ledger.balanceDueKsh)}. Receipt $receiptNumber ready.",
                        "type" to "PAYMENT",
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
                tx.set(
                    db.collection(FirestoreCollections.ADMIN_AUDIT_LOGS).document(),
                    mapOf(
                        "actionType" to "BANK_DEPOSIT_MATCHED",
                        "targetId" to order.orderId,
                        "summary" to "Matched bank deposit KSh ${KenyaFormatters.formatWholeKsh(event.amountKsh)} (Ref: $txRef) to ${order.orderId} → ${ledger.status.code}.",
                        "actorUid" to adminUid,
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()

            autoQueueOrderAllocations(order.orderId)
            Result.success(receiptNumber)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, eventPath)
            Result.failure(e)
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
