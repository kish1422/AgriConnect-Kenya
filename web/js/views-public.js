import {
  CATEGORIES,
  KENYAN_COUNTIES,
  escapeHtml,
  categoryLabel,
  resolveProductImage,
  formatKsh,
  formatQty,
} from "./constants.js";
import { calculateCartDelivery, deliveryCoverageLabel } from "./delivery.js";

function gradeBadgeLabel(grade) {
  const g = String(grade || "STANDARD").toUpperCase();
  return g === "STANDARD" ? "Standard" : `Grade ${g}`;
}

function getProductRatingSummary(reviews, listingId) {
  const matches = (reviews || []).filter((r) => r.type === "PRODUCT" && r.listingId === listingId);
  if (!matches.length) return null;
  const avg = matches.reduce((s, r) => s + Number(r.rating || 0), 0) / matches.length;
  return { avg: avg.toFixed(1), count: matches.length, list: matches };
}

function renderStarsText(rating) {
  const r = Math.max(1, Math.min(5, Math.round(Number(rating || 5))));
  return "★".repeat(r) + "☆".repeat(5 - r);
}

export function getFilteredCatalog(state) {
  const source = state.catalogLoadedFromServer && state.publicCatalog.length > 0
    ? state.publicCatalog
    : state.catalogLoadedFromServer && state.serverHasAnyCatalog
      ? []
      : state.publicCatalog;

  const q = String(state.filters.query || "").trim().toLowerCase();
  const cat = state.filters.category || "ALL";
  const maxPrice = Number(state.filters.maxPrice || 0);
  const onlyFavs = Boolean(state.filters.onlyFavorites);
  const sort = state.filters.sort || "FEATURED";

  const filtered = source.filter((item) => {
    if (cat !== "ALL" && item.category !== cat) return false;
    if (onlyFavs && !state.favorites.has(item.id)) return false;
    if (maxPrice > 0 && Number(item.approvedPriceKsh || 0) > maxPrice) return false;
    if (q) {
      const hay = `${item.name || ""} ${item.shortDescription || ""} ${categoryLabel(item.category)} ${item.grade || ""}`.toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });

  if (sort === "PRICE_ASC") {
    filtered.sort((a, b) => Number(a.approvedPriceKsh || 0) - Number(b.approvedPriceKsh || 0));
  } else if (sort === "PRICE_DESC") {
    filtered.sort((a, b) => Number(b.approvedPriceKsh || 0) - Number(a.approvedPriceKsh || 0));
  } else if (sort === "NAME_ASC") {
    filtered.sort((a, b) => String(a.name || "").localeCompare(String(b.name || "")));
  }
  return filtered;
}

export function renderHomeView(state) {
  const items = getFilteredCatalog(state);
  const cartCount = state.cart.reduce((sum, line) => sum + Number(line.quantity || 0), 0);
  const isSignedIn = Boolean(state.user);

  const categoryChips = CATEGORIES.map((c) => {
    const active = (state.filters.category || "ALL") === c.id;
    return `<button type="button" class="chip ${active ? "is-active" : ""}" data-action="set-category" data-category="${escapeHtml(c.id)}">${escapeHtml(c.label)}</button>`;
  }).join("");

  const cardsHtml = items.length
    ? items
        .map((item) => {
          const isFav = state.favorites.has(item.id);
          const stock = Number(item.availableQuantity || 0);
          const rSum = getProductRatingSummary(state.reviews, item.id);
          return `
            <article class="product-card" data-product-card="${escapeHtml(item.id)}">
              <div class="product-media" data-action="open-product" data-id="${escapeHtml(item.id)}" role="button" tabindex="0" aria-label="View ${escapeHtml(item.name)}">
                <img src="${escapeHtml(resolveProductImage(item))}" alt="${escapeHtml(item.name)}" loading="lazy" />
                <span class="grade-badge">${escapeHtml(gradeBadgeLabel(item.grade))}</span>
                <button
                  type="button"
                  class="fav-btn ${isFav ? "is-fav" : ""}"
                  data-action="toggle-fav"
                  data-id="${escapeHtml(item.id)}"
                  aria-label="${isFav ? "Remove from favourites" : "Save to favourites"}"
                  title="${isFav ? "Saved" : "Save"}"
                >${isFav ? "♥" : "♡"}</button>
              </div>
              <div class="product-body">
                <h3 class="product-name" data-action="open-product" data-id="${escapeHtml(item.id)}">${escapeHtml(item.name)}</h3>
                <p class="product-meta">
                  ${item.farmName ? `<strong>${escapeHtml(item.farmName)}</strong>${item.farmerCounty ? ` (${escapeHtml(item.farmerCounty)})` : ""} · ` : ""}${escapeHtml(categoryLabel(item.category))} · ${formatQty(stock)} ${escapeHtml(item.unit)} avail.
                </p>
                ${rSum ? `<p class="small bold" style="color: #b45309; margin: 2px 0;">★ ${rSum.avg} <span class="muted">(${rSum.count})</span></p>` : ""}
                <div class="row-wrap" style="gap: 4px; margin: 4px 0;">
                  <span class="badge ${item.deliveryScope === "PICKUP_ONLY" ? "badge-neutral" : "badge-green"}">${escapeHtml(deliveryCoverageLabel(item))}</span>
                  <span class="badge ${item.verificationStatus === "SUSPENDED" ? "badge-red" : "badge-green"}">${item.verificationStatus === "SUSPENDED" ? "Suspended" : "Verified Farm"}</span>
                </div>
                ${item.deliveryScope === "PICKUP_ONLY" && item.pickupOutletName ? `<p class="small muted">Pickup: <strong>${escapeHtml(item.pickupOutletName)}</strong> (${escapeHtml(item.pickupOutletCounty || "")})</p>` : ""}
                <p class="product-price">KSh ${formatKsh(item.approvedPriceKsh)} <span class="product-unit">/ ${escapeHtml(item.unit)}</span></p>
                <div class="row" style="gap: 6px; margin-top: 6px;">
                  <button type="button" class="btn btn-gold btn-sm" style="flex: 1;" data-action="order-now" data-id="${escapeHtml(item.id)}" ${stock <= 0 ? "disabled" : ""}>${stock <= 0 ? "Sold Out" : "Order Now"}</button>
                  <button type="button" class="btn btn-primary btn-sm" style="flex: 1;" data-action="quick-add" data-id="${escapeHtml(item.id)}" ${stock <= 0 ? "disabled" : ""}>Add to Cart</button>
                </div>
              </div>
            </article>
          `;
        })
        .join("")
    : state.catalogLoadedFromServer && state.publicCatalog.length === 0
      ? `
      <div class="card" style="grid-column: 1 / -1; text-align: center; padding: 28px 16px;">
        <h3>No live produce listed yet</h3>
        <p class="muted">Fresh verified produce will appear here as soon as the AgriConnect team publishes new listings.</p>
      </div>
    `
      : `
      <div class="card" style="grid-column: 1 / -1; text-align: center; padding: 28px 16px;">
        <h3>No matching produce found</h3>
        <p class="muted">Try another search term, switch category to All, or clear your filters.</p>
        <div>
          <button type="button" class="btn btn-outline btn-sm" data-action="clear-filters">Reset Filters</button>
        </div>
      </div>
    `;

  return `
    <section class="hero">
      <img src="assets/hero.jpg" alt="Fresh Kenyan farm produce" class="hero-img" />
      <div class="hero-scrim"></div>
      <div class="hero-content">
        <span class="hero-eyebrow">Verified Live Marketplace</span>
        <h1>Connecting Farmers. Empowering Markets.</h1>
        <p>Browse quality-checked produce uploaded by verified Kenyan farmers, order directly from your phone, and track every delivery step in real time.</p>
        <div class="hero-cta-row">
          <button type="button" class="btn btn-gold" data-action="scroll-catalog">Shop Fresh Produce</button>
          <button type="button" class="btn btn-primary" data-action="open-order-bot">Smart Order Bot</button>
          <button type="button" class="btn btn-outline" data-action="open-guides">Farming Guides</button>
          <button type="button" class="btn btn-outline" data-action="${isSignedIn ? "nav-portal" : "open-auth"}" data-mode="signup">
            ${isSignedIn ? "Open My Portal" : "Join as Buyer or Farmer"}
          </button>
          ${cartCount > 0 ? `<button type="button" class="btn btn-primary" data-action="open-cart">Cart (${cartCount})</button>` : ""}
        </div>
      </div>
    </section>

    <div class="trust-strip" aria-label="Marketplace standards">
      <span class="trust-chip">✓ Verified Produce Only</span>
      <span class="trust-chip">✓ Transparent KSh Pricing</span>
      <span class="trust-chip">✓ 47 Kenyan Counties</span>
      <span class="trust-chip">✓ iPhone &amp; Android Ready</span>
    </div>

    <section id="catalog-section">
      <div class="toolbar">
        <div class="toolbar-row">
          <input
            type="search"
            id="catalog-search"
            class="search-input"
            placeholder="Search tomatoes, maize, avocados, eggs…"
            value="${escapeHtml(state.filters.query || "")}"
            aria-label="Search produce"
            autocomplete="off"
          />
          <select id="catalog-sort" class="select" style="max-width: 220px;" aria-label="Sort produce">
            <option value="FEATURED" ${(state.filters.sort || "FEATURED") === "FEATURED" ? "selected" : ""}>Sort: Featured</option>
            <option value="PRICE_ASC" ${state.filters.sort === "PRICE_ASC" ? "selected" : ""}>Price: Low to High</option>
            <option value="PRICE_DESC" ${state.filters.sort === "PRICE_DESC" ? "selected" : ""}>Price: High to Low</option>
            <option value="NAME_ASC" ${state.filters.sort === "NAME_ASC" ? "selected" : ""}>Name: A–Z</option>
          </select>
          <select id="catalog-max-price" class="select" style="max-width: 190px;" aria-label="Maximum price">
            <option value="0" ${!Number(state.filters.maxPrice) ? "selected" : ""}>Any Price</option>
            <option value="150" ${Number(state.filters.maxPrice) === 150 ? "selected" : ""}>Up to KSh 150</option>
            <option value="500" ${Number(state.filters.maxPrice) === 500 ? "selected" : ""}>Up to KSh 500</option>
            <option value="1500" ${Number(state.filters.maxPrice) === 1500 ? "selected" : ""}>Up to KSh 1,500</option>
            <option value="5000" ${Number(state.filters.maxPrice) === 5000 ? "selected" : ""}>Up to KSh 5,000</option>
          </select>
          <button
            type="button"
            class="chip ${state.filters.onlyFavorites ? "is-active" : ""}"
            data-action="toggle-only-favs"
          >♥ Saved (${state.favorites.size})</button>
        </div>
        <div class="chip-scroll" role="tablist" aria-label="Categories">
          ${categoryChips}
        </div>
      </div>

      <div class="section-header">
        <h2>Fresh Produce (${items.length})</h2>
        ${!state.catalogLoadedFromServer ? `<span class="muted small">Connecting to live catalog…</span>` : `<span class="badge badge-green">Live Stock</span>`}
      </div>

      <div class="product-grid">
        ${cardsHtml}
      </div>
    </section>

    <section class="section">
      <div class="section-header">
        <h2>How Verification Works</h2>
      </div>
      <div class="steps-grid">
        <div class="card">
          <span class="step-num">1</span>
          <h3>Farmer Uploads Harvest</h3>
          <p class="muted">Approved Kenyan farmers submit harvest quantity, grade, county, and harvest date directly in their portal.</p>
        </div>
        <div class="card">
          <span class="step-num">2</span>
          <h3>Team Verifies Quality &amp; Pricing</h3>
          <p class="muted">AgriConnect operations inspect every batch, record handling costs, and approve a fair market selling price.</p>
        </div>
        <div class="card">
          <span class="step-num">3</span>
          <h3>Listed Live for Buyers</h3>
          <p class="muted">Verified produce appears immediately on the marketplace for Android and iPhone Safari buyers to order.</p>
        </div>
      </div>
    </section>

    <section class="section" id="reviews-section">
      <div class="section-header">
        <h2>Farmer &amp; Buyer Reviews</h2>
        <span class="badge badge-gold">Verified Community</span>
      </div>
      ${(() => {
        const platReviews = (state.reviews || []).filter((r) => r.type === "PLATFORM");
        const reviewCards = platReviews.length
          ? `<div class="steps-grid">${platReviews
              .slice(0, 6)
              .map(
                (r) => `
              <div class="card">
                <div class="row-between">
                  <span class="bold small">${escapeHtml(r.authorName)}</span>
                  <span class="badge ${r.authorRole === "FARMER" ? "badge-gold" : "badge-green"}">${escapeHtml(r.authorRole)}</span>
                </div>
                <p style="color: #b45309; font-size: 14px; margin: 2px 0;">${renderStarsText(r.rating)}</p>
                <p class="muted small">${escapeHtml(r.comment)}</p>
              </div>`
              )
              .join("")}</div>`
          : `<div class="card"><p class="muted small">No community reviews yet — be the first farmer or buyer to share your experience!</p></div>`;
        const formHtml = state.user
          ? `
            <form id="platform-review-form" class="card stack" style="margin-top: 12px;" novalidate>
              <h3>Share Your AgriConnect Experience</h3>
              <div class="form-grid">
                <div class="field">
                  <label for="pr-rating">Rating</label>
                  <select id="pr-rating" name="rating" class="select">
                    <option value="5">★★★★★ (5 — Excellent)</option>
                    <option value="4">★★★★☆ (4 — Good)</option>
                    <option value="3">★★★☆☆ (3 — Average)</option>
                    <option value="2">★★☆☆☆ (2 — Needs Work)</option>
                    <option value="1">★☆☆☆☆ (1 — Poor)</option>
                  </select>
                </div>
                <div class="field" style="grid-column: span 2;">
                  <label for="pr-comment">Your Review *</label>
                  <input id="pr-comment" name="comment" class="input" placeholder="Tell other farmers & buyers how AgriConnect worked for you…" required />
                </div>
              </div>
              <button type="submit" class="btn btn-primary btn-sm" style="align-self: flex-start;" ${state.busy ? "disabled" : ""}>Post Review</button>
            </form>`
          : `<div class="card-subtle small" style="margin-top: 10px;"><button type="button" class="btn btn-outline btn-sm" data-action="open-auth" data-mode="signin">Sign in</button> to share your farmer or buyer review.</div>`;
        return reviewCards + formHtml;
      })()}
    </section>

    <footer class="app-footer">
      <p><strong>AgriConnect Kenya</strong> — Same live marketplace on Android &amp; web.</p>
      <p>On iPhone Safari: tap <strong>Share → Add to Home Screen</strong> to install AgriConnect like an app.</p>
    </footer>
  `;
}

export function renderProductModalHtml(product, state) {
  const isFav = state.favorites.has(product.id);
  const maxQty = Math.max(1, Math.floor(Number(product.availableQuantity || 1)));
  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="${escapeHtml(product.name)}">
        <div class="modal-header">
          <div>
            <span class="badge badge-green">${escapeHtml(gradeBadgeLabel(product.grade))} · Verified</span>
            <h2 style="margin-top: 6px;">${escapeHtml(product.name)}</h2>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>
        <img
          src="${escapeHtml(resolveProductImage(product))}"
          alt="${escapeHtml(product.name)}"
          style="width: 100%; aspect-ratio: 16 / 10; object-fit: cover; border-radius: 14px;"
        />
        <div class="row-between">
          <div>
            <p style="font-size: 1.45rem; font-weight: 800; color: var(--forest);">
              KSh ${formatKsh(product.approvedPriceKsh)}
              <span class="product-unit">/ ${escapeHtml(product.unit)}</span>
            </p>
            <p class="muted small">${escapeHtml(categoryLabel(product.category))} · ${formatQty(product.availableQuantity)} ${escapeHtml(product.unit)} available</p>
          </div>
          <button type="button" class="btn btn-outline btn-sm" data-action="toggle-fav" data-id="${escapeHtml(product.id)}">
            ${isFav ? "♥ Saved" : "♡ Save"}
          </button>
        </div>
        <p class="muted">${escapeHtml(product.shortDescription || "Quality-checked Kenyan farm produce from a verified farmer.")}</p>
        <div class="card-subtle small stack" style="gap: 4px;">
          ${product.farmName ? `<p><strong>Farm:</strong> ${escapeHtml(product.farmName)}${product.farmerCounty ? ` (${escapeHtml(product.farmerCounty)})` : ""}</p>` : ""}
          <p><strong>Delivery Coverage:</strong> ${escapeHtml(deliveryCoverageLabel(product))}</p>
          ${product.deliveryScope === "PICKUP_ONLY" && product.pickupOutletName ? `<p><strong>Designated Pickup Outlet:</strong> ${escapeHtml(product.pickupOutletName)} (${escapeHtml(product.pickupOutletCounty || "")}) — ${escapeHtml(product.pickupOutletAddress || "")}</p>` : ""}
          <p class="muted">Zero platform delivery fee added at checkout.</p>
        </div>
        ${(() => {
          const pReviews = getProductRatingSummary(state.reviews, product.id);
          if (!pReviews) return `<p class="muted small">No buyer ratings yet for this item.</p>`;
          return `
            <div class="card-subtle stack" style="gap: 6px;">
              <p class="small bold" style="color: #b45309;">★ ${pReviews.avg} / 5 (${pReviews.count} verified buyer rating${pReviews.count === 1 ? "" : "s"})</p>
              ${pReviews.list.slice(0, 4).map((r) => `<div class="small"><strong>${escapeHtml(r.authorName)}</strong> · <span style="color:#b45309;">${renderStarsText(r.rating)}</span> — ${escapeHtml(r.comment)}</div>`).join("")}
            </div>`;
        })()}
        <form id="product-add-form" class="row" data-product-id="${escapeHtml(product.id)}" novalidate style="gap: 8px; flex-wrap: wrap;">
          <div class="field" style="width: 110px;">
            <label for="detail-qty">Quantity</label>
            <input id="detail-qty" name="quantity" type="number" inputmode="decimal" class="input" min="1" max="${maxQty}" value="1" required />
          </div>
          <button type="submit" name="intent" value="cart" class="btn btn-primary" style="flex: 1; margin-top: 20px;" ${Number(product.availableQuantity || 0) <= 0 ? "disabled" : ""}>Add to Cart</button>
          <button type="submit" name="intent" value="order_now" class="btn btn-gold" style="flex: 1; margin-top: 20px;" ${Number(product.availableQuantity || 0) <= 0 ? "disabled" : ""}>Order Now</button>
        </form>
      </div>
    </div>
  `;
}

export function renderCartModalHtml(state) {
  const canPayAfterDelivery = Boolean(state.buyerProfile?.allowPayAfterDelivery);
  const defaultCounty = state.checkoutCounty || state.buyerProfile?.county || "Nairobi";
  const defaultPhone = state.buyerProfile?.phoneE164 || "";
  const cfg = state.paymentConfig;
  const bp = state.buyerProfile || {};

  const deliveryCalc = calculateCartDelivery(
    state.cart.map((item) => ({
      ...item.listing,
      unitPriceKsh: Math.round(Number(item.listing.approvedPriceKsh || 0)),
      quantity: Number(item.quantity || 0),
    })),
    defaultCounty
  );
  const subtotal = deliveryCalc.itemsSubtotalKsh;
  const grandTotal = subtotal;

  const linesHtml = state.cart.length
    ? state.cart
        .map((item) => {
          const lineTotal = Math.round(Number(item.listing.approvedPriceKsh || 0)) * Number(item.quantity || 0);
          return `
            <div class="card-subtle row-between" style="flex-wrap: wrap; gap: 8px;">
              <div style="min-width: 0; flex: 1;">
                <p class="bold">${escapeHtml(item.listing.name)}</p>
                <p class="muted small">
                  ${item.listing.farmName ? `${escapeHtml(item.listing.farmName)} (${escapeHtml(item.listing.farmerCounty || "Nairobi")}) · ` : ""}
                  KSh ${formatKsh(item.listing.approvedPriceKsh)} / ${escapeHtml(item.listing.unit)} · ${escapeHtml(deliveryCoverageLabel(item.listing))}
                </p>
                <p class="small bold" style="color: var(--forest); margin-top: 2px;">Line: KSh ${formatKsh(lineTotal)}</p>
              </div>
              <div class="row" style="gap: 4px; align-items: center;">
                <button type="button" class="btn btn-outline btn-sm" data-action="cart-dec" data-id="${escapeHtml(item.listing.id)}" aria-label="Decrease quantity">−</button>
                <input
                  type="number"
                  inputmode="decimal"
                  min="1"
                  class="input"
                  data-action="cart-qty-input"
                  data-id="${escapeHtml(item.listing.id)}"
                  value="${Number(item.quantity || 1)}"
                  aria-label="Quantity for ${escapeHtml(item.listing.name)}"
                  style="width: 68px; text-align: center; padding: 6px;"
                />
                <button type="button" class="btn btn-outline btn-sm" data-action="cart-inc" data-id="${escapeHtml(item.listing.id)}" aria-label="Increase quantity">+</button>
                <button type="button" class="btn btn-danger-outline btn-sm" data-action="cart-remove" data-id="${escapeHtml(item.listing.id)}" aria-label="Remove item">×</button>
              </div>
            </div>
          `;
        })
        .join("")
    : `<div class="card-subtle" style="text-align: center; padding: 20px;"><p class="muted">Your cart is empty. Browse fresh produce to add items.</p></div>`;

  // Compute locked delivery counties / pickup-only outlet constraints from cart items
  let lockedCounties = null;
  let hasPickupOnly = false;
  const pickupOutletsInCart = [];
  for (const item of state.cart) {
    const l = item.listing || {};
    const scope = String(l.deliveryScope || (l.farmerCoversDelivery ? "COUNTRYWIDE" : "PICKUP_ONLY")).toUpperCase();
    if (scope === "PICKUP_ONLY") {
      hasPickupOnly = true;
      if (l.pickupOutletName) pickupOutletsInCart.push(`${l.pickupOutletName} (${l.pickupOutletCounty || ""} — ${l.pickupOutletAddress || ""})`);
    } else if (scope === "SPECIFIC_DESTINATIONS" && l.deliveryDestinations) {
      const tokens = String(l.deliveryDestinations)
        .split(",")
        .map((s) => s.trim())
        .filter(Boolean);
      const matched = KENYAN_COUNTIES.filter((c) => tokens.some((t) => c.toLowerCase() === t.toLowerCase() || c.toLowerCase().includes(t.toLowerCase())));
      const list = matched.length ? matched : tokens;
      if (!lockedCounties) lockedCounties = list;
      else {
        const inter = lockedCounties.filter((c) => list.some((x) => x.toLowerCase() === c.toLowerCase()));
        if (inter.length) lockedCounties = inter;
      }
    }
  }
  const availableCounties = lockedCounties && lockedCounties.length ? lockedCounties : KENYAN_COUNTIES;
  const selectedCounty = availableCounties.includes(defaultCounty) ? defaultCounty : availableCounties[0];

  const countyOptions = availableCounties
    .map((c) => `<option value="${escapeHtml(c)}" ${c === selectedCounty ? "selected" : ""}>${escapeHtml(c)}</option>`)
    .join("");

  const paymentInstructionsHtml = cfg
    ? `
      <div class="card-subtle small stack" style="gap: 4px;">
        <p class="bold" style="color: var(--forest);">Official Payment Instructions</p>
        <p>M-Pesa Paybill: <strong>${cfg.paybillNumber ? escapeHtml(cfg.paybillNumber) : "Pending Admin Setup"}</strong>${cfg.paybillAccountName ? ` · Name: <strong>${escapeHtml(cfg.paybillAccountName)}</strong>` : ""} · <em>Unique 7-char Account Code generated on submit!</em></p>
        ${cfg.bankName ? `<p>Bank: <strong>${escapeHtml(cfg.bankName)}</strong>${cfg.bankBranch ? ` (${escapeHtml(cfg.bankBranch)})` : ""}${cfg.bankAccountNumber ? ` · A/C: <strong>${escapeHtml(cfg.bankAccountNumber)}</strong>` : ""}</p>` : ""}
      </div>
    `
    : `
      <div class="card-subtle small">
        Paybill and invoice downloads appear inside your Buyer Orders detail screen. Invoices issue once ALL farmers accept.
      </div>
    `;

  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Your Cart and Checkout">
        <div class="modal-header">
          <h2>Your Cart (${state.cart.reduce((s, l) => s + Number(l.quantity || 0), 0)})</h2>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <div class="stack">${linesHtml}</div>

        ${
          state.cart.length
            ? `
          <div class="card-subtle stack" style="gap: 6px; border-color: var(--forest);">
            <div class="row-between small"><span>Items Subtotal</span><strong>KSh ${formatKsh(subtotal)}</strong></div>
            <div class="row-between small"><span>Platform Delivery Fee</span><strong>KSh 0 (No fee charged)</strong></div>
            <p class="muted small">Delivery is arranged directly according to each verified farmer's listed coverage.</p>
            <div class="row-between" style="border-top: 1px solid var(--line); padding-top: 6px;">
              <span class="bold">Grand Total</span>
              <span style="font-size: 1.25rem; font-weight: 800; color: var(--forest);">KSh ${formatKsh(grandTotal)}</span>
            </div>
          </div>

          ${
            !state.user
              ? `
            <div class="card-subtle stack">
              <p class="bold">Sign in to complete your order</p>
              <p class="muted small">Your cart stays saved on this device while you sign in or create a buyer account.</p>
              <div class="row-wrap">
                <button type="button" class="btn btn-primary" data-action="open-auth" data-mode="signin">Sign In</button>
                <button type="button" class="btn btn-outline" data-action="open-auth" data-mode="signup">Create Account</button>
              </div>
            </div>
          `
              : `
            <form id="checkout-form" class="stack" novalidate>
              <div class="form-grid">
                <div class="field">
                  <label for="co-address">Delivery Address</label>
                  <input id="co-address" name="deliveryAddress" class="input" placeholder="Estate, street, building or town" required />
                </div>
                <div class="field">
                  <label for="co-county">Delivery County ${lockedCounties ? `<span class="badge badge-amber">Locked by Farmer</span>` : ""}</label>
                  <select id="co-county" name="deliveryCounty" class="select" data-action="checkout-county-change">${countyOptions}</select>
                </div>
                <div class="field">
                  <label for="co-phone">Kenyan Phone</label>
                  <input id="co-phone" name="deliveryPhone" class="input" type="tel" placeholder="0712 345 678" value="${escapeHtml(defaultPhone)}" required />
                </div>
                <div class="field">
                  <label for="co-method">Fulfilment Method ${hasPickupOnly ? `<span class="badge badge-amber">Outlet Pickup Only</span>` : ""}</label>
                  <select id="co-method" name="deliveryMethod" class="select">
                    ${
                      hasPickupOnly
                        ? `<option value="PICKUP" selected>Designated Outlet Pickup (Required)</option>`
                        : `<option value="DELIVERY">Direct Delivery</option><option value="PICKUP">Depot Pickup</option><option value="COURIER">County Courier</option>`
                    }
                  </select>
                </div>
                ${pickupOutletsInCart.length ? `<div class="card-subtle small" style="grid-column: 1 / -1;"><strong>Designated Pickup Outlet:</strong> ${escapeHtml(pickupOutletsInCart.join(" · "))}</div>` : ""}
                <div class="field">
                  <label for="co-plan">Payment Plan</label>
                  <select id="co-plan" name="paymentPlan" class="select">
                    <option value="FULL">Pay Full Amount</option>
                    <option value="DEPOSIT">50% Deposit</option>
                    ${canPayAfterDelivery ? `<option value="PAY_AFTER_DELIVERY">Pay After Delivery (Approved)</option>` : ""}
                  </select>
                </div>
                <div class="field">
                  <label for="co-channel">Payment Channel</label>
                  <select id="co-channel" name="paymentChannel" class="select">
                    <option value="MPESA_PAYBILL">M-Pesa Paybill</option>
                    <option value="BANK_TRANSFER">Bank Transfer</option>
                    <option value="COMPANY_CHEQUE">Company Cheque</option>
                  </select>
                </div>
              </div>
              <div class="card-subtle stack" style="gap: 6px;">
                <p class="small bold">Company Cheque Bank Details (Optional)</p>
                <div class="form-grid">
                  <input name="chequeBankName" class="input" placeholder="Bank Name" value="${escapeHtml(bp.companyBankName || "")}" />
                  <input name="chequeAccountName" class="input" placeholder="Account Name" value="${escapeHtml(bp.companyBankAccountName || "")}" />
                  <input name="chequeAccountNumber" class="input" placeholder="Account Number" value="${escapeHtml(bp.companyBankAccountNumber || "")}" />
                  <input name="chequeBranch" class="input" placeholder="Branch" value="${escapeHtml(bp.companyBankBranch || "")}" />
                </div>
              </div>
              <div class="field">
                <label for="co-notes">Delivery Notes (Optional)</label>
                <textarea id="co-notes" name="deliveryNotes" class="textarea" placeholder="Preferred time, gate contact, crate instructions…"></textarea>
              </div>
              ${paymentInstructionsHtml}
              <button type="submit" class="btn btn-primary btn-block" ${state.busy ? "disabled" : ""}>
                ${state.busy ? "Placing Order…" : `Place Order — KSh ${formatKsh(grandTotal)}`}
              </button>
            </form>
          `
          }
        `
            : ""
        }
      </div>
    </div>
  `;
}

export function renderAuthModalHtml(state) {
  const mode = state.authMode === "signup" ? "signup" : "signin";
  const role = state.authRole === "FARMER" ? "FARMER" : "BUYER";

  return `
    <div class="modal-backdrop" data-action="close-modal-backdrop">
      <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="${mode === "signup" ? "Create Account" : "Sign In"}">
        <div class="modal-header">
          <div>
            <h2>${mode === "signup" ? "Create AgriConnect Account" : "Welcome Back"}</h2>
            <p class="muted small">Same account works on Android and iPhone Safari.</p>
          </div>
          <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
        </div>

        <div class="tabs">
          <button type="button" class="tab-btn ${mode === "signin" ? "is-active" : ""}" data-action="set-auth-mode" data-mode="signin">Sign In</button>
          <button type="button" class="tab-btn ${mode === "signup" ? "is-active" : ""}" data-action="set-auth-mode" data-mode="signup">Create Account</button>
        </div>

        <form id="auth-form" class="stack" data-mode="${mode}" novalidate>
          ${
            mode === "signup"
              ? `
            <div class="stack" style="gap: 6px;">
              <span class="small bold muted">I am joining as a:</span>
              <div class="row">
                <button type="button" class="chip ${role === "BUYER" ? "is-active" : ""}" data-action="set-auth-role" data-role="BUYER">Buyer / Business</button>
                <button type="button" class="chip ${role === "FARMER" ? "is-active" : ""}" data-action="set-auth-role" data-role="FARMER">Farmer / Supplier</button>
              </div>
            </div>
            <div class="field">
              <label for="auth-name">Full Name</label>
              <input id="auth-name" name="fullName" class="input" placeholder="e.g. Wanjiku Ndirangu" autocomplete="name" required />
            </div>
          `
              : ""
          }
          <div class="field">
            <label for="auth-email">Email Address</label>
            <input id="auth-email" name="email" type="email" class="input" placeholder="name@gmail.com" autocomplete="email" required />
          </div>
          <div class="field">
            <label for="auth-password">Password</label>
            <input id="auth-password" name="password" type="password" class="input" placeholder="${mode === "signup" ? "At least 6 characters" : "Enter password"}" autocomplete="${mode === "signup" ? "new-password" : "current-password"}" required />
          </div>
          ${
            mode === "signup"
              ? `
            <div class="field">
              <label for="auth-confirm">Confirm Password</label>
              <input id="auth-confirm" name="confirmPassword" type="password" class="input" placeholder="Re-enter password" autocomplete="new-password" required />
            </div>
          `
              : ""
          }
          <button type="submit" class="btn btn-primary btn-block" ${state.busy ? "disabled" : ""}>
            ${state.busy ? "Please wait…" : mode === "signup" ? "Create Account" : "Sign In"}
          </button>
        </form>

        ${
          mode === "signin"
            ? `<button type="button" class="btn btn-outline btn-sm" data-action="forgot-password">Forgot Password?</button>`
            : `<p class="muted small">We'll automatically send a verification link to your email after sign-up.</p>`
        }

        <div class="row-between" style="color: var(--muted); font-size: 0.8rem;">
          <span style="flex: 1; height: 1px; background: var(--line);"></span>
          <span>or</span>
          <span style="flex: 1; height: 1px; background: var(--line);"></span>
        </div>

        <button type="button" class="btn btn-outline btn-block" data-action="google-signin" ${state.busy ? "disabled" : ""}>
          Continue with Google
        </button>
      </div>
    </div>
  `;
}

export function renderVerifyEmailView(user) {
  return `
    <section class="card" style="max-width: 520px; margin: 28px auto; text-align: center; padding: 26px 20px;">
      <span class="badge badge-amber" style="align-self: center;">Email Verification Required</span>
      <h2>Verify Your Email to Continue</h2>
      <p class="muted">We automatically sent a verification link to <strong>${escapeHtml(user?.email || "your inbox")}</strong>. Open the link on your phone or computer, then tap below.</p>
      <button type="button" class="btn btn-primary btn-block" data-action="check-email-verified">I've Verified — Continue</button>
      <div class="row-wrap">
        <button type="button" class="btn btn-outline" style="flex: 1;" data-nav="home">&larr; Back to Home</button>
        <button type="button" class="btn btn-outline" style="flex: 1;" data-action="sign-out">Sign Out</button>
      </div>
    </section>
  `;
}

export function renderRoleSelectionView(user) {
  return `
    <section class="card" style="max-width: 520px; margin: 28px auto; padding: 24px 20px;">
      <h2>Complete Your Account</h2>
      <p class="muted">Signed in as <strong>${escapeHtml(user?.email || "")}</strong>. Choose how you'll use AgriConnect Kenya.</p>
      <form id="role-select-form" class="stack" novalidate>
        <div class="field">
          <label for="rs-name">Full Name</label>
          <input id="rs-name" name="displayName" class="input" value="${escapeHtml(user?.displayName || "")}" required />
        </div>
        <div class="row-wrap">
          <button type="submit" name="role" value="BUYER" class="btn btn-primary" style="flex: 1;">I'm a Buyer</button>
          <button type="submit" name="role" value="FARMER" class="btn btn-gold" style="flex: 1;">I'm a Farmer</button>
        </div>
      </form>
      <div class="row-wrap">
        <button type="button" class="btn btn-outline btn-sm" style="flex: 1;" data-nav="home">&larr; Back to Home</button>
        <button type="button" class="btn btn-outline btn-sm" style="flex: 1;" data-action="sign-out">Sign Out</button>
      </div>
    </section>
  `;
}
