import {
  onAuthStateChanged,
  getRedirectResult,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import { auth } from "./firebase-config.js";
import {
  COLLECTIONS,
  BACKEND_INTEGRATIONS,
  escapeHtml,
  formatKsh,
  calculateProductPricing,
} from "./constants.js";
import { showSuccess, showError } from "./popup.js";
import { compressImageFileToDataUrl, isValidJpegDataUrl } from "./image-util.js";
import {
  signUpEmail,
  signInEmail,
  signInWithGoogleSafariSafe,
  requestPasswordReset,
  signOutCurrentUser,
  isVerifiedBootstrapAdmin,
  registerUserRole,
  subscribePublicCatalog,
  subscribeAllCatalogForAdmin,
  subscribePaymentConfig,
  subscribeDoc,
  subscribeCollection,
  toggleFavoriteItem,
  saveBuyerProfile,
  saveBuyerCompanyBankDetails,
  placeOrderAtomic,
  fileBuyerComplaint,
  markBuyerNotificationsRead,
  saveFarmerProfile,
  submitFarmerProduce,
  publishFarmerProduct,
  respondToAllocation,
  cancelRefusedAllocation,
  submitPaymentClaim,
  reviewFarmer,
  toggleBuyerPayAfterDelivery,
  acceptSubmission,
  rejectSubmission,
  recordFarmerPayout,
  upsertManagedProduct,
  deleteManagedProduct,
  setProductVerificationStatus,
  markAllocationPayoutPaid,
  reviewPaymentClaim,
  relabelOrderPaymentStatus,
  updateOrderStatus,
  resolveDispute,
  upsertStaffMember,
  toggleStaffActive,
  updateSupportTicket,
  setLiveMode,
  setSmsNotificationsEnabled,
  saveCompanyPaymentConfig,
  saveVaultEndpointUrl,
  saveIntegrationConfigAndPushSecrets,
  deleteFarmerProduct,
  subscribePickupOutlets,
  savePickupOutlet,
  deletePickupOutlet,
  subscribeReviews,
  submitPlatformReview,
  submitProductReview,
  subscribeFarmerNotifications,
  markNotificationRead,
} from "./data.js";
import { downloadCsv, formatEatDateKey } from "./analytics.js";
import {
  renderHomeView,
  renderProductModalHtml,
  renderCartModalHtml,
  renderAuthModalHtml,
  renderVerifyEmailView,
  renderRoleSelectionView,
} from "./views-public.js";
import {
  renderBuyerPortal,
  renderFarmerPortal,
  getAllowedAdminTabs,
  renderAdminPortal,
  renderProductEditorModalHtml,
  buildPricingPreviewInnerHtml,
} from "./views-portals.js";
import {
  answerFarmingQuestion,
  parseOrderBotInput,
  renderOrderBotModalHtml,
  renderGuidesViewHtml,
  renderBuyerOrderDetailModalHtml,
  openPrintableDocument,
} from "./views-hub-bot.js";
import {
  renderAdminOrderDetailModalHtml,
  renderFarmerPayoutModalHtml,
  renderRateItemModalHtml,
} from "./views-modals-extra.js";

const CART_STORAGE_KEY = "agriconnect_cart_v1";
const PRODUCT_DRAFT_KEY = "agriconnect_product_draft_v1";

function loadProductDraft() {
  try {
    const raw = window.sessionStorage.getItem(PRODUCT_DRAFT_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" ? parsed : null;
  } catch {
    return null;
  }
}

function saveProductDraft(draft) {
  try {
    if (!draft) window.sessionStorage.removeItem(PRODUCT_DRAFT_KEY);
    else window.sessionStorage.setItem(PRODUCT_DRAFT_KEY, JSON.stringify(draft));
  } catch {
    // Ignore storage quota / private mode failures
  }
}

function loadSavedCart() {
  try {
    const raw = window.localStorage.getItem(CART_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.filter((x) => x?.listing?.id && x.quantity > 0) : [];
  } catch {
    return [];
  }
}

function saveCart(cart) {
  try {
    window.localStorage.setItem(CART_STORAGE_KEY, JSON.stringify(cart));
  } catch {
    // Ignore storage quota / private mode failures
  }
}

const state = {
  route: "home", // "home" | "portal"
  user: null,
  authReady: false,
  userAccount: null,
  adminDoc: null,
  staffDoc: null,
  adminAccess: null, // { isSuperAdmin: boolean, duties: string[] } | null
  buyerProfile: null,
  buyerOrders: [],
  buyerNotifications: [],
  buyerComplaints: [],
  buyerAllocations: [],
  buyerClaims: [],
  farmerProfile: null,
  farmerSubmissions: [],
  farmerCatalogListings: [],
  farmerAllocations: [],
  adminCatalog: [],
  adminBatches: [],
  adminFarmers: [],
  adminBuyers: [],
  adminSubmissions: [],
  adminOrders: [],
  adminAllocations: [],
  adminClaims: [],
  adminComplaints: [],
  adminReceipts: [],
  adminStaff: [],
  adminUserAccounts: [],
  adminTickets: [],
  platformConfig: null,
  integrationConfigs: {},
  syncErrors: {},
  lastSyncMillis: 0,
  productDraft: loadProductDraft(),
  farmerProduceDraft: null,
  farmerDirectDraft: null,
  farmerNotifications: [],
  pickupOutlets: [],
  editingOutlet: null,
  reviews: [],
  checkoutCounty: "",
  orderBot: { messages: [], matched: [], county: "Nairobi", quote: null },
  guidesBot: { messages: [] },
  favorites: new Set(),
  publicCatalog: [],
  catalogLoadedFromServer: false,
  serverHasAnyCatalog: false,
  paymentConfig: null,
  cart: loadSavedCart(),
  filters: {
    query: "",
    category: "ALL",
    sort: "FEATURED",
    maxPrice: 0,
    onlyFavorites: false,
  },
  modal: null, // { type, ... }
  authMode: "signin",
  authRole: "BUYER",
  buyerTab: "orders",
  farmerTab: "profile",
  adminTab: "overview",
  analyticsRange: "ALL",
  adminFarmerFilter: "ALL",
  busy: false,
};

let userUnsubs = [];
let adminUnsubs = [];
let activeAdminKey = "";
let pendingRender = false;
let focusFlushTimer = null;

function isFormInputFocused() {
  const active = document.activeElement;
  if (!active || active === document.body) return false;
  const tag = active.tagName;
  if (tag !== "INPUT" && tag !== "TEXTAREA" && tag !== "SELECT") return false;
  if (active.id === "catalog-search") return false;
  return Boolean(active.closest("#app-main") || active.closest("#modal-root"));
}

function scheduleBackgroundRender() {
  if (isFormInputFocused()) {
    pendingRender = true;
    return;
  }
  pendingRender = false;
  render();
}

function clearUnsubs(list) {
  while (list.length) {
    const fn = list.pop();
    try {
      fn?.();
    } catch {
      // Ignore cleanup errors
    }
  }
}

function computeAdminAccess() {
  const user = state.user;
  if (!user) return null;
  if (isVerifiedBootstrapAdmin(user) || Boolean(state.adminDoc)) {
    return { isSuperAdmin: true, duties: [] };
  }
  if (state.staffDoc && state.staffDoc.active !== false) {
    const duties = Array.isArray(state.staffDoc.duties) ? state.staffDoc.duties : [];
    if (duties.length > 0) return { isSuperAdmin: false, duties };
  }
  return null;
}

function markSyncOk(key) {
  if (state.syncErrors[key]) delete state.syncErrors[key];
  state.lastSyncMillis = Date.now();
}

function markSyncError(key, err) {
  state.syncErrors[key] = err?.code || err?.message || "Sync interrupted";
  if (state.route === "portal") scheduleBackgroundRender();
}

function refreshAdminSubscriptions() {
  state.adminAccess = computeAdminAccess();
  const key = state.adminAccess
    ? `${state.user?.uid}|${Boolean(state.user?.emailVerified)}|${state.adminAccess.isSuperAdmin}|${state.adminAccess.duties.join(",")}`
    : "";
  if (key === activeAdminKey) return;
  activeAdminKey = key;
  clearUnsubs(adminUnsubs);
  state.adminCatalog = [];
  state.adminBatches = [];
  state.adminFarmers = [];
  state.adminBuyers = [];
  state.adminSubmissions = [];
  state.adminOrders = [];
  state.adminAllocations = [];
  state.adminClaims = [];
  state.adminComplaints = [];
  state.adminReceipts = [];
  state.adminStaff = [];
  state.adminUserAccounts = [];
  state.adminTickets = [];
  state.integrationConfigs = {};
  state.syncErrors = {};

  if (!state.adminAccess) return;
  const isCeo = state.adminAccess.isSuperAdmin;
  const duties = new Set(state.adminAccess.duties || []);

  if (isCeo || duties.has("STOCK_AND_PRICING")) {
    adminUnsubs.push(
      subscribeAllCatalogForAdmin(
        (items) => {
          state.adminCatalog = items;
          markSyncOk("catalog");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        (err) => markSyncError("catalog", err)
      )
    );
  }
  if (isCeo || duties.has("STOCK_AND_PRICING") || duties.has("ORDERS_AND_DISPATCH") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.ADMIN_BATCHES,
        (items) => {
          state.adminBatches = items;
          markSyncOk("batches");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("batches", err)
      )
    );
  }
  if (isCeo || duties.has("FARMER_VERIFICATION")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.FARMER_PROFILES,
        (items) => {
          state.adminFarmers = items;
          markSyncOk("farmers");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("farmers", err)
      )
    );
  }
  if (isCeo || duties.has("PAYMENTS_AND_BILLING") || duties.has("ORDERS_AND_DISPATCH") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.BUYER_PROFILES,
        (items) => {
          state.adminBuyers = items;
          markSyncOk("buyers");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("buyers", err)
      )
    );
  }
  if (isCeo || duties.has("STOCK_AND_PRICING") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.FARMER_SUBMISSIONS,
        (items) => {
          state.adminSubmissions = items;
          markSyncOk("submissions");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("submissions", err)
      )
    );
  }
  if (isCeo || duties.has("ORDERS_AND_DISPATCH") || duties.has("PAYMENTS_AND_BILLING") || duties.has("STOCK_AND_PRICING") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.BUYER_ORDERS,
        (items) => {
          state.adminOrders = items;
          markSyncOk("orders");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("orders", err)
      )
    );
  }
  if (isCeo || duties.has("ORDERS_AND_DISPATCH") || duties.has("PAYMENTS_AND_BILLING") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.FARMER_ORDER_ALLOCATIONS,
        (items) => {
          state.adminAllocations = items;
          markSyncOk("allocations");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("allocations", err)
      ),
      subscribeCollection(
        COLLECTIONS.PAYMENT_CLAIMS,
        (items) => {
          state.adminClaims = items;
          markSyncOk("claims");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("claims", err)
      )
    );
  }
  if (isCeo || duties.has("ORDERS_AND_DISPATCH")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.BUYER_COMPLAINTS,
        (items) => {
          state.adminComplaints = items;
          markSyncOk("complaints");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("complaints", err)
      )
    );
  }
  if (isCeo || duties.has("PAYMENTS_AND_BILLING") || duties.has("ANALYTICS_AND_REPORTS")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.PAYMENT_RECEIPTS,
        (items) => {
          state.adminReceipts = items;
          markSyncOk("receipts");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("receipts", err)
      )
    );
  }
  if (isCeo || duties.has("SUPPORT_AND_EXTENSION")) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.SUPPORT_TICKETS,
        (items) => {
          state.adminTickets = items;
          markSyncOk("tickets");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("tickets", err)
      )
    );
  }
  if (isCeo) {
    adminUnsubs.push(
      subscribeCollection(
        COLLECTIONS.STAFF_MEMBERS,
        (items) => {
          state.adminStaff = items;
          markSyncOk("staff");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("staff", err)
      ),
      subscribeCollection(
        COLLECTIONS.USER_ACCOUNTS,
        (items) => {
          state.adminUserAccounts = items;
          markSyncOk("users");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("users", err)
      ),
      subscribeDoc(
        COLLECTIONS.PLATFORM_CONFIG,
        "global",
        (d) => {
          state.platformConfig = d;
          markSyncOk("platform_config");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        (err) => markSyncError("platform_config", err)
      ),
      subscribeCollection(
        COLLECTIONS.INTEGRATION_CONFIGS,
        (items) => {
          const map = {};
          for (const item of items) {
            map[item.integrationId || item.id] = item;
          }
          state.integrationConfigs = map;
          markSyncOk("integration_configs");
          if (state.route === "portal") scheduleBackgroundRender();
        },
        null,
        null,
        (err) => markSyncError("integration_configs", err)
      )
    );
  }

  const allowed = getAllowedAdminTabs(state.adminAccess);
  if (allowed.length && !allowed.includes(state.adminTab)) {
    state.adminTab = allowed[0];
  }
}

function attachUserSubscriptions(user) {
  clearUnsubs(userUnsubs);
  clearUnsubs(adminUnsubs);
  activeAdminKey = "";
  state.userAccount = null;
  state.adminDoc = null;
  state.staffDoc = null;
  state.adminAccess = null;
  state.buyerProfile = null;
  state.buyerOrders = [];
  state.buyerNotifications = [];
  state.buyerComplaints = [];
  state.buyerAllocations = [];
  state.buyerClaims = [];
  state.farmerProfile = null;
  state.farmerSubmissions = [];
  state.farmerCatalogListings = [];
  state.farmerAllocations = [];
  state.integrationConfigs = {};
  state.favorites = new Set();

  if (!user) return;

  userUnsubs.push(
    subscribeDoc(COLLECTIONS.USER_ACCOUNTS, user.uid, (d) => {
      state.userAccount = d;
      scheduleBackgroundRender();
    }),
    subscribeDoc(COLLECTIONS.ADMINS, user.uid, (d) => {
      state.adminDoc = d;
      refreshAdminSubscriptions();
      scheduleBackgroundRender();
    }),
    subscribeDoc(COLLECTIONS.STAFF_MEMBERS, user.uid, (d) => {
      state.staffDoc = d;
      refreshAdminSubscriptions();
      scheduleBackgroundRender();
    }),
    subscribeDoc(COLLECTIONS.BUYER_PROFILES, user.uid, (d) => {
      state.buyerProfile = d;
      scheduleBackgroundRender();
    }),
    subscribeDoc(COLLECTIONS.BUYER_FAVORITES, user.uid, (d) => {
      const ids = Array.isArray(d?.listingIds) ? d.listingIds : [];
      state.favorites = new Set(ids);
      scheduleBackgroundRender();
    }),
    subscribeCollection(COLLECTIONS.BUYER_ORDERS, (items) => {
      state.buyerOrders = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "buyerUid", user.uid),
    subscribeCollection(COLLECTIONS.BUYER_NOTIFICATIONS, (items) => {
      state.buyerNotifications = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "buyerUid", user.uid),
    subscribeCollection(COLLECTIONS.BUYER_COMPLAINTS, (items) => {
      state.buyerComplaints = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "buyerUid", user.uid),
    subscribeDoc(COLLECTIONS.FARMER_PROFILES, user.uid, (d) => {
      state.farmerProfile = d;
      scheduleBackgroundRender();
    }),
    subscribeCollection(COLLECTIONS.FARMER_SUBMISSIONS, (items) => {
      state.farmerSubmissions = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "farmerUid", user.uid),
    subscribeCollection(COLLECTIONS.PUBLIC_CATALOG, (items) => {
      state.farmerCatalogListings = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "farmerUid", user.uid),
    subscribeCollection(COLLECTIONS.FARMER_ORDER_ALLOCATIONS, (items) => {
      state.farmerAllocations = items;
      if (state.route === "portal") scheduleBackgroundRender();
    }, "farmerUid", user.uid),
    subscribeCollection(COLLECTIONS.FARMER_ORDER_ALLOCATIONS, (items) => {
      state.buyerAllocations = items;
      if (state.route === "portal" || state.modal?.type === "buyer-order-detail") scheduleBackgroundRender();
    }, "buyerUid", user.uid),
    subscribeCollection(COLLECTIONS.PAYMENT_CLAIMS, (items) => {
      state.buyerClaims = items;
      if (state.route === "portal" || state.modal?.type === "buyer-order-detail") scheduleBackgroundRender();
    }, "buyerUid", user.uid),
    subscribeFarmerNotifications(user.uid, (items) => {
      state.farmerNotifications = items;
      if (state.route === "portal") scheduleBackgroundRender();
    })
  );

  refreshAdminSubscriptions();
}

function isPasswordUserUnverified(user) {
  if (!user) return false;
  const usesPassword = (user.providerData || []).some((p) => p?.providerId === "password");
  return usesPassword && !user.emailVerified;
}

function renderCustomActionModal(modal) {
  if (modal.type === "confirm-delete") {
    return `
      <div class="modal-backdrop" data-action="close-modal-backdrop">
        <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Delete Product" style="max-width: 440px;">
          <div class="modal-header">
            <h3>Delete Product?</h3>
            <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
          </div>
          <p class="muted">Remove <strong>${escapeHtml(modal.name)}</strong> from the live marketplace catalog and cost sheet?</p>
          <div class="row">
            <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
            <button type="button" class="btn btn-danger" data-action="confirm-delete-product" data-id="${escapeHtml(modal.id)}" style="flex: 1;">Delete</button>
          </div>
        </div>
      </div>
    `;
  }
  if (modal.type === "reason-prompt") {
    return `
      <div class="modal-backdrop" data-action="close-modal-backdrop">
        <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="${escapeHtml(modal.title)}" style="max-width: 460px;">
          <div class="modal-header">
            <h3>${escapeHtml(modal.title)}</h3>
            <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
          </div>
          <form id="reason-prompt-form" class="stack" novalidate>
            <div class="field">
              <label for="rp-reason">Reason</label>
              <textarea id="rp-reason" name="reason" class="textarea" placeholder="${escapeHtml(modal.placeholder || "Enter a clear reason…")}" required></textarea>
            </div>
            <div class="row">
              <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
              <button type="submit" class="btn btn-danger" style="flex: 1;">Confirm Reject</button>
            </div>
          </form>
        </div>
      </div>
    `;
  }
  if (modal.type === "accept-sub") {
    const sub = modal.sub;
    return `
      <div class="modal-backdrop" data-action="close-modal-backdrop">
        <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Accept Submission" style="max-width: 460px;">
          <div class="modal-header">
            <h3>Accept &amp; Price Harvest</h3>
            <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
          </div>
          <p class="muted small"><strong>${escapeHtml(sub.productType)}</strong> from ${escapeHtml(sub.farmerName || "farmer")}</p>
          <form id="accept-sub-form" class="stack" data-id="${escapeHtml(sub.id)}" novalidate>
            <div class="form-grid">
              <div class="field">
                <label for="as-qty">Accepted Qty (${escapeHtml(sub.unit)})</label>
                <input id="as-qty" name="qty" type="number" step="0.01" min="0.1" class="input" value="${escapeHtml(sub.submittedQuantity)}" required />
              </div>
              <div class="field">
                <label for="as-price">Agreed Price / ${escapeHtml(sub.unit)} (KSh)</label>
                <input id="as-price" name="price" type="number" step="0.01" min="1" class="input" value="${escapeHtml(sub.askingPriceKsh)}" required />
              </div>
            </div>
            <div class="row">
              <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
              <button type="submit" class="btn btn-primary" style="flex: 1;">Accept Harvest</button>
            </div>
          </form>
        </div>
      </div>
    `;
  }
  if (modal.type === "payout-sub") {
    const sub = modal.sub;
    const remaining = Math.max(0, Number(sub.owedAmountKsh || 0) - Number(sub.paidAmountKsh || 0));
    return `
      <div class="modal-backdrop" data-action="close-modal-backdrop">
        <div class="modal-sheet" role="dialog" aria-modal="true" aria-label="Record Farmer Payout" style="max-width: 460px;">
          <div class="modal-header">
            <h3>Record Farmer Payout</h3>
            <button type="button" class="modal-close" data-action="close-modal" aria-label="Close">×</button>
          </div>
          <p class="muted small">Remaining owed to <strong>${escapeHtml(sub.farmerName || "farmer")}</strong>: KSh ${formatKsh(remaining)}</p>
          <form id="payout-sub-form" class="stack" data-id="${escapeHtml(sub.id)}" novalidate>
            <div class="field">
              <label for="ps-amount">Amount Paid (KSh)</label>
              <input id="ps-amount" name="amount" type="number" step="0.01" min="1" max="${remaining}" class="input" value="${escapeHtml(remaining)}" required />
            </div>
            <div class="field">
              <label for="ps-ref">Payment Reference (e.g. M-Pesa Code)</label>
              <input id="ps-ref" name="reference" class="input" placeholder="e.g. SDE49K2P1Q" required />
            </div>
            <div class="row">
              <button type="button" class="btn btn-outline" data-action="close-modal" style="flex: 1;">Cancel</button>
              <button type="submit" class="btn btn-gold" style="flex: 1;">Save Payout</button>
            </div>
          </form>
        </div>
      </div>
    `;
  }
  return "";
}

function renderHeaderAndNav() {
  const headerActions = document.getElementById("header-actions");
  const bottomNav = document.getElementById("bottom-nav");
  const cartCount = state.cart.reduce((sum, l) => sum + Number(l.quantity || 0), 0);
  const unread = state.buyerNotifications.filter((n) => !n.read).length;

  if (headerActions) {
    headerActions.innerHTML = `
      <button type="button" class="btn btn-outline btn-sm" data-action="open-cart" aria-label="Open cart">
        Cart${cartCount > 0 ? ` (${cartCount})` : ""}
      </button>
      ${
        state.user
          ? `<button type="button" class="btn btn-primary btn-sm" data-action="nav-portal">
              ${state.adminAccess ? "Admin" : state.userAccount?.role === "FARMER" ? "Farmer" : "Account"}${unread && !state.adminAccess ? ` (${unread})` : ""}
            </button>`
          : `<button type="button" class="btn btn-primary btn-sm" data-action="open-auth" data-mode="signin">Sign In</button>`
      }
    `;
  }

  if (bottomNav) {
    bottomNav.innerHTML = `
      <button type="button" class="nav-item ${state.route === "home" ? "is-active" : ""}" data-nav="home">
        <span style="font-size: 1.15rem;" aria-hidden="true">⌂</span>
        <span>Market</span>
      </button>
      <button type="button" class="nav-item" data-action="open-cart" aria-label="Cart with ${cartCount} items">
        <span style="font-size: 1.15rem;" aria-hidden="true">🛒</span>
        <span>Cart</span>
        ${cartCount > 0 ? `<span class="cart-badge">${cartCount > 99 ? "99+" : cartCount}</span>` : ""}
      </button>
      <button type="button" class="nav-item ${state.route === "portal" ? "is-active" : ""}" data-action="${state.user ? "nav-portal" : "open-auth"}" data-mode="signin">
        <span style="font-size: 1.15rem;" aria-hidden="true">◉</span>
        <span>${state.user ? (state.adminAccess ? "Admin" : state.userAccount?.role === "FARMER" ? "Farmer" : "Portal") : "Sign In"}</span>
      </button>
    `;
  }
}

function render() {
  renderHeaderAndNav();

  const main = document.getElementById("app-main");
  const modalRoot = document.getElementById("modal-root");
  if (!main || !modalRoot) return;

  // Preserve search focus & cursor if user is typing in #catalog-search
  const activeEl = document.activeElement;
  const searchFocused = activeEl?.id === "catalog-search";
  const searchPos = searchFocused ? activeEl.selectionStart : null;

  if (state.route === "guides") {
    main.innerHTML = renderGuidesViewHtml(state);
  } else if (state.route === "portal" && state.user) {
    if (isPasswordUserUnverified(state.user)) {
      main.innerHTML = renderVerifyEmailView(state.user);
    } else if (state.adminAccess) {
      main.innerHTML = renderAdminPortal(state);
    } else if (!state.userAccount) {
      main.innerHTML = renderRoleSelectionView(state.user);
    } else if (state.userAccount.role === "FARMER") {
      main.innerHTML = renderFarmerPortal(state);
    } else {
      main.innerHTML = renderBuyerPortal(state);
    }
  } else {
    state.route = "home";
    main.innerHTML = renderHomeView(state);
  }

  if (searchFocused) {
    const nextSearch = document.getElementById("catalog-search");
    if (nextSearch) {
      nextSearch.focus();
      if (searchPos !== null) {
        try {
          nextSearch.setSelectionRange(searchPos, searchPos);
        } catch {
          // Ignore on input types without selectionRange
        }
      }
    }
  }

  if (!state.modal) {
    modalRoot.innerHTML = "";
  } else if (state.modal.type === "product") {
    const p = findProductById(state.modal.id);
    modalRoot.innerHTML = p ? renderProductModalHtml(p, state) : "";
  } else if (state.modal.type === "cart") {
    modalRoot.innerHTML = renderCartModalHtml(state);
  } else if (state.modal.type === "auth") {
    modalRoot.innerHTML = renderAuthModalHtml(state);
  } else if (state.modal.type === "order-bot") {
    modalRoot.innerHTML = renderOrderBotModalHtml(state);
  } else if (state.modal.type === "buyer-order-detail") {
    const ord = state.buyerOrders.find((o) => o.orderId === state.modal.orderId || o.id === state.modal.orderId);
    modalRoot.innerHTML = ord ? renderBuyerOrderDetailModalHtml(ord, state) : "";
  } else if (state.modal.type === "admin-order-detail") {
    const ord = state.adminOrders.find((o) => o.id === state.modal.id || o.orderId === state.modal.id);
    modalRoot.innerHTML = ord ? renderAdminOrderDetailModalHtml(ord, state) : "";
  } else if (state.modal.type === "farmer-payout-modal") {
    const alloc = state.adminAllocations.find((a) => a.id === state.modal.id);
    modalRoot.innerHTML = alloc ? renderFarmerPayoutModalHtml(alloc, state) : "";
  } else if (state.modal.type === "rate-item") {
    modalRoot.innerHTML = renderRateItemModalHtml(state.modal, state);
  } else if (state.modal.type === "product-editor") {
    const existing = state.modal.id ? state.adminCatalog.find((p) => p.id === state.modal.id) : null;
    const costSheet = existing ? state.adminBatches.find((b) => b.id === existing.id) : null;
    modalRoot.innerHTML = renderProductEditorModalHtml(existing, costSheet, state.busy, state.productDraft);
  } else {
    modalRoot.innerHTML = renderCustomActionModal(state.modal);
  }
}

function findProductById(id) {
  return (
    state.publicCatalog.find((p) => p.id === id) ||
    state.adminCatalog.find((p) => p.id === id) ||
    null
  );
}

function addToCart(product, qty = 1) {
  if (!product) return;
  const addQty = Math.max(1, Math.round(Number(qty || 1)));
  const maxStock = Math.max(1, Math.floor(Number(product.availableQuantity || 999)));
  const idx = state.cart.findIndex((x) => x.listing.id === product.id);
  if (idx >= 0) {
    state.cart[idx].quantity = Math.min(maxStock, state.cart[idx].quantity + addQty);
    state.cart[idx].listing = product;
  } else {
    state.cart.push({ listing: product, quantity: Math.min(maxStock, addQty) });
  }
  saveCart(state.cart);
  showSuccess(`Added ${product.name} to cart.`);
  render();
}

function readProductEditorFormValues(form) {
  const fd = new FormData(form);
  const existingListingId = form.dataset.existingId || "";
  const prevImg =
    state.productDraft && String(state.productDraft.existingListingId || "") === existingListingId
      ? state.productDraft.imageDataUrl || ""
      : "";
  return {
    existingListingId,
    name: String(fd.get("name") || ""),
    category: String(fd.get("category") || "VEGETABLES"),
    grade: String(fd.get("grade") || "A"),
    unit: String(fd.get("unit") || "kg"),
    stockQuantity: String(fd.get("stockQuantity") ?? ""),
    buyingUnitCost: String(fd.get("buyingUnitCost") ?? ""),
    shortDescription: String(fd.get("shortDescription") || ""),
    transportKsh: String(fd.get("transportKsh") ?? "0"),
    labourKsh: String(fd.get("labourKsh") ?? "0"),
    packagingKsh: String(fd.get("packagingKsh") ?? "0"),
    storageKsh: String(fd.get("storageKsh") ?? "0"),
    paymentChargesKsh: String(fd.get("paymentChargesKsh") ?? "0"),
    otherKsh: String(fd.get("otherKsh") ?? "0"),
    otherDescription: String(fd.get("otherDescription") || ""),
    spoilagePercent: String(fd.get("spoilagePercent") ?? "5"),
    targetMarginPercent: String(fd.get("targetMarginPercent") ?? "20"),
    finalSellingPriceKsh: String(fd.get("finalSellingPriceKsh") ?? ""),
    active: form.querySelector("#pe-active")?.checked ?? true,
    imageDataUrl: prevImg,
  };
}

function readFarmerProduceFormValues(form) {
  const fd = new FormData(form);
  return {
    productType: String(fd.get("productType") || ""),
    category: String(fd.get("category") || "VEGETABLES"),
    grade: String(fd.get("grade") || "A"),
    unit: String(fd.get("unit") || "kg"),
    quantity: String(fd.get("quantity") || ""),
    askingPriceKsh: String(fd.get("askingPriceKsh") || ""),
    county: String(fd.get("county") || "Kiambu"),
    harvestDateIso: String(fd.get("harvestDateIso") || ""),
    imageDataUrl: state.farmerProduceDraft?.imageDataUrl || "",
  };
}

function readFarmerDirectFormValues(form) {
  const fd = new FormData(form);
  const scope = String(fd.get("deliveryScope") || "COUNTRYWIDE");
  return {
    existingListingId: form.dataset.editingId || state.farmerDirectDraft?.existingListingId || "",
    initialQuantity: form.dataset.initialQty || state.farmerDirectDraft?.initialQuantity || "",
    name: String(fd.get("name") || ""),
    category: String(fd.get("category") || "VEGETABLES"),
    grade: String(fd.get("grade") || "A"),
    unit: String(fd.get("unit") || "90 kg bag"),
    availableQuantity: String(fd.get("availableQuantity") || ""),
    priceKsh: String(fd.get("priceKsh") || ""),
    shortDescription: String(fd.get("shortDescription") || ""),
    deliveryScope: scope,
    deliveryDestinations: String(fd.get("deliveryDestinations") || ""),
    pickupOutletId: String(fd.get("pickupOutletId") || ""),
    farmerCoversDelivery: scope !== "PICKUP_ONLY",
    imageDataUrl: state.farmerDirectDraft?.imageDataUrl || "",
  };
}

async function runWithBusy(task) {
  if (state.busy) return;
  state.busy = true;
  pendingRender = false;
  render();
  let timeoutId = null;
  try {
    const timeoutPromise = new Promise((_, reject) => {
      timeoutId = setTimeout(() => {
        reject(new Error("Server is taking longer than expected. Your entered details are saved — please try again."));
      }, 25000);
    });
    await Promise.race([Promise.resolve().then(task), timeoutPromise]);
  } catch (err) {
    showError(err?.code || err?.message || "Something went wrong. Please try again.");
  } finally {
    if (timeoutId !== null) clearTimeout(timeoutId);
    state.busy = false;
    pendingRender = false;
    render();
  }
}

// ---------------- EVENT DELEGATION ----------------

document.addEventListener("click", async (e) => {
  const navBtn = e.target.closest("[data-nav]");
  if (navBtn) {
    const dest = navBtn.dataset.nav;
    state.route = dest === "portal" && state.user ? "portal" : "home";
    window.scrollTo({ top: 0, behavior: "smooth" });
    render();
    return;
  }

  const el = e.target.closest("[data-action]");
  if (!el) return;
  const action = el.dataset.action;

  if (action === "close-modal-backdrop") {
    if (e.target === el) {
      state.modal = null;
      render();
    }
    return;
  }
  if (action === "close-modal") {
    state.modal = null;
    render();
    return;
  }
  if (action === "scroll-catalog") {
    document.getElementById("catalog-section")?.scrollIntoView({ behavior: "smooth" });
    return;
  }
  if (action === "open-cart") {
    state.modal = { type: "cart" };
    render();
    return;
  }
  if (action === "open-auth") {
    state.authMode = el.dataset.mode === "signup" ? "signup" : "signin";
    state.modal = { type: "auth" };
    render();
    return;
  }
  if (action === "set-auth-mode") {
    state.authMode = el.dataset.mode === "signup" ? "signup" : "signin";
    render();
    return;
  }
  if (action === "set-auth-role") {
    state.authRole = el.dataset.role === "FARMER" ? "FARMER" : "BUYER";
    render();
    return;
  }
  if (action === "nav-portal") {
    if (!state.user) {
      state.modal = { type: "auth" };
    } else {
      state.route = "portal";
      state.modal = null;
      window.scrollTo({ top: 0, behavior: "smooth" });
    }
    render();
    return;
  }
  if (action === "set-category") {
    state.filters.category = el.dataset.category || "ALL";
    render();
    return;
  }
  if (action === "toggle-only-favs") {
    if (!state.user) {
      state.authMode = "signin";
      state.modal = { type: "auth" };
      showError("Sign in to view saved favourites.");
    } else {
      state.filters.onlyFavorites = !state.filters.onlyFavorites;
    }
    render();
    return;
  }
  if (action === "clear-filters") {
    state.filters = { query: "", category: "ALL", sort: "FEATURED", maxPrice: 0, onlyFavorites: false };
    render();
    return;
  }
  if (action === "open-product") {
    state.modal = { type: "product", id: el.dataset.id };
    render();
    return;
  }
  if (action === "quick-add") {
    addToCart(findProductById(el.dataset.id), 1);
    return;
  }
  if (action === "order-now") {
    const prod = findProductById(el.dataset.id);
    if (prod) {
      addToCart(prod, 1);
      state.checkoutCounty = state.checkoutCounty || state.buyerProfile?.county || "Nairobi";
      state.modal = { type: "cart" };
      render();
    }
    return;
  }
  if (action === "open-order-bot") {
    state.orderBot = state.orderBot || { messages: [], matched: [], county: state.buyerProfile?.county || "Nairobi", quote: null };
    state.modal = { type: "order-bot" };
    render();
    return;
  }
  if (action === "bot-send-to-cart") {
    const matched = state.orderBot?.matched || [];
    if (!matched.length) return;
    for (const m of matched) {
      addToCart(m.listing, m.quantity);
    }
    state.checkoutCounty = state.orderBot?.county || state.buyerProfile?.county || "Nairobi";
    state.modal = { type: "cart" };
    render();
    return;
  }
  if (action === "open-guides") {
    state.modal = null;
    state.route = "guides";
    window.scrollTo({ top: 0, behavior: "smooth" });
    render();
    return;
  }
  if (action === "open-buyer-order-detail") {
    state.modal = { type: "buyer-order-detail", orderId: el.dataset.id };
    render();
    return;
  }
  if (action === "cancel-refused-alloc") {
    const alloc = state.buyerAllocations.find((a) => a.id === el.dataset.id);
    if (!alloc) return;
    await runWithBusy(async () => {
      await cancelRefusedAllocation(alloc);
      showSuccess("Refused item removed. You can choose an alternative on the marketplace.");
    });
    return;
  }
  if (action === "print-order-invoice") {
    const ord = state.buyerOrders.find((o) => o.orderId === el.dataset.id || o.id === el.dataset.id);
    if (!ord) return;
    const allocs = state.buyerAllocations.filter((a) => a.orderId === ord.orderId && a.status !== "BUYER_CANCELLED");
    if (allocs.length && !allocs.every((a) => a.status === "ACCEPTED" || a.status === "COMPLETED")) {
      showError("Invoice unlocks once all farmers accept this order.");
      return;
    }
    const paid = Number(ord.paidAmountKsh || 0);
    const total = Number(ord.totalKsh || 0);
    const bal = Math.max(0, total - paid);
    openPrintableDocument({
      title: `Order Invoice — ${ord.orderId}`,
      docType: "BUYER INVOICE",
      docNumber: ord.orderId,
      statusLabel: String(ord.paymentStatus || "UNPAID"),
      statusTone: ord.paymentStatus === "PAID" ? "green" : "gold",
      subtitle: "Issued automatically after all farmers confirmed availability.",
      leftMeta: [
        ["Bill To", String(ord.buyerName || "Buyer")],
        ["Destination", `${ord.deliveryCounty || "Nairobi"}`],
        ["Address", String(ord.deliveryAddress || "—")],
      ],
      rightMeta: [
        ["Order ID", ord.orderId],
        ["Paybill A/C Code", String(ord.paymentAccountCode || ord.orderId)],
        ["Payment Plan", String(ord.paymentPlan || "FULL").replace(/_/g, " ")],
        ["Channel", String(ord.paymentChannel || "MPESA_PAYBILL").replace(/_/g, " ")],
      ],
      lines: (ord.items || []).map((it) => [
        `${it.quantity} ${it.unit} × ${it.name} (${it.farmName || "Hub"})`,
        `KSh ${formatKsh(it.lineTotalKsh)}`,
      ]),
      totals: [
        ["Items Subtotal", `KSh ${formatKsh(ord.itemsSubtotalKsh ?? total)}`],
        ["Platform Delivery Fee", "KSh 0"],
        ["Amount Paid", `KSh ${formatKsh(paid)}`],
        ["Balance Due", `KSh ${formatKsh(bal)}`, true],
      ],
      paymentConfig: state.paymentConfig,
      paymentAccountCode: ord.paymentAccountCode || ord.orderId,
      footerNote: "NOT AN eTIMS TAX INVOICE. Issued automatically after all farmers accepted.",
    });
    return;
  }
  if (action === "print-order-receipt") {
    const ord = state.buyerOrders.find((o) => o.orderId === el.dataset.id || o.id === el.dataset.id);
    if (!ord) return;
    const paid = Number(ord.paidAmountKsh || ord.totalKsh || 0);
    openPrintableDocument({
      title: `Official Payment Receipt — ${ord.orderId}`,
      docType: "PAYMENT RECEIPT",
      docNumber: `RCT-${ord.orderId}`,
      statusLabel: String(ord.paymentStatus || "PAID"),
      statusTone: "green",
      subtitle: "Thank you for supporting verified Kenyan farmers with AgriConnect Kenya.",
      leftMeta: [
        ["Received From", String(ord.buyerName || "Buyer")],
        ["County", String(ord.deliveryCounty || "Nairobi")],
      ],
      rightMeta: [
        ["Order Reference", ord.orderId],
        ["Paybill A/C Code", String(ord.paymentAccountCode || ord.orderId)],
        ["Payment Ref", String(ord.paymentReference || "Verified")],
      ],
      lines: (ord.items || []).map((it) => [
        `${it.quantity} ${it.unit} × ${it.name}`,
        `KSh ${formatKsh(it.lineTotalKsh)}`,
      ]),
      totals: [
        ["Order Total", `KSh ${formatKsh(ord.totalKsh)}`],
        ["Amount Received", `KSh ${formatKsh(paid)}`, true],
      ],
      paymentConfig: state.paymentConfig,
      paymentAccountCode: ord.paymentAccountCode || ord.orderId,
      footerNote: "Payment receipt tied to order. Retain for accounting and annual tax return records.",
    });
    return;
  }
  if (action === "farmer-accept-alloc") {
    const alloc = state.farmerAllocations.find((a) => a.id === el.dataset.id);
    if (!alloc) return;
    await runWithBusy(async () => {
      await respondToAllocation(alloc, true);
      showSuccess("Order accepted! Your settlement invoice is now ready to download.");
    });
    return;
  }
  if (action === "farmer-refuse-alloc") {
    const alloc = state.farmerAllocations.find((a) => a.id === el.dataset.id);
    if (!alloc) return;
    state.modal = {
      type: "reason-prompt",
      title: `Refuse Order ${alloc.orderId}`,
      kind: "refuse-alloc",
      targetId: alloc.id,
      placeholder: "Tell the buyer why (e.g. out of stock or harvest delayed)…",
    };
    render();
    return;
  }
  if (action === "print-farmer-invoice") {
    const alloc = state.farmerAllocations.find((a) => a.id === el.dataset.id);
    if (!alloc) return;
    openPrintableDocument({
      title: `Farmer Settlement Invoice — ${alloc.orderId}`,
      docType: "SETTLEMENT INVOICE",
      docNumber: `FRM-${alloc.orderId}`,
      statusLabel: String(alloc.payoutStatus || "UNPAID"),
      statusTone: alloc.payoutStatus === "PAID" ? "green" : "gold",
      subtitle: "Verified produce supply settlement for farmer tax & accounting records.",
      leftMeta: [
        ["Farm Name", String(alloc.farmName || "Verified Farm")],
        ["Origin County", String(alloc.originCounty || "—")],
      ],
      rightMeta: [
        ["Order Reference", alloc.orderId],
        ["Destination County", String(alloc.deliveryCounty || "—")],
        ["Delivery", alloc.farmerCoversDelivery ? "Farmer delivers" : "Farm pickup"],
      ],
      lines: (alloc.items || []).map((it) => [
        `${it.quantity} ${it.unit} × ${it.name}`,
        `KSh ${formatKsh(it.lineTotalKsh)}`,
      ]),
      commissionBox: [
        ["Gross Produce Value", `KSh ${formatKsh(alloc.grossAmountKsh)}`],
        [`Platform Commission (${alloc.commissionRatePercent || 5}%)`, `- KSh ${formatKsh(alloc.commissionAmountKsh)}`],
        ["Net Payable to Farmer", `KSh ${formatKsh(alloc.netFarmerPayoutKsh)}`, true],
      ],
      footerNote: "Privacy notice: Buyer phone, email, and address are withheld. Keep this invoice for filing your own tax returns.",
    });
    return;
  }
  if (action === "toggle-fav") {
    e.stopPropagation();
    if (!state.user) {
      state.authMode = "signin";
      state.modal = { type: "auth" };
      showError("Sign in to save favourites.");
      render();
      return;
    }
    const listingId = el.dataset.id;
    try {
      state.favorites = await toggleFavoriteItem(state.user.uid, listingId, state.favorites);
      showSuccess(state.favorites.has(listingId) ? "Saved to favourites." : "Removed from favourites.");
      render();
    } catch (err) {
      showError(err?.message || "Could not update favourites.");
    }
    return;
  }
  if (action === "cart-inc") {
    const line = state.cart.find((x) => x.listing.id === el.dataset.id);
    if (line) {
      line.quantity += 1;
      saveCart(state.cart);
      render();
    }
    return;
  }
  if (action === "cart-dec") {
    const idx = state.cart.findIndex((x) => x.listing.id === el.dataset.id);
    if (idx >= 0) {
      if (state.cart[idx].quantity > 1) state.cart[idx].quantity -= 1;
      else state.cart.splice(idx, 1);
      saveCart(state.cart);
      render();
    }
    return;
  }
  if (action === "cart-remove") {
    state.cart = state.cart.filter((x) => x.listing.id !== el.dataset.id);
    saveCart(state.cart);
    render();
    return;
  }
  if (action === "forgot-password") {
    const email = document.getElementById("auth-email")?.value || "";
    await runWithBusy(async () => {
      await requestPasswordReset(email);
      showSuccess("Password reset link sent to your email.");
    });
    return;
  }
  if (action === "google-signin") {
    await runWithBusy(async () => {
      const user = await signInWithGoogleSafariSafe();
      if (user) {
        state.modal = null;
        state.route = "portal";
        showSuccess("Signed in with Google.");
      }
    });
    return;
  }
  if (action === "check-email-verified") {
    if (!state.user) return;
    await runWithBusy(async () => {
      await state.user.reload();
      await state.user.getIdToken(true).catch(() => {});
      state.user = auth.currentUser;
      refreshAdminSubscriptions();
      if (state.user?.emailVerified) {
        showSuccess("Email verified. Welcome to AgriConnect!");
      } else {
        showError("Email not verified yet. Open the link in your inbox first.");
      }
    });
    return;
  }
  if (action === "retry-sync") {
    activeAdminKey = "";
    state.syncErrors = {};
    if (state.user) {
      await state.user.getIdToken(true).catch(() => {});
    }
    refreshAdminSubscriptions();
    showSuccess("Refreshing live sync…");
    render();
    return;
  }
  if (action === "sign-out") {
    clearUnsubs(userUnsubs);
    clearUnsubs(adminUnsubs);
    activeAdminKey = "";
    state.busy = false;
    pendingRender = false;
    state.user = null;
    state.userAccount = null;
    state.adminDoc = null;
    state.staffDoc = null;
    state.adminAccess = null;
    state.buyerProfile = null;
    state.buyerOrders = [];
    state.buyerNotifications = [];
    state.buyerComplaints = [];
    state.buyerAllocations = [];
    state.buyerClaims = [];
    state.farmerProfile = null;
    state.farmerSubmissions = [];
    state.farmerCatalogListings = [];
    state.farmerAllocations = [];
    state.adminAllocations = [];
    state.adminClaims = [];
    state.farmerDirectDraft = null;
    state.integrationConfigs = {};
    state.favorites = new Set();
    state.route = "home";
    state.modal = null;
    render();
    await signOutCurrentUser().catch(() => {});
    showSuccess("Signed out.");
    return;
  }
  if (action === "set-buyer-tab") {
    state.buyerTab = el.dataset.tab || "orders";
    render();
    return;
  }
  if (action === "mark-alerts-read") {
    await runWithBusy(async () => {
      await markBuyerNotificationsRead(state.buyerNotifications);
      showSuccess("All alerts marked as read.");
    });
    return;
  }
  if (action === "set-farmer-tab") {
    state.farmerTab = el.dataset.tab || "profile";
    render();
    return;
  }
  if (action === "set-admin-tab") {
    const requested = el.dataset.tab || "overview";
    const allowed = getAllowedAdminTabs(state.adminAccess);
    if (!allowed.includes(requested)) return;
    state.adminTab = requested;
    window.scrollTo({ top: 0, behavior: "smooth" });
    render();
    return;
  }
  if (action === "set-analytics-range") {
    state.analyticsRange = el.dataset.range || "ALL";
    render();
    return;
  }
  if (action === "export-orders-csv") {
    const day = formatEatDateKey();
    downloadCsv(
      `agriconnect-orders-${day}.csv`,
      ["Order ID", "Buyer", "County", "Status", "Payment Status", "Total (KSh)", "Paid (KSh)", "Phone", "Method"],
      (state.adminOrders || []).map((o) => [
        o.orderId,
        o.buyerName,
        o.deliveryCounty,
        o.status,
        o.paymentStatus,
        o.totalKsh,
        o.paidAmountKsh || 0,
        o.deliveryPhoneE164,
        o.deliveryMethod,
      ])
    );
    showSuccess("Orders CSV downloaded.");
    return;
  }
  if (action === "export-catalog-csv") {
    const day = formatEatDateKey();
    const batchMap = new Map((state.adminBatches || []).map((b) => [b.id, b]));
    downloadCsv(
      `agriconnect-catalog-costs-${day}.csv`,
      ["Product", "Category", "Grade", "Unit", "Status", "Stock", "Selling Price (KSh)", "Landed Cost (KSh)", "Best Price (KSh)", "Est. Profit (KSh)"],
      (state.adminCatalog || []).map((p) => {
        const b = batchMap.get(p.id);
        return [
          p.name,
          p.category,
          p.grade,
          p.unit,
          p.active ? "LIVE" : "PAUSED",
          p.availableQuantity ?? 0,
          p.approvedPriceKsh,
          b?.landedCostPerUnitKsh ?? "",
          b?.suggestedPriceKsh ?? "",
          b?.estimatedProfitKsh ?? "",
        ];
      })
    );
    showSuccess("Stock & Costs CSV downloaded.");
    return;
  }
  if (action === "toggle-staff-active") {
    const staff = (state.adminStaff || []).find((s) => s.id === el.dataset.id);
    if (!staff) return;
    await runWithBusy(async () => {
      const next = staff.active === false;
      await toggleStaffActive(state.user.uid, staff, next);
      showSuccess(next ? "Staff access re-activated." : "Staff access paused.");
    });
    return;
  }
  if (action === "set-farmer-filter") {
    state.adminFarmerFilter = el.dataset.filter || "ALL";
    render();
    return;
  }
  if (action === "toggle-live-mode") {
    if (!state.adminAccess?.isSuperAdmin) return;
    const nextLive = el.dataset.next === "true";
    await runWithBusy(async () => {
      await setLiveMode(state.user, nextLive);
      showSuccess(nextLive ? "Platform switched to LIVE MODE." : "Platform switched to Preview Mode.");
    });
    return;
  }
  if (action === "toggle-sms-mode") {
    if (!state.adminAccess?.isSuperAdmin) return;
    const nextSms = el.dataset.next === "true";
    await runWithBusy(async () => {
      await setSmsNotificationsEnabled(state.user, nextSms);
      showSuccess(nextSms ? "SMS order notifications enabled." : "SMS disabled (Email-first mode active).");
    });
    return;
  }
  if (action === "verify-product") {
    const id = el.dataset.id;
    await runWithBusy(async () => {
      await setProductVerificationStatus(id, "VERIFIED", true);
      showSuccess(`${el.dataset.name || "Product"} verified and live.`);
    });
    return;
  }
  if (action === "suspend-product") {
    const id = el.dataset.id;
    await runWithBusy(async () => {
      await setProductVerificationStatus(id, "SUSPENDED", false);
      showSuccess(`${el.dataset.name || "Product"} suspended from marketplace.`);
    });
    return;
  }
  if (action === "unsuspend-product") {
    const id = el.dataset.id;
    await runWithBusy(async () => {
      await setProductVerificationStatus(id, "VERIFIED", true);
      showSuccess(`${el.dataset.name || "Product"} unsuspended and live.`);
    });
    return;
  }
  if (action === "confirm-claim") {
    const claim = state.adminClaims.find((c) => c.id === el.dataset.id);
    if (!claim) return;
    await runWithBusy(async () => {
      await reviewPaymentClaim(state.user.uid, claim, true, "Confirmed by finance team");
      showSuccess("Payment claim confirmed & order marked PAID.");
    });
    return;
  }
  if (action === "reject-claim") {
    const claim = state.adminClaims.find((c) => c.id === el.dataset.id);
    if (!claim) return;
    state.modal = {
      type: "reason-prompt",
      title: "Reject Payment Claim",
      kind: "reject-claim",
      targetId: claim.id,
      placeholder: "State why this payment claim could not be verified…",
    };
    render();
    return;
  }
  if (action === "mark-alloc-paid") {
    const alloc = state.adminAllocations.find((a) => a.id === el.dataset.id);
    if (!alloc) return;
    state.modal = { type: "farmer-payout-modal", id: alloc.id };
    render();
    return;
  }
  if (action === "open-admin-order-detail") {
    state.modal = { type: "admin-order-detail", id: el.dataset.id };
    render();
    return;
  }
  if (action === "open-rate-item") {
    state.modal = {
      type: "rate-item",
      orderId: el.dataset.orderId,
      listingId: el.dataset.listingId,
      listingName: el.dataset.listingName,
      rating: 5,
    };
    render();
    return;
  }
  if (action === "set-modal-rating") {
    if (state.modal?.type === "rate-item") {
      state.modal.rating = Number(el.dataset.rating || 5);
      render();
    }
    return;
  }
  if (action === "edit-farmer-listing") {
    const item = state.farmerCatalogListings.find((p) => p.id === el.dataset.id);
    if (!item) return;
    state.farmerDirectDraft = {
      existingListingId: item.id,
      initialQuantity: String(item.initialQuantity || item.availableQuantity || ""),
      name: item.name || "",
      category: item.category || "VEGETABLES",
      grade: item.grade || "A",
      unit: item.unit || "kg",
      availableQuantity: String(item.availableQuantity ?? ""),
      priceKsh: String(item.approvedPriceKsh ?? ""),
      shortDescription: item.shortDescription || "",
      deliveryScope: item.deliveryScope || "COUNTRYWIDE",
      deliveryDestinations: item.deliveryDestinations || "",
      pickupOutletId: item.pickupOutletId || "",
      imageDataUrl: item.imageDataUrl || "",
    };
    window.scrollTo({ top: 0, behavior: "smooth" });
    render();
    return;
  }
  if (action === "cancel-edit-farmer-listing") {
    state.farmerDirectDraft = null;
    render();
    return;
  }
  if (action === "delete-farmer-listing") {
    const name = el.dataset.name || "this product";
    if (!window.confirm(`Remove "${name}" from the live marketplace?`)) return;
    await runWithBusy(async () => {
      await deleteFarmerProduct(el.dataset.id);
      showSuccess(`${name} removed from the marketplace.`);
    });
    return;
  }
  if (action === "mark-farmer-notif-read") {
    await markNotificationRead(el.dataset.id);
    return;
  }
  if (action === "edit-outlet") {
    const outlet = state.pickupOutlets.find((o) => o.id === el.dataset.id);
    if (outlet) {
      state.editingOutlet = outlet;
      window.scrollTo({ top: 0, behavior: "smooth" });
      render();
    }
    return;
  }
  if (action === "cancel-edit-outlet") {
    state.editingOutlet = null;
    render();
    return;
  }
  if (action === "delete-outlet") {
    const name = el.dataset.name || "this outlet";
    if (!window.confirm(`Delete pickup outlet "${name}"?`)) return;
    await runWithBusy(async () => {
      await deletePickupOutlet(el.dataset.id);
      if (state.editingOutlet?.id === el.dataset.id) state.editingOutlet = null;
      showSuccess(`${name} deleted.`);
    });
    return;
  }
  if (action === "relabel-order") {
    const ord = state.adminOrders.find((o) => o.id === el.dataset.id);
    if (!ord) return;
    const markPaid = el.dataset.paid === "true";
    const note = window.prompt(
      markPaid ? `Optional note / reference for marking ${ord.orderId} PAID:` : `Reason for relabeling ${ord.orderId} UNPAID:`
    );
    if (note === null) return;
    await runWithBusy(async () => {
      await relabelOrderPaymentStatus(ord, markPaid, note.trim() || null, note.trim() || undefined);
      showSuccess(`Order ${ord.orderId} marked ${markPaid ? "PAID" : "UNPAID"}.`);
    });
    return;
  }
  if (action === "open-product-editor") {
    const nextId = el.dataset.id || "";
    if (!state.productDraft || String(state.productDraft.existingListingId || "") !== nextId) {
      state.productDraft = null;
      saveProductDraft(null);
    }
    state.modal = { type: "product-editor", id: nextId };
    render();
    return;
  }
  if (action === "clear-product-draft") {
    state.productDraft = null;
    saveProductDraft(null);
    render();
    return;
  }
  if (action === "clear-product-photo") {
    const form = document.getElementById("product-editor-form");
    if (form) {
      const vals = readProductEditorFormValues(form);
      vals.imageDataUrl = "";
      state.productDraft = vals;
      saveProductDraft(vals);
    } else if (state.productDraft) {
      state.productDraft.imageDataUrl = "";
      saveProductDraft(state.productDraft);
    }
    render();
    return;
  }
  if (action === "clear-farmer-photo") {
    const form = document.getElementById("farmer-produce-form");
    if (form) {
      const vals = readFarmerProduceFormValues(form);
      vals.imageDataUrl = "";
      state.farmerProduceDraft = vals;
    } else if (state.farmerProduceDraft) {
      state.farmerProduceDraft.imageDataUrl = "";
    }
    render();
    return;
  }
  if (action === "clear-direct-photo") {
    const form = document.getElementById("farmer-direct-listing-form");
    if (form) {
      const vals = readFarmerDirectFormValues(form);
      vals.imageDataUrl = "";
      state.farmerDirectDraft = vals;
    } else if (state.farmerDirectDraft) {
      state.farmerDirectDraft.imageDataUrl = "";
    }
    render();
    return;
  }
  if (action === "apply-best-price") {
    const priceInput = document.getElementById("pe-price");
    if (priceInput) {
      priceInput.value = el.dataset.price || "";
      priceInput.dispatchEvent(new Event("input", { bubbles: true }));
    }
    return;
  }
  if (action === "delete-product") {
    state.modal = { type: "confirm-delete", id: el.dataset.id, name: el.dataset.name || "this product" };
    render();
    return;
  }
  if (action === "confirm-delete-product") {
    const id = el.dataset.id;
    await runWithBusy(async () => {
      await deleteManagedProduct(id);
      state.modal = null;
      showSuccess("Product deleted from live catalog.");
    });
    return;
  }
  if (action === "approve-farmer") {
    const id = el.dataset.id;
    await runWithBusy(async () => {
      await reviewFarmer(state.user.uid, id, "APPROVED");
      showSuccess("Farmer verified and approved.");
    });
    return;
  }
  if (action === "reject-farmer") {
    state.modal = {
      type: "reason-prompt",
      title: "Reject Farmer Application",
      kind: "farmer",
      targetId: el.dataset.id,
      placeholder: "Tell the farmer what needs correction…",
    };
    render();
    return;
  }
  if (action === "accept-sub") {
    const sub = state.adminSubmissions.find((s) => s.id === el.dataset.id);
    if (sub) {
      state.modal = { type: "accept-sub", sub };
      render();
    }
    return;
  }
  if (action === "reject-sub") {
    state.modal = {
      type: "reason-prompt",
      title: "Reject Harvest Submission",
      kind: "submission",
      targetId: el.dataset.id,
      placeholder: "Explain quality or grading issue…",
    };
    render();
    return;
  }
  if (action === "payout-sub") {
    const sub = state.adminSubmissions.find((s) => s.id === el.dataset.id);
    if (sub) {
      state.modal = { type: "payout-sub", sub };
      render();
    }
    return;
  }
});

document.addEventListener("input", (e) => {
  if (e.target.id === "catalog-search") {
    state.filters.query = e.target.value;
    render();
    return;
  }

  // Live pricing preview + automatic draft preservation inside #product-editor-form
  if (e.target.closest("#product-editor-form")) {
    const form = e.target.closest("#product-editor-form");
    const values = readProductEditorFormValues(form);
    state.productDraft = values;
    saveProductDraft(values);
    const preview = document.getElementById("pricing-preview-box");
    if (preview) {
      const b = calculateProductPricing({
        stockQty: Number(values.stockQuantity || 0),
        buyingUnitCost: Number(values.buyingUnitCost || 0),
        transport: Number(values.transportKsh || 0),
        labour: Number(values.labourKsh || 0),
        packaging: Number(values.packagingKsh || 0),
        storage: Number(values.storageKsh || 0),
        paymentCharges: Number(values.paymentChargesKsh || 0),
        other: Number(values.otherKsh || 0),
        spoilagePercent: Number(values.spoilagePercent || 0),
        targetMarginPercent: Number(values.targetMarginPercent || 20),
        overrideSellingPrice: Number(values.finalSellingPriceKsh || 0),
      });
      preview.classList.toggle("is-below-cost", Boolean(b?.isBelowCost));
      preview.innerHTML = buildPricingPreviewInnerHtml(values);
    }
  }

  if (e.target.closest("#farmer-produce-form")) {
    const form = e.target.closest("#farmer-produce-form");
    state.farmerProduceDraft = readFarmerProduceFormValues(form);
  }
  if (e.target.closest("#farmer-direct-listing-form")) {
    const form = e.target.closest("#farmer-direct-listing-form");
    state.farmerDirectDraft = readFarmerDirectFormValues(form);
  }
  if (e.target.dataset?.action === "cart-qty-input") {
    const id = e.target.dataset.id;
    const raw = Number(e.target.value);
    const line = state.cart.find((x) => x.listing.id === id);
    if (line && Number.isFinite(raw) && raw >= 1) {
      line.quantity = Math.max(1, Math.min(Math.floor(Number(line.listing.availableQuantity || 999)), raw));
      saveCart(state.cart);
    }
  }
});

document.addEventListener("change", async (e) => {
  if (e.target.id === "pe-image-input") {
    const file = e.target.files?.[0];
    if (!file) return;
    const form = document.getElementById("product-editor-form");
    if (form) {
      state.productDraft = readProductEditorFormValues(form);
      saveProductDraft(state.productDraft);
    }
    try {
      const dataUrl = await compressImageFileToDataUrl(file);
      if (isValidJpegDataUrl(dataUrl)) {
        state.productDraft = { ...(state.productDraft || {}), imageDataUrl: dataUrl };
        saveProductDraft(state.productDraft);
        showSuccess("Product picture added.");
        render();
      }
    } catch (err) {
      showError(err?.message || "Could not process that image.");
    }
    return;
  }
  if (e.target.id === "fp-image-input") {
    const file = e.target.files?.[0];
    if (!file) return;
    const form = document.getElementById("farmer-produce-form");
    if (form) state.farmerProduceDraft = readFarmerProduceFormValues(form);
    try {
      const dataUrl = await compressImageFileToDataUrl(file);
      if (isValidJpegDataUrl(dataUrl)) {
        state.farmerProduceDraft = { ...(state.farmerProduceDraft || {}), imageDataUrl: dataUrl };
        showSuccess("Harvest photo attached.");
        render();
      }
    } catch (err) {
      showError(err?.message || "Could not process that image.");
    }
    return;
  }
  if (e.target.id === "fd-image-input") {
    const file = e.target.files?.[0];
    if (!file) return;
    const form = document.getElementById("farmer-direct-listing-form");
    if (form) state.farmerDirectDraft = readFarmerDirectFormValues(form);
    try {
      const dataUrl = await compressImageFileToDataUrl(file);
      if (isValidJpegDataUrl(dataUrl)) {
        state.farmerDirectDraft = { ...(state.farmerDirectDraft || {}), imageDataUrl: dataUrl };
        showSuccess("Product photo attached.");
        render();
      }
    } catch (err) {
      showError(err?.message || "Could not process that image.");
    }
    return;
  }
  if (e.target.closest("#product-editor-form") && e.target.type !== "file") {
    const form = e.target.closest("#product-editor-form");
    state.productDraft = readProductEditorFormValues(form);
    saveProductDraft(state.productDraft);
  }
  if (e.target.closest("#farmer-produce-form") && e.target.type !== "file") {
    const form = e.target.closest("#farmer-produce-form");
    state.farmerProduceDraft = readFarmerProduceFormValues(form);
  }
  if (e.target.closest("#farmer-direct-listing-form") && e.target.type !== "file") {
    const form = e.target.closest("#farmer-direct-listing-form");
    state.farmerDirectDraft = readFarmerDirectFormValues(form);
  }
  if (e.target.dataset?.action === "cart-qty-input") {
    const id = e.target.dataset.id;
    const raw = Number(e.target.value);
    const line = state.cart.find((x) => x.listing.id === id);
    if (line) {
      line.quantity = Number.isFinite(raw) && raw >= 1
        ? Math.max(1, Math.min(Math.floor(Number(line.listing.availableQuantity || 999)), raw))
        : 1;
      saveCart(state.cart);
      render();
    }
    return;
  }
  if (e.target.dataset?.action === "checkout-county-change") {
    state.checkoutCounty = e.target.value;
    render();
    return;
  }
  if (e.target.id === "catalog-sort") {
    state.filters.sort = e.target.value;
    render();
    return;
  }
  if (e.target.id === "catalog-max-price") {
    state.filters.maxPrice = Number(e.target.value || 0);
    render();
    return;
  }
  if (e.target.dataset.action === "toggle-buyer-pad") {
    const buyerUid = e.target.dataset.id;
    const checked = e.target.checked;
    try {
      await toggleBuyerPayAfterDelivery(buyerUid, checked);
      showSuccess(checked ? "Pay After Delivery enabled." : "Pay After Delivery disabled.");
    } catch (err) {
      e.target.checked = !checked;
      showError(err?.message || "Could not update buyer permission.");
    }
  }
});

document.addEventListener("submit", async (e) => {
  const form = e.target;
  if (!(form instanceof HTMLFormElement)) return;
  e.preventDefault();

  if (form.id === "product-add-form") {
    const product = findProductById(form.dataset.productId);
    const qty = Number(new FormData(form).get("quantity") || 1);
    const isOrderNow = e.submitter?.value === "order_now";
    addToCart(product, qty);
    if (isOrderNow) {
      state.checkoutCounty = state.checkoutCounty || state.buyerProfile?.county || "Nairobi";
      state.modal = { type: "cart" };
    } else {
      state.modal = null;
    }
    render();
    return;
  }

  if (form.id === "auth-form") {
    const fd = new FormData(form);
    const mode = form.dataset.mode;
    const email = String(fd.get("email") || "");
    const password = String(fd.get("password") || "");
    await runWithBusy(async () => {
      if (mode === "signup") {
        const confirm = String(fd.get("confirmPassword") || "");
        if (password !== confirm) throw new Error("Passwords do not match.");
        const fullName = String(fd.get("fullName") || "");
        await signUpEmail({ fullName, email, password, role: state.authRole });
        state.modal = null;
        state.route = "portal";
        showSuccess("Account created! Verification link sent to your email.");
      } else {
        await signInEmail({ email, password });
        state.modal = null;
        state.route = "portal";
        showSuccess("Signed in successfully.");
      }
    });
    return;
  }

  if (form.id === "role-select-form") {
    const role = e.submitter?.value === "FARMER" ? "FARMER" : "BUYER";
    const name = String(new FormData(form).get("displayName") || "");
    await runWithBusy(async () => {
      await registerUserRole(state.user, role, name);
      showSuccess(`Account set up as ${role === "FARMER" ? "Farmer" : "Buyer"}.`);
    });
    return;
  }

  if (form.id === "checkout-form") {
    const fd = new FormData(form);
    const chequeAcct = String(fd.get("chequeAccountNumber") || "").trim();
    const chequeBankDetails = chequeAcct
      ? {
          bankName: fd.get("chequeBankName"),
          accountName: fd.get("chequeAccountName"),
          accountNumber: chequeAcct,
          branch: fd.get("chequeBranch"),
        }
      : null;
    await runWithBusy(async () => {
      const res = await placeOrderAtomic({
        user: state.user,
        buyerName: state.buyerProfile?.fullName || state.user?.displayName,
        cartItems: state.cart,
        deliveryAddress: fd.get("deliveryAddress"),
        deliveryCounty: fd.get("deliveryCounty"),
        deliveryPhone: fd.get("deliveryPhone"),
        deliveryMethod: fd.get("deliveryMethod"),
        deliveryNotes: fd.get("deliveryNotes"),
        paymentPlan: fd.get("paymentPlan"),
        paymentChannel: fd.get("paymentChannel"),
        chequeBankDetails,
        smsNotificationsEnabled: Boolean(state.platformConfig?.smsNotificationsEnabled),
      });
      const placedId = typeof res === "string" ? res : res.orderId;
      const acctCode = typeof res === "string" ? "" : res.paymentAccountCode;
      state.cart = [];
      saveCart(state.cart);
      state.modal = null;
      state.buyerTab = "orders";
      state.route = "portal";
      showSuccess(`Order ${placedId} placed!${acctCode ? ` Paybill Account Code: ${acctCode}.` : ""} Stock updated in real time.`);
    });
    return;
  }

  if (form.id === "buyer-profile-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await saveBuyerProfile(state.user, state.buyerProfile, {
        fullName: fd.get("fullName"),
        buyerType: fd.get("buyerType"),
        organizationName: fd.get("organizationName"),
        phone: fd.get("phone"),
        county: fd.get("county"),
      });
      showSuccess("Buyer profile saved.");
    });
    return;
  }

  if (form.id === "buyer-bank-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await saveBuyerCompanyBankDetails(state.user, {
        bankName: fd.get("bankName"),
        accountName: fd.get("accountName"),
        accountNumber: fd.get("accountNumber"),
        branch: fd.get("branch"),
      });
      showSuccess("Company bank details saved.");
    });
    return;
  }

  if (form.id === "order-bot-form") {
    const msg = String(new FormData(form).get("message") || "").trim();
    if (!msg) return;
    const prev = state.orderBot?.messages || [];
    const parsed = parseOrderBotInput(msg, state.publicCatalog, state.orderBot?.county || state.buyerProfile?.county || "Nairobi");
    state.orderBot = {
      messages: [...prev, { role: "user", text: msg }, { role: "bot", text: parsed.reply }],
      matched: parsed.matched || [],
      county: parsed.county || "Nairobi",
      quote: parsed.quote || null,
    };
    render();
    return;
  }

  if (form.id === "guides-bot-form") {
    const q = String(new FormData(form).get("question") || "").trim();
    if (!q) return;
    const prev = state.guidesBot?.messages || [];
    state.guidesBot = {
      messages: [...prev, { role: "user", text: q }, { role: "bot", text: answerFarmingQuestion(q) }],
    };
    render();
    return;
  }

  if (form.id === "mpesa-claim-form") {
    const fd = new FormData(form);
    const mpesaMessage = String(fd.get("mpesaMessage") || "").trim();
    if (mpesaMessage.length < 8) {
      showError("Paste the full M-Pesa confirmation message.");
      return;
    }
    await runWithBusy(async () => {
      const code = await submitPaymentClaim(state.user, {
        orderId: form.dataset.orderId,
        buyerName: state.buyerProfile?.fullName || state.user?.displayName,
        channel: "MPESA_FORWARDED_SMS",
        amountKsh: Number(form.dataset.amount || 0),
        mpesaMessage,
      });
      showSuccess(code ? `M-Pesa message logged (${code}) for verification.` : "M-Pesa message logged for team tracking.");
    });
    return;
  }

  if (form.id === "cheque-claim-form") {
    const fd = new FormData(form);
    const chequeNumber = String(fd.get("chequeNumber") || "").trim();
    if (!chequeNumber) {
      showError("Enter the cheque number.");
      return;
    }
    await runWithBusy(async () => {
      await submitPaymentClaim(state.user, {
        orderId: form.dataset.orderId,
        buyerName: state.buyerProfile?.fullName || state.user?.displayName,
        channel: "COMPANY_CHEQUE",
        amountKsh: Number(form.dataset.amount || 0),
        chequeNumber,
        bankName: fd.get("bankName"),
        bankAccountNumber: fd.get("bankAccountNumber"),
        bankBranch: fd.get("bankBranch"),
      });
      showSuccess("Company cheque details submitted for verification.");
    });
    return;
  }

  if (form.id === "buyer-complaint-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await fileBuyerComplaint(
        state.user,
        state.buyerProfile?.fullName || state.user?.displayName,
        fd.get("orderId"),
        fd.get("category"),
        fd.get("description")
      );
      showSuccess("Order issue submitted to our support team.");
    });
    return;
  }

  if (form.id === "farmer-profile-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await saveFarmerProfile(state.user, state.farmerProfile, {
        fullName: fd.get("fullName"),
        phone: fd.get("phone"),
        farmName: fd.get("farmName"),
        county: fd.get("county"),
        farmSizeAcres: fd.get("farmSizeAcres"),
        primaryProduce: fd.get("primaryProduce"),
      });
      showSuccess("Farmer profile submitted for verification.");
    });
    return;
  }

  if (form.id === "farmer-produce-form") {
    const draft = readFarmerProduceFormValues(form);
    state.farmerProduceDraft = draft;
    await runWithBusy(async () => {
      await submitFarmerProduce(state.user, state.farmerProfile?.fullName, {
        productType: draft.productType,
        category: draft.category,
        grade: draft.grade,
        unit: draft.unit,
        quantity: draft.quantity,
        askingPriceKsh: draft.askingPriceKsh,
        county: draft.county,
        harvestDateIso: draft.harvestDateIso,
        imageDataUrl: draft.imageDataUrl,
      });
      state.farmerProduceDraft = null;
      showSuccess("Harvest uploaded for team verification.");
    });
    return;
  }

  if (form.id === "product-editor-form") {
    const values = readProductEditorFormValues(form);
    // Preserve draft immediately so re-rendering during save or any error NEVER clears user input
    state.productDraft = values;
    saveProductDraft(values);
    await runWithBusy(async () => {
      await upsertManagedProduct(state.user.uid, values);
      state.productDraft = null;
      saveProductDraft(null);
      state.modal = null;
      showSuccess(values.existingListingId ? "Product updated live." : "Product published live.");
    });
    return;
  }

  if (form.id === "farmer-direct-listing-form") {
    const draft = readFarmerDirectFormValues(form);
    if (draft.deliveryScope === "PICKUP_ONLY" && draft.pickupOutletId) {
      const outlet = (state.pickupOutlets || []).find((o) => o.id === draft.pickupOutletId);
      if (outlet) {
        draft.pickupOutletName = outlet.name;
        draft.pickupOutletCounty = outlet.county;
        draft.pickupOutletAddress = outlet.address;
      }
    }
    state.farmerDirectDraft = draft;
    await runWithBusy(async () => {
      await publishFarmerProduct(state.user, state.farmerProfile, draft);
      const wasEdit = Boolean(draft.existingListingId);
      state.farmerDirectDraft = null;
      showSuccess(wasEdit ? "Listing updated live!" : "Product published live to the marketplace!");
    });
    return;
  }

  if (form.id === "farmer-payout-modal-form") {
    const alloc = state.adminAllocations.find((a) => a.id === form.dataset.allocId);
    if (!alloc) return;
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await markAllocationPayoutPaid(alloc, fd.get("payoutRef"), fd.get("payoutMethod"), fd.get("payoutNote"));
      state.modal = null;
      showSuccess(`Payout marked PAID for ${alloc.farmName}.`);
    });
    return;
  }

  if (form.id === "admin-outlet-form") {
    const fd = new FormData(form);
    const id = form.dataset.outletId || undefined;
    await runWithBusy(async () => {
      await savePickupOutlet({
        id,
        name: fd.get("name"),
        county: fd.get("county"),
        address: fd.get("address"),
        hours: fd.get("hours"),
        phone: fd.get("phone"),
        active: Boolean(form.querySelector('input[name="active"]')?.checked),
      });
      state.editingOutlet = null;
      showSuccess(id ? "Pickup outlet updated." : "Pickup outlet added live!");
    });
    return;
  }

  if (form.id === "platform-review-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await submitPlatformReview(state.user, {
        authorName: state.buyerProfile?.fullName || state.farmerProfile?.fullName || state.user?.displayName || "Member",
        authorRole: state.userAccount?.role === "FARMER" ? "FARMER" : "BUYER",
        rating: Number(fd.get("rating") || 5),
        comment: fd.get("comment"),
      });
      form.reset();
      showSuccess("Thank you! Your review is now live.");
    });
    return;
  }

  if (form.id === "rate-item-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await submitProductReview(state.user, {
        authorName: state.buyerProfile?.fullName || state.user?.displayName || "Verified Buyer",
        listingId: form.dataset.listingId,
        listingName: form.dataset.listingName,
        orderId: form.dataset.orderId,
        rating: Number(fd.get("rating") || 5),
        comment: fd.get("comment"),
      });
      state.modal = null;
      showSuccess("Product rating submitted! Thank you.");
    });
    return;
  }

  if (form.id === "reason-prompt-form" && state.modal?.type === "reason-prompt") {
    const reason = String(new FormData(form).get("reason") || "");
    const { kind, targetId } = state.modal;
    await runWithBusy(async () => {
      if (kind === "farmer") {
        await reviewFarmer(state.user.uid, targetId, "REJECTED", reason);
        showSuccess("Farmer application rejected.");
      } else if (kind === "refuse-alloc") {
        const alloc = state.farmerAllocations.find((a) => a.id === targetId);
        if (alloc) await respondToAllocation(alloc, false, reason);
        showSuccess("Order declined. Buyer has been notified to choose another option.");
      } else if (kind === "reject-claim") {
        const claim = state.adminClaims.find((c) => c.id === targetId);
        if (claim) await reviewPaymentClaim(state.user.uid, claim, false, reason);
        showSuccess("Payment claim rejected.");
      } else {
        await rejectSubmission(state.user.uid, targetId, reason);
        showSuccess("Harvest submission rejected.");
      }
      state.modal = null;
    });
    return;
  }

  if (form.id === "accept-sub-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await acceptSubmission(state.user.uid, form.dataset.id, fd.get("qty"), fd.get("price"));
      state.modal = null;
      showSuccess("Harvest accepted and payout amount calculated.");
    });
    return;
  }

  if (form.id === "payout-sub-form") {
    const fd = new FormData(form);
    const sub = state.adminSubmissions.find((s) => s.id === form.dataset.id);
    if (!sub) return;
    await runWithBusy(async () => {
      await recordFarmerPayout(sub, fd.get("amount"), fd.get("reference"));
      state.modal = null;
      showSuccess("Farmer payout recorded.");
    });
    return;
  }

  if (form.dataset.action === "update-order-form") {
    const order = state.adminOrders.find((o) => o.id === form.dataset.id);
    if (!order) return;
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await updateOrderStatus(order, fd.get("status"), fd.get("note"));
      showSuccess(`Order ${order.orderId} updated & buyer notified.`);
    });
    return;
  }

  if (form.dataset.action === "resolve-dispute-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await resolveDispute(state.user.uid, form.dataset.id, fd.get("status"), fd.get("note"));
      showSuccess("Dispute updated.");
    });
    return;
  }

  if (form.id === "staff-assign-form") {
    const fd = new FormData(form);
    const uid = String(fd.get("uid") || "");
    const acct = (state.adminUserAccounts || []).find((u) => (u.userId || u.id) === uid);
    if (!acct) {
      showError("Select a valid signed-in user account.");
      return;
    }
    const duties = fd.getAll("duties").map(String);
    await runWithBusy(async () => {
      await upsertStaffMember(
        state.user.uid,
        uid,
        acct.email,
        acct.displayName || acct.email,
        fd.get("jobTitle"),
        duties,
        true
      );
      showSuccess("Staff permissions saved.");
    });
    return;
  }

  if (form.dataset.action === "update-ticket-form") {
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await updateSupportTicket(form.dataset.id, fd.get("status"), fd.get("note"));
      showSuccess("Support ticket updated.");
    });
    return;
  }

  if (form.id === "super-admin-bank-form") {
    if (!state.adminAccess?.isSuperAdmin) return;
    const fd = new FormData(form);
    await runWithBusy(async () => {
      await saveCompanyPaymentConfig(state.user, {
        bankName: fd.get("bankName"),
        bankAccountName: fd.get("bankAccountName"),
        bankAccountNumber: fd.get("bankAccountNumber"),
        bankBranch: fd.get("bankBranch"),
        paybillNumber: fd.get("paybillNumber"),
        paybillAccountName: fd.get("paybillAccountName"),
        defaultDepositPercent: fd.get("defaultDepositPercent"),
      });
      showSuccess("Company bank & M-Pesa Paybill details saved live!");
    });
    return;
  }

  if (form.id === "vault-endpoint-form") {
    if (!state.adminAccess?.isSuperAdmin) return;
    const fd = new FormData(form);
    await runWithBusy(async () => {
      const saved = await saveVaultEndpointUrl(state.user, fd.get("vaultEndpointUrl"));
      showSuccess(saved ? "Backend vault HTTPS URL saved." : "Backend vault URL cleared.");
    });
    return;
  }

  if (form.dataset.action === "integration-config-form") {
    if (!state.adminAccess?.isSuperAdmin) return;
    const spec = BACKEND_INTEGRATIONS.find((x) => x.id === form.dataset.id);
    if (!spec) return;
    const fd = new FormData(form);
    const environment = String(fd.get("environment") || "SANDBOX");
    const provider = String(fd.get("provider") || spec.defaultProvider);
    const enabled = Boolean(form.querySelector('input[name="enabled"]')?.checked);
    const metaRef = String(fd.get("metaRef") || "").trim();
    const secrets = {};
    for (const f of spec.secretFields) {
      const raw = String(fd.get(`secret:${f.envKey}`) || "").trim();
      if (raw) secrets[f.envKey] = raw;
    }
    // Immediately wipe all password input DOM values before awaiting network calls
    form.querySelectorAll('input[type="password"]').forEach((inp) => {
      inp.value = "";
    });
    await runWithBusy(async () => {
      const res = await saveIntegrationConfigAndPushSecrets({
        user: state.user,
        vaultEndpointUrl: state.platformConfig?.vaultEndpointUrl || "",
        integration: spec,
        environment,
        provider,
        enabled,
        metadata: metaRef ? { reference: metaRef } : {},
        secrets,
      });
      showSuccess(res.message);
    });
    return;
  }
});

