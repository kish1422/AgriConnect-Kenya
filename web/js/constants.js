export const COLLECTIONS = {
  ADMINS: "admins",
  USER_ACCOUNTS: "user_accounts",
  FARMER_PROFILES: "farmer_profiles",
  FARMER_SUBMISSIONS: "farmer_submissions",
  BUYER_PROFILES: "buyer_profiles",
  BUYER_ORDERS: "buyer_orders",
  BUYER_NOTIFICATIONS: "buyer_notifications",
  BUYER_COMPLAINTS: "buyer_complaints",
  BUYER_FAVORITES: "buyer_favorites",
  PUBLIC_CATALOG: "public_catalog",
  PUBLIC_PAYMENT_CONFIG: "public_payment_config",
  ADMIN_BATCHES: "admin_batches",
  ADMIN_SETTINGS: "admin_settings",
  STAFF_MEMBERS: "staff_members",
  PAYMENT_RECEIPTS: "payment_receipts",
  PAYMENT_TRANSACTIONS: "payment_transactions",
  CREDIT_NOTES: "credit_notes",
  SUPPORT_TICKETS: "support_tickets",
  PLATFORM_CONFIG: "platform_config",
  INTEGRATION_CONFIGS: "integration_configs",
  ADMIN_AUDIT_LOGS: "admin_audit_logs",
  FARMER_ORDER_ALLOCATIONS: "farmer_order_allocations",
  PAYMENT_CLAIMS: "payment_claims",
  NOTIFICATION_OUTBOX: "notification_outbox",
  PICKUP_OUTLETS: "pickup_outlets",
  REVIEWS: "reviews",
};

export const BACKEND_INTEGRATIONS = [
  {
    id: "daraja",
    title: "Safaricom Daraja (M-Pesa Paybill)",
    subtitle: "Automated STK Push prompts & C2B payment callbacks using the order ID.",
    defaultProvider: "SAFARICOM_DARAJA",
    providerOptions: ["SAFARICOM_DARAJA"],
    secretFields: [
      { envKey: "DARAJA_CONSUMER_KEY", label: "Consumer Key" },
      { envKey: "DARAJA_CONSUMER_SECRET", label: "Consumer Secret" },
      { envKey: "DARAJA_PASSKEY", label: "Lipa Na M-Pesa Passkey" },
    ],
    envVarSummary: "DARAJA_CONSUMER_KEY, DARAJA_CONSUMER_SECRET, DARAJA_PASSKEY",
  },
  {
    id: "bank_webhook",
    title: "Bank Account Auto-Sync (IPN Webhook)",
    subtitle: "HMAC-SHA256 verification for automatic bank deposit updates of any amount.",
    defaultProvider: "KCB_BUNI",
    providerOptions: ["KCB_BUNI", "EQUITY_JENGA", "COOP_CONNECT", "PESAPAL", "GENERIC_KENYA_BANK"],
    secretFields: [
      { envKey: "BANK_WEBHOOK_SECRET", label: "Webhook HMAC Secret (min 32 chars)" },
    ],
    envVarSummary: "BANK_WEBHOOK_SECRET",
  },
  {
    id: "kra_etims",
    title: "KRA eTIMS (OSCU / VSCU)",
    subtitle: "Fiscal invoice signing. PDFs stay marked 'NOT AN eTIMS TAX INVOICE' until live.",
    defaultProvider: "KRA_ETIMS_OSCU",
    providerOptions: ["KRA_ETIMS_OSCU", "KRA_ETIMS_VSCU"],
    secretFields: [
      { envKey: "ETIMS_CMC_KEY", label: "CMC / API Key" },
    ],
    envVarSummary: "ETIMS_CMC_KEY",
  },
  {
    id: "email_reports",
    title: "CEO Reports & Receipt Email",
    subtitle: "Nightly/monthly reports, tax schedules & receipts sent automatically.",
    defaultProvider: "RESEND",
    providerOptions: ["RESEND", "SENDGRID"],
    secretFields: [
      { envKey: "RESEND_API_KEY", label: "Email Provider API Key" },
    ],
    envVarSummary: "RESEND_API_KEY",
  },
  {
    id: "sms_alerts",
    title: "SMS OTP & Order Alerts",
    subtitle: "Phone verification codes and Kenyan SMS notifications.",
    defaultProvider: "AFRICAS_TALKING",
    providerOptions: ["AFRICAS_TALKING"],
    secretFields: [
      { envKey: "AT_API_KEY", label: "Africa's Talking API Key" },
    ],
    envVarSummary: "AT_API_KEY",
  },
];

