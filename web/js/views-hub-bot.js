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
    return "AgriConnect charges zero delivery fee on checkout. Each verified product clearly shows whether the farmer delivers countrywide, to specific destinations, or offers farm pickup only.";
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
    reply: `Found ${summary} for ${matchedCounty}. Total KSh ${formatKsh(calc.grandTotalKsh)} (zero platform delivery fee).`,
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
                ? `<p class="small bold">Total: KSh ${formatKsh(bot.quote.grandTotalKsh)} · Zero delivery fee</p>`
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
        <p class="small muted">${a.farmerCoversDelivery ? "Farmer offers delivery" : "Farm pickup / arrange directly with farmer"}</p>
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
          <div class="row-between" style="flex-wrap: wrap;">
            <span class="small">M-Pesa Account Code:</span>
            <span class="badge badge-gold" style="font-size: 13px; letter-spacing: 0.08em;">${escapeHtml(order.paymentAccountCode || order.orderId)}</span>
          </div>
          <p class="small">Items Subtotal: <strong>KSh ${formatKsh(order.itemsSubtotalKsh ?? order.totalKsh)}</strong></p>
          <p class="small">Platform Delivery Fee: <strong>KSh 0 (Arranged per farm coverage)</strong></p>
          <p class="bold" style="color: var(--forest);">Grand Total: KSh ${formatKsh(order.totalKsh)} · Balance Due: KSh ${formatKsh(balance)}</p>
        </div>

        <div class="stack" style="gap: 6px;">
          <h3>Items Ordered</h3>
          ${(order.items || [])
            .map(
              (it) => `
            <div class="row-between card-subtle" style="gap: 8px; flex-wrap: wrap;">
              <div>
                <p class="small bold">${escapeHtml(it.name)} × ${formatQty(it.quantity)} ${escapeHtml(it.unit || "")}</p>
                <p class="small muted">KSh ${formatKsh(it.lineTotalKsh || it.unitPriceKsh * it.quantity)}</p>
              </div>
              ${
                it.listingId
                  ? `<button type="button" class="btn btn-outline btn-sm" data-action="open-rate-item" data-order-id="${escapeHtml(order.orderId)}" data-listing-id="${escapeHtml(it.listingId)}" data-listing-name="${escapeHtml(it.name)}">★ Rate Item</button>`
                  : ""
              }
            </div>`
            )
            .join("")}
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
            <p class="small">Paybill: <strong>${cfg.paybillNumber ? escapeHtml(cfg.paybillNumber) : "Pending Admin Setup"}</strong> · Account No: <strong style="letter-spacing: 0.06em;">${escapeHtml(order.paymentAccountCode || order.orderId)}</strong> · Amount: <strong>KSh ${formatKsh(balance)}</strong></p>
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