// Flush deferred background snapshot renders once user leaves form fields
document.addEventListener("focusout", () => {
  if (focusFlushTimer) clearTimeout(focusFlushTimer);
  focusFlushTimer = setTimeout(() => {
    if (pendingRender && !isFormInputFocused()) {
      pendingRender = false;
      render();
    }
  }, 120);
});

// Automatically refresh email verification status when returning to Safari
document.addEventListener("visibilitychange", async () => {
  if (document.visibilityState === "visible" && state.user && isPasswordUserUnverified(state.user)) {
    try {
      await state.user.reload();
      await state.user.getIdToken(true).catch(() => {});
      state.user = auth.currentUser;
      refreshAdminSubscriptions();
      scheduleBackgroundRender();
    } catch {
      // Ignore transient reload error
    }
  }
});

// ---------------- BOOTSTRAP ----------------

subscribePublicCatalog((items, err) => {
  if (err) {
    state.catalogLoadedFromServer = true;
    scheduleBackgroundRender();
    return;
  }
  state.catalogLoadedFromServer = true;
  state.serverHasAnyCatalog = items.length > 0;
  state.publicCatalog = items;
  scheduleBackgroundRender();
});

subscribePaymentConfig((cfg) => {
  state.paymentConfig = cfg;
  if (state.modal?.type === "cart" || state.modal?.type === "buyer-order-detail") scheduleBackgroundRender();
});

subscribeDoc(COLLECTIONS.PLATFORM_CONFIG, "global", (cfg) => {
  state.platformConfig = cfg;
  if (state.route === "portal" || state.modal?.type === "cart") scheduleBackgroundRender();
});

subscribePickupOutlets((items) => {
  state.pickupOutlets = items;
  if (state.route === "portal" || state.modal?.type === "cart") scheduleBackgroundRender();
});

subscribeReviews((items) => {
  state.reviews = items;
  if (state.route === "home" || state.modal?.type === "product") scheduleBackgroundRender();
});

getRedirectResult(auth)
  .then((res) => {
    if (res?.user) {
      state.route = "portal";
      showSuccess("Signed in with Google.");
    }
  })
  .catch((err) => {
    if (err?.code) showError(err.code);
  });

onAuthStateChanged(auth, (user) => {
  state.user = user;
  state.authReady = true;
  attachUserSubscriptions(user);
  render();
});

render();
