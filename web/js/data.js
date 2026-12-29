import {
  createUserWithEmailAndPassword,
  signInWithEmailAndPassword,
  signInWithPopup,
  signInWithRedirect,
  GoogleAuthProvider,
  sendPasswordResetEmail,
  sendEmailVerification,
  updateProfile,
  signOut,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js";
import {
  collection,
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  addDoc,
  query,
  where,
  onSnapshot,
  runTransaction,
  serverTimestamp,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";
import { auth, db, BOOTSTRAP_ADMIN_EMAILS } from "./firebase-config.js";
import {
  COLLECTIONS,
  KENYAN_COUNTIES,
  normalizeKenyanPhone,
  generateOrderId,
  slugifyBatchKey,
  calculateProductPricing,
  orderStatusLabel,
} from "./constants.js";

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: "select_account" });

// ---------------- AUTH ----------------

export async function signUpEmail({ fullName, email, password, role }) {
  const cleanName = String(fullName || "").trim().slice(0, 100);
  const cleanEmail = String(email || "").trim();
  if (cleanName.length < 2) throw new Error("Enter your full name (at least 2 characters).");
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) throw new Error("Enter a valid email address.");
  if (String(password || "").length < 6) throw new Error("Password must be at least 6 characters.");

  const cred = await createUserWithEmailAndPassword(auth, cleanEmail, password);
  const user = cred.user;
  await setDoc(doc(db, COLLECTIONS.USER_ACCOUNTS, user.uid), {
    userId: user.uid,
    role: role === "FARMER" ? "FARMER" : "BUYER",
    email: user.email || cleanEmail,
    displayName: cleanName,
    emailVerified: user.emailVerified,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  }).catch(() => {});
  await updateProfile(user, { displayName: cleanName }).catch(() => {});
  await sendEmailVerification(user).catch(() => {});
  return user;
}

export async function signInEmail({ email, password }) {
  const cleanEmail = String(email || "").trim();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) throw new Error("Enter a valid email address.");
  if (!password) throw new Error("Enter your password.");
  const cred = await signInWithEmailAndPassword(auth, cleanEmail, password);
  return cred.user;
}

export async function signInWithGoogleSafariSafe() {
  try {
    const res = await signInWithPopup(auth, googleProvider);
    return res.user;
  } catch (err) {
    if (err?.code === "auth/popup-blocked" || err?.code === "auth/cancelled-popup-request") {
      await signInWithRedirect(auth, googleProvider);
      return null;
    }
    throw err;
  }
}

export async function requestPasswordReset(email) {
  const cleanEmail = String(email || "").trim();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
    throw new Error("Enter your account email first, then tap Forgot Password.");
  }
  await sendPasswordResetEmail(auth, cleanEmail);
}

export async function signOutCurrentUser() {
  await signOut(auth);
}

export function isVerifiedBootstrapAdmin(user) {
  if (!user || !user.emailVerified) return false;
  return BOOTSTRAP_ADMIN_EMAILS.has(String(user.email || "").trim().toLowerCase());
}

export async function registerUserRole(user, role, displayName) {
  const safeName = String(displayName || user.displayName || user.email?.split("@")[0] || "User")
    .trim()
    .slice(0, 100);
  if (safeName.length < 2) throw new Error("Enter your full name (at least 2 characters).");
  await setDoc(doc(db, COLLECTIONS.USER_ACCOUNTS, user.uid), {
    userId: user.uid,
    role: role === "FARMER" ? "FARMER" : "BUYER",
    email: user.email,
    displayName: safeName,
    emailVerified: Boolean(user.emailVerified),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// ---------------- SUBSCRIPTIONS ----------------

export function subscribePublicCatalog(onData) {
  const q = query(collection(db, COLLECTIONS.PUBLIC_CATALOG), where("active", "==", true));
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs.map((d) => ({ id: d.id, ...d.data() }));
      onData(items, null);
    },
    (err) => onData([], err)
  );
}

export function subscribeAllCatalogForAdmin(onData, onError = null) {
  return onSnapshot(
    collection(db, COLLECTIONS.PUBLIC_CATALOG),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => String(a.name || "").localeCompare(String(b.name || "")));
      onData(items);
    },
    (err) => {
      if (onError) onError(err);
      else onData([]);
    }
  );
}

