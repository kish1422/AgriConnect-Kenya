import { KENYAN_COUNTIES, escapeHtml, formatKsh, formatQty, orderStatusLabel } from "./constants.js";

function countyOptions(selected) {
  return KENYAN_COUNTIES.map(
    (c) => `<option value="${escapeHtml(c)}" ${c === selected ? "selected" : ""}>${escapeHtml(c)}</option>`
  ).join("");
}

export function renderAdminOutletsTab(state) {
  const outlets = state.pickupOutlets || [];
  const editing = state.editingOutlet || null;
  const rows = outlets.length
    ? outlets
        .map(
          (o) => `
      <div class="card row-between" style="flex-wrap: wrap; gap: 8px;">
        <div>
          <p class="bold">${escapeHtml(o.name)} <span class="badge ${o.active !== false ? "badge-green" : "badge-red"}">${o.active !== false ? "ACTIVE" : "INACTIVE"}</span></p>
          <p class="small muted">${escapeHtml(o.county)} · ${escapeHtml(o.address)}</p>
          <p class="small muted">${o.hours ? `Hours: ${escapeHtml(o.hours)}` : ""}${o.phone ? ` · Tel: ${escapeHtml(o.phone)}` : ""}</p>
        </div>
        <div class="row-wrap" style="gap: 6px;">
          <button type="button" class="btn btn-outline btn-sm" data-action="edit-outlet" data-id="${escapeHtml(o.id)}">Edit</button>
          <button type="button" class="btn btn-danger-outline btn-sm" data-action="delete-outlet" data-id="${escapeHtml(o.id)}" data-name="${escapeHtml(o.name)}">Delete</button>
        </div>
      </div>`
        )
        .join("")
    : `<div class="card"><p class="muted">No designated pickup outlets added yet. Add your first shop or depot above so farmers can select it when listing pickup-only produce.</p></div>`;

  return `
    <div class="stack">
      <form id="admin-outlet-form" class="card" novalidate data-outlet-id="${escapeHtml(editing?.id || "")}">
        <div class="row-between" style="flex-wrap: wrap;">
          <div>
            <h3>${editing ? `Edit Pickup Outlet: ${escapeHtml(editing.name)}` : "Add Designated Pickup Outlet / Shop"}</h3>
            <p class="muted small">Verified farmers choosing <strong>Pickup Only</strong> select from these official AgriConnect shops.</p>
          </div>
          ${editing ? `<button type="button" class="btn btn-outline btn-sm" data-action="cancel-edit-outlet">Cancel Edit</button>` : ""}
        </div>
        <div class="form-grid">
          <div class="field">
            <label for="ot-name">Outlet / Shop Name *</label>
            <input id="ot-name" name="name" class="input" placeholder="e.g. AgriConnect Wakulima Depot" value="${escapeHtml(editing?.name || "")}" required />
          </div>
          <div class="field">
            <label for="ot-county">County *</label>
            <select id="ot-county" name="county" class="select">${countyOptions(editing?.county || "Nairobi")}</select>
          </div>
          <div class="field">
            <label for="ot-address">Street Address / Landmark *</label>
            <input id="ot-address" name="address" class="input" placeholder="Building, road, stall number" value="${escapeHtml(editing?.address || "")}" required />
          </div>
          <div class="field">
            <label for="ot-hours">Opening Hours</label>
            <input id="ot-hours" name="hours" class="input" placeholder="Mon–Sat 7:00 AM – 6:00 PM" value="${escapeHtml(editing?.hours || "")}" />
          </div>
          <div class="field">
            <label for="ot-phone">Contact Phone</label>
            <input id="ot-phone" name="phone" class="input" placeholder="07XX XXX XXX" value="${escapeHtml(editing?.phone || "")}" />
          </div>
          <label class="switch-row" style="align-self: end;">
            <span class="bold small">Active for Pickup</span>
            <input type="checkbox" name="active" ${editing ? (editing.active !== false ? "checked" : "") : "checked"} />
          </label>
        </div>
        <button type="submit" class="btn btn-primary btn-sm" ${state.busy ? "disabled" : ""}>${editing ? "Save Outlet Changes" : "Add Pickup Outlet"}</button>
      </form>

      <h3>Registered Pickup Outlets (${outlets.length})</h3>
      ${rows}
    </div>
  `;
}

