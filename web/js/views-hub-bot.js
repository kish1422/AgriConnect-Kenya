import { escapeHtml, formatKsh, formatQty, KENYAN_COUNTIES } from "./constants.js";
import { calculateCartDelivery, PLATFORM_COMMISSION_PERCENT } from "./delivery.js";

export const FARMING_GUIDES = [
  {
    id: "tomato-handling",
    category: "Post-Harvest",
    title: "Reducing Tomato Spoilage During Transport",
    summary: "Pick tomatoes at the turning/pink stage, pack in ventilated plastic crates (max 20 kg), avoid direct sun, and pre-cool before morning dispatch.",
    tip: "Plastic crates cut bruising losses by up to 40% compared to woven sacks.",
  },
  {
    id: "maize-moisture",
    category: "Storage",
    title: "Proper Maize Drying & Aflatoxin Prevention",
    summary: "Dry maize to 13.5% moisture content on clean tarpaulins off bare soil. Store in hermetic (PICS) bags on wooden pallets.",
    tip: "Hermetic bags eliminate weevil damage without chemical pesticides.",
  },
  {
    id: "fair-pricing",
    category: "Business & Tax",
    title: "Setting Fair Farm-Gate Prices & Filing Returns",
    summary: "Include seed, fertilizer, labour, transport, and 5% platform commission when pricing. Keep M-Pesa statements & settlement invoices for your annual tax returns.",
    tip: "Each farmer files their own returns; AgriConnect provides downloadable settlement invoices.",
  },
  {
    id: "avocado-export",
    category: "Quality Grading",
    title: "Grade A Hass Avocado Harvesting Checklist",
    summary: "Harvest with secateurs leaving a 5 mm stalk. Check dry matter (>=23%). Keep fruit off the ground and sort by uniform size.",
    tip: "Grade A uniformity earns the fastest buyer acceptance and repeat institutional orders.",
  },
];

export function answerFarmingQuestion(rawQuestion) {
  const q = String(rawQuestion || "").toLowerCase();
  if (!q.trim()) return "Ask me about tomato pests, maize drying, storage, pricing, delivery fees, or tax returns.";
  if (q.includes("tomato") && (q.includes("blight") || q.includes("pest") || q.includes("yellow") || q.includes("spoil"))) {
    return "For tomatoes: remove infected lower leaves early, avoid overhead watering late in the day, rotate crops every season, and pack harvested fruit in ventilated 20 kg crates rather than sacks. For severe outbreaks, escalate to a certified extension officer.";
  }
  if (q.includes("maize") || q.includes("dry") || q.includes("aflatoxin") || q.includes("weevil")) {
    return "Dry maize off the ground on clean tarpaulins until moisture hits 13.5% or below, then seal in hermetic (PICS) bags on raised pallets to prevent mould, aflatoxin, and weevils.";
  }
  if (q.includes("deliver") || q.includes("transport") || q.includes("fee") || q.includes("shipping")) {
    return "Delivery fees are calculated automatically: if the farmer covers delivery, buyers pay KSh 0. Otherwise short distances charge at least KSh 100 per 2.5 km (for loads up to 90 kg), tapered over longer inter-county trips, with a 5% bulk discount per extra 90 kg load (capped at 35%).";
  }
  if (q.includes("commission") || q.includes("tax") || q.includes("return") || q.includes("invoice")) {
    return `AgriConnect charges a ${PLATFORM_COMMISSION_PERCENT}% commission on every completed farmer order. Farmers download Settlement Invoices after accepting orders and file their own tax returns. Buyers get the full Order Invoice automatically once all farmers accept.`;
  }
  if (q.includes("paybill") || q.includes("mpesa") || q.includes("m-pesa") || q.includes("cheque") || q.includes("pay")) {
    return "Buyers can pay via M-Pesa Paybill (using the Order ID as account) or Company Cheque. If Paybill confirmation delays, paste the forwarded M-Pesa SMS directly inside the order detail screen for instant tracking.";
  }
  if (q.includes("photo") || q.includes("picture") || q.includes("upload")) {
    return "Product photos are mandatory for direct farmer listings so buyers can inspect real produce quality before ordering. Clear daylight photos increase order acceptance rates.";
  }
  return "Tip: Start with clean, graded produce, keep accurate stock counts, and upload clear daylight photos. For crop-specific diagnosis, share the crop name, county, and symptom—or contact an extension officer in the Support section.";
}

