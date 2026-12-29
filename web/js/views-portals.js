import {
  CATEGORIES,
  GRADES,
  BUYER_TYPES,
  ORDER_STATUSES,
  COMPLAINT_CATEGORIES,
  KENYAN_COUNTIES,
  escapeHtml,
  categoryLabel,
  resolveProductImage,
  orderStatusLabel,
  formatKsh,
  formatQty,
  calculateProductPricing,
} from "./constants.js";
import { isValidJpegDataUrl } from "./image-util.js";
import {
  renderAdminOverviewTab,
  renderAdminAnalyticsTab,
  renderAdminStaffTab,
  renderAdminSupportTab,
} from "./views-admin-overview.js";
import { renderAdminPlatformTab } from "./views-admin-platform.js";

function statusBadgeClass(status) {
  const s = String(status || "").toUpperCase();
  if (["APPROVED", "ACCEPTED", "DELIVERED", "PAID", "RESOLVED", "CLOSED", "LIVE"].includes(s)) return "badge-green";
  if (["REJECTED", "CANCELLED", "PAUSED", "DISMISSED"].includes(s)) return "badge-red";
  if (["PENDING", "SUBMITTED", "PARTIAL", "OPEN", "IN_REVIEW", "PREPARING", "ORDER_PLACED"].includes(s)) return "badge-amber";
  return "badge-neutral";
}

function countyOptionsHtml(selected) {
  return KENYAN_COUNTIES.map(
    (c) => `<option value="${escapeHtml(c)}" ${c === selected ? "selected" : ""}>${escapeHtml(c)}</option>`
  ).join("");
}

function categoryOptionsHtml(selected, includeAll = false) {
  return CATEGORIES.filter((c) => includeAll || c.id !== "ALL")
    .map((c) => `<option value="${escapeHtml(c.id)}" ${c.id === selected ? "selected" : ""}>${escapeHtml(c.label)}</option>`)
    .join("");
}

function gradeOptionsHtml(selected) {
  return GRADES.map((g) => `<option value="${escapeHtml(g)}" ${g === selected ? "selected" : ""}>${g === "STANDARD" ? "Standard" : `Grade ${g}`}</option>`).join("");
}

function formatDateMillis(ts) {
  if (!ts) return "";
  try {
    const ms = typeof ts.toMillis === "function" ? ts.toMillis() : Number(ts);
    if (!Number.isFinite(ms)) return "";
    return new Date(ms).toLocaleDateString("en-KE", { day: "numeric", month: "short", year: "numeric" });
  } catch {
    return "";
  }
}

// ---------------- BUYER PORTAL ----------------