export function subscribePaymentConfig(onData, onError = null) {
  return onSnapshot(
    doc(db, COLLECTIONS.PUBLIC_PAYMENT_CONFIG, "company"),
    (snap) => onData(snap.exists() ? snap.data() : null),
    (err) => {
      if (onError) onError(err);
      else onData(null);
    }
  );
}

export function subscribeDoc(colName, docId, onData, onError = null) {
  return onSnapshot(
    doc(db, colName, docId),
    (snap) => onData(snap.exists() ? { id: snap.id, ...snap.data() } : null),
    (err) => {
      if (onError) onError(err);
      else onData(null);
    }
  );
}

export function subscribeCollection(colName, onData, filterField = null, filterVal = null, onError = null) {
  const colRef = collection(db, colName);
  const target = filterField ? query(colRef, where(filterField, "==", filterVal)) : colRef;
  return onSnapshot(
    target,
    (snap) => onData(snap.docs.map((d) => ({ id: d.id, ...d.data() }))),
    (err) => {
      if (onError) onError(err);
      else onData([]);
    }
  );
}

// ---------------- BUYER ----------------

export async function toggleFavoriteItem(buyerUid, listingId, currentSet) {
  const next = new Set(currentSet);
  if (next.has(listingId)) next.delete(listingId);
  else next.add(listingId);
  await setDoc(doc(db, COLLECTIONS.BUYER_FAVORITES, buyerUid), {
    buyerUid,
    listingIds: Array.from(next),
    updatedAt: serverTimestamp(),
  });
  return next;
}

