import type * as admin from "firebase-admin";

export interface EmailSendResult {
  status: "SENT" | "NOT_CONFIGURED" | "FAILED";
  message: string;
}

const KENYA_TZ = "Africa/Nairobi";

export function formatKenyaDateKey(date: Date = new Date()): string {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: KENYA_TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(date);
}

export function formatKenyaMonthKey(date: Date = new Date()): string {
  return formatKenyaDateKey(date).slice(0, 7);
}

export function daysUntilInKenya(dueDateIso: string, now: Date = new Date()): number {
  const todayKey = formatKenyaDateKey(now);
  const [ty, tm, td] = todayKey.split("-").map(Number);
  const [dy, dm, dd] = dueDateIso.split("-").map(Number);
  const todayUtc = Date.UTC(ty, tm - 1, td);
  const dueUtc = Date.UTC(dy, dm - 1, dd);
  return Math.round((dueUtc - todayUtc) / 86_400_000);
}

export function isEmailProviderConfigured(): boolean {
  const provider = (process.env.REPORT_EMAIL_PROVIDER ?? "").trim().toLowerCase();
  if (provider === "resend") {
    return Boolean(process.env.RESEND_API_KEY && process.env.REPORT_EMAIL_FROM);
  }
  return false;
}

export async function sendCeoReportEmail(
  recipient: string,
  subject: string,
  plainTextBody: string
): Promise<EmailSendResult> {
  if (!isEmailProviderConfigured()) {
    return {
      status: "NOT_CONFIGURED",
      message: "Email delivery is not configured yet. Set REPORT_EMAIL_PROVIDER=resend, RESEND_API_KEY, and REPORT_EMAIL_FROM on the server.",
    };
  }
  try {
    const res = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${process.env.RESEND_API_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        from: process.env.REPORT_EMAIL_FROM,
        to: [recipient],
        subject,
        text: plainTextBody,
      }),
    });
    if (!res.ok) {
      const errText = await res.text();
      return { status: "FAILED", message: `Email API error (${res.status}): ${errText.slice(0, 240)}` };
    }
    return { status: "SENT", message: `Report emailed to ${recipient}.` };
  } catch (err) {
    return {
      status: "FAILED",
      message: err instanceof Error ? err.message : "Failed to dispatch email.",
    };
  }
}

export async function runEveningReportJob(db: admin.firestore.Firestore): Promise<{ dateKeyEat: string; emailStatus: string }> {
  const dateKeyEat = formatKenyaDateKey();
  const cfgSnap = await db.collection("admin_report_settings").doc("config").get();
  const cfg = cfgSnap.data() ?? {};
  const ceoEmail = String(cfg.ceoEmail ?? process.env.CEO_REPORT_EMAIL ?? "").trim();

  const ordersSnap = await db.collection("buyer_orders").get();
  const receiptsSnap = await db.collection("payment_receipts").get();
  const batchesSnap = await db.collection("admin_batches").get();
  const creditNotesSnap = await db.collection("credit_notes").get();

  const dayOrders = ordersSnap.docs
    .map((d) => d.data())
    .filter((o) => o.createdAt?.toDate && formatKenyaDateKey(o.createdAt.toDate()) === dateKeyEat);
  const activeOrders = dayOrders.filter((o) => o.status !== "CANCELLED");
  const cancelledOrders = dayOrders.filter((o) => o.status === "CANCELLED");
  const grossSales = activeOrders.reduce((sum, o) => sum + Number(o.totalKsh ?? 0), 0);
  const dayReceipts = receiptsSnap.docs
    .map((d) => d.data())
    .filter((r) => typeof r.issuedAtMillis === "number" && formatKenyaDateKey(new Date(r.issuedAtMillis)) === dateKeyEat);
  const cashCollected = dayReceipts.reduce((sum, r) => sum + Number(r.amountKsh ?? 0), 0);
  const unpaidOrders = ordersSnap.docs
    .map((d) => d.data())
    .filter((o) => o.status !== "CANCELLED" && Number(o.balanceDueKsh ?? 0) > 0);
  const unpaidBalance = unpaidOrders.reduce((sum, o) => sum + Number(o.balanceDueKsh ?? 0), 0);
  const creditNotesTotal = creditNotesSnap.docs
    .map((d) => d.data())
    .filter((cn) => typeof cn.issuedAtMillis === "number" && formatKenyaDateKey(new Date(cn.issuedAtMillis)) === dateKeyEat)
    .reduce((sum, cn) => sum + Number(cn.amountKsh ?? 0), 0);
  const overrides = batchesSnap.docs
    .map((d) => d.data())
    .filter((b) => Math.abs(Number(b.approvedPriceKsh ?? 0) - Number(b.suggestedPriceKsh ?? 0)) >= 1);

  const summary = [
    `AgriConnect Kenya — Evening Report (${dateKeyEat} EAT)`,
    `All figures calculated on server code.`,
    `Orders placed: ${dayOrders.length} | Cancelled: ${cancelledOrders.length}`,
    `Gross sales: KSh ${grossSales} | Credit notes: KSh ${creditNotesTotal} | Net sales: KSh ${Math.max(0, grossSales - creditNotesTotal)}`,
    `Cash collected today: KSh ${cashCollected}`,
    `Unpaid / part-paid orders: ${unpaidOrders.length} (Balance: KSh ${unpaidBalance})`,
    `Active price overrides flagged: ${overrides.length}`,
  ].join("\n");

  const emailResult = ceoEmail
    ? await sendCeoReportEmail(ceoEmail, `AgriConnect Evening Report — ${dateKeyEat}`, summary)
    : { status: "NOT_CONFIGURED" as const, message: "No CEO email configured." };

  await db.collection("admin_reports").add({
    reportType: "EVENING",
    periodKey: dateKeyEat,
    title: `Evening Report (${dateKeyEat} EAT)`,
    summaryText: summary,
    emailStatus: emailResult.status,
    createdByAdminUid: "server_scheduler",
    generatedAtMillis: Date.now(),
    createdAt: new Date(),
  });

  return { dateKeyEat, emailStatus: emailResult.status };
}