export const STAFF_DUTIES = [
  { id: "FARMER_VERIFICATION", label: "Farmer Verification" },
  { id: "STOCK_AND_PRICING", label: "Stock, Pricing & Products" },
  { id: "ORDERS_AND_DISPATCH", label: "Orders & Disputes" },
  { id: "PAYMENTS_AND_BILLING", label: "Payments & Billing" },
  { id: "ANALYTICS_AND_REPORTS", label: "Overview & Analytics" },
  { id: "SUPPORT_AND_EXTENSION", label: "Support & Extension" },
];

export const CATEGORIES = [
  { id: "ALL", label: "All" },
  { id: "VEGETABLES", label: "Vegetables" },
  { id: "FRUITS", label: "Fruits" },
  { id: "CEREALS_AND_GRAINS", label: "Cereals & Grains" },
  { id: "TUBERS", label: "Tubers" },
  { id: "POULTRY", label: "Poultry" },
  { id: "DAIRY", label: "Dairy" },
  { id: "LIVESTOCK", label: "Livestock" },
  { id: "SEEDS_AND_SEEDLINGS", label: "Seeds & Seedlings" },
  { id: "INPUTS", label: "Inputs" },
];

export const GRADES = ["A", "B", "C", "STANDARD"];

export const BUYER_TYPES = [
  { id: "INDIVIDUAL", label: "Individual" },
  { id: "COMPANY", label: "Company" },
  { id: "INSTITUTION", label: "Institution" },
  { id: "RESTAURANT", label: "Restaurant" },
  { id: "RETAILER", label: "Retailer" },
  { id: "WHOLESALER", label: "Wholesaler" },
  { id: "OTHER", label: "Other" },
];

export const ORDER_STATUSES = [
  { id: "ORDER_PLACED", label: "Order Placed" },
  { id: "ORDER_RECEIVED", label: "Received" },
  { id: "CONFIRMED", label: "Confirmed" },
  { id: "PREPARING", label: "Preparing" },
  { id: "READY_FOR_DISPATCH", label: "Ready for Dispatch" },
  { id: "OUT_FOR_DELIVERY", label: "Out for Delivery" },
  { id: "DELIVERED", label: "Delivered" },
  { id: "CANCELLED", label: "Cancelled" },
];

export const COMPLAINT_CATEGORIES = [
  { id: "QUALITY", label: "Produce Quality" },
  { id: "QUANTITY", label: "Missing / Wrong Quantity" },
  { id: "DAMAGED", label: "Damaged Items" },
  { id: "LATE_DELIVERY", label: "Late Delivery" },
  { id: "PAYMENT", label: "Payment / Invoice" },
  { id: "OTHER", label: "Other" },
];

export const KENYAN_COUNTIES = [
  "Baringo", "Bomet", "Bungoma", "Busia", "Elgeyo-Marakwet", "Embu", "Garissa",
  "Homa Bay", "Isiolo", "Kajiado", "Kakamega", "Kericho", "Kiambu", "Kilifi",
  "Kirinyaga", "Kisii", "Kisumu", "Kitui", "Kwale", "Laikipia", "Lamu",
  "Machakos", "Makueni", "Mandera", "Marsabit", "Meru", "Migori", "Mombasa",
  "Murang'a", "Nairobi", "Nakuru", "Nandi", "Narok", "Nyamira", "Nyandarua",
  "Nyeri", "Samburu", "Siaya", "Taita-Taveta", "Tana River", "Tharaka-Nithi",
  "Trans Nzoia", "Turkana", "Uasin Gishu", "Vihiga", "Wajir", "West Pokot",
];



export function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function categoryLabel(category) {
  return CATEGORIES.find((c) => c.id === category)?.label || String(category || "").replace(/_/g, " ");
}

export function categoryImage(category) {
  if (category === "VEGETABLES") return "assets/veg.jpg";
  if (category === "FRUITS") return "assets/fruit.jpg";
  if (category === "CEREALS_AND_GRAINS" || category === "SEEDS_AND_SEEDLINGS") return "assets/grain.jpg";
  return "assets/hero.jpg";
}

export function resolveProductImage(item) {
  const raw = item?.imageDataUrl;
  if (typeof raw === "string" && raw.length <= 220000 && /^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(raw)) {
    return raw;
  }
  return categoryImage(item?.category);
}

export function orderStatusLabel(status) {
  return ORDER_STATUSES.find((s) => s.id === status)?.label || status || "Order Placed";
}

