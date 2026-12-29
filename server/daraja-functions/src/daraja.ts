import * as admin from "firebase-admin";

const DARAJA_SANDBOX_BASE = "https://sandbox.safaricom.co.ke";
const DARAJA_PROD_BASE = "https://api.safaricom.co.ke";
const SEVEN_YEARS_MS = 7 * 365 * 24 * 60 * 60 * 1000 + 2 * 24 * 60 * 60 * 1000;

function getDarajaBaseUrl(): string {
  return process.env.DARAJA_ENV === "production" ? DARAJA_PROD_BASE : DARAJA_SANDBOX_BASE;
}

export interface StkPushRequestInput {
  orderId: string;
  buyerUid: string;
  phoneE164: string;
  amountKsh: number;
  transactionId: string;
  description?: string;
}

export interface StkCallbackPayload {
  Body?: {
    stkCallback?: {
      MerchantRequestID?: string;
      CheckoutRequestID?: string;
      ResultCode?: number;
      ResultDesc?: string;
      CallbackMetadata?: {
        Item?: Array<{ Name: string; Value?: string | number }>;
      };
    };
  };
}

function formatMsisdn(phoneE164: string): string {
  return phoneE164.replace(/^\+/, "").trim();
}

function formatDarajaTimestamp(date = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return (
    date.getFullYear().toString() +
    pad(date.getMonth() + 1) +
    pad(date.getDate()) +
    pad(date.getHours()) +
    pad(date.getMinutes()) +
    pad(date.getSeconds())
  );
}

export function isDarajaConfigured(): boolean {
  return Boolean(
    process.env.DARAJA_CONSUMER_KEY &&
      process.env.DARAJA_CONSUMER_SECRET &&
      process.env.DARAJA_PASSKEY &&
      process.env.DARAJA_SHORTCODE &&
      process.env.DARAJA_CALLBACK_URL
  );
}

async function fetchOAuthToken(): Promise<string> {
  const key = process.env.DARAJA_CONSUMER_KEY!;
  const secret = process.env.DARAJA_CONSUMER_SECRET!;
  const creds = Buffer.from(`${key}:${secret}`).toString("base64");
  const resp = await fetch(
    `${getDarajaBaseUrl()}/oauth/v1/generate?grant_type=client_credentials`,
    { headers: { Authorization: `Basic ${creds}` } }
  );
  if (!resp.ok) {
    throw new Error(`Daraja OAuth failed: HTTP ${resp.status}`);
  }
  const data = (await resp.json()) as { access_token?: string };
  if (!data.access_token) {
    throw new Error("Daraja OAuth response missing access_token");
  }
  return data.access_token;
}

/**
 * Initiates a Safaricom Daraja STK Push (CustomerPayBillOnline) with orderId as AccountReference.
 */
export async function initiateStkPush(
  db: admin.firestore.Firestore,
  input: StkPushRequestInput
): Promise<{ checkoutRequestId: string; merchantRequestId: string }> {
  if (!isDarajaConfigured()) {
    throw new Error("Daraja sandbox credentials are not configured on the server.");
  }
  if (!Number.isInteger(input.amountKsh) || input.amountKsh <= 0) {
    throw new Error("STK Push amount must be a positive whole KSh integer.");
  }

  const token = await fetchOAuthToken();
  const shortcode = process.env.DARAJA_SHORTCODE!;
  const passkey = process.env.DARAJA_PASSKEY!;
  const timestamp = formatDarajaTimestamp();
  const password = Buffer.from(`${shortcode}${passkey}${timestamp}`).toString("base64");

  const payload = {
    BusinessShortCode: shortcode,
    Password: password,
    Timestamp: timestamp,
    TransactionType: "CustomerPayBillOnline",
    Amount: input.amountKsh,
    PartyA: formatMsisdn(input.phoneE164),
    PartyB: shortcode,
    PhoneNumber: formatMsisdn(input.phoneE164),
    CallBackURL: process.env.DARAJA_CALLBACK_URL!,
    AccountReference: input.orderId.slice(0, 12),
    TransactionDesc: (input.description ?? `Order ${input.orderId}`).slice(0, 13),
  };

  const resp = await fetch(`${getDarajaBaseUrl()}/mpesa/stkpush/v1/processrequest`, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });
  const body = (await resp.json()) as {
    ResponseCode?: string;
    ResponseDescription?: string;
    CheckoutRequestID?: string;
    MerchantRequestID?: string;
  };
  if (!resp.ok || body.ResponseCode !== "0" || !body.CheckoutRequestID) {
    throw new Error(body.ResponseDescription ?? `Daraja STK push rejected (HTTP ${resp.status})`);
  }

  await db.collection("payment_transactions").doc(input.transactionId).update({
    checkoutRequestId: body.CheckoutRequestID,
    merchantRequestId: body.MerchantRequestID ?? null,
    status: "AWAITING_CALLBACK",
    environment: process.env.DARAJA_ENV === "production" ? "PRODUCTION" : "SANDBOX",
    updatedAt: admin.firestore.FieldValue.serverTimestamp(),
  });

  return {
    checkoutRequestId: body.CheckoutRequestID,
    merchantRequestId: body.MerchantRequestID ?? "",
  };
}

function getMetadataValue(
  items: Array<{ Name: string; Value?: string | number }> | undefined,
  name: string
): string | number | undefined {
  return items?.find((entry) => entry.Name === name)?.Value;
}

/**
 * Idempotent Safaricom Daraja STK Callback processor.
 * - Handles duplicate callbacks safely via processed MpesaReceiptNumber & tx status checks.
 * - Handles failed/cancelled callbacks (ResultCode != 0) without marking the order paid.
 * - Handles part payments accurately (UNPAID / PARTIAL / PAID / OVERPAID).
 * - Creates an immutable 7-year receipt for every confirmed payment.
 */