export function renderBuyerPortal(state) {
  const tab = state.buyerTab || "orders";
  const profile = state.buyerProfile;
  const orders = [...state.buyerOrders].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  const alerts = [...state.buyerNotifications].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
  const unread = alerts.filter((n) => !n.read).length;
  const complaints = [...state.buyerComplaints].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));

  let body = "";
  if (tab === "profile") {
    const bType = profile?.buyerType || "INDIVIDUAL";
    const county = profile?.county || "Nairobi";
    body = `
      <form id="buyer-profile-form" class="card" novalidate>
        <h3>Buyer Profile</h3>
        <div class="form-grid">
          <div class="field">
            <label for="bp-name">Full Name</label>
            <input id="bp-name" name="fullName" class="input" value="${escapeHtml(profile?.fullName || state.user?.displayName || "")}" required />
          </div>
          <div class="field">
            <label for="bp-type">Buyer Type</label>
            <select id="bp-type" name="buyerType" class="select">
              ${BUYER_TYPES.map((t) => `<option value="${escapeHtml(t.id)}" ${t.id === bType ? "selected" : ""}>${escapeHtml(t.label)}</option>`).join("")}
            </select>
          </div>
          <div class="field">
            <label for="bp-org">Business / Institution (Optional)</label>
            <input id="bp-org" name="organizationName" class="input" value="${escapeHtml(profile?.organizationName || "")}" />
          </div>
          <div class="field">
            <label for="bp-phone">Kenyan Phone</label>
            <input id="bp-phone" name="phone" class="input" type="tel" placeholder="0712 345 678" value="${escapeHtml(profile?.phoneE164 || "")}" required />
          </div>
          <div class="field">
            <label for="bp-county">County</label>
            <select id="bp-county" name="county" class="select">${countyOptionsHtml(county)}</select>
          </div>
          <div class="field">
            <label>Pay After Delivery</label>
            <div class="card-subtle small">${profile?.allowPayAfterDelivery ? "✓ Approved by AgriConnect" : "Standard payment before dispatch"}</div>
          </div>
        </div>
        <button type="submit" class="btn btn-primary" ${state.busy ? "disabled" : ""}>Save Profile</button>
      </form>
    `;
  } else if (tab === "alerts") {
    body = `
      <div class="stack">
        <div class="row-between">
          <h3>Order Alerts (${unread} unread)</h3>
          ${unread > 0 ? `<button type="button" class="btn btn-outline btn-sm" data-action="mark-alerts-read">Mark All Read</button>` : ""}
        </div>
        ${
          alerts.length
            ? alerts
                .map(
                  (n) => `
                <div class="card">
                  <div class="row-between">
                    <span class="bold">${escapeHtml(n.title || "Update")}</span>
                    <span class="badge ${n.read ? "badge-neutral" : "badge-green"}">${n.read ? "Read" : "New"}</span>
                  </div>
                  <p class="muted small">${escapeHtml(n.message || "")}</p>
                  <p class="muted small">${escapeHtml(n.orderId || "")} ${formatDateMillis(n.createdAt) ? `· ${escapeHtml(formatDateMillis(n.createdAt))}` : ""}</p>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No alerts yet. Order status updates appear here automatically.</p></div>`
        }
      </div>
    `;
  } else if (tab === "disputes") {
    const orderOpts = orders
      .map((o) => `<option value="${escapeHtml(o.orderId)}">${escapeHtml(o.orderId)} — KSh ${formatKsh(o.totalKsh)}</option>`)
      .join("");
    body = `
      <div class="stack">
        <form id="buyer-complaint-form" class="card" novalidate>
          <h3>Report an Order Issue</h3>
          ${
            orders.length
              ? `
            <div class="form-grid">
              <div class="field">
                <label for="bc-order">Order</label>
                <select id="bc-order" name="orderId" class="select">${orderOpts}</select>
              </div>
              <div class="field">
                <label for="bc-cat">Category</label>
                <select id="bc-cat" name="category" class="select">
                  ${COMPLAINT_CATEGORIES.map((c) => `<option value="${escapeHtml(c.id)}">${escapeHtml(c.label)}</option>`).join("")}
                </select>
              </div>
            </div>
            <div class="field">
              <label for="bc-desc">Description</label>
              <textarea id="bc-desc" name="description" class="textarea" placeholder="Explain the issue clearly…" required></textarea>
            </div>
            <button type="submit" class="btn btn-primary" ${state.busy ? "disabled" : ""}>Submit Issue</button>
          `
              : `<p class="muted small">You need at least one order before filing an order issue.</p>`
          }
        </form>

        ${complaints
          .map(
            (c) => `
          <div class="card">
            <div class="row-between">
              <span class="bold">${escapeHtml(c.orderId)} · ${escapeHtml(c.category)}</span>
              <span class="badge ${statusBadgeClass(c.status)}">${escapeHtml(c.status)}</span>
            </div>
            <p class="muted small">${escapeHtml(c.description)}</p>
            ${c.adminResolutionNote ? `<div class="card-subtle small"><strong>Team note:</strong> ${escapeHtml(c.adminResolutionNote)}</div>` : ""}
          </div>
        `
          )
          .join("")}
      </div>
    `;
  } else {
    body = orders.length
      ? `<div class="stack">${orders
          .map((o) => {
            const items = Array.isArray(o.items) ? o.items : [];
            const history = Array.isArray(o.statusHistory) ? o.statusHistory : [];
            const paid = Number(o.paidAmountKsh || 0);
            const balance = Math.max(0, Number(o.totalKsh || 0) - paid);
            return `
              <div class="card">
                <div class="row-between">
                  <div>
                    <p class="bold">${escapeHtml(o.orderId)}</p>
                    <p class="muted small">${escapeHtml(o.deliveryCounty || "")} · ${escapeHtml(o.deliveryMethod || "DELIVERY")}</p>
                  </div>
                  <span class="badge ${statusBadgeClass(o.status)}">${escapeHtml(orderStatusLabel(o.status))}</span>
                </div>
                <div class="stack" style="gap: 4px;">
                  ${items
                    .map(
                      (it) =>
                        `<p class="small">• ${formatQty(it.quantity)} ${escapeHtml(it.unit)} × <strong>${escapeHtml(it.name)}</strong> — KSh ${formatKsh(it.lineTotalKsh)}</p>`
                    )
                    .join("")}
                </div>
                <div class="row-between" style="border-top: 1px solid var(--line); padding-top: 8px;">
                  <span class="bold" style="color: var(--forest);">Total: KSh ${formatKsh(o.totalKsh)}</span>
                  <span class="small muted">Balance due: KSh ${formatKsh(balance)}</span>
                </div>
                ${
                  history.length
                    ? `<div class="card-subtle small">${history
                        .slice(-3)
                        .map((h) => `<div><strong>${escapeHtml(orderStatusLabel(h.status))}</strong>: ${escapeHtml(h.note || "")}</div>`)
                        .join("")}</div>`
                    : ""
                }
              </div>
            `;
          })
          .join("")}</div>`
      : `<div class="card"><p class="muted">No orders yet. Add fresh produce to your cart to place your first order.</p><div><button type="button" class="btn btn-primary btn-sm" data-nav="home">Browse Produce</button></div></div>`;
  }

  return `
    <div class="stack">
      <div class="row-between" style="flex-wrap: wrap;">
        <div>
          <h2>Buyer Portal</h2>
          <p class="muted small">${escapeHtml(state.user?.email || "")}</p>
        </div>
        <div class="row-wrap">
          <button type="button" class="btn btn-outline btn-sm" data-nav="home">&larr; Home</button>
          <button type="button" class="btn btn-outline btn-sm" data-action="sign-out">Sign Out</button>
        </div>
      </div>
      <div class="tabs">
        <button type="button" class="tab-btn ${tab === "orders" ? "is-active" : ""}" data-action="set-buyer-tab" data-tab="orders">Orders (${orders.length})</button>
        <button type="button" class="tab-btn ${tab === "profile" ? "is-active" : ""}" data-action="set-buyer-tab" data-tab="profile">Profile</button>
        <button type="button" class="tab-btn ${tab === "alerts" ? "is-active" : ""}" data-action="set-buyer-tab" data-tab="alerts">Alerts${unread ? ` (${unread})` : ""}</button>
        <button type="button" class="tab-btn ${tab === "disputes" ? "is-active" : ""}" data-action="set-buyer-tab" data-tab="disputes">Disputes</button>
      </div>
      ${body}
    </div>
  `;
}

// ---------------- FARMER PORTAL ----------------

