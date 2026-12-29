import * as admin from "firebase-admin";
import * as crypto from "crypto";

export interface NormalizedBankWebhookPayload {
  provider?: string;
  transactionRef: string;
  amountKsh: number;
  accountReference?: string;
  narration?: string;
  bankName?: string;
  payerName?: string;
  payerAccountMasked?: string;
  paidAtIso?: string;
}

const SEVEN_YEARS_MS = 7 * 365 * 24 * 60 * 60 * 1000 + 2 * 24 * 60 * 60 * 1000;

export function isBankWebhookConfigured(): boolean {
  const secret = process.env.BANK_WEBHOOK_SECRET ?? "";
  return secret.length >= 16 && !secret.startsWith("REPLACE_");
}

/**
 * Constant-time HMAC-SHA256 verification for incoming bank/IPN webhooks.
 * Supports KCB Buni, Equity Jenga, Co-op Connect, Pesapal, or custom bank forwarders.
 */
export function verifyBankWebhookSignature(rawBody: Buffer, signatureHeader: string): boolean {
  const secret = process.env.BANK_WEBHOOK_SECRET ?? "";
  if (!isBankWebhookConfigured() || !signatureHeader) return false;

  const expected = crypto.createHmac("sha256", secret).update(rawBody).digest("hex");
  const provided = signatureHeader.trim().replace(/^sha256=/i, "").toLowerCase();
  if (expected.length !== provided.length) return false;

  return crypto.timingSafeEqual(Buffer.from(expected, "hex"), Buffer.from(provided, "hex"));
}

/**
 * Extracts AgriConnect order ID (e.g., AC-20261228-ABCD) from account reference or transfer narration.
 */
export function extractOrderIdFromReference(accountRef?: string, narration?: string): string | null {
  const combined = `${accountRef ?? ""} ${narration ?? ""}`.toUpperCase();
  const match = combined.match(/\bAC-\d{8}-[A-Z0-9]{4,8}\b/);
  return match ? match[0] : null;
}

function sanitizeDocId(raw: string): string {
  return raw.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 120);
}

function computeOrderPaymentStatus(
  totalKsh: number,
  creditedKsh: number,
  cumulativePaidKsh: number
): { status: string; balanceDueKsh: number } {
  const netTotal = Math.max(0, totalKsh - creditedKsh);
  if (cumulativePaidKsh <= 0) {
    return { status: "UNPAID", balanceDueKsh: netTotal };
  }
  if (cumulativePaidKsh > netTotal) {
    return { status: "OVERPAID", balanceDueKsh: 0 };
  }
  if (cumulativePaidKsh === netTotal) {
    return { status: "PAID", balanceDueKsh: 0 };
  }
  return { status: "PARTIAL", balanceDueKsh: netTotal - cumulativePaidKsh };
}

/**
 * Atomically records ANY incoming bank deposit (deposit, partial, full, or overpayment).
 * - Duplicate transaction refs are idempotently ignored.
 * - Matched orders update in real time with an immutable 7-year receipt + buyer notification + audit log.
 * - Unmatched deposits are queued in bank_webhook_events (status: UNMATCHED) for Finance staff allocation.
 */
