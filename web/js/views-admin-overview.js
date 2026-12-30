import { STAFF_DUTIES, escapeHtml, formatKsh, formatQty } from "./constants.js";
import { buildAdminAnalytics } from "./analytics.js";

function renderBarCard(title, rows, emptyText, options = {}) {
  const { prefix = "KSh ", barClass = "" } = options;
  const max = rows.reduce((m, r) => Math.max(m, Number(r.value || 0)), 0) || 1;
  const body = rows.length
    ? `<div class="bar-list">${rows
        .map((r) => {
          const pct = Math.max(3, Math.round((Number(r.value || 0) / max) * 100));
          return `
            <div class="bar-item">
              <div class="bar-meta">
                <span>${escapeHtml(r.label)}</span>
                <strong>${escapeHtml(prefix)}${formatKsh(r.value)}</strong>
              </div>
              <div class="bar-track"><div class="bar-fill ${barClass}" style="width: ${pct}%;"></div></div>
            </div>
          `;
        })
        .join("")}</div>`
    : `<p class="muted small">${escapeHtml(emptyText)}</p>`;

  return `
    <div class="card">
      <h3>${escapeHtml(title)}</h3>
      ${body}
    </div>
  `;
}

export function renderAdminOverviewTab(state, allowedTabs) {
  const a = buildAdminAnalytics(state, "ALL");
  const canOpen = (tab) => allowedTabs.includes(tab);

  const alerts = [];
  if (a.pendingFarmers > 0 && canOpen("farmers")) {
    alerts.push({
      cls: "is-warn",
      text: `${a.pendingFarmers} farmer application(s) waiting verification`,
      tab: "farmers",
      cta: "Review Farmers",
    });
  }
  if (a.pendingSubs > 0 && canOpen("submissions")) {
    alerts.push({
      cls: "is-warn",
      text: `${a.pendingSubs} harvest submission(s) waiting inspection`,
      tab: "submissions",
      cta: "Inspect",
    });
  }
  if (a.farmerPayoutsOwed > 0 && canOpen("submissions")) {
    alerts.push({
      cls: "is-warn",
      text: `KSh ${formatKsh(a.farmerPayoutsOwed)} owed in accepted farmer payouts`,
      tab: "submissions",
      cta: "Payouts",
    });
  }
  if (a.unpaidOrdersCount > 0 && canOpen("orders")) {
    alerts.push({
      cls: "is-warn",
      text: `${a.unpaidOrdersCount} active order(s) with KSh ${formatKsh(a.unpaidBalance)} unpaid balance`,
      tab: "orders",
      cta: "View Orders",
    });
  }
  if (a.belowCostListings.length > 0 && canOpen("products")) {
    alerts.push({
      cls: "is-danger",
      text: `${a.belowCostListings.length} product(s) priced below landed cost`,
      tab: "products",
      cta: "Fix Pricing",
    });
  }
  if (a.lowStockProducts.length > 0 && canOpen("products")) {
    alerts.push({
      cls: "",
      text: `${a.lowStockProducts.length} product(s) running low on stock (≤ 20 units)`,
      tab: "products",
      cta: "Restock",
    });
  }
  if (a.openDisputes > 0 && canOpen("disputes")) {
    alerts.push({
      cls: "is-danger",
      text: `${a.openDisputes} open buyer dispute(s) awaiting resolution`,
      tab: "disputes",
      cta: "Resolve",
    });
  }
  if (a.openTickets > 0 && canOpen("support")) {
    alerts.push({
      cls: "is-warn",
      text: `${a.openTickets} open support / extension request(s)`,
      tab: "support",
      cta: "Respond",
    });
  }

  const quickItems = [
    canOpen("analytics") && { tab: "analytics", title: "Full Analytics", sub: "Charts, EAT reports & CSV" },
    canOpen("products") && { tab: "products", title: "Products & Pricing", sub: `${a.liveProductsCount} live · ${a.pausedProductsCount} paused` },
    canOpen("farmers") && { tab: "farmers", title: "Farmers", sub: `${a.approvedFarmers} verified · ${a.pendingFarmers} pending` },
    canOpen("buyers") && { tab: "buyers", title: "Buyers", sub: `${a.buyersCount} total · ${a.padBuyers} PAD` },
    canOpen("submissions") && { tab: "submissions", title: "Submissions", sub: `${a.pendingSubs} pending review` },
    canOpen("orders") && { tab: "orders", title: "Orders", sub: `${a.ordersCount} active · ${a.cancelledCount} cancelled` },
    canOpen("disputes") && { tab: "disputes", title: "Disputes", sub: `${a.openDisputes} open` },
    canOpen("support") && { tab: "support", title: "Support", sub: `${a.openTickets} open` },
    canOpen("staff") && { tab: "staff", title: "Staff & Duties", sub: `${a.staffCount} staff assigned` },
    canOpen("platform") && { tab: "platform", title: "Go-Live & API Keys", sub: "Mode & backend vault" },
  ].filter(Boolean);

  const orders = state.adminOrders || [];
  const allocs = state.adminAllocations || [];
  const moneyIn = Math.max(
    a.cashCollected,
    orders.reduce((sum, o) => sum + Number(o.paidAmountKsh || (o.paymentStatus === "PAID" ? o.totalKsh || 0 : 0)), 0)
  );
  const allocPaidOut = allocs
    .filter((al) => al.payoutStatus === "PAID")
    .reduce((sum, al) => sum + Number(al.netFarmerPayoutKsh || 0), 0);
  const moneyOut = Math.round(allocPaidOut + Number(a.farmerPayoutsPaid || 0));
  const moneyLeft = Math.round(moneyIn - moneyOut);
  const queuedPayouts = allocs
    .filter((al) => al.payoutStatus === "AUTO_PAYOUT_QUEUED")
    .reduce((sum, al) => sum + Number(al.netFarmerPayoutKsh || 0), 0);
  const unpaidAllocOwed = allocs
    .filter((al) => al.payoutStatus !== "PAID" && al.status !== "REFUSED" && al.status !== "BUYER_CANCELLED")
    .reduce((sum, al) => sum + Number(al.netFarmerPayoutKsh || 0), 0);
  const grossProfit5Pct = Math.round(
    allocs
      .filter((al) => al.status !== "REFUSED" && al.status !== "BUYER_CANCELLED")
      .reduce((sum, al) => sum + Number(al.commissionAmountKsh || Math.round(Number(al.grossAmountKsh || 0) * 0.05)), 0)
  );
  const effectiveGrossProfit = grossProfit5Pct > 0
    ? grossProfit5Pct
    : Math.round(orders.filter((o) => o.status !== "CANCELLED").reduce((sum, o) => sum + Number(o.commissionTotalKsh || 0), 0));

  return `
    <div class="stack">
      <div class="card" style="border-left: 5px solid var(--forest); background: linear-gradient(135deg, #f3faf5 0%, #fffdf6 100%);">
        <div class="row-between" style="flex-wrap: wrap;">
          <div>
            <h3>Accountant Financial Ledger (Real-Time)</h3>
            <p class="muted small">Live cashflow across confirmed buyer payments, farmer payouts &amp; 5% platform commission.</p>
          </div>
          <span class="badge badge-green">Live Sync</span>
        </div>
        <div class="kpi-grid-lg" style="margin-top: 10px;">
          <div class="kpi-tile">
            <span class="kpi-label">Money In (Received)</span>
            <span class="kpi-val-lg kpi-val-green">KSh ${formatKsh(moneyIn)}</span>
            <span class="kpi-sub">Confirmed buyer payments</span>
          </div>
          <div class="kpi-tile">
            <span class="kpi-label">Money Out (Paid Farmers)</span>
            <span class="kpi-val-lg">KSh ${formatKsh(moneyOut)}</span>
            <span class="kpi-sub">Completed payouts</span>
          </div>
          <div class="kpi-tile">
            <span class="kpi-label">Money Left in Account</span>
            <span class="kpi-val-lg ${moneyLeft >= 0 ? "kpi-val-green" : "kpi-val-red"}">KSh ${formatKsh(moneyLeft)}</span>
            <span class="kpi-sub">Money In minus Money Out</span>
          </div>
          <div class="kpi-tile">
            <span class="kpi-label">Gross Profit (5% Fee)</span>
            <span class="kpi-val-lg kpi-val-green">KSh ${formatKsh(effectiveGrossProfit)}</span>
            <span class="kpi-sub">Pending payouts: KSh ${formatKsh(unpaidAllocOwed + a.farmerPayoutsOwed)}${queuedPayouts > 0 ? ` · Auto-queued: KSh ${formatKsh(queuedPayouts)}` : ""}</span>
          </div>
        </div>
      </div>

      <div class="kpi-grid-lg">
        <div class="kpi-tile">
          <span class="kpi-label">Gross Sales (Active)</span>
          <span class="kpi-val-lg">KSh ${formatKsh(a.grossSales)}</span>
          <span class="kpi-sub">${a.ordersCount} order(s) · Avg KSh ${formatKsh(a.avgOrderValue)}</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Cash Collected</span>
          <span class="kpi-val-lg kpi-val-green">KSh ${formatKsh(a.cashCollected)}</span>
          <span class="kpi-sub">M-Pesa KSh ${formatKsh(a.mpesaCollected)} · Bank KSh ${formatKsh(a.bankCollected)}</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Unpaid Order Balance</span>
          <span class="kpi-val-lg ${a.unpaidBalance > 0 ? "kpi-val-amber" : "kpi-val-green"}">KSh ${formatKsh(a.unpaidBalance)}</span>
          <span class="kpi-sub">${a.unpaidOrdersCount} active unpaid order(s)</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Live Stock Value</span>
          <span class="kpi-val-lg">KSh ${formatKsh(a.stockRetailValue)}</span>
          <span class="kpi-sub">${a.liveProductsCount} live · ${a.lowStockProducts.length} low stock</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Verified Farmers</span>
          <span class="kpi-val-lg kpi-val-green">${a.approvedFarmers}</span>
          <span class="kpi-sub">${a.pendingFarmers} pending · ${a.rejectedFarmers} rejected</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Registered Buyers</span>
          <span class="kpi-val-lg">${a.buyersCount}</span>
          <span class="kpi-sub">${a.verifiedBuyers} verified · ${a.padBuyers} Pay-After-Delivery</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Batch Expenses Recorded</span>
          <span class="kpi-val-lg">KSh ${formatKsh(a.totalExpenses)}</span>
          <span class="kpi-sub">${a.batchesCount} costed batch(es)</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Farmer Payouts Owed</span>
          <span class="kpi-val-lg ${a.farmerPayoutsOwed > 0 ? "kpi-val-amber" : "kpi-val-green"}">KSh ${formatKsh(a.farmerPayoutsOwed)}</span>
          <span class="kpi-sub">Paid so far: KSh ${formatKsh(a.farmerPayoutsPaid)}</span>
        </div>
      </div>

      <div class="card">
        <div class="row-between">
          <h3>Needs Attention (${alerts.length})</h3>
          <span class="badge ${alerts.length ? "badge-amber" : "badge-green"}">${alerts.length ? "Action Needed" : "All Clear"}</span>
        </div>
        ${
          alerts.length
            ? `<div class="alert-list">${alerts
                .map(
                  (al) => `
                <div class="alert-item ${al.cls}">
                  <span class="small bold">${escapeHtml(al.text)}</span>
                  <button type="button" class="btn btn-outline btn-sm" data-action="set-admin-tab" data-tab="${escapeHtml(al.tab)}">${escapeHtml(al.cta)}</button>
                </div>
              `
                )
                .join("")}</div>`
            : `<p class="muted small">Everything is up to date — no pending farmer approvals, disputes, or low-stock warnings.</p>`
        }
      </div>

      <div class="card">
        <h3>Jump to Operations</h3>
        <div class="quick-grid">
          ${quickItems
            .map(
              (q) => `
            <button type="button" class="quick-card" data-action="set-admin-tab" data-tab="${escapeHtml(q.tab)}">
              <span class="bold small" style="color: var(--forest);">${escapeHtml(q.title)}</span>
              <span class="muted small">${escapeHtml(q.sub)}</span>
            </button>
          `
            )
            .join("")}
        </div>
      </div>

      ${renderBarCard("Top Products by Revenue", a.byProduct, "No active orders recorded yet — sales bars will fill automatically once buyers order.")}
    </div>
  `;
}