export function parseOrderBotInput(rawMessage, catalog, destCounty = "Nairobi") {
  const msg = String(rawMessage || "").trim();
  const lower = msg.toLowerCase();
  if (!msg) return { matched: [], reply: "Tell me what you'd like to order — e.g. \"2 bags maize and 5 kg tomatoes to Nairobi\"." };

  const matchedCounty = KENYAN_COUNTIES.find((c) => lower.includes(c.toLowerCase())) || destCounty || "Nairobi";
  const matched = [];
  for (const p of catalog || []) {
    const pName = String(p.name || "").toLowerCase();
    const tokens = pName.split(/\s+/).filter((t) => t.length >= 4);
    const hit = lower.includes(pName) || tokens.some((t) => lower.includes(t));
    if (!hit) continue;
    let qty = 1;
    for (const t of [pName, ...tokens]) {
      const rx = new RegExp(`(\\d+(?:\\.\\d+)?)\\s*(?:bags?|kg|kgs|crates?|trays?|units?|pcs|of|\\s){0,3}${t.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}`, "i");
      const m = msg.match(rx);
      if (m) {
        qty = Math.max(1, Math.min(Number(p.availableQuantity || 999), Number(m[1])));
        break;
      }
    }
    matched.push({ listing: p, quantity: qty });
  }

  if (!matched.length) {
    const sample = (catalog || []).slice(0, 4).map((p) => p.name).join(", ");
    return {
      matched: [],
      county: matchedCounty,
      reply: sample
        ? `I couldn't match an exact item in stock. Currently available items include: ${sample}. Try naming the product and quantity!`
        : "There are no live items available in the catalog right now.",
    };
  }

  const calc = calculateCartDelivery(
    matched.map((m) => ({
      ...m.listing,
      unitPriceKsh: m.listing.approvedPriceKsh,
      quantity: m.quantity,
    })),
    matchedCounty
  );

  const summary = matched.map((m) => `${m.quantity} × ${m.listing.name}`).join(", ");
  return {
    matched,
    county: matchedCounty,
    quote: calc,
    reply: `Found ${summary} for ${matchedCounty}. Subtotal KSh ${formatKsh(calc.itemsSubtotalKsh)} + Delivery KSh ${formatKsh(calc.totalBuyerDeliveryFeeKsh)} = Total KSh ${formatKsh(calc.grandTotalKsh)}.`,
  };
}

