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
  getDocs,
  setDoc,
  updateDoc,
  deleteDoc,
  addDoc,
  query,
  where,
  onSnapshot,
  runTransaction,
  writeBatch,
  serverTimestamp,
} from "https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js";
import { auth, db, BOOTSTRAP_ADMIN_EMAILS } from "./firebase-config.js";
import {
  COLLECTIONS,
  KENYAN_COUNTIES,
  normalizeKenyanPhone,
  generateOrderId,
  generatePaymentAccountCode,
  slugifyBatchKey,
  calculateProductPricing,
  orderStatusLabel,
} from "./constants.js";
import {
  calculateCartDelivery,
  extractMpesaCode,
  PLATFORM_COMMISSION_PERCENT,
} from "./delivery.js";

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

export async function saveBuyerCompanyBankDetails(user, data) {
  if (!user) throw new Error("Please sign in first.");
  await updateDoc(doc(db, COLLECTIONS.BUYER_PROFILES, user.uid), {
    companyBankName: String(data.bankName || "").trim().slice(0, 100),
    companyBankAccountName: String(data.accountName || "").trim().slice(0, 120),
    companyBankAccountNumber: String(data.accountNumber || "").trim().slice(0, 60),
    companyBankBranch: String(data.branch || "").trim().slice(0, 100),
    updatedAt: serverTimestamp(),
  });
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
  chequeBankDetails = null,
  smsNotificationsEnabled = false,
}) {
  if (!user) throw new Error("Sign in as a Buyer to place an order.");
  if (!cartItems?.length) throw new Error("Your cart is empty.");
  const cleanAddress = String(deliveryAddress || "").trim();
  if (cleanAddress.length < 4) throw new Error("Enter a complete delivery address.");
  const phoneE164 = normalizeKenyanPhone(deliveryPhone);
  if (!phoneE164) throw new Error("Enter a valid Kenyan phone number (07XX, 01XX, or +254...).");
  const orderId = generateOrderId();
  const paymentAccountCode = generatePaymentAccountCode();
  const orderItems = [];
  const deliveryCalcItems = [];
  const stockUpdates = [];

  for (const item of cartItems) {
    const listing = item.listing || {};
    if (!listing.id) continue;
    const unitPrice = Math.round(Number(listing.approvedPriceKsh || 0));
    if (unitPrice <= 0) throw new Error(`Price unavailable for ${listing.name || "item"}.`);
    const qty = Math.max(1, Number(item.quantity || 1));
    const availableQty = listing.availableQuantity != null ? Number(listing.availableQuantity) : null;
    if (availableQty != null && Number.isFinite(availableQty) && availableQty >= 0 && qty > availableQty) {
      throw new Error(`Only ${availableQty} ${listing.unit || "unit"} of ${listing.name} left in stock.`);
    }
    const lineTotal = Math.round(unitPrice * qty);
    const scope = String(listing.deliveryScope || (listing.farmerCoversDelivery ? "COUNTRYWIDE" : "PICKUP_ONLY")).toUpperCase();
    const coversDelivery = scope !== "PICKUP_ONLY";
    const destText = String(listing.deliveryDestinations || "").trim();
    if (scope === "SPECIFIC_DESTINATIONS" && destText) {
      const allowed = destText.split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
      const chosen = String(deliveryCounty || "").trim().toLowerCase();
      if (allowed.length && !allowed.some((a) => a === chosen || chosen.includes(a) || a.includes(chosen))) {
        throw new Error(`${listing.name} only delivers to: ${destText}.`);
      }
    }
    orderItems.push({
      listingId: listing.id,
      name: listing.name || "Produce Item",
      grade: listing.grade || "A",
      unit: listing.unit || "kg",
      quantity: qty,
      unitPriceKsh: unitPrice,
      lineTotalKsh: lineTotal,
      farmerUid: listing.farmerUid || null,
      farmName: listing.farmName || "AgriConnect Kenya Hub",
      farmerCounty: listing.farmerCounty || "Nairobi",
      farmerCoversDelivery: coversDelivery,
    });
    deliveryCalcItems.push({
      listingId: listing.id,
      name: listing.name || "Produce Item",
      unit: listing.unit || "kg",
      quantity: qty,
      unitPriceKsh: unitPrice,
      farmerUid: listing.farmerUid || null,
      farmName: listing.farmName || "AgriConnect Kenya Hub",
      farmerCounty: listing.farmerCounty || "Nairobi",
      farmerCoversDelivery: coversDelivery,
      deliveryScope: scope,
      deliveryDestinations: destText,
    });
    if (availableQty != null && Number.isFinite(availableQty) && availableQty > 0) {
      const newQty = Number(Math.max(0, availableQty - qty).toFixed(2));
      const initialQty = Number(listing.initialQuantity || availableQty);
      stockUpdates.push({
        listingId: listing.id,
        name: listing.name || "Produce Item",
        unit: listing.unit || "kg",
        farmerUid: listing.farmerUid || null,
        farmName: listing.farmName || "Farm",
        previousQty: availableQty,
        newQty,
        initialQty: initialQty > 0 ? initialQty : availableQty,
      });
    }
  }

  if (!orderItems.length) throw new Error("Your cart has no valid items.");

  const delivery = calculateCartDelivery(deliveryCalcItems, deliveryCounty);
  const farmerUids = Array.from(new Set(orderItems.map((i) => i.farmerUid).filter(Boolean)));
  const allAccepted = farmerUids.length === 0;
  const grandTotalKsh = delivery.itemsSubtotalKsh;
  const depositRequired = paymentPlan === "DEPOSIT" ? Math.ceil(grandTotalKsh * 0.5) : 0;

  const orderPayload = {
    orderId,
    paymentAccountCode,
    buyerUid: user.uid,
    buyerName: String(buyerName || user.displayName || "AgriConnect Buyer").trim().slice(0, 100),
    items: orderItems,
    itemsSubtotalKsh: delivery.itemsSubtotalKsh,
    deliveryFeeKsh: 0,
    deliveryBreakdown: delivery.groups.map((g) => ({
      farmerKey: g.farmerKey,
      farmName: g.farmName,
      originCounty: g.originCounty,
      distanceKm: 0,
      totalWeightKg: g.totalWeightKg,
      loadUnits: 1,
      bulkDiscountPercent: 0,
      farmerCoversDelivery: g.farmerCoversDelivery,
      buyerDeliveryFeeKsh: 0,
      itemsSubtotalKsh: g.itemsSubtotalKsh,
    })),
    totalKsh: grandTotalKsh,
    paidAmountKsh: 0,
    balanceDueKsh: grandTotalKsh,
    depositRequiredKsh: depositRequired,
    farmerUids,
    allFarmersAccepted: allAccepted,
    hasFarmerRefusal: false,
    commissionTotalKsh: delivery.totalCommissionKsh,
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
        note: `Order placed (Paybill Account Code: ${paymentAccountCode})`,
        changedAtMillis: Date.now(),
      },
    ],
    stockRestored: false,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (chequeBankDetails && chequeBankDetails.accountNumber) {
    orderPayload.chequeBankDetails = {
      bankName: String(chequeBankDetails.bankName || "").trim().slice(0, 100),
      accountName: String(chequeBankDetails.accountName || "").trim().slice(0, 120),
      accountNumber: String(chequeBankDetails.accountNumber || "").trim().slice(0, 60),
      branch: String(chequeBankDetails.branch || "").trim().slice(0, 100),
    };
  }

  // Single atomic writeBatch commit: 1 round trip including stock decrement & alerts!
  const batch = writeBatch(db);
  batch.set(doc(db, COLLECTIONS.BUYER_ORDERS, orderId), orderPayload);

  for (const su of stockUpdates) {
    if (su.newQty < su.previousQty) {
      batch.update(doc(db, COLLECTIONS.PUBLIC_CATALOG, su.listingId), {
        availableQuantity: su.newQty,
        updatedAt: serverTimestamp(),
      });
    }
    const threshold = su.initialQty * 0.2;
    if (su.farmerUid && su.newQty <= threshold) {
      const pctLeft = su.initialQty > 0 ? Math.round((su.newQty / su.initialQty) * 100) : 0;
      const alertTitle = `Low Stock (${pctLeft}% left): ${su.name}`;
      const alertBody = `${su.name} on ${su.farmName} is down to ${su.newQty} ${su.unit} out of ${su.initialQty} ${su.unit} (${pctLeft}% remaining). Please restock or update your listing.`;
      batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
        recipientUid: su.farmerUid,
        createdByUid: user.uid,
        recipientRole: "FARMER",
        orderId,
        channel: "IN_APP",
        subject: alertTitle,
        body: alertBody,
        status: "UNREAD",
        createdAt: serverTimestamp(),
      });
      batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
        recipientUid: su.farmerUid,
        createdByUid: user.uid,
        recipientRole: "FARMER",
        orderId,
        channel: "EMAIL",
        subject: alertTitle,
        body: alertBody,
        status: "QUEUED",
        createdAt: serverTimestamp(),
      });
      if (smsNotificationsEnabled) {
        batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
          recipientUid: su.farmerUid,
          createdByUid: user.uid,
          recipientRole: "FARMER",
          orderId,
          channel: "SMS",
          subject: alertTitle.slice(0, 60),
          body: `AgriConnect Low Stock: ${su.name} has ${su.newQty} ${su.unit} (${pctLeft}%) left. Restock soon.`,
          status: "QUEUED",
          createdAt: serverTimestamp(),
        });
      }
    }
  }

  for (const group of delivery.groups) {
    if (!group.farmerUid) continue;
    const allocId = `${orderId}_${group.farmerUid}`;
    const allocItems = orderItems
      .filter((i) => i.farmerUid === group.farmerUid)
      .map((i) => ({
        listingId: i.listingId,
        name: i.name,
        grade: i.grade,
        unit: i.unit,
        quantity: i.quantity,
        unitPriceKsh: i.unitPriceKsh,
        lineTotalKsh: i.lineTotalKsh,
      }));
    batch.set(doc(db, COLLECTIONS.FARMER_ORDER_ALLOCATIONS, allocId), {
      id: allocId,
      orderId,
      buyerUid: user.uid,
      farmerUid: group.farmerUid,
      farmName: group.farmName,
      originCounty: group.originCounty,
      deliveryCounty,
      distanceKm: 0,
      totalWeightKg: group.totalWeightKg,
      farmerCoversDelivery: group.farmerCoversDelivery,
      deliveryFeeKsh: 0,
      items: allocItems,
      grossAmountKsh: group.itemsSubtotalKsh,
      commissionRatePercent: PLATFORM_COMMISSION_PERCENT,
      commissionAmountKsh: group.commissionKsh,
      netFarmerPayoutKsh: group.netFarmerPayoutKsh,
      status: "PENDING_ACCEPTANCE",
      payoutStatus: "UNPAID",
      invoiceIssued: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });

    const itemSummary = allocItems.map((i) => `${i.quantity} ${i.unit} ${i.name}`).join(", ");
    batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
      recipientUid: group.farmerUid,
      createdByUid: user.uid,
      recipientRole: "FARMER",
      orderId,
      channel: "EMAIL",
      subject: `New Order ${orderId} for ${group.farmName}`,
      body: `Items: ${itemSummary}. Gross: KSh ${group.itemsSubtotalKsh}, 5% commission: KSh ${group.commissionKsh}, Net owed: KSh ${group.netFarmerPayoutKsh}.`,
      status: "QUEUED",
      createdAt: serverTimestamp(),
    });

    if (smsNotificationsEnabled) {
      batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
        recipientUid: group.farmerUid,
        createdByUid: user.uid,
        recipientRole: "FARMER",
        orderId,
        channel: "SMS",
        subject: `Order ${orderId}`,
        body: `AgriConnect: New order ${orderId} (${itemSummary}). Net after 5%: KSh ${group.netFarmerPayoutKsh}. Open app to accept.`,
        status: "QUEUED",
        createdAt: serverTimestamp(),
      });
    }
  }

  batch.set(doc(collection(db, COLLECTIONS.NOTIFICATION_OUTBOX)), {
    recipientUid: "admin",
    createdByUid: user.uid,
    recipientRole: "ADMIN",
    orderId,
    channel: "EMAIL",
    subject: `New Buyer Order ${orderId}`,
    body: `${buyerName} placed order ${orderId} to ${deliveryCounty} (${orderItems.length} item(s), KSh ${grandTotalKsh}).`,
    status: "QUEUED",
    createdAt: serverTimestamp(),
  });

  await batch.commit();
  return { orderId, paymentAccountCode };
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