export function renderFarmerPortal(state) {
  const tab = state.farmerTab || "profile";
  const profile = state.farmerProfile;
  const vStatus = profile?.verificationStatus || "NOT_SUBMITTED";
  const isApproved = vStatus === "APPROVED";
  const subs = [...state.farmerSubmissions].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));

  let body = "";
  if (tab === "produce") {
    if (!isApproved) {
      body = `
        <div class="card">
          <h3>Verification Required Before Uploading Produce</h3>
          <p class="muted">Complete your Farmer Profile first. Once the AgriConnect team verifies your farm, you can upload harvests here for inspection and listing.</p>
          <p class="small">Current status: <span class="badge ${statusBadgeClass(vStatus)}">${escapeHtml(vStatus)}</span></p>
          ${profile?.rejectionReason ? `<div class="card-subtle small danger-text">Reason: ${escapeHtml(profile.rejectionReason)}</div>` : ""}
          <div><button type="button" class="btn btn-primary btn-sm" data-action="set-farmer-tab" data-tab="profile">Go to Profile</button></div>
        </div>
      `;
    } else {
      const todayIso = new Date().toISOString().slice(0, 10);
      const fpDraft = state.farmerProduceDraft || {};
      const fpImg = isValidJpegDataUrl(fpDraft.imageDataUrl) ? fpDraft.imageDataUrl : "";
      body = `
        <div class="stack">
          <form id="farmer-produce-form" class="card" novalidate>
            <h3>Upload Harvest for Verification</h3>
            <p class="muted small">Our team verifies every upload and sets the approved market price before publishing to the product list.</p>
            <div class="form-grid">
              <div class="field">
                <label for="fp-prod">Produce Name</label>
                <input id="fp-prod" name="productType" class="input" placeholder="e.g. Fresh Plum Tomatoes" value="${escapeHtml(fpDraft.productType || "")}" required />
              </div>
              <div class="field">
                <label for="fp-cat">Category</label>
                <select id="fp-cat" name="category" class="select">${categoryOptionsHtml(fpDraft.category || "VEGETABLES")}</select>
              </div>
              <div class="field">
                <label for="fp-grade">Grade</label>
                <select id="fp-grade" name="grade" class="select">${gradeOptionsHtml(fpDraft.grade || "A")}</select>
              </div>
              <div class="field">
                <label for="fp-unit">Unit</label>
                <input id="fp-unit" name="unit" class="input" placeholder="kg, 90 kg bag, tray" value="${escapeHtml(fpDraft.unit || "kg")}" required />
              </div>
              <div class="field">
                <label for="fp-qty">Quantity Available</label>
                <input id="fp-qty" name="quantity" type="number" step="0.01" min="0.1" class="input" value="${escapeHtml(fpDraft.quantity || "")}" required />
              </div>
              <div class="field">
                <label for="fp-price">Asking Price per Unit (KSh)</label>
                <input id="fp-price" name="askingPriceKsh" type="number" step="0.01" min="1" class="input" value="${escapeHtml(fpDraft.askingPriceKsh || "")}" required />
              </div>
              <div class="field">
                <label for="fp-county">Farm County</label>
                <select id="fp-county" name="county" class="select">${countyOptionsHtml(fpDraft.county || profile?.county || "Kiambu")}</select>
              </div>
              <div class="field">
                <label for="fp-date">Harvest Date</label>
                <input id="fp-date" name="harvestDateIso" type="date" class="input" value="${escapeHtml(fpDraft.harvestDateIso || todayIso)}" required />
              </div>
            </div>
            <div class="image-upload-box">
              <label for="fp-image-input" class="small bold">Harvest Photo (Optional)</label>
              <input id="fp-image-input" type="file" accept="image/*" class="input" />
              ${
                fpImg
                  ? `<div class="image-preview-row">
                      <img src="${escapeHtml(fpImg)}" alt="Harvest preview" class="image-preview-thumb" />
                      <button type="button" class="btn btn-outline btn-sm" data-action="clear-farmer-photo">Remove Photo</button>
                    </div>`
                  : `<p class="muted small">Add a clear photo of your produce (automatically resized for fast upload).</p>`
              }
            </div>
            <button type="submit" class="btn btn-primary" ${state.busy ? "disabled" : ""}>Submit Harvest</button>
          </form>

          <h3>My Submissions (${subs.length})</h3>
          ${
            subs.length
              ? subs
                  .map(
                    (s) => `
                  <div class="card">
                    <div class="row-between" style="align-items: flex-start; gap: 10px;">
                      <div class="row" style="gap: 10px; align-items: flex-start; flex: 1; min-width: 180px;">
                        ${isValidJpegDataUrl(s.imageDataUrl) ? `<img src="${escapeHtml(s.imageDataUrl)}" alt="${escapeHtml(s.productType)}" class="catalog-thumb" />` : ""}
                        <div>
                          <p class="bold">${escapeHtml(s.productType)} (${escapeHtml(s.grade)})</p>
                          <p class="muted small">${formatQty(s.submittedQuantity)} ${escapeHtml(s.unit)} · Asking KSh ${formatKsh(s.askingPriceKsh)}/${escapeHtml(s.unit)}</p>
                        </div>
                      </div>
                      <span class="badge ${statusBadgeClass(s.status)}">${escapeHtml(s.status)}</span>
                    </div>
                    ${
                      s.status === "ACCEPTED"
                        ? `<p class="small">Owed: <strong>KSh ${formatKsh(s.owedAmountKsh)}</strong> · Paid: <strong>KSh ${formatKsh(s.paidAmountKsh)}</strong> (${escapeHtml(s.paymentStatus || "UNPAID")})</p>`
                        : ""
                    }
                    ${s.rejectionReason ? `<p class="small danger-text">Rejection reason: ${escapeHtml(s.rejectionReason)}</p>` : ""}
                  </div>
                `
                  )
                  .join("")
              : `<div class="card"><p class="muted">No harvests submitted yet.</p></div>`
          }
        </div>
      `;
    }
  } else {
    const disabledAttr = isApproved ? "disabled" : "";
    body = `
      <form id="farmer-profile-form" class="card" novalidate>
        <div class="row-between">
          <h3>Farmer Profile</h3>
          <span class="badge ${statusBadgeClass(vStatus)}">${escapeHtml(vStatus)}</span>
        </div>
        ${isApproved ? `<div class="card-subtle small success-text">Your farmer account is verified and approved. Go to <strong>My Produce</strong> to submit harvests.</div>` : ""}
        ${profile?.rejectionReason ? `<div class="card-subtle small danger-text">Review note: ${escapeHtml(profile.rejectionReason)}</div>` : ""}
        <div class="form-grid">
          <div class="field">
            <label for="f-name">Full Name</label>
            <input id="f-name" name="fullName" class="input" value="${escapeHtml(profile?.fullName || state.user?.displayName || "")}" ${disabledAttr} required />
          </div>
          <div class="field">
            <label for="f-phone">Kenyan Phone</label>
            <input id="f-phone" name="phone" class="input" type="tel" placeholder="0712 345 678" value="${escapeHtml(profile?.phoneE164 || "")}" ${disabledAttr} required />
          </div>
          <div class="field">
            <label for="f-farm">Farm Name</label>
            <input id="f-farm" name="farmName" class="input" value="${escapeHtml(profile?.farmName || "")}" ${disabledAttr} required />
          </div>
          <div class="field">
            <label for="f-county">County</label>
            <select id="f-county" name="county" class="select" ${disabledAttr}>${countyOptionsHtml(profile?.county || "Kiambu")}</select>
          </div>
          <div class="field">
            <label for="f-acres">Farm Size (Acres)</label>
            <input id="f-acres" name="farmSizeAcres" type="number" step="0.1" min="0.1" class="input" value="${escapeHtml(profile?.farmSizeAcres || "")}" ${disabledAttr} required />
          </div>
          <div class="field">
            <label for="f-produce">Main Produce</label>
            <input id="f-produce" name="primaryProduce" class="input" placeholder="e.g. Tomatoes, Avocados" value="${escapeHtml(profile?.primaryProduce || "")}" ${disabledAttr} required />
          </div>
        </div>
        ${
          isApproved
            ? `<button type="button" class="btn btn-primary" data-action="set-farmer-tab" data-tab="produce">Go to My Produce</button>`
            : `<button type="submit" class="btn btn-primary" ${state.busy ? "disabled" : ""}>Save &amp; Submit for Verification</button>`
        }
      </form>
    `;
  }

  return `
    <div class="stack">
      <div class="row-between" style="flex-wrap: wrap;">
        <div>
          <h2>Farmer Portal</h2>
          <p class="muted small">${escapeHtml(state.user?.email || "")}</p>
        </div>
        <div class="row-wrap">
          <button type="button" class="btn btn-outline btn-sm" data-nav="home">&larr; Home</button>
          <button type="button" class="btn btn-outline btn-sm" data-action="sign-out">Sign Out</button>
        </div>
      </div>
      <div class="tabs">
        <button type="button" class="tab-btn ${tab === "profile" ? "is-active" : ""}" data-action="set-farmer-tab" data-tab="profile">Profile</button>
        <button type="button" class="tab-btn ${tab === "produce" ? "is-active" : ""}" data-action="set-farmer-tab" data-tab="produce">My Produce (${subs.length})</button>
      </div>
      ${body}
    </div>
  `;
}

