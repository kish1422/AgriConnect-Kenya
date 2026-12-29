import * as admin from "firebase-admin";
import { onRequest } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { handleBankWebhookEvent, isBankWebhookConfigured, NormalizedBankWebhookPayload, verifyBankWebhookSignature } from "./bankWebhooks";
import { handleStkCallback, initiateStkPush, isDarajaConfigured, StkCallbackPayload } from "./daraja";
import { buildEtimsInvoicePayload, isEtimsEnabled, submitToKraEtims } from "./etims";
import { isCallerSuperAdmin, SaveIntegrationSecretPayload, saveIntegrationSecretsToVault } from "./integrationsVault";
import { runEveningReportJob, runMonthlyReportJob, runTaxPrepReminderJob } from "./reports";

admin.initializeApp();
const db = admin.firestore();

export const darajaStkPush = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed" });
    return;
  }
  try {
    const authHeader = req.headers.authorization ?? "";
    const idToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
    if (!idToken) {
      res.status(401).json({ error: "Missing Firebase ID token" });
      return;
    }
    const decoded = await admin.auth().verifyIdToken(idToken);
    if (!isDarajaConfigured()) {
      res.status(503).json({
        error: "DARAJA_NOT_CONFIGURED",
        message: "Safaricom Daraja sandbox credentials are not configured on this server yet.",
      });
      return;
    }

    const { orderId, phoneE164, amountKsh, transactionId } = req.body ?? {};
    const orderSnap = await db.collection("buyer_orders").doc(String(orderId)).get();
    if (!orderSnap.exists || orderSnap.data()?.buyerUid !== decoded.uid) {
      res.status(403).json({ error: "Order not found or not owned by caller." });
      return;
    }

    const result = await initiateStkPush(db, {
      orderId: String(orderId),
      buyerUid: decoded.uid,
      phoneE164: String(phoneE164),
      amountKsh: Number(amountKsh),
      transactionId: String(transactionId),
    });
    res.status(200).json({ status: "STK_SENT", ...result });
  } catch (err) {
    res.status(500).json({ error: err instanceof Error ? err.message : "STK push error" });
  }
});

export const darajaStkCallback = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed" });
    return;
  }
  try {
    const outcome = await handleStkCallback(db, req.body as StkCallbackPayload);
    // Safaricom expects HTTP 200 with ResultCode 0 to stop retrying delivered callbacks
    res.status(200).json({ ResultCode: 0, ResultDesc: "Accepted", outcome: outcome.outcome });
  } catch (err) {
    res.status(400).json({ ResultCode: 1, ResultDesc: err instanceof Error ? err.message : "Invalid callback" });
  }
});

export const etimsSubmitInvoice = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed" });
    return;
  }
  const invoiceNumber = String(req.body?.invoiceNumber ?? "");
  const snap = await db.collection("fiscal_invoices").doc(invoiceNumber).get();
  if (!snap.exists) {
    res.status(404).json({ error: "Invoice not found" });
    return;
  }
  const inv = snap.data()!;
  const payload = buildEtimsInvoicePayload({
    invoiceNumber: inv.invoiceNumber,
    orderId: inv.orderId,
    buyerName: inv.buyerName,
    totalKsh: inv.totalKsh,
    items: inv.items ?? [],
  });
  const result = await submitToKraEtims(payload);
  await db.collection("etims_logs").add({
    invoiceNumber,
    enabled: isEtimsEnabled(),
    status: result.status,
    message: result.message,
    createdAt: admin.firestore.FieldValue.serverTimestamp(),
  });
  res.status(200).json({ ...result, payload });
});

// Runs every evening at 19:00 Kenya time (Africa/Nairobi)
export const scheduledEveningReport = onSchedule(
  { schedule: "0 19 * * *", timeZone: "Africa/Nairobi" },
  async () => {
    await runEveningReportJob(db);
  }
);

// Runs on the 1st of every month at 08:00 Kenya time (Africa/Nairobi)
export const scheduledMonthlyReport = onSchedule(
  { schedule: "0 8 1 * *", timeZone: "Africa/Nairobi" },
  async () => {
    await runMonthlyReportJob(db);
  }
);

// Runs daily at 07:00 Kenya time to check admin-set tax filing dates and prepare schedules 5 days before
// NEVER files anything with KRA.
export const scheduledTaxPrepCheck = onSchedule(
  { schedule: "0 7 * * *", timeZone: "Africa/Nairobi" },
  async () => {
    await runTaxPrepReminderJob(db);
  }
);

// Automated Bank Account Payment Webhook / IPN (HMAC-SHA256 verified).
// Accepts ANY deposit, part payment, full payment, or overpayment and updates orders + receipts in real time.
export const bankPaymentWebhook = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed" });
    return;
  }
  if (!isBankWebhookConfigured()) {
    res.status(503).json({
      error: "BANK_WEBHOOK_NOT_CONFIGURED",
      message: "Set BANK_WEBHOOK_SECRET in server environment variables before enabling live bank webhooks.",
    });
    return;
  }
  const sigHeader = String(req.headers["x-webhook-signature"] ?? req.headers["x-signature"] ?? "");
  const rawBody = req.rawBody ?? Buffer.from(JSON.stringify(req.body ?? {}));
  if (!verifyBankWebhookSignature(rawBody, sigHeader)) {
    res.status(401).json({ error: "Invalid HMAC-SHA256 webhook signature" });
    return;
  }
  try {
    const result = await handleBankWebhookEvent(db, req.body as NormalizedBankWebhookPayload);
    res.status(200).json({ ok: true, ...result });
  } catch (err) {
    res.status(400).json({ error: err instanceof Error ? err.message : "Invalid bank webhook payload" });
  }
});

// Super Admin-only write-only API key & secret vault endpoint.
// Verifies Firebase ID token + /admins/{uid} active status, stores secrets encrypted in Google Cloud Secret Manager,
// and NEVER returns secret values to any client.
export const saveIntegrationSecret = onRequest(async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method not allowed" });
    return;
  }
  try {
    const authHeader = req.headers.authorization ?? "";
    const idToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7) : "";
    if (!idToken) {
      res.status(401).json({ error: "Missing Firebase ID token" });
      return;
    }
    const decoded = await admin.auth().verifyIdToken(idToken);
    const allowed = await isCallerSuperAdmin(db, decoded.uid);
    if (!allowed) {
      res.status(403).json({ error: "Only the active Super Admin / CEO may update backend API secrets." });
      return;
    }
    const result = await saveIntegrationSecretsToVault(
      db,
      decoded.uid,
      decoded.email ?? "",
      req.body as SaveIntegrationSecretPayload
    );
    res.status(200).json({ ok: true, ...result });
  } catch (err) {
    res.status(400).json({ error: err instanceof Error ? err.message : "Could not save integration secret." });
  }
});