export async function publishFarmerProduct(user, farmerProfile, data) {
  if (!user) throw new Error("Sign in as an approved farmer.");
  if (farmerProfile?.verificationStatus !== "APPROVED") {
    throw new Error("Your farm account must be approved before publishing live.");
  }
  const cleanName = String(data.name || "").trim().slice(0, 80);
  const cleanUnit = String(data.unit || "").trim().slice(0, 40);
  const qty = Number(data.availableQuantity);
  const price = Math.round(Number(data.priceKsh));
  const cleanImg = String(data.imageDataUrl || "").trim();
  if (cleanName.length < 2) throw new Error("Enter a product name (at least 2 characters).");
  if (!cleanUnit) throw new Error("Enter a selling unit (e.g. kg, 90 kg bag).");
  if (!Number.isFinite(qty) || qty <= 0) throw new Error("Enter an available quantity greater than 0.");
  if (!Number.isFinite(price) || price <= 0) throw new Error("Enter a selling price greater than KSh 0.");
  if (!/^data:image\/jpeg;base64,[A-Za-z0-9+/=]+$/.test(cleanImg) || cleanImg.length < 50) {
    throw new Error("Product photo is mandatory. Please upload a clear picture of your produce.");
  }
  const allowedScopes = ["COUNTRYWIDE", "SPECIFIC_DESTINATIONS", "PICKUP_ONLY"];
  const deliveryScope = allowedScopes.includes(data.deliveryScope) ? data.deliveryScope : "COUNTRYWIDE";
  const deliveryDestinations = deliveryScope === "SPECIFIC_DESTINATIONS"
    ? String(data.deliveryDestinations || "").trim().slice(0, 250)
    : "";
  if (deliveryScope === "SPECIFIC_DESTINATIONS" && deliveryDestinations.length < 2) {
    throw new Error("Enter the towns or counties you deliver to.");
  }
  const pickupOutletId = deliveryScope === "PICKUP_ONLY" ? String(data.pickupOutletId || "").trim() : "";
  const pickupOutletName = deliveryScope === "PICKUP_ONLY" ? String(data.pickupOutletName || "").trim().slice(0, 120) : "";
  const pickupOutletCounty = deliveryScope === "PICKUP_ONLY" ? String(data.pickupOutletCounty || "").trim().slice(0, 40) : "";
  const pickupOutletAddress = deliveryScope === "PICKUP_ONLY" ? String(data.pickupOutletAddress || "").trim().slice(0, 250) : "";

  const isEdit = Boolean(data.existingListingId);
  const slug = slugifyBatchKey(cleanName, data.grade || "A", cleanUnit);
  const listingId = isEdit
    ? data.existingListingId
    : `farm-${slug.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 38)}-${Date.now() % 100000}`;

  if (isEdit) {
    const updatePayload = {
      name: cleanName,
      category: data.category || "VEGETABLES",
      grade: data.grade || "A",
      unit: cleanUnit,
      approvedPriceKsh: price,
      availableQuantity: qty,
      initialQuantity: Number(data.initialQuantity || qty) >= qty ? Number(data.initialQuantity || qty) : qty,
      shortDescription: String(data.shortDescription || "").trim().slice(0, 400) || `Fresh Grade ${data.grade || "A"} ${cleanName} from ${farmerProfile.farmName}.`,
      farmerCoversDelivery: deliveryScope !== "PICKUP_ONLY",
      deliveryScope,
      deliveryDestinations: deliveryDestinations || null,
      pickupOutletId: pickupOutletId || null,
      pickupOutletName: pickupOutletName || null,
      pickupOutletCounty: pickupOutletCounty || null,
      pickupOutletAddress: pickupOutletAddress || null,
      imageDataUrl: cleanImg,
      active: data.active !== false,
      updatedAt: serverTimestamp(),
    };
    await updateDoc(doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId), updatePayload);
    return listingId;
  }

  const payload = {
    name: cleanName,
    category: data.category || "VEGETABLES",
    grade: data.grade || "A",
    unit: cleanUnit,
    approvedPriceKsh: price,
    availableQuantity: qty,
    initialQuantity: qty,
    shortDescription: String(data.shortDescription || "").trim().slice(0, 400) || `Fresh Grade ${data.grade || "A"} ${cleanName} from ${farmerProfile.farmName}.`,
    active: true,
    farmerUid: user.uid,
    farmName: String(farmerProfile.farmName || "Verified Farm").trim().slice(0, 100),
    farmerCounty: String(farmerProfile.county || "Nairobi").trim(),
    farmerCoversDelivery: deliveryScope !== "PICKUP_ONLY",
    deliveryScope,
    farmerListing: true,
    verificationStatus: "VERIFIED",
    imageDataUrl: cleanImg,
    publishedAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (deliveryDestinations) payload.deliveryDestinations = deliveryDestinations;
  if (pickupOutletId) payload.pickupOutletId = pickupOutletId;
  if (pickupOutletName) payload.pickupOutletName = pickupOutletName;
  if (pickupOutletCounty) payload.pickupOutletCounty = pickupOutletCounty;
  if (pickupOutletAddress) payload.pickupOutletAddress = pickupOutletAddress;
  await setDoc(doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId), payload);
  return listingId;
}