export async function saveBuyerProfile(user, existing, data) {
  if (!user) throw new Error("Please sign in first.");
  const email = String(user.email || "").trim();
  if (!email) throw new Error("Your account must include an email address.");
  const cleanName = String(data.fullName || "").trim().slice(0, 100);
  if (cleanName.length < 2) throw new Error("Full name must be at least 2 characters.");
  const phoneE164 = normalizeKenyanPhone(data.phone);
  if (!phoneE164) throw new Error("Enter a valid Kenyan phone number (07XX, 01XX, or +254...).");
  const county = String(data.county || "").trim();
  if (!KENYAN_COUNTIES.includes(county)) throw new Error("Select a valid Kenyan county.");
  const org = String(data.organizationName || "").trim().slice(0, 120);
  const ref = doc(db, COLLECTIONS.BUYER_PROFILES, user.uid);

  if (!existing) {
    const payload = {
      userId: user.uid,
      fullName: cleanName,
      buyerType: data.buyerType || "INDIVIDUAL",
      email,
      phoneE164,
      county,
      emailVerified: Boolean(user.emailVerified),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
    if (org) payload.organizationName = org;
    await setDoc(ref, payload);
  } else {
    await updateDoc(ref, {
      fullName: cleanName,
      organizationName: org || null,
      buyerType: data.buyerType || "INDIVIDUAL",
      phoneE164,
      county,
      emailVerified: Boolean(user.emailVerified),
      updatedAt: serverTimestamp(),
    });
  }
}

export async function placeOrderAtomic({
  user,
  buyerName,
  cartItems,
  deliveryAddress,
  deliveryCounty,
  deliveryPhone,
  deliveryMethod,
  deliveryNotes,
  paymentPlan = "FULL",
  paymentChannel = "MPESA_PAYBILL",
}) {
  if (!user) throw new Error("Sign in as a Buyer to place an order.");
  if (!cartItems?.length) throw new Error("Your cart is empty.");
  const cleanAddress = String(deliveryAddress || "").trim();
  if (cleanAddress.length < 4) throw new Error("Enter a complete delivery address.");
  const phoneE164 = normalizeKenyanPhone(deliveryPhone);
  if (!phoneE164) throw new Error("Enter a valid Kenyan phone number (07XX, 01XX, or +254...).");
  const orderId = generateOrderId();

  await runTransaction(db, async (tx) => {
    const snaps = [];
    for (const item of cartItems) {
      const snap = await tx.get(doc(db, COLLECTIONS.PUBLIC_CATALOG, item.listing.id));
      snaps.push({ item, snap });
    }
    const orderItems = [];
    let totalKsh = 0;

    for (const { item, snap } of snaps) {
      if (!snap.exists()) {
        throw new Error(`${item.listing.name} is no longer available.`);
      }
      const data = snap.data();
      if (!data.active) {
        throw new Error(`${item.listing.name} is currently paused.`);
      }
      const unitPrice = Math.round(Number(data.approvedPriceKsh || 0));
      if (unitPrice <= 0) throw new Error(`Price unavailable for ${item.listing.name}.`);
      const qty = Math.max(1, Math.round(Number(item.quantity || 1)));
      const lineTotal = unitPrice * qty;
      totalKsh += lineTotal;
      orderItems.push({
        listingId: item.listing.id,
        name: data.name || item.listing.name,
        grade: data.grade || item.listing.grade,
        unit: data.unit || item.listing.unit,
        quantity: qty,
        unitPriceKsh: unitPrice,
        lineTotalKsh: lineTotal,
      });
    }

    tx.set(doc(db, COLLECTIONS.BUYER_ORDERS, orderId), {
      orderId,
      buyerUid: user.uid,
      buyerName: String(buyerName || user.displayName || "AgriConnect Buyer").trim().slice(0, 100),
      items: orderItems,
      totalKsh,
      deliveryAddress: cleanAddress.slice(0, 300),
      deliveryCounty,
      deliveryPhoneE164: phoneE164,
      deliveryMethod,
      deliveryNotes: String(deliveryNotes || "").trim().slice(0, 500),
      status: "ORDER_PLACED",
      paymentStatus: "UNPAID",
      paymentPlan,
      paymentChannel,
      statusHistory: [
        {
          status: "ORDER_PLACED",
          note: "Order placed via web",
          changedAtMillis: Date.now(),
        },
      ],
      stockRestored: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  });

  return orderId;
}

export async function fileBuyerComplaint(user, buyerName, orderId, category, description) {
  const cleanDesc = String(description || "").trim();
  if (cleanDesc.length < 10) throw new Error("Describe the issue in at least 10 characters.");
  await addDoc(collection(db, COLLECTIONS.BUYER_COMPLAINTS), {
    buyerUid: user.uid,
    buyerName: String(buyerName || "Buyer").trim().slice(0, 100),
    orderId,
    category,
    description: cleanDesc.slice(0, 1000),
    status: "OPEN",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function markBuyerNotificationsRead(notifications) {
  for (const n of notifications) {
    if (!n.read) {
      await updateDoc(doc(db, COLLECTIONS.BUYER_NOTIFICATIONS, n.id), { read: true }).catch(() => {});
    }
  }
}

// ---------------- FARMER ----------------

export async function saveFarmerProfile(user, existing, data) {
  if (!user) throw new Error("Please sign in first.");
  const email = String(user.email || "").trim();
  if (!email) throw new Error("Your account must include an email address.");
  if (existing?.verificationStatus === "APPROVED") {
    throw new Error("Your farmer account is already verified and approved.");
  }
  const cleanName = String(data.fullName || "").trim().slice(0, 100);
  const cleanFarm = String(data.farmName || "").trim().slice(0, 100);
  const cleanProduce = String(data.primaryProduce || "").trim().slice(0, 120);
  const county = String(data.county || "").trim();
  const acres = Number(data.farmSizeAcres);
  const phoneE164 = normalizeKenyanPhone(data.phone);
  if (cleanName.length < 2) throw new Error("Full name must be at least 2 characters.");
  if (!phoneE164) throw new Error("Enter a valid Kenyan phone number (07XX, 01XX, or +254...).");
  if (!KENYAN_COUNTIES.includes(county)) throw new Error("Select a valid Kenyan county.");
  if (cleanFarm.length < 2) throw new Error("Enter your farm name (at least 2 characters).");
  if (!Number.isFinite(acres) || acres <= 0 || acres > 100000) throw new Error("Farm size must be between 0.1 and 100,000 acres.");
  if (cleanProduce.length < 2) throw new Error("Enter your main produce (at least 2 characters).");

  const ref = doc(db, COLLECTIONS.FARMER_PROFILES, user.uid);
  if (!existing) {
    await setDoc(ref, {
      userId: user.uid,
      fullName: cleanName,
      email,
      phoneE164,
      county,
      farmName: cleanFarm,
      farmSizeAcres: acres,
      primaryProduce: cleanProduce,
      idDocumentStatus: "NOT_UPLOADED",
      farmPhotoStatus: "NOT_UPLOADED",
      emailVerified: Boolean(user.emailVerified),
      phoneVerified: Boolean(user.phoneNumber && user.phoneNumber === phoneE164),
      verificationStatus: "PENDING",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  } else {
    await updateDoc(ref, {
      fullName: cleanName,
      phoneE164,
      county,
      farmName: cleanFarm,
      farmSizeAcres: acres,
      primaryProduce: cleanProduce,
      emailVerified: Boolean(user.emailVerified),
      verificationStatus: "PENDING",
      updatedAt: serverTimestamp(),
    });
  }
}

export async function submitFarmerProduce(user, farmerName, data) {
  const cleanProduct = String(data.productType || "").trim();
  const cleanUnit = String(data.unit || "").trim();
  const qty = Number(data.quantity);
  const price = Number(data.askingPriceKsh);
  if (cleanProduct.length < 2) throw new Error("Enter produce name.");
  if (!cleanUnit) throw new Error("Enter a unit (e.g. kg, 90 kg bag).");
  if (!Number.isFinite(qty) || qty <= 0) throw new Error("Enter a valid quantity > 0.");
  if (!Number.isFinite(price) || price <= 0) throw new Error("Enter an asking price > 0.");
  if (!/^\d{4}-\d{2}-\d{2}$/.test(data.harvestDateIso)) {
    throw new Error("Use YYYY-MM-DD for harvest date.");
  }

  const cleanImg =
    typeof data.imageDataUrl === "string" &&
    data.imageDataUrl.length <= 220000 &&
    /^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(data.imageDataUrl)
      ? data.imageDataUrl
      : null;

  const payload = {
    farmerUid: user.uid,
    farmerName: String(farmerName || user.displayName || "Verified Farmer").trim().slice(0, 100),
    productType: cleanProduct,
    category: data.category,
    grade: data.grade,
    unit: cleanUnit,
    submittedQuantity: qty,
    askingPriceKsh: price,
    county: data.county,
    harvestDateIso: data.harvestDateIso,
    photoRefs: cleanImg ? ["harvest_photo.jpg"] : [],
    photoStatus: cleanImg ? "UPLOADED" : "NOT_UPLOADED",
    status: "SUBMITTED",
    owedAmountKsh: 0,
    paidAmountKsh: 0,
    paymentStatus: "UNPAID",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (cleanImg) payload.imageDataUrl = cleanImg;
  await addDoc(collection(db, COLLECTIONS.FARMER_SUBMISSIONS), payload);
}

// ---------------- ADMIN & STAFF ----------------

export async function reviewFarmer(adminUid, farmerUid, newStatus, reason = null) {
  const cleanReason = reason ? String(reason).trim().slice(0, 500) : null;
  if (newStatus === "REJECTED" && (!cleanReason || cleanReason.length < 3)) {
    throw new Error("Enter a clear rejection reason.");
  }
  await updateDoc(doc(db, COLLECTIONS.FARMER_PROFILES, farmerUid), {
    verificationStatus: newStatus,
    rejectionReason: newStatus === "REJECTED" ? cleanReason : null,
    reviewedByAdminUid: adminUid,
    reviewedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function toggleBuyerPayAfterDelivery(buyerUid, allowed) {
  await updateDoc(doc(db, COLLECTIONS.BUYER_PROFILES, buyerUid), {
    allowPayAfterDelivery: Boolean(allowed),
    updatedAt: serverTimestamp(),
  });
}

export async function acceptSubmission(adminUid, subId, acceptedQty, acceptedPrice) {
  const qty = Number(acceptedQty);
  const price = Number(acceptedPrice);
  if (!Number.isFinite(qty) || qty <= 0 || !Number.isFinite(price) || price <= 0) {
    throw new Error("Enter valid quantity and price > 0.");
  }
  const owed = Number((qty * price).toFixed(2));
  await updateDoc(doc(db, COLLECTIONS.FARMER_SUBMISSIONS, subId), {
    status: "ACCEPTED",
    acceptedQuantity: qty,
    acceptedUnitPriceKsh: price,
    owedAmountKsh: owed,
    paidAmountKsh: 0,
    paymentStatus: "UNPAID",
    rejectionReason: null,
    reviewedByAdminUid: adminUid,
    reviewedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function rejectSubmission(adminUid, subId, reason) {
  const clean = String(reason || "").trim().slice(0, 500);
  if (clean.length < 3) throw new Error("Enter a clear rejection reason.");
  await updateDoc(doc(db, COLLECTIONS.FARMER_SUBMISSIONS, subId), {
    status: "REJECTED",
    rejectionReason: clean,
    owedAmountKsh: 0,
    paidAmountKsh: 0,
    paymentStatus: "UNPAID",
    reviewedByAdminUid: adminUid,
    reviewedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function recordFarmerPayout(sub, amount, reference) {
  const add = Number(amount);
  if (!Number.isFinite(add) || add <= 0) throw new Error("Enter a valid payout amount.");
  const nextPaid = Number((Number(sub.paidAmountKsh || 0) + add).toFixed(2));
  const owed = Number(sub.owedAmountKsh || 0);
  if (nextPaid > owed + 0.01) throw new Error("Payment exceeds remaining balance owed.");
  const status = nextPaid + 0.01 >= owed ? "PAID" : "PARTIAL";
  await updateDoc(doc(db, COLLECTIONS.FARMER_SUBMISSIONS, sub.id), {
    paidAmountKsh: Math.min(nextPaid, owed),
    paymentStatus: status,
    lastPaymentRef: String(reference || "").trim().slice(0, 120),
    updatedAt: serverTimestamp(),
  });
}

export async function upsertManagedProduct(adminUid, data) {
  const cleanName = String(data.name || "").trim().slice(0, 80);
  const cleanUnit = String(data.unit || "").trim().slice(0, 40);
  const qty = Number(data.stockQuantity);
  const buyCost = Math.max(0, Number(data.buyingUnitCost) || 0);
  const finalPrice = Math.round(Number(data.finalSellingPriceKsh));
  if (cleanName.length < 2) throw new Error("Product name must be at least 2 characters.");
  if (!cleanUnit) throw new Error("Enter a unit (e.g. kg, 90 kg bag).");
  if (!Number.isFinite(qty) || qty <= 0) throw new Error("Quantity must be greater than 0.");
  if (!Number.isFinite(finalPrice) || finalPrice <= 0) throw new Error("Selling price must be greater than KSh 0.");

  const batchKey = slugifyBatchKey(cleanName, data.grade, cleanUnit);
  const listingId =
    data.existingListingId ||
    `prod-${batchKey.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 48)}-${Date.now() % 10000}`;

  const breakdown = calculateProductPricing({
    stockQty: qty,
    buyingUnitCost: buyCost,
    transport: data.transportKsh,
    labour: data.labourKsh,
    packaging: data.packagingKsh,
    storage: data.storageKsh,
    paymentCharges: data.paymentChargesKsh,
    other: data.otherKsh,
    spoilagePercent: data.spoilagePercent,
    targetMarginPercent: data.targetMarginPercent,
    overrideSellingPrice: finalPrice,
  });
  if (!breakdown) throw new Error("Could not calculate pricing breakdown.");

  const cleanDesc =
    String(data.shortDescription || "").trim().slice(0, 400) ||
    `Quality-graded Grade ${data.grade} ${cleanName} supplied directly by AgriConnect Kenya.`;

  const contrib = [
    {
      submissionId: `managed_${listingId}`,
      farmerUid: adminUid,
      farmerName: "Direct Listing",
      quantity: qty,
      unitPriceKsh: buyCost,
    },
  ];

  // 1. Save private expenses & pricing breakdown in admin_batches
  const batchRef = doc(db, COLLECTIONS.ADMIN_BATCHES, listingId);
  const batchSnap = await getDoc(batchRef);
  const costPayload = {
    contributions: contrib,
    transportKsh: Number(data.transportKsh) || 0,
    labourKsh: Number(data.labourKsh) || 0,
    packagingKsh: Number(data.packagingKsh) || 0,
    storageKsh: Number(data.storageKsh) || 0,
    paymentChargesKsh: Number(data.paymentChargesKsh) || 0,
    otherKsh: Number(data.otherKsh) || 0,
    otherDescription: String(data.otherDescription || "").trim().slice(0, 300),
    spoilagePercent: Number(data.spoilagePercent) || 0,
    targetMarginPercent: Number(data.targetMarginPercent) || 20,
    totalQuantity: breakdown.totalQuantity,
    sellableQuantity: breakdown.sellableQuantity,
    totalCostKsh: breakdown.totalCost,
    landedCostPerUnitKsh: breakdown.landedCostPerUnit,
    suggestedPriceKsh: Math.max(1, breakdown.suggestedPriceKsh),
    approvedPriceKsh: finalPrice,
    estimatedRevenueKsh: breakdown.estimatedRevenueKsh,
    estimatedProfitKsh: breakdown.estimatedProfitKsh,
    published: Boolean(data.active),
    updatedByAdminUid: adminUid,
    updatedAt: serverTimestamp(),
  };

  if (!batchSnap.exists()) {
    await setDoc(batchRef, {
      batchKey,
      productType: cleanName,
      category: data.category,
      grade: data.grade,
      unit: cleanUnit,
      ...costPayload,
      createdAt: serverTimestamp(),
    });
  } else {
    await updateDoc(batchRef, costPayload);
  }

  // 2. Save clean public catalog listing
  const cleanImage =
    typeof data.imageDataUrl === "string" &&
    data.imageDataUrl.length <= 220000 &&
    /^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(data.imageDataUrl)
      ? data.imageDataUrl
      : null;
  const catRef = doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId);
  const catSnap = await getDoc(catRef);
  const publishedAt = catSnap.exists() ? catSnap.data().publishedAt || serverTimestamp() : serverTimestamp();
  const publicPayload = {
    name: cleanName,
    category: data.category,
    grade: data.grade,
    unit: cleanUnit,
    approvedPriceKsh: finalPrice,
    availableQuantity: qty,
    shortDescription: cleanDesc,
    active: Boolean(data.active),
    publishedAt,
    updatedAt: serverTimestamp(),
  };
  if (cleanImage) publicPayload.imageDataUrl = cleanImage;
  await setDoc(catRef, publicPayload);

  return listingId;
}

export async function deleteManagedProduct(listingId) {
  await deleteDoc(doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId));
  const batchRef = doc(db, COLLECTIONS.ADMIN_BATCHES, listingId);
  const snap = await getDoc(batchRef);
  if (snap.exists()) {
    await deleteDoc(batchRef);
  }
}

export async function updateOrderStatus(order, newStatus, note = "") {
  const history = Array.isArray(order.statusHistory) ? [...order.statusHistory] : [];
  history.push({
    status: newStatus,
    note: String(note || `Updated to ${orderStatusLabel(newStatus)}`).trim().slice(0, 200),
    changedAtMillis: Date.now(),
  });
  await updateDoc(doc(db, COLLECTIONS.BUYER_ORDERS, order.id), {
    status: newStatus,
    statusHistory: history,
    updatedAt: serverTimestamp(),
  });
  await addDoc(collection(db, COLLECTIONS.BUYER_NOTIFICATIONS), {
    buyerUid: order.buyerUid,
    orderId: order.orderId,
    title: `Order ${orderStatusLabel(newStatus)}`,
    message: note || `Your order ${order.orderId} is now ${orderStatusLabel(newStatus)}.`,
    type: "ORDER_STATUS",
    read: false,
    createdAt: serverTimestamp(),
  }).catch(() => {});
}

export async function resolveDispute(adminUid, complaintId, status, note) {
  await updateDoc(doc(db, COLLECTIONS.BUYER_COMPLAINTS, complaintId), {
    status,
    adminResolutionNote: String(note || "").trim().slice(0, 500),
    resolvedByAdminUid: adminUid,
    updatedAt: serverTimestamp(),
  });
}

export async function upsertStaffMember(superAdminUid, targetUid, email, displayName, jobTitle, duties, active = true) {
  const uid = String(targetUid || "").trim();
  const cleanEmail = String(email || "").trim();
  const cleanName = String(displayName || "").trim().slice(0, 100);
  const cleanTitle = String(jobTitle || "Operations Staff").trim().slice(0, 80);
  if (!uid || !/^[a-zA-Z0-9_-]{4,128}$/.test(uid)) throw new Error("Select a valid signed-in user account.");
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) throw new Error("Enter a valid email address.");
  if (cleanName.length < 2) throw new Error("Enter staff member's full name.");
  const dutyList = Array.isArray(duties) ? duties.slice(0, 12) : [];
  await setDoc(doc(db, COLLECTIONS.STAFF_MEMBERS, uid), {
    uid,
    email: cleanEmail,
    displayName: cleanName,
    jobTitle: cleanTitle,
    duties: dutyList,
    active: Boolean(active),
    assignedBySuperAdminUid: superAdminUid,
    updatedAt: serverTimestamp(),
  });
}

export async function toggleStaffActive(superAdminUid, staff, active) {
  await updateDoc(doc(db, COLLECTIONS.STAFF_MEMBERS, staff.uid || staff.id), {
    active: Boolean(active),
    assignedBySuperAdminUid: superAdminUid,
    updatedAt: serverTimestamp(),
  });
}

export async function updateSupportTicket(ticketId, status, note) {
  await updateDoc(doc(db, COLLECTIONS.SUPPORT_TICKETS, ticketId), {
    status,
    adminResponse: String(note || "").trim().slice(0, 1000),
    updatedAt: serverTimestamp(),
  });
}

// ---------------- SUPER ADMIN ONLY: PLATFORM MODE & SECRET VAULT ----------------

function validateHttpsVaultEndpoint(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    throw new Error("Enter a valid HTTPS Cloud Function URL.");
  }
  if (parsed.protocol !== "https:") {
    throw new Error("Backend vault endpoint must use HTTPS.");
  }
  const host = (parsed.hostname || "").toLowerCase();
  if (!host) throw new Error("Backend vault endpoint is missing a hostname.");
  if (host === "localhost" || host === "127.0.0.1" || host === "::1" || host.endsWith(".local")) {
    throw new Error("Vault endpoint cannot point to a local/loopback address.");
  }
  if (/^(10\.|127\.|169\.254\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(host)) {
    throw new Error("Vault endpoint cannot point to a private or link-local IP address.");
  }
  return trimmed;
}

export async function setLiveMode(user, enabled) {
  if (!user) throw new Error("Please sign in as Super Admin.");
  const now = Date.now();
  await setDoc(
    doc(db, COLLECTIONS.PLATFORM_CONFIG, "global"),
    {
      liveModeEnabled: Boolean(enabled),
      updatedAtMillis: now,
      updatedByUid: user.uid,
      updatedByEmail: user.email || "",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await addDoc(collection(db, COLLECTIONS.ADMIN_AUDIT_LOGS), {
    actionType: "PLATFORM_MODE_CHANGED",
    entityType: "PLATFORM_CONFIG",
    entityId: "global",
    summary: enabled
      ? "Super Admin switched platform to LIVE MODE."
      : "Super Admin switched platform to DEMO PREVIEW MODE.",
    actorUid: user.uid,
    actorEmail: user.email || "",
    createdAtMillis: now,
    createdAt: serverTimestamp(),
  }).catch(() => {});
}

export async function saveVaultEndpointUrl(user, urlInput) {
  if (!user) throw new Error("Please sign in as Super Admin.");
  const trimmed = String(urlInput || "").trim();
  const safeUrl = trimmed ? validateHttpsVaultEndpoint(trimmed) : "";
  await setDoc(
    doc(db, COLLECTIONS.PLATFORM_CONFIG, "global"),
    {
      vaultEndpointUrl: safeUrl,
      updatedAtMillis: Date.now(),
      updatedByUid: user.uid,
      updatedByEmail: user.email || "",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  return safeUrl;
}

export async function saveIntegrationConfigAndPushSecrets({
  user,
  vaultEndpointUrl,
  integration,
  environment,
  provider,
  enabled,
  metadata,
  secrets,
}) {
  if (!user) throw new Error("Please sign in as Super Admin.");
  const safeEnv = environment === "PRODUCTION" ? "PRODUCTION" : "SANDBOX";
  const cleanMeta = {};
  for (const [k, v] of Object.entries(metadata || {})) {
    const lk = k.toLowerCase();
    if (!lk.includes("secret") && !lk.includes("key") && !lk.includes("pass")) {
      const val = String(v || "").trim().slice(0, 200);
      if (val) cleanMeta[k] = val;
    }
  }

  await setDoc(
    doc(db, COLLECTIONS.INTEGRATION_CONFIGS, integration.id),
    {
      integrationId: integration.id,
      environment: safeEnv,
      provider: String(provider || integration.defaultProvider).trim().slice(0, 80),
      enabled: Boolean(enabled),
      metadata: cleanMeta,
      updatedAtMillis: Date.now(),
      updatedByUid: user.uid,
      updatedByEmail: user.email || "",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );

  const nonEmptySecrets = {};
  for (const [k, v] of Object.entries(secrets || {})) {
    const trimmed = String(v || "").trim();
    if (trimmed) nonEmptySecrets[k] = trimmed;
  }

  if (Object.keys(nonEmptySecrets).length === 0) {
    return {
      storedOnServer: false,
      message: `Saved non-secret settings for ${integration.title}. No new secret key was entered.`,
    };
  }

  const cleanVaultUrl = String(vaultEndpointUrl || "").trim();
  if (!cleanVaultUrl) {
    return {
      storedOnServer: false,
      message: `Non-secret settings saved. Secret key was NOT stored in the browser for security. Paste your deployed saveIntegrationSecret HTTPS URL above to push secrets into Google Cloud Secret Manager.`,
    };
  }

  const safeVaultUrl = validateHttpsVaultEndpoint(cleanVaultUrl);
  const idToken = await user.getIdToken(false);
  if (!idToken) throw new Error("Could not verify Super Admin session token.");

  const resp = await fetch(safeVaultUrl, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${idToken}`,
    },
    body: JSON.stringify({
      integrationId: integration.id,
      environment: safeEnv,
      provider: String(provider || integration.defaultProvider).trim(),
      metadata: cleanMeta,
      secrets: nonEmptySecrets,
    }),
  });

  const text = await resp.text();
  let json = {};
  try {
    json = text ? JSON.parse(text) : {};
  } catch {
    json = {};
  }
  if (!resp.ok) {
    throw new Error(json.error || `Backend vault returned HTTP ${resp.status}.`);
  }
  const storedKeys = Array.isArray(json.storedKeys) ? json.storedKeys : Object.keys(nonEmptySecrets);
  return {
    storedOnServer: true,
    storedKeys,
    message: `${integration.title}: ${storedKeys.length} key(s) securely stored in backend Secret Manager.`,
  };
}