export async function runTaxPrepReminderJob(db: admin.firestore.Firestore): Promise<{ checked: number; triggered: number }> {
  const cfgSnap = await db.collection("admin_report_settings").doc("config").get();
  const cfg = cfgSnap.data() ?? {};
  const ceoEmail = String(cfg.ceoEmail ?? process.env.CEO_REPORT_EMAIL ?? "").trim();
  const filingDates: Array<{ label: string; dueDateIso: string }> = Array.isArray(cfg.taxFilingDates)
    ? cfg.taxFilingDates
    : [];

  let triggered = 0;
  for (const item of filingDates) {
    if (!item?.dueDateIso) continue;
    const daysUntil = daysUntilInKenya(String(item.dueDateIso));
    // Trigger schedule preparation exactly 5 days before filing date (never file with KRA!)
    if (daysUntil === 5) {
      triggered++;
      const periodMonth = formatKenyaMonthKey();
      const body = [
        `DRAFT FOR ACCOUNTANT — NOT FILED WITH KRA`,
        `Tax Filing: ${item.label}`,
        `Due Date: ${item.dueDateIso} (in 5 days — Kenya time)`,
        `Period reference: ${periodMonth}`,
        `Open Admin → Reports & AI → Tax Prep to export Sales, Purchase, and Expense CSV schedules for your accountant.`,
        `AgriConnect never files taxes automatically.`,
      ].join("\n");

      const emailResult = ceoEmail
        ? await sendCeoReportEmail(ceoEmail, `Tax Prep Due in 5 Days: ${item.label} (${item.dueDateIso})`, body)
        : { status: "NOT_CONFIGURED" as const, message: "No CEO email configured." };

      await db.collection("admin_reports").add({
        reportType: "TAX_PREP",
        periodKey: String(item.dueDateIso),
        title: `Tax Prep Reminder: ${item.label}`,
        summaryText: body,
        emailStatus: emailResult.status,
        createdByAdminUid: "server_scheduler",
        generatedAtMillis: Date.now(),
        createdAt: new Date(),
      });
    }
  }
  return { checked: filingDates.length, triggered };
}

export async function runMonthlyReportJob(db: admin.firestore.Firestore): Promise<{ monthKeyEat: string; emailStatus: string }> {
  const monthKeyEat = formatKenyaMonthKey();
  const cfgSnap = await db.collection("admin_report_settings").doc("config").get();
  const cfg = cfgSnap.data() ?? {};
  const ceoEmail = String(cfg.ceoEmail ?? process.env.CEO_REPORT_EMAIL ?? "").trim();

  const ordersSnap = await db.collection("buyer_orders").get();
  const receiptsSnap = await db.collection("payment_receipts").get();
  const monthOrders = ordersSnap.docs
    .map((d) => d.data())
    .filter((o) => o.createdAt?.toDate && formatKenyaMonthKey(o.createdAt.toDate()) === monthKeyEat && o.status !== "CANCELLED");
  const grossSales = monthOrders.reduce((sum, o) => sum + Number(o.totalKsh ?? 0), 0);
  const monthReceipts = receiptsSnap.docs
    .map((d) => d.data())
    .filter((r) => typeof r.issuedAtMillis === "number" && formatKenyaMonthKey(new Date(r.issuedAtMillis)) === monthKeyEat);
  const mpesaTotal = monthReceipts.filter((r) => r.channel === "MPESA_PAYBILL").reduce((sum, r) => sum + Number(r.amountKsh ?? 0), 0);
  const bankTotal = monthReceipts.filter((r) => r.channel === "BANK_TRANSFER").reduce((sum, r) => sum + Number(r.amountKsh ?? 0), 0);

  const summary = [
    `AgriConnect Kenya — Monthly Statement (${monthKeyEat} EAT)`,
    `Active orders: ${monthOrders.length} | Gross sales: KSh ${grossSales}`,
    `M-Pesa receipts: KSh ${mpesaTotal} | Bank receipts: KSh ${bankTotal}`,
    `Open Admin → Reports & AI → Monthly for full product/county/buyer-type profit breakdown, reconciliation, and AI explanation.`,
  ].join("\n");

  const emailResult = ceoEmail
    ? await sendCeoReportEmail(ceoEmail, `AgriConnect Monthly Report — ${monthKeyEat}`, summary)
    : { status: "NOT_CONFIGURED" as const, message: "No CEO email configured." };

  await db.collection("admin_reports").add({
    reportType: "MONTHLY",
    periodKey: monthKeyEat,
    title: `Monthly Statement (${monthKeyEat})`,
    summaryText: summary,
    emailStatus: emailResult.status,
    createdByAdminUid: "server_scheduler",
    generatedAtMillis: Date.now(),
    createdAt: new Date(),
  });

  return { monthKeyEat, emailStatus: emailResult.status };
}