export async function deleteFarmerProduct(listingId) {
  await deleteDoc(doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId));
}

export async function respondToAllocation(alloc, accept, refusalReason = "") {
  const status = accept ? "ACCEPTED" : "REFUSED";
  await updateDoc(doc(db, COLLECTIONS.FARMER_ORDER_ALLOCATIONS, alloc.id), {
    status,
    refusalReason: accept ? null : String(refusalReason || "Out of stock").trim().slice(0, 300),
    respondedAtMillis: Date.now(),
    invoiceIssued: Boolean(accept),
    updatedAt: serverTimestamp(),
  });
  await addDoc(collection(db, COLLECTIONS.BUYER_NOTIFICATIONS), {
    buyerUid: alloc.buyerUid,
    orderId: alloc.orderId,
    title: accept ? `${alloc.farmName} accepted your order` : `${alloc.farmName} declined your order`,
    message: accept
      ? `Order ${alloc.orderId} accepted by ${alloc.farmName}. Once all farmers accept, your invoice is ready.`
      : `Order ${alloc.orderId}: ${alloc.farmName} declined (${refusalReason || "Out of stock"}). Open your order to remove or choose an alternative.`,
    type: "ORDER_STATUS",
    read: false,
    createdAt: serverTimestamp(),
  }).catch(() => {});
}