export async function handleStkCallback(
  db: admin.firestore.Firestore,
  payload: StkCallbackPayload
): Promise<{ outcome: "CONFIRMED" | "DUPLICATE_IGNORED" | "FAILED" | "NOT_FOUND" }> {
  const cb = payload.Body?.stkCallback;
  if (!cb?.CheckoutRequestID) {
    throw new Error("Invalid Daraja callback payload: missing CheckoutRequestID.");
  }

  const txQuery = await db
    .collection("payment_transactions")
    .where("checkoutRequestId", "==", cb.CheckoutRequestID)
    .limit(1)
    .get();

  if (txQuery.empty) {
    return { outcome: "NOT_FOUND" };
  }

  const txRef = txQuery.docs[0].ref;
  const metaItems = cb.CallbackMetadata?.Item;
  const mpesaReceipt = String(getMetadataValue(metaItems, "MpesaReceiptNumber") ?? "").trim();
  const paidAmountRaw = Number(getMetadataValue(metaItems, "Amount") ?? 0);
  const resultCode = Number(cb.ResultCode ?? -1);
  const resultDesc = String(cb.ResultDesc ?? "Unknown Daraja callback result").slice(0, 300);

  return db.runTransaction(async (t) => {
    const txSnap = await t.get(txRef);
    const txData = txSnap.data();
    if (!txData) return { outcome: "NOT_FOUND" };

    // Duplicate guard 1: transaction already confirmed
    if (txData.status === "CONFIRMED") {
      return { outcome: "DUPLICATE_IGNORED" };
    }

    // Failed or cancelled callback (never mark order paid!)
    if (resultCode !== 0 || !mpesaReceipt || paidAmountRaw <= 0) {
      t.update(txRef, {
        status: "FAILED",
        resultCode,
        failureReason: resultDesc,
        callbackProcessedAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      t.set(db.collection("buyer_notifications").doc(), {
        buyerUid: txData.buyerUid,
        orderId: txData.orderId,
        title: "M-Pesa Payment Failed",
        message: `Order ${txData.orderId}: ${resultDesc}. No payment was recorded.`,
        type: "PAYMENT",
        read: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      return { outcome: "FAILED" };
    }

    // Duplicate guard 2: M-Pesa receipt number already recorded on another receipt
    const dupReceiptQuery = await db
      .collection("payment_receipts")
      .where("paymentReference", "==", mpesaReceipt)
      .limit(1)
      .get();
    if (!dupReceiptQuery.empty) {
      t.update(txRef, {
        status: "DUPLICATE_IGNORED",
        providerReference: mpesaReceipt,
        failureReason: `Duplicate callback ignored: receipt ${mpesaReceipt} already processed.`,
        callbackProcessedAt: admin.firestore.FieldValue.serverTimestamp(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      return { outcome: "DUPLICATE_IGNORED" };
    }

    const orderRef = db.collection("buyer_orders").doc(txData.orderId);
    const orderSnap = await t.get(orderRef);
    if (!orderSnap.exists) {
      return { outcome: "NOT_FOUND" };
    }
    const order = orderSnap.data()!;
    const amountKsh = Math.round(paidAmountRaw);
    const totalKsh = Number(order.totalKsh ?? 0);
    const prevPaid = Number(order.paidAmountKsh ?? 0);
    const newPaid = prevPaid + amountKsh;
    const balanceDue = Math.max(0, totalKsh - newPaid);
    const paymentStatus =
      newPaid <= 0
        ? "UNPAID"
        : newPaid > totalKsh
        ? "OVERPAID"
        : newPaid === totalKsh
        ? "PAID"
        : "PARTIAL";

    const nowMs = Date.now();
    const receiptNumber = `RCT-${mpesaReceipt.replace(/[^a-zA-Z0-9]/g, "").slice(0, 20)}`;

    t.update(txRef, {
      status: "CONFIRMED",
      amountKsh,
      providerReference: mpesaReceipt,
      receiptNumber,
      resultCode: 0,
      callbackProcessedAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    t.update(orderRef, {
      paidAmountKsh: newPaid,
      balanceDueKsh: balanceDue,
      paymentStatus,
      paymentReference: mpesaReceipt,
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    // Immutable 7-year receipt record
    t.set(db.collection("payment_receipts").doc(receiptNumber), {
      receiptNumber,
      orderId: txData.orderId,
      buyerUid: txData.buyerUid,
      buyerName: order.buyerName ?? "Buyer",
      channel: "MPESA_PAYBILL",
      paymentReference: mpesaReceipt,
      amountKsh,
      totalOrderKsh: totalKsh,
      cumulativePaidKsh: newPaid,
      balanceRemainingKsh: balanceDue,
      paymentStatusAfter: paymentStatus,
      issuedByUid: "SYSTEM_DARAJA_CALLBACK",
      isSandbox: process.env.DARAJA_ENV !== "production",
      issuedAtMillis: nowMs,
      retentionYears: 7,
      retentionUntilMillis: nowMs + SEVEN_YEARS_MS,
      immutable: true,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    t.set(db.collection("buyer_notifications").doc(), {
      buyerUid: txData.buyerUid,
      orderId: txData.orderId,
      title: paymentStatus === "PARTIAL" ? "Part Payment Confirmed" : "Payment Confirmed",
      message: `Received KSh ${amountKsh} (${mpesaReceipt}) for ${txData.orderId}. Balance: KSh ${balanceDue}. Receipt ${receiptNumber} issued.`,
      type: "PAYMENT",
      read: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    return { outcome: "CONFIRMED" };
  });
}