export function renderAdminAnalyticsTab(state) {
  const range = state.analyticsRange || "ALL";
  const a = buildAdminAnalytics(state, range);

  return `
    <div class="stack">
      <div class="row-between" style="flex-wrap: wrap;">
        <div>
          <h3>Analytics &amp; Financial Reports</h3>
          <p class="muted small">Live figures calculated from Firestore in Kenya time (EAT UTC+3) · Period: <strong>${escapeHtml(a.rangeLabel)}</strong></p>
        </div>
        <div class="row-wrap">
          <button type="button" class="btn btn-outline btn-sm" data-action="export-orders-csv">Export Orders CSV</button>
          <button type="button" class="btn btn-outline btn-sm" data-action="export-catalog-csv">Export Stock &amp; Costs CSV</button>
        </div>
      </div>

      <div class="row-wrap">
        ${[
          { id: "TODAY", label: "Today (EAT)" },
          { id: "MONTH", label: "This Month" },
          { id: "ALL", label: "All Time" },
        ]
          .map(
            (r) =>
              `<button type="button" class="chip ${range === r.id ? "is-active" : ""}" data-action="set-analytics-range" data-range="${r.id}">${escapeHtml(r.label)}</button>`
          )
          .join("")}
      </div>

      <div class="kpi-grid-lg">
        <div class="kpi-tile">
          <span class="kpi-label">Net Sales</span>
          <span class="kpi-val-lg">KSh ${formatKsh(a.grossSales)}</span>
          <span class="kpi-sub">${a.ordersCount} active order(s)</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Cash Collected</span>
          <span class="kpi-val-lg kpi-val-green">KSh ${formatKsh(a.cashCollected)}</span>
          <span class="kpi-sub">${a.receiptsCount} receipt(s) recorded</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Est. Catalog Profit</span>
          <span class="kpi-val-lg ${a.estCatalogProfit >= 0 ? "kpi-val-green" : "kpi-val-red"}">KSh ${formatKsh(a.estCatalogProfit)}</span>
          <span class="kpi-sub">Total batch cost KSh ${formatKsh(a.totalBatchCost)}</span>
        </div>
        <div class="kpi-tile">
          <span class="kpi-label">Cancelled Orders</span>
          <span class="kpi-val-lg ${a.cancelledCount > 0 ? "kpi-val-red" : ""}">${a.cancelledCount}</span>
          <span class="kpi-sub">Value: KSh ${formatKsh(a.cancelledValue)}</span>
        </div>
      </div>

      <div class="analytics-grid">
        ${renderBarCard("Sales by Product", a.byProduct, "No product sales recorded in this period.", { barClass: "is-fresh" })}
        ${renderBarCard("Sales by County", a.byCounty, "No county order data in this period.")}
        ${renderBarCard("Sales by Buyer Type", a.byBuyerType, "No buyer-type breakdown in this period.", { barClass: "is-gold" })}
        ${renderBarCard("Order Status Breakdown", a.orderStatusRows, "No orders placed in this period.", { prefix: "", barClass: "is-fresh" })}
        ${renderBarCard("Batch Expense Breakdown", a.expenseRows, "Add expenses inside Products & Pricing → Edit to populate this chart.", { barClass: "is-red" })}
        <div class="card">
          <h3>Payment Channels &amp; Health</h3>
          <div class="stack" style="gap: 8px;">
            <div class="row-between small"><span>M-Pesa Paybill Receipts</span><strong>KSh ${formatKsh(a.mpesaCollected)}</strong></div>
            <div class="row-between small"><span>Bank Transfer Receipts</span><strong>KSh ${formatKsh(a.bankCollected)}</strong></div>
            <div class="row-between small"><span>Unpaid Order Balance</span><strong class="${a.unpaidBalance > 0 ? "danger-text" : ""}">KSh ${formatKsh(a.unpaidBalance)}</strong></div>
            <div class="row-between small"><span>Farmer Payouts Owed</span><strong>KSh ${formatKsh(a.farmerPayoutsOwed)}</strong></div>
            <div class="row-between small"><span>Avg. Order Value</span><strong>KSh ${formatKsh(a.avgOrderValue)}</strong></div>
            <div class="row-between small"><span>Low-Stock Products (≤ 20)</span><strong>${a.lowStockProducts.length}</strong></div>
          </div>
        </div>
      </div>

      ${
        a.lowStockProducts.length
          ? `
        <div class="card">
          <h3>Low Stock Watchlist (${a.lowStockProducts.length})</h3>
          <div class="stack" style="gap: 6px;">
            ${a.lowStockProducts
              .map(
                (p) => `
              <div class="row-between small" style="border-bottom: 1px solid var(--line); padding-bottom: 6px;">
                <span><strong>${escapeHtml(p.name)}</strong> (${escapeHtml(p.grade)})</span>
                <span class="badge ${Number(p.availableQuantity) <= 5 ? "badge-red" : "badge-amber"}">${formatQty(p.availableQuantity)} ${escapeHtml(p.unit)} left</span>
              </div>
            `
              )
              .join("")}
          </div>
        </div>
      `
          : ""
      }
    </div>
  `;
}