export function renderAdminOrderDetailModalHtml(order, state) {
  if (!order) return "";
  const allocs = (state.adminAllocations || []).filter((a) => a.orderId === (order.orderId || order.id));
  const items = Array.isArray(order.items) ? order.items : [];
  const history = Array.isArray(order.statusHistory) ? order.statusHistory : [];
  const paid = Number(order.paidAmountKsh || 0);
  const balance = Math.max(0, Number(order.totalKsh || 0) - paid);
  const cheque = order.chequeBankDetails;

  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Full Order Details ${escapeHtml(order.orderId)}" style="max-width: 720px;">
        <div class="modal-header">
          <div>
            <h2>Order ${escapeHtml(order.orderId)}</h2>
            <p class="muted small">Full Transparent View · ${escapeHtml(orderStatusLabel(order.status))} · Payment: <strong>${escapeHtml(order.paymentStatus || "UNPAID")}</strong></p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <div class="card-subtle stack" style="gap: 4px; border-left: 4px solid var(--gold);">
          <div class="row-between" style="flex-wrap: wrap;">
            <span class="small bold">M-Pesa Paybill Account Code:</span>
            <span class="badge badge-gold" style="font-size: 13px; letter-spacing: 0.08em;">${escapeHtml(order.paymentAccountCode || order.orderId)}</span>
          </div>
          <p class="small">Buyer: <strong>${escapeHtml(order.buyerName || "Buyer")}</strong> · Phone: <strong>${escapeHtml(order.deliveryPhoneE164 || "—")}</strong></p>
          <p class="small">Destination: <strong>${escapeHtml(order.deliveryCounty || "—")}</strong> · ${escapeHtml(order.deliveryAddress || "—")} (${escapeHtml(order.deliveryMethod || "DELIVERY")})</p>
          ${order.deliveryNotes ? `<p class="small muted">Notes: ${escapeHtml(order.deliveryNotes)}</p>` : ""}
        </div>

        <div class="kpi-grid">
          <div class="kpi-card"><div class="kpi-value">KSh ${formatKsh(order.totalKsh)}</div><div class="kpi-label">Order Total</div></div>
          <div class="kpi-card"><div class="kpi-value" style="color: var(--forest);">KSh ${formatKsh(paid)}</div><div class="kpi-label">Paid</div></div>
          <div class="kpi-card"><div class="kpi-value" style="color: ${balance > 0 ? "#b45309" : "var(--forest)"};">KSh ${formatKsh(balance)}</div><div class="kpi-label">Balance Due</div></div>
          <div class="kpi-card"><div class="kpi-value">KSh ${formatKsh(order.commissionTotalKsh || Math.round(Number(order.totalKsh || 0) * 0.05))}</div><div class="kpi-label">5% Gross Profit</div></div>
        </div>

        <div class="card-subtle small stack" style="gap: 4px;">
          <p><strong>Payment Plan:</strong> ${escapeHtml(order.paymentPlan || "FULL")} · <strong>Channel:</strong> ${escapeHtml(order.paymentChannel || "MPESA_PAYBILL")}</p>
          ${order.paymentReference ? `<p><strong>Payment Ref:</strong> ${escapeHtml(order.paymentReference)}</p>` : ""}
          ${order.relabelNote ? `<p class="muted">Note: ${escapeHtml(order.relabelNote)}</p>` : ""}
          ${cheque ? `<p><strong>Cheque Bank Details:</strong> ${escapeHtml(cheque.bankName || "")} · A/C ${escapeHtml(cheque.accountNumber || "")} (${escapeHtml(cheque.accountName || "")}, ${escapeHtml(cheque.branch || "")})</p>` : ""}
        </div>

        <div class="stack" style="gap: 6px;">
          <h3>Items Ordered (${items.length})</h3>
          ${items
            .map(
              (it) => `
            <div class="card-subtle row-between" style="flex-wrap: wrap;">
              <div>
                <p class="small bold">${escapeHtml(it.name)} (Grade ${escapeHtml(it.grade || "A")})</p>
                <p class="small muted">${formatQty(it.quantity)} ${escapeHtml(it.unit)} × KSh ${formatKsh(it.unitPriceKsh)} · Farm: ${escapeHtml(it.farmName || "Hub")}</p>
              </div>
              <span class="small bold">KSh ${formatKsh(it.lineTotalKsh || it.unitPriceKsh * it.quantity)}</span>
            </div>`
            )
            .join("")}
        </div>

        <div class="stack" style="gap: 6px;">
          <h3>Per-Farmer Allocation &amp; Payout Breakdown (${allocs.length})</h3>
          ${
            allocs.length
              ? allocs
                  .map(
                    (a) => `
              <div class="card-subtle stack" style="gap: 4px;">
                <div class="row-between" style="flex-wrap: wrap;">
                  <span class="small bold">${escapeHtml(a.farmName)} (${escapeHtml(a.originCounty || "")})</span>
                  <span class="badge ${a.payoutStatus === "PAID" ? "badge-green" : a.payoutStatus === "AUTO_PAYOUT_QUEUED" ? "badge-amber" : "badge-neutral"}">${escapeHtml(a.payoutStatus || "UNPAID")}</span>
                </div>
                <p class="small">Farmer Status: <strong>${escapeHtml(a.status)}</strong> · Gross: KSh ${formatKsh(a.grossAmountKsh)} · 5% Fee: KSh ${formatKsh(a.commissionAmountKsh)} · <strong>Net Owed: KSh ${formatKsh(a.netFarmerPayoutKsh)}</strong></p>
                ${a.payoutRef ? `<p class="small muted">Payout Ref: ${escapeHtml(a.payoutRef)}${a.payoutMethod ? ` via ${escapeHtml(a.payoutMethod)}` : ""}</p>` : ""}
                ${a.refusalReason ? `<p class="small danger-text">Refusal Reason: ${escapeHtml(a.refusalReason)}</p>` : ""}
                ${
                  (a.status === "ACCEPTED" || a.status === "COMPLETED") && a.payoutStatus !== "PAID"
                    ? `<div><button type="button" class="btn btn-gold btn-sm" data-action="mark-alloc-paid" data-id="${escapeHtml(a.id)}">Record Payout (KSh ${formatKsh(a.netFarmerPayoutKsh)})</button></div>`
                    : ""
                }
              </div>`
                  )
                  .join("")
              : `<p class="small muted">No separate farmer allocations for this order.</p>`
          }
        </div>

        ${
          history.length
            ? `<div class="stack" style="gap: 6px;">
                <h3>Order Status Timeline</h3>
                ${history
                  .map(
                    (h) => `
                  <div class="card-subtle row-between small" style="flex-wrap: wrap;">
                    <span><strong>${escapeHtml(orderStatusLabel(h.status))}</strong> — ${escapeHtml(h.note || "")}</span>
                    <span class="muted">${h.changedAtMillis ? new Date(h.changedAtMillis).toLocaleString("en-KE") : ""}</span>
                  </div>`
                  )
                  .join("")}
              </div>`
            : ""
        }
      </div>
    </div>
  `;
}

export function renderFarmerPayoutModalHtml(alloc, state) {
  if (!alloc) return "";
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Record Farmer Payout" style="max-width: 500px;">
        <div class="modal-header">
          <div>
            <h2>Record Farmer Payout</h2>
            <p class="muted small">${escapeHtml(alloc.farmName)} · Order ${escapeHtml(alloc.orderId)}</p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <div class="card-subtle stack" style="gap: 6px; border-left: 4px solid var(--forest);">
          <div class="row-between small"><span>Gross Order Amount</span><strong>KSh ${formatKsh(alloc.grossAmountKsh)}</strong></div>
          <div class="row-between small"><span>Platform Commission (5%)</span><strong class="danger-text">− KSh ${formatKsh(alloc.commissionAmountKsh)}</strong></div>
          <div class="row-between" style="border-top: 1px solid var(--line); padding-top: 6px;">
            <span class="bold">Net Payable to Farmer</span>
            <strong style="font-size: 1.25rem; color: var(--forest);">KSh ${formatKsh(alloc.netFarmerPayoutKsh)}</strong>
          </div>
        </div>

        <div class="card-subtle small">
          <strong>Auto-Redirect Status:</strong> Live automated Daraja B2C / Bank transfers run on the backend server once payout API keys are configured in Super Admin &rarr; Go-Live &amp; API Keys. Confirming here records the completed payout reference immediately.
        </div>

        <form id="farmer-payout-modal-form" data-alloc-id="${escapeHtml(alloc.id)}" class="stack" novalidate>
          <div class="field">
            <label for="po-method">Payment Method</label>
            <select id="po-method" name="payoutMethod" class="select">
              <option value="M-Pesa B2C">M-Pesa B2C / Send Money</option>
              <option value="Bank Transfer">Bank Transfer (EFT / PesaLink)</option>
              <option value="Cheque">Company Cheque</option>
            </select>
          </div>
          <div class="field">
            <label for="po-ref">Transaction / Reference Code *</label>
            <input id="po-ref" name="payoutRef" class="input" placeholder="e.g. QK84T92M1X or Bank Ref" required />
          </div>
          <div class="field">
            <label for="po-note">Optional Note</label>
            <input id="po-note" name="payoutNote" class="input" placeholder="Paid to farmer registered number / account" />
          </div>
          <div class="row-wrap">
            <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
            <button type="submit" class="btn btn-primary" style="flex: 2;" ${state.busy ? "disabled" : ""}>Confirm Paid — KSh ${formatKsh(alloc.netFarmerPayoutKsh)}</button>
          </div>
        </form>
      </div>
    </div>
  `;
}