// ---------------- ADMIN & STAFF PORTAL ----------------

export function getAllowedAdminTabs(access) {
  if (!access) return [];
  if (access.isSuperAdmin) {
    return ["overview", "analytics", "products", "farmers", "buyers", "submissions", "orders", "disputes", "support", "staff", "platform"];
  }
  const duties = new Set(access.duties || []);
  const tabs = ["overview"];
  if (duties.has("ANALYTICS_AND_REPORTS")) tabs.push("analytics");
  if (duties.has("STOCK_AND_PRICING")) {
    tabs.push("products");
    tabs.push("submissions");
  }
  if (duties.has("FARMER_VERIFICATION")) tabs.push("farmers");
  if (duties.has("PAYMENTS_AND_BILLING") || duties.has("ORDERS_AND_DISPATCH") || duties.has("ANALYTICS_AND_REPORTS")) {
    tabs.push("buyers");
  }
  if (duties.has("ORDERS_AND_DISPATCH") || duties.has("PAYMENTS_AND_BILLING") || duties.has("STOCK_AND_PRICING") || duties.has("ANALYTICS_AND_REPORTS")) {
    tabs.push("orders");
  }
  if (duties.has("ORDERS_AND_DISPATCH")) tabs.push("disputes");
  if (duties.has("SUPPORT_AND_EXTENSION")) tabs.push("support");
  return tabs;
}