export function renderAdminStaffTab(state) {
  const staff = state.adminStaff || [];
  const accounts = state.adminUserAccounts || [];

  const userOpts = accounts
    .map(
      (u) =>
        `<option value="${escapeHtml(u.userId || u.id)}">${escapeHtml(u.displayName || u.email)} — ${escapeHtml(u.email)} (${escapeHtml(u.role)})</option>`
    )
    .join("");

  return `
    <div class="stack">
      <form id="staff-assign-form" class="card" novalidate>
        <h3>Appoint or Update Staff Member</h3>
        <p class="muted small">Assign duty-locked access to any signed-in user. Staff only see the tabs you tick below.</p>
        ${
          accounts.length
            ? `
          <div class="form-grid">
            <div class="field">
              <label for="st-user">Select Signed-In Account</label>
              <select id="st-user" name="uid" class="select">${userOpts}</select>
            </div>
            <div class="field">
              <label for="st-title">Job Title</label>
              <input id="st-title" name="jobTitle" class="input" placeholder="e.g. Stock Officer" required />
            </div>
          </div>
          <div class="stack" style="gap: 6px;">
            <span class="small bold muted">Allowed Duties:</span>
            <div class="duty-grid">
              ${STAFF_DUTIES.map(
                (d) => `
                <label class="duty-check">
                  <input type="checkbox" name="duties" value="${escapeHtml(d.id)}" />
                  <span>${escapeHtml(d.label)}</span>
                </label>
              `
              ).join("")}
            </div>
          </div>
          <button type="submit" class="btn btn-primary" ${state.busy ? "disabled" : ""}>Save Staff Permissions</button>
        `
            : `<p class="muted small">No user accounts loaded yet. Users appear here after signing in.</p>`
        }
      </form>

      <h3>Assigned Staff (${staff.length})</h3>
      ${
        staff.length
          ? staff
              .map(
                (s) => `
              <div class="card">
                <div class="row-between" style="flex-wrap: wrap;">
                  <div>
                    <p class="bold">${escapeHtml(s.displayName || s.email)} — ${escapeHtml(s.jobTitle || "Staff")}</p>
                    <p class="muted small">${escapeHtml(s.email || "")}</p>
                    <p class="small muted">Duties: ${escapeHtml((s.duties || []).join(", ") || "None")}</p>
                  </div>
                  <span class="badge ${s.active !== false ? "badge-green" : "badge-red"}">${s.active !== false ? "ACTIVE" : "PAUSED"}</span>
                </div>
                <div>
                  <button type="button" class="btn btn-outline btn-sm" data-action="toggle-staff-active" data-id="${escapeHtml(s.id)}">
                    ${s.active !== false ? "Pause Access" : "Re-Activate"}
                  </button>
                </div>
              </div>
            `
              )
              .join("")
          : `<div class="card"><p class="muted">No staff members appointed yet.</p></div>`
      }
    </div>
  `;
}