export async function cancelRefusedAllocation(alloc) {
  await updateDoc(doc(db, COLLECTIONS.FARMER_ORDER_ALLOCATIONS, alloc.id), {
    status: "BUYER_CANCELLED",
    updatedAt: serverTimestamp(),
  });
}

export async function submitPaymentClaim(user, data) {
  if (!user) throw new Error("Sign in first.");
  const extractedCode = data.channel === "MPESA_FORWARDED_SMS" ? extractMpesaCode(data.mpesaMessage) : null;
  await addDoc(collection(db, COLLECTIONS.PAYMENT_CLAIMS), {
    orderId: data.orderId,
    buyerUid: user.uid,
    buyerName: String(data.buyerName || user.displayName || "Buyer").trim().slice(0, 100),
    channel: data.channel,
    amountKsh: Math.max(1, Math.round(Number(data.amountKsh || 0))),
    mpesaMessage: data.mpesaMessage ? String(data.mpesaMessage).trim().slice(0, 1000) : null,
    extractedCode,
    chequeNumber: data.chequeNumber ? String(data.chequeNumber).trim().slice(0, 80) : null,
    bankName: data.bankName ? String(data.bankName).trim().slice(0, 100) : null,
    bankAccountNumber: data.bankAccountNumber ? String(data.bankAccountNumber).trim().slice(0, 60) : null,
    bankBranch: data.bankBranch ? String(data.bankBranch).trim().slice(0, 100) : null,
    status: "PENDING_REVIEW",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return extractedCode;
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

export async function setProductVerificationStatus(listingId, newStatus, active) {
  await updateDoc(doc(db, COLLECTIONS.PUBLIC_CATALOG, listingId), {
    verificationStatus: newStatus,
    active: Boolean(active),
    updatedAt: serverTimestamp(),
  });
}

export async function markAllocationPayoutPaid(alloc, payoutRef, payoutMethod = "M-Pesa B2C", payoutNote = "") {
  const cleanRef = String(payoutRef || "").trim().slice(0, 120);
  if (!cleanRef) throw new Error("Enter a payout reference code.");
  await updateDoc(doc(db, COLLECTIONS.FARMER_ORDER_ALLOCATIONS, alloc.id), {
    payoutStatus: "PAID",
    payoutRef: cleanRef,
    payoutMethod: String(payoutMethod || "M-Pesa B2C").trim().slice(0, 60),
    payoutNote: String(payoutNote || "").trim().slice(0, 300) || null,
    updatedAt: serverTimestamp(),
  });
}

async function autoQueueOrderAllocations(orderId) {
  try {
    const q = query(collection(db, COLLECTIONS.FARMER_ORDER_ALLOCATIONS), where("orderId", "==", orderId));
    const snap = await getDocs(q);
    if (snap.empty) return 0;
    const batch = writeBatch(db);
    let queued = 0;
    const now = Date.now();
    snap.forEach((d) => {
      const a = d.data();
      if (a.payoutStatus === "UNPAID") {
        batch.update(d.ref, {
          payoutStatus: "AUTO_PAYOUT_QUEUED",
          autoPayoutQueuedAtMillis: now,
          updatedAt: serverTimestamp(),
        });
        queued += 1;
      }
    });
    if (queued > 0) await batch.commit();
    return queued;
  } catch {
    return 0;
  }
}

export async function reviewPaymentClaim(adminUid, claim, confirm, note) {
  await updateDoc(doc(db, COLLECTIONS.PAYMENT_CLAIMS, claim.id), {
    status: confirm ? "CONFIRMED" : "REJECTED",
    reviewNote: String(note || "").trim().slice(0, 300),
    reviewedByUid: adminUid,
    updatedAt: serverTimestamp(),
  });
  if (confirm) {
    const orderRef = doc(db, COLLECTIONS.BUYER_ORDERS, claim.orderId);
    const snap = await getDoc(orderRef);
    if (snap.exists()) {
      const o = snap.data();
      const paid = Number(o.totalKsh || 0);
      await updateDoc(orderRef, {
        paymentStatus: "PAID",
        paidAmountKsh: paid,
        balanceDueKsh: 0,
        paymentReference: claim.extractedCode || claim.chequeNumber || "CLAIM_CONFIRMED",
        relabelNote: note || "Confirmed from payment claim",
        updatedAt: serverTimestamp(),
      });
      await autoQueueOrderAllocations(claim.orderId);
    }
  }
}

export async function relabelOrderPaymentStatus(order, markAsPaid, reference, note) {
  const total = Number(order.totalKsh || 0);
  await updateDoc(doc(db, COLLECTIONS.BUYER_ORDERS, order.id), {
    paymentStatus: markAsPaid ? "PAID" : "UNPAID",
    paidAmountKsh: markAsPaid ? total : 0,
    balanceDueKsh: markAsPaid ? 0 : total,
    paymentReference: reference ? String(reference).trim().slice(0, 100) : order.paymentReference || null,
    relabelNote: String(note || (markAsPaid ? "Manually marked Paid" : "Manually marked Unpaid")).trim().slice(0, 300),
    updatedAt: serverTimestamp(),
  });
  if (markAsPaid) {
    await autoQueueOrderAllocations(order.orderId || order.id);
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

export async function setSmsNotificationsEnabled(user, enabled) {
  if (!user) throw new Error("Please sign in as Super Admin.");
  const now = Date.now();
  await setDoc(
    doc(db, COLLECTIONS.PLATFORM_CONFIG, "global"),
    {
      smsNotificationsEnabled: Boolean(enabled),
      updatedAtMillis: now,
      updatedByUid: user.uid,
      updatedByEmail: user.email || "",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await addDoc(collection(db, COLLECTIONS.ADMIN_AUDIT_LOGS), {
    actionType: "SMS_TOGGLE_CHANGED",
    entityType: "PLATFORM_CONFIG",
    entityId: "global",
    summary: enabled
      ? "Super Admin enabled SMS order notifications."
      : "Super Admin disabled SMS order notifications (email-first mode).",
    actorUid: user.uid,
    actorEmail: user.email || "",
    createdAtMillis: now,
    createdAt: serverTimestamp(),
  }).catch(() => {});
}

export async function saveCompanyPaymentConfig(user, data) {
  if (!user) throw new Error("Please sign in as Super Admin.");
  const paybillNumber = String(data.paybillNumber || "").trim().slice(0, 20);
  const paybillAccountName = String(data.paybillAccountName || "").trim().slice(0, 100);
  const bankName = String(data.bankName || "").trim().slice(0, 100);
  const bankAccountName = String(data.bankAccountName || "").trim().slice(0, 100);
  const bankAccountNumber = String(data.bankAccountNumber || "").trim().slice(0, 40);
  const bankBranch = String(data.bankBranch || "").trim().slice(0, 80);
  const depositPercent = Math.max(1, Math.min(99, Math.round(Number(data.defaultDepositPercent || 50))));

  if (!paybillNumber && !bankAccountNumber) {
    throw new Error("Enter at least an M-Pesa Paybill number or a Bank Account number.");
  }

  await setDoc(doc(db, COLLECTIONS.PUBLIC_PAYMENT_CONFIG, "company"), {
    paybillNumber,
    paybillAccountName,
    bankName,
    bankAccountName,
    bankAccountNumber,
    bankBranch,
    defaultDepositPercent: depositPercent,
    darajaSandboxMode: true,
    etimsEnabled: false,
    bankWebhookProvider: "GENERIC_KENYA_BANK",
    bankWebhookEnabled: false,
    updatedByAdminUid: user.uid,
    updatedAt: serverTimestamp(),
  });
  await addDoc(collection(db, COLLECTIONS.ADMIN_AUDIT_LOGS), {
    actionType: "COMPANY_BANK_CONFIG_UPDATED",
    entityType: "PUBLIC_PAYMENT_CONFIG",
    entityId: "company",
    summary: `Updated company bank (${bankName}) and Paybill (${paybillNumber}) details.`,
    actorUid: user.uid,
    actorEmail: user.email || "",
    createdAtMillis: Date.now(),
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

// ---------------- PICKUP OUTLETS / SHOPS ----------------

export function subscribePickupOutlets(onData, onError = null) {
  return onSnapshot(
    collection(db, COLLECTIONS.PICKUP_OUTLETS),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => String(a.county || "").localeCompare(String(b.county || "")));
      onData(items);
    },
    (err) => {
      if (onError) onError(err);
      else onData([]);
    }
  );
}

export async function savePickupOutlet(data) {
  const name = String(data.name || "").trim().slice(0, 120);
  const county = String(data.county || "").trim().slice(0, 40);
  const address = String(data.address || "").trim().slice(0, 250);
  const hours = String(data.hours || "").trim().slice(0, 100);
  const phone = String(data.phone || "").trim().slice(0, 30);
  if (name.length < 2) throw new Error("Enter the outlet/shop name.");
  if (!KENYAN_COUNTIES.includes(county)) throw new Error("Select a valid county.");
  if (address.length < 3) throw new Error("Enter the outlet street address or landmark.");

  const outletId = data.id || `outlet-${Date.now()}-${Math.floor(Math.random() * 1000)}`;
  const ref = doc(db, COLLECTIONS.PICKUP_OUTLETS, outletId);
  const snap = await getDoc(ref);
  await setDoc(ref, {
    name,
    county,
    address,
    hours: hours || null,
    phone: phone || null,
    active: data.active !== false,
    createdAt: snap.exists() ? snap.data().createdAt || serverTimestamp() : serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return outletId;
}

export async function deletePickupOutlet(outletId) {
  await deleteDoc(doc(db, COLLECTIONS.PICKUP_OUTLETS, outletId));
}

// ---------------- REVIEWS & PRODUCT RATINGS ----------------

export function subscribeReviews(onData, onError = null) {
  return onSnapshot(
    collection(db, COLLECTIONS.REVIEWS),
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      onData(items);
    },
    (err) => {
      if (onError) onError(err);
      else onData([]);
    }
  );
}

export async function submitPlatformReview(user, { authorName, authorRole, rating, comment }) {
  if (!user) throw new Error("Sign in to submit a review.");
  const r = Math.max(1, Math.min(5, Math.round(Number(rating || 5))));
  const cleanComment = String(comment || "").trim().slice(0, 600);
  if (cleanComment.length < 3) throw new Error("Write at least a short review message.");
  await addDoc(collection(db, COLLECTIONS.REVIEWS), {
    type: "PLATFORM",
    authorUid: user.uid,
    authorName: String(authorName || user.displayName || "AgriConnect Member").trim().slice(0, 100),
    authorRole: authorRole === "FARMER" ? "FARMER" : "BUYER",
    rating: r,
    comment: cleanComment,
    createdAt: serverTimestamp(),
  });
}

export async function submitProductReview(user, { authorName, listingId, listingName, orderId, rating, comment }) {
  if (!user) throw new Error("Sign in as a buyer to rate this product.");
  const r = Math.max(1, Math.min(5, Math.round(Number(rating || 5))));
  const cleanComment = String(comment || "").trim().slice(0, 600);
  if (cleanComment.length < 3) throw new Error("Write a short comment about this product.");
  await addDoc(collection(db, COLLECTIONS.REVIEWS), {
    type: "PRODUCT",
    authorUid: user.uid,
    authorName: String(authorName || user.displayName || "Verified Buyer").trim().slice(0, 100),
    authorRole: "BUYER",
    rating: r,
    comment: cleanComment,
    listingId: String(listingId),
    listingName: String(listingName || "Produce").trim().slice(0, 100),
    orderId: String(orderId),
    createdAt: serverTimestamp(),
  });
}

export async function deleteReview(reviewId) {
  await deleteDoc(doc(db, COLLECTIONS.REVIEWS, reviewId));
}

export function subscribeFarmerNotifications(farmerUid, onData, onError = null) {
  if (!farmerUid) return () => {};
  const q = query(
    collection(db, COLLECTIONS.NOTIFICATION_OUTBOX),
    where("recipientUid", "==", farmerUid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const items = snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .filter((n) => n.channel === "IN_APP")
        .sort((a, b) => (b.createdAt?.seconds || 0) - (a.createdAt?.seconds || 0));
      onData(items);
    },
    (err) => {
      if (onError) onError(err);
      else onData([]);
    }
  );
}

export async function markNotificationRead(notifId) {
  await updateDoc(doc(db, COLLECTIONS.NOTIFICATION_OUTBOX, notifId), {
    status: "READ",
  }).catch(() => {});
}