export function renderAdminPortal(state) {
  const access = state.adminAccess;
  const allowedTabs = getAllowedAdminTabs(access);
  const tab = allowedTabs.includes(state.adminTab) ? state.adminTab : allowedTabs[0] || "overview";
  const isCeo = Boolean(access?.isSuperAdmin);

  const tabLabels = {
    overview: "Overview",
    analytics: "Analytics",
    products: `Products (${state.adminCatalog.length})`,
    farmers: `Farmers (${state.adminFarmers.length})`,
    buyers: `Buyers (${state.adminBuyers.length})`,
    submissions: `Submissions (${state.adminSubmissions.length})`,
    orders: `Orders (${state.adminOrders.length})`,
    disputes: `Disputes (${state.adminComplaints.length})`,
    support: `Support (${(state.adminTickets || []).length})`,
    staff: `Staff (${(state.adminStaff || []).length})`,
    ...(isCeo ? { platform: "Go-Live & API Keys" } : {}),
  };

  let body = "";

  if (tab === "overview") {
    body = renderAdminOverviewTab(state, allowedTabs);
  } else if (tab === "analytics") {
    body = renderAdminAnalyticsTab(state);
  } else if (tab === "staff") {
    body = renderAdminStaffTab(state);
  } else if (tab === "support") {
    body = renderAdminSupportTab(state);
  } else if (tab === "platform" && isCeo) {
    body = renderAdminPlatformTab(state);
  } else if (tab === "products") {
    const batchMap = new Map(state.adminBatches.map((b) => [b.id, b]));
    const rows = state.adminCatalog
      .map((item) => {
        const cost = batchMap.get(item.id);
        const profitLine = cost
          ? `Landed: KSh ${formatKsh(cost.landedCostPerUnitKsh)} · Best: KSh ${formatKsh(cost.suggestedPriceKsh)} · Est. Profit: KSh ${formatKsh(cost.estimatedProfitKsh)}`
          : "Direct catalog listing — tap Edit to add expenses & cost sheet.";
        return `
          <div class="card">
            <div class="row-between" style="align-items: flex-start; flex-wrap: wrap;">
              <div class="row" style="gap: 12px; align-items: flex-start; min-width: 220px; flex: 1;">
                <img src="${escapeHtml(resolveProductImage(item))}" alt="${escapeHtml(item.name)}" class="catalog-thumb" />
                <div style="min-width: 140px; flex: 1;">
                  <div class="row-wrap" style="gap: 6px; margin-bottom: 4px;">
                    <span class="bold">${escapeHtml(item.name)}</span>
                    <span class="badge ${item.active ? "badge-green" : "badge-red"}">${item.active ? "LIVE" : "PAUSED"}</span>
                    <span class="badge badge-neutral">${escapeHtml(item.grade)}</span>
                  </div>
                  <p class="small"><strong>KSh ${formatKsh(item.approvedPriceKsh)}</strong> / ${escapeHtml(item.unit)} · ${formatQty(item.availableQuantity)} avail. · ${escapeHtml(categoryLabel(item.category))}</p>
                  <p class="muted small" style="margin-top: 3px;">${escapeHtml(profitLine)}</p>
                </div>
              </div>
              <div class="row">
                <button type="button" class="btn btn-outline btn-sm" data-action="open-product-editor" data-id="${escapeHtml(item.id)}">Edit</button>
                <button type="button" class="btn btn-danger-outline btn-sm" data-action="delete-product" data-id="${escapeHtml(item.id)}" data-name="${escapeHtml(item.name)}">Delete</button>
              </div>
            </div>
          </div>
        `;
      })
      .join("");

    body = `
      <div class="stack">
        <div class="row-between" style="flex-wrap: wrap;">
          <h3>Catalog &amp; Pricing Manager</h3>
          <button type="button" class="btn btn-primary btn-sm" data-action="open-product-editor" data-id="">+ Add Product</button>
        </div>
        ${rows || `<div class="card"><p class="muted">No products in catalog yet. Tap Add Product to list your first verified item.</p></div>`}
      </div>
    `;
  } else if (tab === "farmers") {
    const fFilter = state.adminFarmerFilter || "ALL";
    const list = state.adminFarmers.filter((f) => fFilter === "ALL" || f.verificationStatus === fFilter);
    body = `
      <div class="stack">
        <div class="row-wrap">
          ${["ALL", "PENDING", "APPROVED", "REJECTED"]
            .map(
              (st) =>
                `<button type="button" class="chip ${fFilter === st ? "is-active" : ""}" data-action="set-farmer-filter" data-filter="${st}">${st}</button>`
            )
            .join("")}
        </div>
        ${
          list.length
            ? list
                .map(
                  (f) => `
                <div class="card">
                  <div class="row-between" style="flex-wrap: wrap;">
                    <div>
                      <p class="bold">${escapeHtml(f.fullName)} — ${escapeHtml(f.farmName || "")}</p>
                      <p class="muted small">${escapeHtml(f.email || "")} · ${escapeHtml(f.phoneE164 || "")} · ${escapeHtml(f.county || "")}</p>
                      <p class="small muted">${escapeHtml(f.primaryProduce || "")} · ${formatQty(f.farmSizeAcres)} acres</p>
                      ${f.rejectionReason ? `<p class="small danger-text">Rejected: ${escapeHtml(f.rejectionReason)}</p>` : ""}
                    </div>
                    <span class="badge ${statusBadgeClass(f.verificationStatus)}">${escapeHtml(f.verificationStatus)}</span>
                  </div>
                  <div class="row-wrap">
                    ${f.verificationStatus !== "APPROVED" ? `<button type="button" class="btn btn-primary btn-sm" data-action="approve-farmer" data-id="${escapeHtml(f.id)}">Approve</button>` : ""}
                    ${f.verificationStatus !== "REJECTED" ? `<button type="button" class="btn btn-danger-outline btn-sm" data-action="reject-farmer" data-id="${escapeHtml(f.id)}">Reject</button>` : ""}
                  </div>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No farmers match this filter.</p></div>`
        }
      </div>
    `;
  } else if (tab === "buyers") {
    body = `
      <div class="stack">
        ${
          state.adminBuyers.length
            ? state.adminBuyers
                .map(
                  (b) => `
                <div class="card">
                  <div class="row-between" style="flex-wrap: wrap;">
                    <div>
                      <p class="bold">${escapeHtml(b.fullName)}${b.organizationName ? ` · ${escapeHtml(b.organizationName)}` : ""}</p>
                      <p class="muted small">${escapeHtml(b.buyerType || "BUYER")} · ${escapeHtml(b.county || "")} · ${escapeHtml(b.email || "")} · ${escapeHtml(b.phoneE164 || "")}</p>
                    </div>
                    <span class="badge ${b.emailVerified ? "badge-green" : "badge-amber"}">${b.emailVerified ? "Verified" : "Unverified"}</span>
                  </div>
                  <label class="switch-row small" style="border-top: 1px solid var(--line); padding-top: 6px;">
                    <span>Allow Pay After Delivery</span>
                    <input type="checkbox" data-action="toggle-buyer-pad" data-id="${escapeHtml(b.id)}" ${b.allowPayAfterDelivery ? "checked" : ""} />
                  </label>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No buyers yet.</p></div>`
        }
      </div>
    `;
  } else if (tab === "submissions") {
    body = `
      <div class="stack">
        ${
          state.adminSubmissions.length
            ? state.adminSubmissions
                .map(
                  (s) => `
                <div class="card">
                  <div class="row-between" style="flex-wrap: wrap; align-items: flex-start;">
                    <div class="row" style="gap: 10px; align-items: flex-start; flex: 1; min-width: 200px;">
                      ${isValidJpegDataUrl(s.imageDataUrl) ? `<img src="${escapeHtml(s.imageDataUrl)}" alt="${escapeHtml(s.productType)}" class="catalog-thumb" />` : ""}
                      <div>
                        <p class="bold">${escapeHtml(s.productType)} (${escapeHtml(s.grade)}) — ${escapeHtml(s.farmerName || "")}</p>
                        <p class="muted small">${formatQty(s.submittedQuantity)} ${escapeHtml(s.unit)} · Asking KSh ${formatKsh(s.askingPriceKsh)}/${escapeHtml(s.unit)} · ${escapeHtml(s.county || "")}</p>
                        ${s.status === "ACCEPTED" ? `<p class="small">Accepted: ${formatQty(s.acceptedQuantity)} × KSh ${formatKsh(s.acceptedUnitPriceKsh)} · Owed: <strong>KSh ${formatKsh(s.owedAmountKsh)}</strong> · Paid: <strong>KSh ${formatKsh(s.paidAmountKsh)}</strong></p>` : ""}
                      </div>
                    </div>
                    <span class="badge ${statusBadgeClass(s.status)}">${escapeHtml(s.status)}</span>
                  </div>
                  <div class="row-wrap">
                    ${s.status === "SUBMITTED" ? `<button type="button" class="btn btn-primary btn-sm" data-action="accept-sub" data-id="${escapeHtml(s.id)}">Accept &amp; Price</button>` : ""}
                    ${s.status === "SUBMITTED" ? `<button type="button" class="btn btn-danger-outline btn-sm" data-action="reject-sub" data-id="${escapeHtml(s.id)}">Reject</button>` : ""}
                    ${s.status === "ACCEPTED" && s.paymentStatus !== "PAID" ? `<button type="button" class="btn btn-gold btn-sm" data-action="payout-sub" data-id="${escapeHtml(s.id)}">Record Payout</button>` : ""}
                  </div>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No farmer harvest submissions yet.</p></div>`
        }
      </div>
    `;
  } else if (tab === "orders") {
    const orders = [...state.adminOrders].sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
    body = `
      <div class="stack">
        ${
          orders.length
            ? orders
                .map(
                  (o) => `
                <div class="card">
                  <div class="row-between" style="flex-wrap: wrap;">
                    <div>
                      <p class="bold">${escapeHtml(o.orderId)} — ${escapeHtml(o.buyerName || "")}</p>
                      <p class="muted small">${escapeHtml(o.deliveryCounty || "")} · ${escapeHtml(o.deliveryPhoneE164 || "")} · ${escapeHtml(o.deliveryAddress || "")}</p>
                      <p class="small bold" style="color: var(--forest);">KSh ${formatKsh(o.totalKsh)} · ${(o.items || []).length} item(s)</p>
                    </div>
                    <span class="badge ${statusBadgeClass(o.status)}">${escapeHtml(orderStatusLabel(o.status))}</span>
                  </div>
                  <form class="row-wrap" data-action="update-order-form" data-id="${escapeHtml(o.id)}" novalidate>
                    <select name="status" class="select" style="flex: 1; min-width: 170px;">
                      ${ORDER_STATUSES.map((st) => `<option value="${escapeHtml(st.id)}" ${st.id === o.status ? "selected" : ""}>${escapeHtml(st.label)}</option>`).join("")}
                    </select>
                    <input name="note" class="input" placeholder="Status note for buyer…" style="flex: 1.5; min-width: 180px;" />
                    <button type="submit" class="btn btn-primary btn-sm">Update</button>
                  </form>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No buyer orders yet.</p></div>`
        }
      </div>
    `;
  } else if (tab === "disputes") {
    body = `
      <div class="stack">
        ${
          state.adminComplaints.length
            ? state.adminComplaints
                .map(
                  (c) => `
                <div class="card">
                  <div class="row-between">
                    <span class="bold">${escapeHtml(c.orderId)} · ${escapeHtml(c.category)} — ${escapeHtml(c.buyerName || "")}</span>
                    <span class="badge ${statusBadgeClass(c.status)}">${escapeHtml(c.status)}</span>
                  </div>
                  <p class="muted small">${escapeHtml(c.description)}</p>
                  <form class="row-wrap" data-action="resolve-dispute-form" data-id="${escapeHtml(c.id)}" novalidate>
                    <select name="status" class="select" style="flex: 1; min-width: 150px;">
                      ${["OPEN", "IN_REVIEW", "RESOLVED", "CLOSED"]
                        .map((st) => `<option value="${st}" ${st === c.status ? "selected" : ""}>${st}</option>`)
                        .join("")}
                    </select>
                    <input name="note" class="input" placeholder="Resolution note…" value="${escapeHtml(c.adminResolutionNote || "")}" style="flex: 2; min-width: 180px;" />
                    <button type="submit" class="btn btn-primary btn-sm">Save</button>
                  </form>
                </div>
              `
                )
                .join("")
            : `<div class="card"><p class="muted">No open buyer disputes.</p></div>`
        }
      </div>
    `;
  }

  const syncErrKeys = Object.keys(state.syncErrors || {});
  const hasSyncErr = syncErrKeys.length > 0;
  const syncPillHtml = hasSyncErr
    ? `<span class="live-pill is-error"><span class="live-dot"></span>Sync Issue (${syncErrKeys.length})</span>`
    : `<span class="live-pill" title="Connected in real time to AgriConnect Firestore"><span class="live-dot"></span>Live Sync</span>`;

  return `
    <div class="stack">
      <div class="row-between" style="flex-wrap: wrap;">
        <div>
          <div class="row-wrap" style="gap: 8px; align-items: center;">
            <h2>${isCeo ? "CEO Admin Console" : "Staff Operations Console"}</h2>
            ${syncPillHtml}
          </div>
          <p class="muted small">${escapeHtml(state.user?.email || "")} · ${isCeo ? "Full Access" : `${(access?.duties || []).length} duty module(s)`}</p>
        </div>
        <div class="row-wrap">
          ${hasSyncErr ? `<button type="button" class="btn btn-outline btn-sm" data-action="retry-sync">Retry Sync</button>` : ""}
          <button type="button" class="btn btn-outline btn-sm" data-nav="home">&larr; Home</button>
          <button type="button" class="btn btn-outline btn-sm" data-action="sign-out">Sign Out</button>
        </div>
      </div>
      ${
        hasSyncErr
          ? `<div class="card-subtle small danger-text">Real-time sync warning: ${escapeHtml(Object.values(state.syncErrors)[0] || "Could not refresh some records.")} Tap <strong>Retry Sync</strong> or verify your email is confirmed.</div>`
          : ""
      }

      <div class="tabs">
        ${allowedTabs
          .map(
            (t) =>
              `<button type="button" class="tab-btn ${tab === t ? "is-active" : ""}" data-action="set-admin-tab" data-tab="${t}">${escapeHtml(tabLabels[t] || t)}</button>`
          )
          .join("")}
      </div>

      ${
        tab !== "overview"
          ? `
        <div class="kpi-grid">
          <div class="kpi-card"><div class="kpi-value">${state.adminCatalog.length}</div><div class="kpi-label">Products</div></div>
          <div class="kpi-card"><div class="kpi-value">${state.adminFarmers.length}</div><div class="kpi-label">Farmers</div></div>
          <div class="kpi-card"><div class="kpi-value">${state.adminBuyers.length}</div><div class="kpi-label">Buyers</div></div>
          <div class="kpi-card"><div class="kpi-value">${state.adminOrders.length}</div><div class="kpi-label">Orders</div></div>
        </div>
      `
          : ""
      }

      ${body}
    </div>
  `;
}