export function renderRateItemModalHtml(target, state) {
  if (!target) return "";
  const rating = Number(target.rating || 5);
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Rate Product" style="max-width: 460px;">
        <div class="modal-header">
          <div>
            <h2>Rate ${escapeHtml(target.listingName || "Product")}</h2>
            <p class="muted small">Verified purchase from order ${escapeHtml(target.orderId || "")}</p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>
        <form id="rate-item-form" data-listing-id="${escapeHtml(target.listingId)}" data-listing-name="${escapeHtml(target.listingName || "")}" data-order-id="${escapeHtml(target.orderId)}" class="stack" novalidate>
          <div class="field">
            <label>Your Star Rating</label>
            <div class="row" style="gap: 6px;">
              ${[1, 2, 3, 4, 5]
                .map(
                  (s) =>
                    `<button type="button" class="btn ${s <= rating ? "btn-gold" : "btn-outline"} btn-sm" data-action="set-modal-rating" data-rating="${s}" style="min-width: 44px; font-size: 16px;">${s <= rating ? "★" : "☆"}</button>`
                )
                .join("")}
            </div>
            <input type="hidden" name="rating" value="${rating}" />
          </div>
          <div class="field">
            <label for="ri-comment">Your Review *</label>
            <textarea id="ri-comment" name="comment" class="textarea" placeholder="Share freshness, grading, packaging & delivery experience…" required></textarea>
          </div>
          <div class="row-wrap">
            <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
            <button type="submit" class="btn btn-primary" style="flex: 2;" ${state.busy ? "disabled" : ""}>Submit Rating</button>
          </div>
        </form>
      </div>
    </div>
  `;
}