export function renderAdminSupportTab(state) {
  const tickets = state.adminTickets || [];
  return `
    <div class="stack">
      ${
        tickets.length
          ? tickets
              .map(
                (t) => `
              <div class="card">
                <div class="row-between" style="flex-wrap: wrap;">
                  <div>
                    <p class="bold">${escapeHtml(t.subject)} — ${escapeHtml(t.ownerName || "")}</p>
                    <p class="muted small">${escapeHtml(t.category || "")} · Priority: ${escapeHtml(t.priority || "NORMAL")}</p>
                  </div>
                  <span class="badge ${t.status === "RESOLVED" ? "badge-green" : "badge-amber"}">${escapeHtml(t.status)}</span>
                </div>
                <p class="small muted">${escapeHtml(t.message || "")}</p>
                <form class="row-wrap" data-action="update-ticket-form" data-id="${escapeHtml(t.id)}" novalidate>
                  <select name="status" class="select" style="flex: 1; min-width: 150px;">
                    ${["OPEN", "IN_REVIEW", "ESCALATED_TO_OFFICER", "RESOLVED"]
                      .map((st) => `<option value="${st}" ${st === t.status ? "selected" : ""}>${st}</option>`)
                      .join("")}
                  </select>
                  <input name="note" class="input" placeholder="Response note…" value="${escapeHtml(t.adminResponse || "")}" style="flex: 2; min-width: 180px;" />
                  <button type="submit" class="btn btn-primary btn-sm">Update</button>
                </form>
              </div>
            `
              )
              .join("")
          : `<div class="card"><p class="muted">No support or extension requests yet.</p></div>`
      }
    </div>
  `;
}
