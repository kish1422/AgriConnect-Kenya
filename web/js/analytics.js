import { ORDER_STATUSES, orderStatusLabel } from "./constants.js";

const EAT_OFFSET_MS = 3 * 60 * 60 * 1000;

function toMillis(ts) {
  if (!ts) return 0;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts.seconds === "number") return ts.seconds * 1000;
  const num = Number(ts);
  return Number.isFinite(num) ? num : 0;
}

export function formatEatDateKey(ms = Date.now()) {
  const d = new Date(ms + EAT_OFFSET_MS);
  const y = d.getUTCFullYear();
  const m = String(d.getUTCMonth() + 1).padStart(2, "0");
  const day = String(d.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

export function formatEatMonthKey(ms = Date.now()) {
  return formatEatDateKey(ms).slice(0, 7);
}

function addToMap(map, key, val) {
  const k = String(key || "Unknown").trim() || "Unknown";
  map.set(k, (map.get(k) || 0) + val);
}

function mapToSortedList(map, limit = 8) {
  return Array.from(map.entries())
    .map(([label, value]) => ({ label, value: Math.round(value) }))
    .sort((a, b) => b.value - a.value)
    .slice(0, limit);
}

/**
 * Computes real-time operational & financial metrics purely from live Firestore docs
 * using Kenya time (EAT / UTC+3). Never invents or mocks figures.
 */
export function buildAdminAnalytics(state, range = "ALL") {
  const nowMs = Date.now();
  const todayKey = formatEatDateKey(nowMs);
  const monthKey = formatEatMonthKey(nowMs);

  const inRange = (ts) => {
    if (range === "ALL") return true;
    const ms = toMillis(ts);
    if (!ms) return false;
    if (range === "TODAY") return formatEatDateKey(ms) === todayKey;
    if (range === "MONTH") return formatEatMonthKey(ms) === monthKey;
    return true;
  };

  const buyerTypeByUid = new Map(
    (state.adminBuyers || []).map((b) => [b.userId || b.id, b.buyerType || "INDIVIDUAL"])
  );

  const ordersAll = state.adminOrders || [];
  const orders = ordersAll.filter((o) => inRange(o.createdAt));
  const activeOrders = orders.filter((o) => o.status !== "CANCELLED");
  const cancelledOrders = orders.filter((o) => o.status === "CANCELLED");

  const receipts = (state.adminReceipts || []).filter((r) => inRange(r.issuedAtMillis || r.createdAt));
  const mpesaCollected = receipts
    .filter((r) => r.channel === "MPESA_PAYBILL")
    .reduce((s, r) => s + Number(r.amountKsh || 0), 0);
  const bankCollected = receipts
    .filter((r) => r.channel === "BANK_TRANSFER")
    .reduce((s, r) => s + Number(r.amountKsh || 0), 0);

  const grossSales = activeOrders.reduce((s, o) => s + Number(o.totalKsh || 0), 0);
  const orderPaidSum = activeOrders.reduce((s, o) => s + Number(o.paidAmountKsh || 0), 0);
  const cashCollected = Math.max(orderPaidSum, mpesaCollected + bankCollected);
  const unpaidBalance = activeOrders.reduce((s, o) => {
    const due = Math.max(0, Number(o.totalKsh || 0) - Number(o.paidAmountKsh || 0) - Number(o.creditedAmountKsh || 0));
    return s + due;
  }, 0);
  const unpaidOrdersCount = activeOrders.filter(
    (o) => Number(o.totalKsh || 0) - Number(o.paidAmountKsh || 0) - Number(o.creditedAmountKsh || 0) > 0
  ).length;

  const statusCounts = new Map();
  for (const st of ORDER_STATUSES) statusCounts.set(st.id, 0);
  for (const o of orders) {
    statusCounts.set(o.status, (statusCounts.get(o.status) || 0) + 1);
  }
  const orderStatusRows = ORDER_STATUSES.map((st) => ({
    id: st.id,
    label: orderStatusLabel(st.id),
    value: statusCounts.get(st.id) || 0,
  })).filter((r) => r.value > 0);

  const byProductMap = new Map();
  const byCountyMap = new Map();
  const byBuyerTypeMap = new Map();
  for (const o of activeOrders) {
    addToMap(byCountyMap, o.deliveryCounty || "Unspecified", Number(o.totalKsh || 0));
    const rawType = buyerTypeByUid.get(o.buyerUid) || "INDIVIDUAL";
    const niceType = rawType.charAt(0) + rawType.slice(1).toLowerCase();
    addToMap(byBuyerTypeMap, niceType, Number(o.totalKsh || 0));
    for (const it of o.items || []) {
      addToMap(byProductMap, it.name || "Item", Number(it.lineTotalKsh || 0));
    }
  }

  // Catalog & Batch Costing
  const catalog = state.adminCatalog || [];
  const liveProducts = catalog.filter((p) => p.active);
  const pausedProducts = catalog.filter((p) => !p.active);
  const lowStockProducts = catalog.filter((p) => Number(p.availableQuantity || 0) <= 20);
  const stockRetailValue = liveProducts.reduce(
    (s, p) => s + Number(p.approvedPriceKsh || 0) * Number(p.availableQuantity || 0),
    0
  );

  const batches = state.adminBatches || [];
  const expenseTotals = {
    Transport: 0,
    Labour: 0,
    Packaging: 0,
    Storage: 0,
    "Payment Fees": 0,
    Other: 0,
  };
  let totalBatchCost = 0;
  let estCatalogProfit = 0;
  const belowCostListings = [];

  for (const b of batches) {
    expenseTotals.Transport += Number(b.transportKsh || 0);
    expenseTotals.Labour += Number(b.labourKsh || 0);
    expenseTotals.Packaging += Number(b.packagingKsh || 0);
    expenseTotals.Storage += Number(b.storageKsh || 0);
    expenseTotals["Payment Fees"] += Number(b.paymentChargesKsh || 0);
    expenseTotals.Other += Number(b.otherKsh || 0);
    totalBatchCost += Number(b.totalCostKsh || 0);
    estCatalogProfit += Number(b.estimatedProfitKsh || 0);
    if (Number(b.approvedPriceKsh || 0) > 0 && Number(b.approvedPriceKsh || 0) < Number(b.landedCostPerUnitKsh || 0)) {
      belowCostListings.push(b);
    }
  }

  const totalExpenses = Object.values(expenseTotals).reduce((s, v) => s + v, 0);
  const expenseRows = Object.entries(expenseTotals)
    .map(([label, value]) => ({ label, value: Math.round(value) }))
    .filter((r) => r.value > 0)
    .sort((a, b) => b.value - a.value);

  // Farmers, Buyers, Submissions, Disputes
  const farmers = state.adminFarmers || [];
  const pendingFarmers = farmers.filter((f) => f.verificationStatus === "PENDING").length;
  const approvedFarmers = farmers.filter((f) => f.verificationStatus === "APPROVED").length;
  const rejectedFarmers = farmers.filter((f) => f.verificationStatus === "REJECTED").length;

  const buyers = state.adminBuyers || [];
  const verifiedBuyers = buyers.filter((b) => b.emailVerified).length;
  const padBuyers = buyers.filter((b) => b.allowPayAfterDelivery).length;

  const submissions = state.adminSubmissions || [];
  const pendingSubs = submissions.filter((s) => s.status === "SUBMITTED").length;
  const acceptedSubs = submissions.filter((s) => s.status === "ACCEPTED");
  const farmerPayoutsOwed = acceptedSubs.reduce(
    (s, sub) => s + Math.max(0, Number(sub.owedAmountKsh || 0) - Number(sub.paidAmountKsh || 0)),
    0
  );
  const farmerPayoutsPaid = acceptedSubs.reduce((s, sub) => s + Number(sub.paidAmountKsh || 0), 0);

  const openDisputes = (state.adminComplaints || []).filter(
    (c) => c.status === "OPEN" || c.status === "IN_REVIEW"
  ).length;
  const openTickets = (state.adminTickets || []).filter(
    (t) => t.status === "OPEN" || t.status === "IN_REVIEW" || t.status === "ESCALATED_TO_OFFICER"
  ).length;

  const rangeLabel =
    range === "TODAY"
      ? `Today (${todayKey} EAT)`
      : range === "MONTH"
        ? `This Month (${monthKey} EAT)`
        : "All Time";

  return {
    rangeLabel,
    todayKey,
    monthKey,
    ordersCount: activeOrders.length,
    cancelledCount: cancelledOrders.length,
    cancelledValue: Math.round(cancelledOrders.reduce((s, o) => s + Number(o.totalKsh || 0), 0)),
    grossSales: Math.round(grossSales),
    cashCollected: Math.round(cashCollected),
    mpesaCollected: Math.round(mpesaCollected),
    bankCollected: Math.round(bankCollected),
    unpaidBalance: Math.round(unpaidBalance),
    unpaidOrdersCount,
    avgOrderValue: activeOrders.length ? Math.round(grossSales / activeOrders.length) : 0,
    receiptsCount: receipts.length,
    orderStatusRows,
    byProduct: mapToSortedList(byProductMap),
    byCounty: mapToSortedList(byCountyMap),
    byBuyerType: mapToSortedList(byBuyerTypeMap),
    liveProductsCount: liveProducts.length,
    pausedProductsCount: pausedProducts.length,
    totalProductsCount: catalog.length,
    lowStockProducts,
    stockRetailValue: Math.round(stockRetailValue),
    batchesCount: batches.length,
    totalBatchCost: Math.round(totalBatchCost),
    totalExpenses: Math.round(totalExpenses),
    estCatalogProfit: Math.round(estCatalogProfit),
    belowCostListings,
    expenseRows,
    farmersCount: farmers.length,
    pendingFarmers,
    approvedFarmers,
    rejectedFarmers,
    buyersCount: buyers.length,
    verifiedBuyers,
    padBuyers,
    pendingSubs,
    farmerPayoutsOwed: Math.round(farmerPayoutsOwed),
    farmerPayoutsPaid: Math.round(farmerPayoutsPaid),
    openDisputes,
    openTickets,
    staffCount: (state.adminStaff || []).length,
  };
}

function csvCell(val) {
  const s = String(val ?? "");
  return `"${s.replace(/"/g, '""')}"`;
}

export function downloadCsv(filename, headers, rows) {
  const lines = [
    headers.map(csvCell).join(","),
    ...rows.map((r) => r.map(csvCell).join(",")),
  ];
  const blob = new Blob([lines.join("\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