export function renderOrderBotModalHtml(state) {
  const bot = state.orderBot || { messages: [], matched: [], county: state.buyerProfile?.county || "Nairobi" };
  const msgsHtml = (bot.messages || [])
    .map(
      (m) => `
      <div class="card-subtle" style="align-self: ${m.role === "user" ? "flex-end" : "flex-start"}; max-width: 90%; background: ${m.role === "user" ? "var(--forest-soft)" : "var(--surface)"};">
        <p class="small" style="font-weight: 700; margin-bottom: 2px;">${m.role === "user" ? "You" : "AgriConnect Order Bot"}</p>
        <p class="small">${escapeHtml(m.text)}</p>
      </div>`
    )
    .join("");

  const hasMatches = Array.isArray(bot.matched) && bot.matched.length > 0;
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Smart Order Bot">
        <div class="modal-header">
          <div>
            <h2>Smart Order Bot</h2>
            <p class="muted small">Order directly in plain language with instant delivery estimates.</p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>
        <div class="stack" style="max-height: 260px; overflow-y: auto;">
          ${msgsHtml || `<div class="card-subtle small">Try typing: <em>"3 kg tomatoes and 1 bag maize to Kiambu"</em></div>`}
        </div>
        ${
          hasMatches
            ? `
          <div class="card-subtle stack" style="gap: 6px; border-color: var(--forest);">
            <p class="bold small" style="color: var(--forest);">Suggested Order Ready (${escapeHtml(bot.county)})</p>
            ${bot.matched
              .map(
                (m) =>
                  `<p class="small">• ${formatQty(m.quantity)} ${escapeHtml(m.listing.unit)} × <strong>${escapeHtml(m.listing.name)}</strong> — KSh ${formatKsh(m.listing.approvedPriceKsh * m.quantity)}</p>`
              )
              .join("")}
            ${
              bot.quote
                ? `<p class="small bold">Delivery: KSh ${formatKsh(bot.quote.totalBuyerDeliveryFeeKsh)} · Total: KSh ${formatKsh(bot.quote.grandTotalKsh)}</p>`
                : ""
            }
            <button type="button" class="btn btn-primary btn-sm" data-action="bot-send-to-cart">Add to Cart &amp; Checkout</button>
          </div>`
            : ""
        }
        <form id="order-bot-form" class="row" novalidate>
          <input id="order-bot-input" name="message" class="input" placeholder="e.g. 5 kg tomatoes to Nairobi" style="flex: 1;" required />
          <button type="submit" class="btn btn-primary btn-sm">Send</button>
        </form>
      </div>
    </div>
  `;
}

export function renderGuidesViewHtml(state) {
  const hub = state.guidesBot || { messages: [] };
  const guideCards = FARMING_GUIDES.map(
    (g) => `
    <div class="card">
      <span class="badge badge-green" style="align-self: flex-start;">${escapeHtml(g.category)}</span>
      <h3>${escapeHtml(g.title)}</h3>
      <p class="small muted">${escapeHtml(g.summary)}</p>
      <div class="card-subtle small"><strong>Tip:</strong> ${escapeHtml(g.tip)}</div>
    </div>`
  ).join("");

  const chatHtml = (hub.messages || [])
    .map(
      (m) => `
      <div class="card-subtle small" style="align-self: ${m.role === "user" ? "flex-end" : "flex-start"}; max-width: 90%; background: ${m.role === "user" ? "var(--forest-soft)" : "var(--surface)"};">
        <strong>${m.role === "user" ? "You" : "Farming Bot"}:</strong> ${escapeHtml(m.text)}
      </div>`
    )
    .join("");

  return `
    <div class="stack">
      <div class="row-between" style="flex-wrap: wrap;">
        <div>
          <h2>Farmer Lessons, Guides &amp; Active Bot</h2>
          <p class="muted small">Practical Kenyan farming playbooks plus instant Q&amp;A support.</p>
        </div>
        <button type="button" class="btn btn-outline btn-sm" data-nav="home">&larr; Home</button>
      </div>

      <div class="card stack">
        <h3>Ask the Active Farming Bot</h3>
        <div class="stack" style="max-height: 220px; overflow-y: auto;">
          ${chatHtml || `<p class="muted small">Ask about tomato spoilage, maize drying, delivery fees, 5% commission, Paybill, or tax returns.</p>`}
        </div>
        <form id="guides-bot-form" class="row" novalidate>
          <input id="guides-bot-input" name="question" class="input" placeholder="Ask a farming or marketplace question…" style="flex: 1;" required />
          <button type="submit" class="btn btn-primary btn-sm">Ask Bot</button>
        </form>
      </div>

      <div class="steps-grid">${guideCards}</div>
    </div>
  `;
}

export function renderBuyerOrderDetailModalHtml(order, state) {
  if (!order) return "";
  const allocs = (state.buyerAllocations || []).filter((a) => a.orderId === order.orderId);
  const activeAllocs = allocs.filter((a) => a.status !== "BUYER_CANCELLED");
  const allAccepted = activeAllocs.length === 0 || activeAllocs.every((a) => a.status === "ACCEPTED" || a.status === "COMPLETED");
  const claims = (state.buyerClaims || []).filter((c) => c.orderId === order.orderId);
  const cfg = state.paymentConfig || {};
  const paid = Number(order.paidAmountKsh || 0);
  const balance = Math.max(0, Number(order.totalKsh || 0) - paid);
  const bp = state.buyerProfile || {};

  const allocHtml = allocs.length
    ? allocs
        .map(
          (a) => `
      <div class="card-subtle stack" style="gap: 4px;">
        <div class="row-between">
          <span class="small bold">${escapeHtml(a.farmName)} (${escapeHtml(a.originCounty)})</span>
          <span class="badge ${a.status === "ACCEPTED" || a.status === "COMPLETED" ? "badge-green" : a.status === "REFUSED" || a.status === "BUYER_CANCELLED" ? "badge-red" : "badge-amber"}">${escapeHtml(a.status.replace(/_/g, " "))}</span>
        </div>
        <p class="small muted">${a.farmerCoversDelivery ? "Delivery covered by farmer" : `Buyer pays delivery KSh ${formatKsh(a.deliveryFeeKsh)} (~${a.distanceKm} km)`}</p>
        ${
          a.status === "REFUSED"
            ? `<p class="small danger-text">Declined: ${escapeHtml(a.refusalReason || "Out of stock")}</p>
               <button type="button" class="btn btn-outline btn-sm" data-action="cancel-refused-alloc" data-id="${escapeHtml(a.id)}">Remove Refused Item &amp; Choose Alternative</button>`
            : ""
        }
      </div>`
        )
        .join("")
    : `<p class="small muted">Direct hub order — fulfilled by AgriConnect Kenya.</p>`;

  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Order Details ${escapeHtml(order.orderId)}">
        <div class="modal-header">
          <div>
            <h2>Order ${escapeHtml(order.orderId)}</h2>
            <p class="muted small">${escapeHtml(order.status)} · Payment: <strong>${escapeHtml(order.paymentStatus || "UNPAID")}</strong></p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <div class="card-subtle stack" style="gap: 4px;">
          <p class="small">Items Subtotal: <strong>KSh ${formatKsh(order.itemsSubtotalKsh ?? order.totalKsh)}</strong></p>
          <p class="small">Automated Delivery Fee: <strong>KSh ${formatKsh(order.deliveryFeeKsh || 0)}</strong></p>
          <p class="bold" style="color: var(--forest);">Grand Total: KSh ${formatKsh(order.totalKsh)} · Balance Due: KSh ${formatKsh(balance)}</p>
        </div>

        <div class="stack" style="gap: 6px;">
          <h3>Farmer Acceptance (${activeAllocs.filter((a) => a.status === "ACCEPTED" || a.status === "COMPLETED").length}/${activeAllocs.length || 1})</h3>
          ${allocHtml}
        </div>

        <div class="row-wrap">
          ${
            allAccepted
              ? `<button type="button" class="btn btn-primary btn-sm" data-action="print-order-invoice" data-id="${escapeHtml(order.orderId)}">Download / Print Invoice</button>`
              : `<div class="card-subtle small" style="width: 100%;">Invoice unlocks automatically once <strong>ALL farmers</strong> accept this order.</div>`
          }
          ${
            paid > 0 || order.paymentStatus === "PAID"
              ? `<button type="button" class="btn btn-gold btn-sm" data-action="print-order-receipt" data-id="${escapeHtml(order.orderId)}">Download / Print Receipt</button>`
              : ""
          }
        </div>

        ${
          balance > 0 && order.paymentStatus !== "PAID"
            ? `
          <div class="card-subtle stack" style="gap: 8px;">
            <h4>Pay Unpaid Order — M-Pesa Paybill</h4>
            <p class="small">Paybill: <strong>${escapeHtml(cfg.paybillNumber || "Set in Admin Payments")}</strong> · Account: <strong>${escapeHtml(order.orderId)}</strong> · Amount: <strong>KSh ${formatKsh(balance)}</strong></p>
            <form id="mpesa-claim-form" data-order-id="${escapeHtml(order.orderId)}" data-amount="${balance}" class="stack" novalidate>
              <label for="mpesa-sms-text" class="small bold">Not confirmed automatically? Forward / Paste M-Pesa SMS:</label>
              <textarea id="mpesa-sms-text" name="mpesaMessage" class="textarea" placeholder="Paste full M-Pesa confirmation message (code auto-detected)…" required></textarea>
              <button type="submit" class="btn btn-primary btn-sm">Submit M-Pesa Message for Tracking</button>
            </form>
            <form id="cheque-claim-form" data-order-id="${escapeHtml(order.orderId)}" data-amount="${balance}" class="stack" novalidate>
              <p class="small bold">Or Pay by Company Cheque</p>
              <div class="form-grid">
                <input name="chequeNumber" class="input" placeholder="Cheque Number" required />
                <input name="bankName" class="input" placeholder="Bank Name" value="${escapeHtml(bp.companyBankName || order.chequeBankDetails?.bankName || "")}" required />
                <input name="bankAccountNumber" class="input" placeholder="Account Number" value="${escapeHtml(bp.companyBankAccountNumber || order.chequeBankDetails?.accountNumber || "")}" required />
                <input name="bankBranch" class="input" placeholder="Branch" value="${escapeHtml(bp.companyBankBranch || order.chequeBankDetails?.branch || "")}" />
              </div>
              <button type="submit" class="btn btn-outline btn-sm">Submit Cheque Details</button>
            </form>
          </div>`
            : ""
        }

        ${
          claims.length
            ? `<div class="stack" style="gap: 4px;">
                <h4>Submitted Payment Claims</h4>
                ${claims.map((c) => `<p class="small">• ${escapeHtml(c.channel)} — ${escapeHtml(c.extractedCode || c.chequeNumber || "Tracked")} (${escapeHtml(c.status)})</p>`).join("")}
              </div>`
            : ""
        }
      </div>
    </div>
  `;
}