// ---------------- PRODUCT EDITOR MODAL (CRUD + EXPENSES + BEST PRICE) ----------------

export function buildPricingPreviewInnerHtml(values) {
  const b = calculateProductPricing({
    stockQty: values.stockQuantity,
    buyingUnitCost: values.buyingUnitCost,
    transport: values.transportKsh,
    labour: values.labourKsh,
    packaging: values.packagingKsh,
    storage: values.storageKsh,
    paymentCharges: values.paymentChargesKsh,
    other: values.otherKsh,
    spoilagePercent: values.spoilagePercent,
    targetMarginPercent: values.targetMarginPercent,
    overrideSellingPrice: values.finalSellingPriceKsh,
  });

  if (!b) {
    return `<p class="muted small">Enter quantity &gt; 0 to calculate landed cost and best selling price.</p>`;
  }

  return `
    <div class="row-between">
      <span class="small bold">Landed Cost / unit:</span>
      <span class="small bold">KSh ${formatKsh(b.landedCostPerUnit)}</span>
    </div>
    <div class="row-between">
      <span class="small">Total Expenses:</span>
      <span class="small">KSh ${formatKsh(b.totalExpenses)} (All-in cost: KSh ${formatKsh(b.totalCost)})</span>
    </div>
    <div class="row-between" style="align-items: center;">
      <div>
        <span class="small bold" style="color: var(--forest);">Best Selling Price: </span>
        <strong style="font-size: 1.05rem; color: var(--forest);">KSh ${formatKsh(b.suggestedPriceKsh)}</strong>
      </div>
      <button type="button" class="btn btn-gold btn-sm" data-action="apply-best-price" data-price="${b.suggestedPriceKsh}">Use Best Price</button>
    </div>
    <div class="row-between">
      <span class="small bold">Est. Profit (${b.actualMarginPercent}% margin):</span>
      <span class="small bold ${b.isBelowCost ? "danger-text" : "success-text"}">KSh ${formatKsh(b.estimatedProfitKsh)}</span>
    </div>
    ${b.isBelowCost ? `<p class="small danger-text">⚠ Selling price is below landed cost! Adjust price upward.</p>` : ""}
  `;
}