export async function handleBankWebhookEvent(
  db: admin.firestore.Firestore,
  payload: NormalizedBankWebhookPayload
): Promise<{ outcome: "CONFIRMED" | "DUPLICATE_IGNORED" | "UNMATCHED"; orderId?: string; eventId: string }> {
  const txRef = String(payload.transactionRef ?? "").trim().toUpperCase();
  const amountKsh = Math.round(Number(payload.amountKsh ?? 0));
  if (txRef.length < 3) {
    throw new Error("Missing or invalid transactionRef.");
  }
  if (!Number.isFinite(amountKsh) || amountKsh <= 0) {
    throw new Error("Bank deposit amountKsh must be a positive number.");
  }

  const provider = String(payload.provider ?? process.env.BANK_WEBHOOK_PROVIDER ?? "BANK_IPN").trim().toUpperCase();
  const bankName = String(payload.bankName ?? process.env.BANK_NAME ?? "Company Bank Account").trim();
  const accountReference = String(payload.accountReference ?? "").trim().slice(0, 120);
  const narration = String(payload.narration ?? "").trim().slice(0, 300);
  const payerName = String(payload.payerName ?? "").trim().slice(0, 120);
  const payerAccountMasked = String(payload.payerAccountMasked ?? "").trim().slice(0, 40);

  const eventId = sanitizeDocId(`${provider}_${txRef}`);
  const eventRef = db.collection("bank_webhook_events").doc(eventId);
  const matchedOrderId = extractOrderIdFromReference(accountReference, narration);

  const nowMs = Date.now();
  const receiptNumber = `RCT-${txRef.replace(/[^A-Z0-9]/g, "").slice(0, 16)}`;

  return await db.runTransaction(async (tx) => {
    const existingEvent = await tx.get(eventRef);
    if (existingEvent.exists) {
      return { outcome: "DUPLICATE_IGNORED" as const, orderId: existingEvent.data()?.matchedOrderId, eventId };
    }

    const orderRef = matchedOrderId ? db.collection("buyer_orders").doc(matchedOrderId) : null;
    const orderSnap = orderRef ? await tx.get(orderRef) : null;

    if (!orderSnap || !orderSnap.exists || !orderRef) {
      tx.set(eventRef, {
        provider,
        bankName,
        transactionRef: txRef,
        amountKsh,
        accountReference,
        narration,
        payerName,
        payerAccountMasked,
        status: "UNMATCHED",
        matchedOrderId: null,
        receiptNumber: null,
        receivedAtMillis: nowMs,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      return { outcome: "UNMATCHED" as const, eventId };
    }

    const order = orderSnap.data()!;
    const prevPaid = Number(order.paidAmountKsh ?? 0);
    const totalKsh = Number(order.totalKsh ?? 0);
    const creditedKsh = Number(order.creditedAmountKsh ?? 0);
    const cumulativePaidKsh = prevPaid + amountKsh;
    const { status: newPaymentStatus, balanceDueKsh } = computeOrderPaymentStatus(
      totalKsh,
      creditedKsh,
      cumulativePaidKsh
    );

    const existingHistory = Array.isArray(order.statusHistory) ? order.statusHistory : [];
    const newHistory = [
      ...existingHistory,
      {
        status: String(order.status ?? "ORDER_PLACED"),
        note: `Bank deposit auto-received: KSh ${amountKsh.toLocaleString("en-KE")} (${bankName}, Ref: ${txRef}). Balance: KSh ${balanceDueKsh.toLocaleString("en-KE")}.`,
        changedAtMillis: nowMs,
      },
    ];

    tx.update(orderRef, {
      paidAmountKsh: cumulativePaidKsh,
      balanceDueKsh,
      paymentStatus: newPaymentStatus,
      paymentReference: txRef,
      statusHistory: newHistory,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Record payment ledger entry
    const ledgerRef = db.collection("payment_transactions").doc(`bank_${eventId}`);
    tx.set(ledgerRef, {
      orderId: matchedOrderId,
      buyerUid: order.buyerUid,
      channel: "BANK_TRANSFER",
      amountKsh,
      accountReference: accountReference || matchedOrderId,
      status: "CONFIRMED",
      isSandbox: (process.env.BANK_WEBHOOK_ENV ?? "sandbox") !== "production",
      providerReference: txRef,
      receiptNumber,
      recordedByUid: `BANK_WEBHOOK:${provider}`,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Issue immutable 7-year receipt
    const receiptRef = db.collection("payment_receipts").doc(receiptNumber);
    tx.set(receiptRef, {
      receiptNumber,
      orderId: matchedOrderId,
      buyerUid: order.buyerUid,
      buyerName: order.buyerName ?? "AgriConnect Buyer",
      channel: "BANK_TRANSFER",
      paymentReference: txRef,
      amountKsh,
      totalOrderKsh: totalKsh,
      cumulativePaidKsh,
      balanceRemainingKsh: balanceDueKsh,
      paymentStatusAfter: newPaymentStatus,
      issuedByUid: `BANK_WEBHOOK:${provider}`,
      isSandbox: (process.env.BANK_WEBHOOK_ENV ?? "sandbox") !== "production",
      immutable: true,
      retentionYears: 7,
      issuedAtMillis: nowMs,
      retentionUntilMillis: nowMs + SEVEN_YEARS_MS,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Save webhook event record
    tx.set(eventRef, {
      provider,
      bankName,
      transactionRef: txRef,
      amountKsh,
      accountReference,
      narration,
      payerName,
      payerAccountMasked,
      status: "MATCHED",
      matchedOrderId,
      receiptNumber,
      receivedAtMillis: nowMs,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Real-time notification to buyer
    const notifRef = db.collection("buyer_notifications").doc();
    tx.set(notifRef, {
      buyerUid: order.buyerUid,
      orderId: matchedOrderId,
      title: newPaymentStatus === "PAID" ? "Payment Received (Paid in Full)" : "Bank Deposit Received",
      message: `KSh ${amountKsh.toLocaleString("en-KE")} received automatically via ${bankName} (Ref: ${txRef}). Remaining balance: KSh ${balanceDueKsh.toLocaleString("en-KE")}. Receipt ${receiptNumber} ready.`,
      type: "PAYMENT",
      read: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Audit trail for analytics & CEO monitoring
    const auditRef = db.collection("admin_audit_logs").doc();
    tx.set(auditRef, {
      actionType: "BANK_AUTO_PAYMENT",
      targetId: matchedOrderId,
      summary: `Auto-confirmed KSh ${amountKsh.toLocaleString("en-KE")} bank transfer (${bankName}, Ref: ${txRef}) → ${newPaymentStatus}.`,
      actorUid: `BANK_WEBHOOK:${provider}`,
      createdAtMillis: nowMs,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { outcome: "CONFIRMED" as const, orderId: matchedOrderId ?? undefined, eventId };
  });
}