export function openPrintableDocument({ title, subtitle, lines, footerNote }) {
  const win = window.open("", "_blank", "width=760,height=680");
  if (!win) return;
  win.document.write(`
    <!doctype html>
    <html>
      <head>
        <meta charset="utf-8" />
        <title>${escapeHtml(title)}</title>
        <style>
          body { font-family: system-ui, -apple-system, sans-serif; padding: 32px; color: #1a281d; }
          h1 { margin: 0 0 4px; color: #1f5f35; }
          .sub { color: #556; margin-bottom: 18px; }
          table { width: 100%; border-collapse: collapse; margin: 16px 0; }
          td { padding: 8px 6px; border-bottom: 1px solid #ddd; font-size: 14px; }
          .note { margin-top: 24px; padding: 12px; background: #fff8e6; border: 1px solid #e6c675; font-size: 12px; }
        </style>
      </head>
      <body>
        <h1>${escapeHtml(title)}</h1>
        <div class="sub">${escapeHtml(subtitle)}</div>
        <table>${lines.map(([k, v]) => `<tr><td><strong>${escapeHtml(k)}</strong></td><td style="text-align:right;">${escapeHtml(v)}</td></tr>`).join("")}</table>
        <div class="note">${escapeHtml(footerNote || "NOT AN eTIMS TAX INVOICE — Keep for records & tax return filing.")}</div>
        <script>window.onload = function() { window.print(); };</script>
      </body>
    </html>
  `);
  win.document.close();
}