export function renderProductEditorModalHtml(product, costSheet, isBusy = false, draft = null) {
  const isEdit = Boolean(product);
  const contribs = Array.isArray(costSheet?.contributions) ? costSheet.contributions : [];
  const defaultBuyCost = contribs[0]?.unitPriceKsh ?? (product ? Math.round(Number(product.approvedPriceKsh || 0) * 0.72) : 0);
  const useDraft = Boolean(draft) && String(draft.existingListingId || "") === String(product?.id || "");
  const d = useDraft ? draft : null;
  const vals = {
    name: d ? d.name : (product?.name || ""),
    category: d ? d.category : (product?.category || "VEGETABLES"),
    grade: d ? d.grade : (product?.grade || "A"),
    unit: d ? d.unit : (product?.unit || "kg"),
    stockQuantity: d ? d.stockQuantity : (product?.availableQuantity ?? 100),
    shortDescription: d ? d.shortDescription : (product?.shortDescription || ""),
    active: d ? Boolean(d.active) : (product ? Boolean(product.active) : true),
    buyingUnitCost: d ? d.buyingUnitCost : defaultBuyCost,
    transportKsh: d ? d.transportKsh : (costSheet?.transportKsh ?? 0),
    labourKsh: d ? d.labourKsh : (costSheet?.labourKsh ?? 0),
    packagingKsh: d ? d.packagingKsh : (costSheet?.packagingKsh ?? 0),
    storageKsh: d ? d.storageKsh : (costSheet?.storageKsh ?? 0),
    paymentChargesKsh: d ? d.paymentChargesKsh : (costSheet?.paymentChargesKsh ?? 0),
    otherKsh: d ? d.otherKsh : (costSheet?.otherKsh ?? 0),
    otherDescription: d ? d.otherDescription : (costSheet?.otherDescription || ""),
    spoilagePercent: d ? d.spoilagePercent : (costSheet?.spoilagePercent ?? 5),
    targetMarginPercent: d ? d.targetMarginPercent : (costSheet?.targetMarginPercent ?? 20),
    finalSellingPriceKsh: d ? d.finalSellingPriceKsh : (product?.approvedPriceKsh ?? ""),
    imageDataUrl: d ? (d.imageDataUrl || "") : (product?.imageDataUrl || ""),
  };
  const validPreviewImg = isValidJpegDataUrl(vals.imageDataUrl) ? vals.imageDataUrl : "";

  const b = calculateProductPricing({
    stockQty: vals.stockQuantity,
    buyingUnitCost: vals.buyingUnitCost,
    transport: vals.transportKsh,
    labour: vals.labourKsh,
    packaging: vals.packagingKsh,
    storage: vals.storageKsh,
    paymentCharges: vals.paymentChargesKsh,
    other: vals.otherKsh,
    spoilagePercent: vals.spoilagePercent,
    targetMarginPercent: vals.targetMarginPercent,
    overrideSellingPrice: vals.finalSellingPriceKsh,
  });

  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="${isEdit ? "Edit Product" : "Add Product"}">
        <div class="modal-header">
          <h2>${isEdit ? "Edit Product &amp; Pricing" : "Add New Product"}</h2>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <form id="product-editor-form" class="stack" data-existing-id="${escapeHtml(product?.id || "")}" novalidate>
          <div class="form-grid">
            <div class="field">
              <label for="pe-name">Product Name</label>
              <input id="pe-name" name="name" class="input" value="${escapeHtml(vals.name)}" required />
            </div>
            <div class="field">
              <label for="pe-cat">Category</label>
              <select id="pe-cat" name="category" class="select">${categoryOptionsHtml(vals.category)}</select>
            </div>
            <div class="field">
              <label for="pe-grade">Grade</label>
              <select id="pe-grade" name="grade" class="select">${gradeOptionsHtml(vals.grade)}</select>
            </div>
            <div class="field">
              <label for="pe-unit">Unit</label>
              <input id="pe-unit" name="unit" class="input" placeholder="kg, 90 kg bag, tray" value="${escapeHtml(vals.unit)}" required />
            </div>
            <div class="field">
              <label for="pe-qty">Stock Quantity</label>
              <input id="pe-qty" name="stockQuantity" type="number" step="0.01" min="0.1" class="input" value="${escapeHtml(vals.stockQuantity)}" required />
            </div>
            <div class="field">
              <label for="pe-buy">Buying Cost / unit (KSh)</label>
              <input id="pe-buy" name="buyingUnitCost" type="number" step="0.01" min="0" class="input" value="${escapeHtml(vals.buyingUnitCost)}" required />
            </div>
          </div>

          <div class="field">
            <label for="pe-desc">Short Description</label>
            <textarea id="pe-desc" name="shortDescription" class="textarea" placeholder="Freshness, sizing, packaging details…">${escapeHtml(vals.shortDescription)}</textarea>
          </div>

          <div class="image-upload-box">
            <label for="pe-image-input" class="small bold">Product Picture (Optional)</label>
            <input id="pe-image-input" type="file" accept="image/*" class="input" />
            ${
              validPreviewImg
                ? `<div class="image-preview-row">
                    <img src="${escapeHtml(validPreviewImg)}" alt="Product preview" class="image-preview-thumb" />
                    <button type="button" class="btn btn-outline btn-sm" data-action="clear-product-photo">Remove Photo</button>
                  </div>`
                : `<p class="muted small">Upload a product photo from your phone or computer (resized automatically for fast loading).</p>`
            }
          </div>

          <div class="card-subtle stack">
            <p class="bold small">All Expenses Occurred (Total for Batch, KSh)</p>
            <div class="form-grid">
              <div class="field">
                <label for="pe-transport">Transport</label>
                <input id="pe-transport" name="transportKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.transportKsh)}" />
              </div>
              <div class="field">
                <label for="pe-labour">Labour / Sorting</label>
                <input id="pe-labour" name="labourKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.labourKsh)}" />
              </div>
              <div class="field">
                <label for="pe-pack">Packaging / Crates</label>
                <input id="pe-pack" name="packagingKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.packagingKsh)}" />
              </div>
              <div class="field">
                <label for="pe-storage">Storage / Cooling</label>
                <input id="pe-storage" name="storageKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.storageKsh)}" />
              </div>
              <div class="field">
                <label for="pe-fees">Payment Fees</label>
                <input id="pe-fees" name="paymentChargesKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.paymentChargesKsh)}" />
              </div>
              <div class="field">
                <label for="pe-other">Other Expenses</label>
                <input id="pe-other" name="otherKsh" type="number" min="0" step="1" class="input" value="${escapeHtml(vals.otherKsh)}" />
              </div>
              <div class="field">
                <label for="pe-spoil">Expected Spoilage (%)</label>
                <input id="pe-spoil" name="spoilagePercent" type="number" min="0" max="90" step="0.5" class="input" value="${escapeHtml(vals.spoilagePercent)}" />
              </div>
              <div class="field">
                <label for="pe-margin">Target Margin (%)</label>
                <input id="pe-margin" name="targetMarginPercent" type="number" min="0" max="90" step="1" class="input" value="${escapeHtml(vals.targetMarginPercent)}" />
              </div>
            </div>
            <div class="field">
              <label for="pe-other-desc">Other Expense Note (Optional)</label>
              <input id="pe-other-desc" name="otherDescription" class="input" value="${escapeHtml(vals.otherDescription)}" placeholder="e.g. market cess, weighing fee" />
            </div>
          </div>

          <div id="pricing-preview-box" class="pricing-box ${b?.isBelowCost ? "is-below-cost" : ""}">
            ${buildPricingPreviewInnerHtml(vals)}
          </div>

          <div class="form-grid">
            <div class="field">
              <label for="pe-price">Final Selling Price / unit (KSh)</label>
              <input id="pe-price" name="finalSellingPriceKsh" type="number" min="1" step="1" class="input" value="${escapeHtml(vals.finalSellingPriceKsh || b?.suggestedPriceKsh || "")}" required />
            </div>
            <label class="switch-row" style="align-self: end;">
              <span class="bold small">Visible Live in Marketplace</span>
              <input id="pe-active" name="active" type="checkbox" ${vals.active ? "checked" : ""} />
            </label>
          </div>

          <div class="row-wrap">
            <button type="button" class="btn btn-outline" data-action="clear-product-draft">Clear</button>
            <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
            <button type="submit" class="btn btn-primary" style="flex: 2;" ${isBusy ? "disabled" : ""}>
              ${isBusy ? "Saving…" : isEdit ? "Save Changes" : "Publish Product"}
            </button>
          </div>
        </form>
      </div>
    </div>
  `;
}