export function formatKsh(amount) {
  const num = Number(amount || 0);
  if (!Number.isFinite(num)) return "0";
  return Math.round(num).toLocaleString("en-KE");
}

export function formatQty(value) {
  const num = Number(value || 0);
  if (!Number.isFinite(num)) return "0";
  return num % 1 === 0 ? num.toLocaleString("en-KE") : num.toLocaleString("en-KE", { maximumFractionDigits: 2 });
}

export function normalizeKenyanPhone(raw) {
  const digits = String(raw || "").trim().replace(/[\s\-()]/g, "");
  if (/^\+254(7|1)\d{8}$/.test(digits)) return digits;
  if (/^254(7|1)\d{8}$/.test(digits)) return `+${digits}`;
  if (/^0(7|1)\d{8}$/.test(digits)) return `+254${digits.slice(1)}`;
  return null;
}

export function slugifyBatchKey(name, grade, unit) {
  const clean = (s) =>
    String(s || "")
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, "_")
      .replace(/^_+|_+$/g, "");
  return `${clean(name)}__${clean(grade)}__${clean(unit)}`;
}

export function generateOrderId() {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let suffix = "";
  const buf = new Uint8Array(4);
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(buf);
    for (let i = 0; i < 4; i++) suffix += chars[buf[i] % chars.length];
  } else {
    for (let i = 0; i < 4; i++) suffix += chars[Math.floor(Math.random() * chars.length)];
  }
  return `AC-${y}${m}${day}-${suffix}`;
}

export function generatePaymentAccountCode() {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let suffix = "";
  const buf = new Uint8Array(5);
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(buf);
    for (let i = 0; i < 5; i++) suffix += chars[buf[i] % chars.length];
  } else {
    for (let i = 0; i < 5; i++) suffix += chars[Math.floor(Math.random() * chars.length)];
  }
  return `AC${suffix}`;
}

export function calculateProductPricing({
  stockQty,
  buyingUnitCost,
  transport = 0,
  labour = 0,
  packaging = 0,
  storage = 0,
  paymentCharges = 0,
  other = 0,
  spoilagePercent = 5,
  targetMarginPercent = 20,
  overrideSellingPrice = null,
}) {
  const qty = Math.max(0, Number(stockQty) || 0);
  const unitCost = Math.max(0, Number(buyingUnitCost) || 0);
  const totalExpenses =
    Math.max(0, Number(transport) || 0) +
    Math.max(0, Number(labour) || 0) +
    Math.max(0, Number(packaging) || 0) +
    Math.max(0, Number(storage) || 0) +
    Math.max(0, Number(paymentCharges) || 0) +
    Math.max(0, Number(other) || 0);
  const spoilage = Math.min(99, Math.max(0, Number(spoilagePercent) || 0));
  const margin = Math.min(99, Math.max(0, Number(targetMarginPercent) || 0));

  if (qty <= 0) return null;

  const produceCost = qty * unitCost;
  const totalCost = produceCost + totalExpenses;
  const sellableQty = Number((qty * (1 - spoilage / 100)).toFixed(4));
  if (sellableQty <= 0) return null;

  const landedCostExact = totalCost / sellableQty;
  const landedCostDisplay = Number(landedCostExact.toFixed(2));
  const suggestedPrice = Math.max(1, Math.ceil(landedCostExact / (1 - margin / 100)));
  const activePrice =
    overrideSellingPrice && Number(overrideSellingPrice) > 0
      ? Math.round(Number(overrideSellingPrice))
      : suggestedPrice;
  const estimatedRevenue = Math.round(sellableQty * activePrice);
  const estimatedProfit = Math.round(estimatedRevenue - totalCost);
  const actualMarginPercent =
    estimatedRevenue > 0 ? Number(((estimatedProfit / estimatedRevenue) * 100).toFixed(1)) : 0;

  return {
    totalQuantity: qty,
    produceCost: Number(produceCost.toFixed(2)),
    totalExpenses: Number(totalExpenses.toFixed(2)),
    totalCost: Number(totalCost.toFixed(2)),
    sellableQuantity: sellableQty,
    landedCostPerUnit: landedCostDisplay,
    suggestedPriceKsh: suggestedPrice,
    activePriceKsh: activePrice,
    estimatedRevenueKsh: estimatedRevenue,
    estimatedProfitKsh: estimatedProfit,
    actualMarginPercent,
    isBelowCost: activePrice < landedCostExact,
  };
}