export function openPrintableDocument({
  title,
  docType = "OFFICIAL DOCUMENT",
  docNumber = "",
  statusLabel = "",
  statusTone = "green",
  subtitle = "",
  leftMeta = [],
  rightMeta = [],
  lines = [],
  totals = [],
  commissionBox = null,
  paymentConfig = null,
  paymentAccountCode = "",
  footerNote = "",
}) {
  const win = window.open("", "_blank", "width=860,height=780");
  if (!win) return;
  const logoUrl = `${window.location.origin}/assets/logo.jpg`;
  const issuedDate = new Date().toLocaleDateString("en-KE", {
    year: "numeric",
    month: "long",
    day: "numeric",
  });
  const pillColors =
    statusTone === "gold"
      ? { bg: "#FFF4D1", fg: "#7A5800", border: "#D4A017" }
      : statusTone === "red"
        ? { bg: "#FDE8E8", fg: "#9B1C1C", border: "#E05252" }
        : { bg: "#E6F4EC", fg: "#1B4332", border: "#2D6A4F" };

  const metaHtml =
    leftMeta.length || rightMeta.length
      ? `
      <div class="meta-grid">
        <div class="meta-card">
          ${leftMeta.map(([k, v]) => `<div class="meta-row"><span class="meta-k">${escapeHtml(k)}</span><span class="meta-v">${escapeHtml(v)}</span></div>`).join("")}
        </div>
        <div class="meta-card">
          ${rightMeta.map(([k, v]) => `<div class="meta-row"><span class="meta-k">${escapeHtml(k)}</span><span class="meta-v">${escapeHtml(v)}</span></div>`).join("")}
        </div>
      </div>`
      : "";

  const rowsHtml = lines
    .map(
      ([k, v], idx) =>
        `<tr class="${idx % 2 === 1 ? "zebra" : ""}"><td>${escapeHtml(k)}</td><td class="num">${escapeHtml(v)}</td></tr>`
    )
    .join("");

  const totalsHtml = totals.length
    ? `
      <div class="totals-wrap">
        <div class="totals-box">
          ${totals
            .map(([k, v, emphasis]) =>
              emphasis
                ? `<div class="total-row total-grand"><span>${escapeHtml(k)}</span><span>${escapeHtml(v)}</span></div>`
                : `<div class="total-row"><span>${escapeHtml(k)}</span><span>${escapeHtml(v)}</span></div>`
            )
            .join("")}
        </div>
      </div>`
    : "";

  const commissionHtml = commissionBox
    ? `
      <div class="commission-box">
        <div class="box-title">FARMER SETTLEMENT &amp; COMMISSION BREAKDOWN</div>
        ${commissionBox.map(([k, v, bold]) => `<div class="pay-row ${bold ? "pay-bold" : ""}"><span>${escapeHtml(k)}</span><span>${escapeHtml(v)}</span></div>`).join("")}
      </div>`
    : "";

  const hasPayInfo =
    paymentConfig &&
    (paymentConfig.paybillNumber || paymentConfig.bankAccountNumber || paymentConfig.bankName);
  const payBoxHtml = hasPayInfo
    ? `
      <div class="pay-box">
        <div class="box-title">OFFICIAL PAYMENT DETAILS</div>
        <div class="pay-grid">
          ${
            paymentConfig.paybillNumber
              ? `<div><strong>M-Pesa Paybill:</strong> ${escapeHtml(paymentConfig.paybillNumber)}<br/><strong>Account Name:</strong> ${escapeHtml(paymentConfig.paybillAccountName || "AgriConnect Kenya")}<br/><strong>Account No:</strong> ${escapeHtml(paymentAccountCode || docNumber || "Order ID")}</div>`
              : `<div><strong>M-Pesa Paybill:</strong> Not yet configured<br/><strong>Account No:</strong> ${escapeHtml(paymentAccountCode || docNumber || "Order ID")}</div>`
          }
          ${
            paymentConfig.bankAccountNumber
              ? `<div><strong>Bank:</strong> ${escapeHtml(paymentConfig.bankName || "")} (${escapeHtml(paymentConfig.bankBranch || "")})<br/><strong>Account Name:</strong> ${escapeHtml(paymentConfig.bankAccountName || "")}<br/><strong>Account No:</strong> ${escapeHtml(paymentConfig.bankAccountNumber)}</div>`
              : ""
          }
        </div>
      </div>`
    : "";

  win.document.write(`
    <!doctype html>
    <html>
      <head>
        <meta charset="utf-8" />
        <title>${escapeHtml(title)}</title>
        <style>
          @page { size: A4; margin: 0; }
          * { box-sizing: border-box; }
          body {
            margin: 0;
            font-family: "Segoe UI", system-ui, -apple-system, Roboto, sans-serif;
            background: #F4F7F4;
            color: #16261B;
            -webkit-print-color-adjust: exact;
            print-color-adjust: exact;
          }
          .sheet {
            max-width: 820px;
            margin: 20px auto;
            background: #FFFFFF;
            box-shadow: 0 10px 30px rgba(27, 67, 50, 0.14);
            overflow: hidden;
            border-radius: 8px;
          }
          .coverhead {
            background: linear-gradient(135deg, #1B4332 0%, #245C3E 65%, #163727 100%);
            color: #FFFFFF;
            padding: 28px 34px 24px;
            display: flex;
            justify-content: space-between;
            align-items: center;
            gap: 20px;
          }
          .brand { display: flex; align-items: center; gap: 14px; }
          .brand-logo {
            width: 58px;
            height: 58px;
            border-radius: 12px;
            object-fit: cover;
            border: 2px solid #D4A017;
            background: #FFFFFF;
          }
          .brand h1 { margin: 0; font-size: 23px; letter-spacing: 0.4px; font-weight: 800; }
          .brand-tag { margin: 3px 0 0; font-size: 12px; color: #D8EBD9; letter-spacing: 0.3px; }
          .doc-badge { text-align: right; }
          .doc-type {
            display: inline-block;
            background: #D4A017;
            color: #16261B;
            font-weight: 800;
            font-size: 11px;
            letter-spacing: 1px;
            padding: 6px 14px;
            border-radius: 999px;
            text-transform: uppercase;
          }
          .doc-num { margin: 8px 0 2px; font-size: 15px; font-weight: 700; color: #FFFFFF; }
          .doc-date { font-size: 11px; color: #D8EBD9; }
          .gold-bar { height: 6px; background: linear-gradient(90deg, #D4A017, #F1C954, #B68810); }
          .body { padding: 26px 34px 28px; }
          .title-row { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; gap: 12px; flex-wrap: wrap; }
          .doc-title { margin: 0; font-size: 20px; color: #1B4332; }
          .sub { font-size: 12.5px; color: #526356; margin: 2px 0 0; }
          .status-pill {
            padding: 5px 14px;
            border-radius: 999px;
            font-size: 11px;
            font-weight: 800;
            letter-spacing: 0.6px;
            text-transform: uppercase;
            background: ${pillColors.bg};
            color: ${pillColors.fg};
            border: 1px solid ${pillColors.border};
          }
          .meta-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; margin-bottom: 20px; }
          .meta-card {
            background: #F4F9F5;
            border: 1px solid #D5E5D9;
            border-left: 4px solid #1B4332;
            border-radius: 8px;
            padding: 12px 14px;
          }
          .meta-row { display: flex; justify-content: space-between; gap: 8px; font-size: 12.5px; padding: 3px 0; }
          .meta-k { color: #526356; font-weight: 600; }
          .meta-v { color: #16261B; font-weight: 700; text-align: right; }
          table { width: 100%; border-collapse: collapse; margin: 8px 0 18px; border: 1px solid #D5E5D9; border-radius: 8px; overflow: hidden; }
          thead th {
            background: #1B4332;
            color: #FFFFFF;
            text-align: left;
            font-size: 11.5px;
            letter-spacing: 0.5px;
            text-transform: uppercase;
            padding: 11px 14px;
          }
          thead th.num { text-align: right; }
          tbody td { padding: 11px 14px; font-size: 13px; border-bottom: 1px solid #E6EFE8; }
          tbody tr.zebra td { background: #F8FBF9; }
          tbody td.num { text-align: right; font-weight: 700; white-space: nowrap; }
          .totals-wrap { display: flex; justify-content: flex-end; margin-bottom: 18px; }
          .totals-box { width: 320px; background: #F4F9F5; border: 1px solid #C8DEC9; border-radius: 8px; overflow: hidden; }
          .total-row { display: flex; justify-content: space-between; padding: 9px 14px; font-size: 13px; border-bottom: 1px solid #DCE9DF; }
          .total-grand { background: #1B4332; color: #FFFFFF; font-weight: 800; font-size: 15px; border-bottom: none; padding: 12px 14px; }
          .pay-box, .commission-box {
            border-radius: 8px;
            padding: 14px 16px;
            margin-bottom: 14px;
            font-size: 12.5px;
            line-height: 1.6;
          }
          .pay-box { background: #FFFCF0; border: 1px solid #E5C86A; border-left: 4px solid #D4A017; }
          .commission-box { background: #F2F7F4; border: 1px solid #C3DAC9; border-left: 4px solid #1B4332; }
          .box-title { font-size: 11px; font-weight: 800; letter-spacing: 0.8px; color: #1B4332; margin-bottom: 6px; }
          .pay-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }
          .pay-row { display: flex; justify-content: space-between; padding: 3px 0; }
          .pay-bold { font-weight: 800; color: #1B4332; border-top: 1px solid #C3DAC9; margin-top: 5px; padding-top: 6px; font-size: 14px; }
          .sig-row { display: flex; justify-content: space-between; margin: 26px 0 14px; gap: 40px; }
          .sig-box { flex: 1; border-top: 1.5px solid #9EB3A3; padding-top: 6px; font-size: 11.5px; color: #526356; }
          .footer {
            background: #EFF5F0;
            border-top: 2px solid #D4A017;
            padding: 14px 34px;
            font-size: 11px;
            color: #465A4C;
            display: flex;
            justify-content: space-between;
            gap: 12px;
            flex-wrap: wrap;
          }
          .print-bar { text-align: center; padding: 12px; }
          .print-btn {
            background: #1B4332; color: #FFFFFF; border: none; padding: 10px 22px;
            border-radius: 999px; font-weight: 700; cursor: pointer; font-size: 13px;
          }
          @media print {
            body { background: #FFFFFF; }
            .sheet { margin: 0; border-radius: 0; box-shadow: none; max-width: 100%; }
            .print-bar { display: none; }
          }
        </style>
      </head>
      <body>
        <div class="sheet">
          <div class="coverhead">
            <div class="brand">
              <img src="${escapeHtml(logoUrl)}" alt="AgriConnect Kenya" class="brand-logo" onerror="this.style.display='none'" />
              <div>
                <h1>AgriConnect Kenya</h1>
                <p class="brand-tag">Connecting Farmers. Empowering Markets. · Nairobi, Kenya</p>
              </div>
            </div>
            <div class="doc-badge">
              <span class="doc-type">${escapeHtml(docType)}</span>
              ${docNumber ? `<div class="doc-num">${escapeHtml(docNumber)}</div>` : ""}
              <div class="doc-date">Issued: ${escapeHtml(issuedDate)}</div>
            </div>
          </div>
          <div class="gold-bar"></div>
          <div class="body">
            <div class="title-row">
              <div>
                <h2 class="doc-title">${escapeHtml(title)}</h2>
                ${subtitle ? `<p class="sub">${escapeHtml(subtitle)}</p>` : ""}
              </div>
              ${statusLabel ? `<span class="status-pill">${escapeHtml(statusLabel)}</span>` : ""}
            </div>
            ${metaHtml}
            <table>
              <thead><tr><th>Description</th><th class="num">Amount / Value</th></tr></thead>
              <tbody>${rowsHtml}</tbody>
            </table>
            ${totalsHtml}
            ${commissionHtml}
            ${payBoxHtml}
            <div class="sig-row">
              <div class="sig-box">Authorized Signature / Stamp — AgriConnect Kenya Ltd</div>
              <div class="sig-box">Received &amp; Verified By (Name, Date &amp; Signature)</div>
            </div>
          </div>
          <div class="footer">
            <span>${escapeHtml(footerNote || "NOT AN eTIMS TAX INVOICE — Retain for accounting & annual tax return records.")}</span>
            <span><strong>AgriConnect Kenya</strong> · 7-Year Record Copy</span>
          </div>
        </div>
        <div class="print-bar">
          <button type="button" class="print-btn" onclick="window.print()">Print / Save as PDF</button>
        </div>
        <script>window.onload = function() { setTimeout(function() { window.print(); }, 250); };</script>
      </body>
    </html>
  `);
  win.document.close();
}
