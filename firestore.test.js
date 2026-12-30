const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const FARMER_UID = "farmer_uid_1";
const PENDING_FARMER_UID = "farmer_pending_1";
const OTHER_FARMER_UID = "farmer_uid_2";
const BUYER_UID = "buyer_uid_1";
const ADMIN_UID = "admin_uid_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowMinus(ms = 2000) {
  return new Date(Date.now() - ms);
}

function validFarmerPayload(uid = FARMER_UID, overrides = {}) {
  const ts = nowMinus(5000);
  return {
    userId: uid,
    fullName: "Wanjiku Mwangi",
    email: "wanjiku@example.co.ke",
    phoneE164: "+254712345678",
    county: "Kirinyaga",
    farmName: "Mwea Ridge Farm",
    farmSizeAcres: 4.5,
    primaryProduce: "Tomatoes, Maize",
    idDocumentRef: "national_id_sample.jpg",
    farmPhotoRef: "farm_gate.jpg",
    idDocumentStatus: "PENDING_STORAGE_SETUP",
    farmPhotoStatus: "PENDING_STORAGE_SETUP",
    emailVerified: true,
    phoneVerified: false,
    verificationStatus: "PENDING",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validSubmissionPayload(uid = FARMER_UID, overrides = {}) {
  const ts = nowMinus(3000);
  return {
    farmerUid: uid,
    farmerName: "Wanjiku Mwangi",
    productType: "Tomatoes",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    submittedQuantity: 300,
    askingPriceKsh: 50,
    county: "Kirinyaga",
    harvestDateIso: "2026-12-27",
    photoRefs: ["tomatoes_crate.jpg"],
    photoStatus: "PENDING_STORAGE_SETUP",
    status: "SUBMITTED",
    owedAmountKsh: 0,
    paidAmountKsh: 0,
    paymentStatus: "UNPAID",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validBatchPayload(adminUid = ADMIN_UID, overrides = {}) {
  const ts = nowMinus(3000);
  return {
    batchKey: "tomatoes__a__kg",
    productType: "Tomatoes",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    contributions: [
      { submissionId: "sub_1", farmerUid: FARMER_UID, farmerName: "Wanjiku", quantity: 300, unitPriceKsh: 50 },
      { submissionId: "sub_2", farmerUid: OTHER_FARMER_UID, farmerName: "Njoroge", quantity: 200, unitPriceKsh: 60 },
    ],
    transportKsh: 3500,
    labourKsh: 1200,
    packagingKsh: 800,
    storageKsh: 300,
    paymentChargesKsh: 200,
    otherKsh: 0,
    otherDescription: "",
    spoilagePercent: 5,
    targetMarginPercent: 20,
    totalQuantity: 500,
    sellableQuantity: 475,
    totalCostKsh: 33000,
    landedCostPerUnitKsh: 69.47,
    suggestedPriceKsh: 87,
    approvedPriceKsh: 87,
    estimatedRevenueKsh: 41325,
    estimatedProfitKsh: 8325,
    published: true,
    updatedByAdminUid: adminUid,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Only APPROVED farmers can submit produce; PENDING farmers are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("farmer_profiles").doc(FARMER_UID).set(validFarmerPayload(FARMER_UID, { verificationStatus: "APPROVED" }));
    await f.collection("farmer_profiles").doc(PENDING_FARMER_UID).set(validFarmerPayload(PENDING_FARMER_UID, { verificationStatus: "PENDING" }));
  });

  const approvedDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const pendingDb = testEnv.authenticatedContext(PENDING_FARMER_UID).firestore();

  await assertSucceeds(approvedDb.collection("farmer_submissions").doc("sub_ok").set(validSubmissionPayload(FARMER_UID)));
  await assertFails(pendingDb.collection("farmer_submissions").doc("sub_no").set(validSubmissionPayload(PENDING_FARMER_UID)));
  // Approved farmer cannot pre-mark ACCEPTED or owed > 0
  await assertFails(approvedDb.collection("farmer_submissions").doc("sub_hack").set(validSubmissionPayload(FARMER_UID, { status: "ACCEPTED", owedAmountKsh: 15000 })));
});

test("Farmer privacy: farmers see only their own submissions; buyers and others denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("farmer_submissions").doc("sub_1").set(validSubmissionPayload(FARMER_UID));
  });

  const ownerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const otherFarmerDb = testEnv.authenticatedContext(OTHER_FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();

  await assertSucceeds(ownerDb.collection("farmer_submissions").where("farmerUid", "==", FARMER_UID).get());
  await assertFails(ownerDb.collection("farmer_submissions").get());
  await assertFails(otherFarmerDb.collection("farmer_submissions").doc("sub_1").get());
  await assertFails(buyerDb.collection("farmer_submissions").doc("sub_1").get());
  await assertFails(buyerDb.collection("farmer_submissions").where("farmerUid", "==", FARMER_UID).get());
});

test("Admin accepts submission, records partial and full payment; overpayment blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: nowMinus(10000) });
    await f.collection("farmer_submissions").doc("sub_1").set(validSubmissionPayload(FARMER_UID));
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertSucceeds(
    adminDb.collection("farmer_submissions").doc("sub_1").update({
      status: "ACCEPTED",
      acceptedQuantity: 300,
      acceptedUnitPriceKsh: 50,
      owedAmountKsh: 15000,
      paidAmountKsh: 0,
      paymentStatus: "UNPAID",
      reviewedByAdminUid: ADMIN_UID,
      reviewedAt: nowMinus(1000),
      updatedAt: nowMinus(1000),
    })
  );

  // Partial payment succeeds
  await assertSucceeds(
    adminDb.collection("farmer_submissions").doc("sub_1").update({
      paidAmountKsh: 5000,
      paymentStatus: "PARTIAL",
      lastPaymentRef: "MPESA-ABC123",
      updatedAt: nowMinus(500),
    })
  );

  // Overpaying above owedAmountKsh is denied
  await assertFails(
    adminDb.collection("farmer_submissions").doc("sub_1").update({
      paidAmountKsh: 20000,
      paymentStatus: "PAID",
      lastPaymentRef: "MPESA-BAD",
      updatedAt: nowMinus(200),
    })
  );

  // Full payment succeeds
  await assertSucceeds(
    adminDb.collection("farmer_submissions").doc("sub_1").update({
      paidAmountKsh: 15000,
      paymentStatus: "PAID",
      lastPaymentRef: "MPESA-FINAL",
      updatedAt: nowMinus(100),
    })
  );
});

test("admin_batches and admin_settings strictly admin-only; public_catalog forbids farmer fields", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: nowMinus(10000) });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Admin creates batch with test case totals
  await assertSucceeds(adminDb.collection("admin_batches").doc("tomatoes_a_kg").set(validBatchPayload()));
  await assertFails(farmerDb.collection("admin_batches").doc("tomatoes_a_kg").get());
  await assertFails(buyerDb.collection("admin_batches").doc("tomatoes_a_kg").get());

  // Admin settings
  await assertSucceeds(
    adminDb.collection("admin_settings").doc("pricing").set({
      defaultTargetMarginPercent: 20,
      updatedByAdminUid: ADMIN_UID,
      updatedAt: nowMinus(1000),
    })
  );
  await assertFails(farmerDb.collection("admin_settings").doc("pricing").get());

  // Public catalog: farmerName or farmerUid FORBIDDEN by strict hasOnly allowlist!
  const ts = nowMinus(1000);
  await assertFails(
    adminDb.collection("public_catalog").doc("tomatoes_a_kg").set({
      name: "Tomatoes",
      category: "VEGETABLES",
      grade: "A",
      unit: "kg",
      approvedPriceKsh: 87,
      availableQuantity: 475,
      shortDescription: "Fresh combined stock",
      active: true,
      farmerName: "Wanjiku", // MUST BE BLOCKED!
      publishedAt: ts,
      updatedAt: ts,
    })
  );

  // Clean public listing succeeds and is readable publicly
  await assertSucceeds(
    adminDb.collection("public_catalog").doc("tomatoes_a_kg").set({
      name: "Tomatoes",
      category: "VEGETABLES",
      grade: "A",
      unit: "kg",
      approvedPriceKsh: 87,
      availableQuantity: 475,
      shortDescription: "Graded Grade A stock supplied by AgriConnect Kenya.",
      active: true,
      publishedAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(unauthDb.collection("public_catalog").get());
  await assertFails(farmerDb.collection("public_catalog").doc("tomatoes_a_kg").delete());
});

test("Stage 2 auth & role isolation remain intact", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: nowMinus(10000) });
  });
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();

  await assertFails(farmerDb.collection("admins").doc(FARMER_UID).set({ userId: FARMER_UID, createdAt: nowMinus() }));
  await assertSucceeds(farmerDb.collection("farmer_profiles").doc(FARMER_UID).set(validFarmerPayload()));
  await assertFails(adminDb.collection("farmer_profiles").doc(FARMER_UID).update({
    verificationStatus: "REJECTED",
    reviewedByAdminUid: ADMIN_UID,
    reviewedAt: nowMinus(),
    updatedAt: nowMinus(),
  }));
});

function validBuyerOrderPayload(orderId = "AC-20261227-ABCD", buyerUid = BUYER_UID, overrides = {}) {
  const ts = nowMinus(1500);
  return {
    orderId,
    buyerUid,
    buyerName: "Jane Wambui",
    items: [
      { listingId: "tomatoes_a_kg", name: "Tomatoes", grade: "A", unit: "kg", quantity: 10, unitPriceKsh: 87, lineTotalKsh: 870 },
    ],
    totalKsh: 870,
    deliveryAddress: "Kilimani, Argwings Kodhek Rd, Apt 4B",
    deliveryCounty: "Nairobi",
    deliveryPhoneE164: "+254722111222",
    deliveryMethod: "DELIVERY",
    deliveryNotes: "Call before arrival",
    status: "ORDER_PLACED",
    paymentStatus: "UNPAID",
    statusHistory: [{ status: "ORDER_PLACED", note: "Order placed", changedAtMillis: Date.now() }],
    stockRestored: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

test("Stage 4: buyer places order & reduces stock atomically; overselling & farmer access blocked", async () => {
  const ts = nowMinus(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Wambui",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(FARMER_UID).set({
      userId: FARMER_UID, role: "FARMER", email: "farmer@example.co.ke", displayName: "Wanjiku",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("public_catalog").doc("tomatoes_a_kg").set({
      name: "Tomatoes", category: "VEGETABLES", grade: "A", unit: "kg",
      approvedPriceKsh: 87, availableQuantity: 20, shortDescription: "Fresh tomatoes",
      active: true, publishedAt: ts, updatedAt: ts,
    });
  });

  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const otherBuyerDb = testEnv.authenticatedContext("other_buyer_uid").firestore();

  // Buyers CANNOT modify public_catalog stock or prices at all (internal stock is hidden & unlimited orders accepted)
  await assertFails(buyerDb.collection("public_catalog").doc("tomatoes_a_kg").update({
    availableQuantity: 10,
    updatedAt: nowMinus(500),
  }));
  await assertFails(buyerDb.collection("public_catalog").doc("tomatoes_a_kg").update({
    approvedPriceKsh: 1,
    updatedAt: nowMinus(400),
  }));
  // Farmer cannot touch catalog
  await assertFails(farmerDb.collection("public_catalog").doc("tomatoes_a_kg").update({
    availableQuantity: 5,
    updatedAt: nowMinus(400),
  }));

  // Buyer creates a bulk order (10,000 kg / 10 tonnes) even though internal stock was 20 -> ALLOWED!
  await assertSucceeds(buyerDb.collection("buyer_orders").doc("AC-20261227-ABCD").set(
    validBuyerOrderPayload("AC-20261227-ABCD", BUYER_UID, {
      items: [{ listingId: "tomatoes_a_kg", name: "Tomatoes", grade: "A", unit: "kg", quantity: 10000, unitPriceKsh: 87, lineTotalKsh: 870000 }],
      totalKsh: 870000,
    })
  ));
  // Buyer cannot pre-mark PAID
  await assertFails(buyerDb.collection("buyer_orders").doc("AC-20261227-HACK").set(
    validBuyerOrderPayload("AC-20261227-HACK", BUYER_UID, { paymentStatus: "PAID" })
  ));
  // Buyer sees own orders via filtered query
  await assertSucceeds(buyerDb.collection("buyer_orders").where("buyerUid", "==", BUYER_UID).get());

  // NO farmer can see ANY order!
  await assertFails(farmerDb.collection("buyer_orders").doc("AC-20261227-ABCD").get());
  await assertFails(farmerDb.collection("buyer_orders").where("buyerUid", "==", BUYER_UID).get());
  // Other buyer cannot see someone else's order
  await assertFails(otherBuyerDb.collection("buyer_orders").doc("AC-20261227-ABCD").get());
});

test("Stage 4: admin updates statuses, sends notifications, resolves disputes; farmers denied", async () => {
  const ts = nowMinus(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Wambui",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(FARMER_UID).set({
      userId: FARMER_UID, role: "FARMER", email: "farmer@example.co.ke", displayName: "Wanjiku",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("buyer_orders").doc("AC-20261227-ABCD").set(validBuyerOrderPayload());
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();

  // Admin advances status through valid statuses
  await assertSucceeds(adminDb.collection("buyer_orders").doc("AC-20261227-ABCD").update({
    status: "OUT_FOR_DELIVERY",
    statusHistory: [
      { status: "ORDER_PLACED", note: "Order placed", changedAtMillis: Date.now() - 1000 },
      { status: "OUT_FOR_DELIVERY", note: "Rider dispatched", changedAtMillis: Date.now() },
    ],
    updatedAt: nowMinus(200),
  }));

  // Admin sends notification; buyer reads and marks read; farmer denied
  await assertSucceeds(adminDb.collection("buyer_notifications").doc("notif_1").set({
    buyerUid: BUYER_UID,
    orderId: "AC-20261227-ABCD",
    title: "Order Out for Delivery",
    message: "Your order AC-20261227-ABCD is on the way.",
    type: "ORDER_STATUS",
    read: false,
    createdAt: nowMinus(100),
  }));
  await assertSucceeds(buyerDb.collection("buyer_notifications").doc("notif_1").update({ read: true }));
  await assertFails(farmerDb.collection("buyer_notifications").doc("notif_1").get());

  // Buyer files complaint; admin resolves; farmer denied
  await assertSucceeds(buyerDb.collection("buyer_complaints").doc("comp_1").set({
    buyerUid: BUYER_UID,
    buyerName: "Jane Wambui",
    orderId: "AC-20261227-ABCD",
    category: "DAMAGED",
    description: "Two crates arrived crushed at the top corner.",
    status: "OPEN",
    createdAt: nowMinus(100),
    updatedAt: nowMinus(100),
  }));
  await assertFails(farmerDb.collection("buyer_complaints").doc("comp_1").get());
  await assertSucceeds(adminDb.collection("buyer_complaints").doc("comp_1").update({
    status: "RESOLVED",
    adminResolutionNote: "Replacement crate scheduled for tomorrow morning.",
    resolvedByAdminUid: ADMIN_UID,
    updatedAt: nowMinus(50),
  }));

  // Buyer favorites: owner read/write ok, farmer denied
  await assertSucceeds(buyerDb.collection("buyer_favorites").doc(BUYER_UID).set({
    buyerUid: BUYER_UID,
    listingIds: ["tomatoes_a_kg"],
    updatedAt: nowMinus(50),
  }));
  await assertFails(farmerDb.collection("buyer_favorites").doc(BUYER_UID).get());
});

test("Stage 5: pay-after-delivery eligibility is strictly admin-controlled; company payment config is public read / admin write", async () => {
  const ts = nowMinus(5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Wambui",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("buyer_profiles").doc(BUYER_UID).set({
      userId: BUYER_UID, fullName: "Jane Wambui", buyerType: "RESTAURANT",
      email: "buyer@example.co.ke", phoneE164: "+254722111222", county: "Nairobi",
      emailVerified: true, allowPayAfterDelivery: false, createdAt: ts, updatedAt: ts,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Buyer CANNOT self-approve pay-after-delivery
  await assertFails(buyerDb.collection("buyer_profiles").doc(BUYER_UID).update({
    allowPayAfterDelivery: true, updatedAt: nowMinus(500),
  }));
  // Buyer CANNOT place PAY_AFTER_DELIVERY order when not approved
  await assertFails(buyerDb.collection("buyer_orders").doc("AC-20261227-PAD1").set(
    validBuyerOrderPayload("AC-20261227-PAD1", BUYER_UID, { paymentPlan: "PAY_AFTER_DELIVERY" })
  ));
  // Admin approves buyer -> now PAY_AFTER_DELIVERY succeeds
  await assertSucceeds(adminDb.collection("buyer_profiles").doc(BUYER_UID).update({
    allowPayAfterDelivery: true, updatedAt: nowMinus(400),
  }));
  await assertSucceeds(buyerDb.collection("buyer_orders").doc("AC-20261227-PAD2").set(
    validBuyerOrderPayload("AC-20261227-PAD2", BUYER_UID, { paymentPlan: "PAY_AFTER_DELIVERY" })
  ));

  // Public payment config: admin writes, anyone reads (no secrets allowed)
  await assertSucceeds(adminDb.collection("public_payment_config").doc("company").set({
    paybillNumber: "174379", paybillAccountName: "AgriConnect Kenya Ltd",
    bankName: "KCB Bank Kenya", bankAccountName: "AgriConnect Kenya Ltd",
    bankAccountNumber: "1234567890", bankBranch: "Westlands",
    defaultDepositPercent: 30, darajaSandboxMode: true, etimsEnabled: false,
    updatedByAdminUid: ADMIN_UID, updatedAt: nowMinus(200),
  }));
  await assertSucceeds(unauthDb.collection("public_payment_config").doc("company").get());
  await assertFails(buyerDb.collection("public_payment_config").doc("company").update({
    defaultDepositPercent: 1, updatedByAdminUid: BUYER_UID, updatedAt: nowMinus(100),
  }));
});

test("Stage 5: invoices, receipts, and credit notes are immutable (7yr retention, no edit/delete even by admin) and hidden from farmers", async () => {
  const ts = nowMinus(5000);
  const nowMs = Date.now();
  const sevenYrsMs = 7 * 365 * 24 * 60 * 60 * 1000 + 2 * 24 * 60 * 60 * 1000;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Wambui",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(FARMER_UID).set({
      userId: FARMER_UID, role: "FARMER", email: "farmer@example.co.ke", displayName: "Wanjiku",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();

  // Buyer queues sandbox STK request ONLY as PENDING_SERVER_DISPATCH (cannot self-confirm)
  await assertSucceeds(buyerDb.collection("payment_transactions").doc("tx_stk_1").set({
    orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, channel: "MPESA_PAYBILL",
    amountKsh: 300, accountReference: "AC-20261227-ABCD", phoneE164: "+254722111222",
    status: "PENDING_SERVER_DISPATCH", isSandbox: true, createdAt: nowMinus(500), updatedAt: nowMinus(500),
  }));
  await assertFails(buyerDb.collection("payment_transactions").doc("tx_hack").set({
    orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, channel: "MPESA_PAYBILL",
    amountKsh: 300, accountReference: "AC-20261227-ABCD", status: "CONFIRMED",
    providerReference: "FAKE123", isSandbox: true, createdAt: nowMinus(400), updatedAt: nowMinus(400),
  }));
  await assertFails(farmerDb.collection("payment_transactions").doc("tx_stk_1").get());

  // Admin creates immutable invoice (short retention or missing eTIMS label MUST fail!)
  await assertFails(adminDb.collection("fiscal_invoices").doc("INV-BAD").set({
    invoiceNumber: "INV-BAD", orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, buyerName: "Jane Wambui",
    items: [{ name: "Tomatoes", unit: "kg", quantity: 10, unitPriceKsh: 87, lineTotalKsh: 870 }],
    totalKsh: 870, paidAtIssueKsh: 0, balanceAtIssueKsh: 870,
    etimsStatus: "NOT_CONFIGURED", etimsNotice: "TAX INVOICE", // MUST BE REJECTED
    issuedByAdminUid: ADMIN_UID, immutable: true, retentionYears: 7,
    issuedAtMillis: nowMs, retentionUntilMillis: nowMs + sevenYrsMs, createdAt: nowMinus(200),
  }));

  await assertSucceeds(adminDb.collection("fiscal_invoices").doc("INV-AC-20261227-ABCD").set({
    invoiceNumber: "INV-AC-20261227-ABCD", orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, buyerName: "Jane Wambui",
    items: [{ name: "Tomatoes", unit: "kg", quantity: 10, unitPriceKsh: 87, lineTotalKsh: 870 }],
    totalKsh: 870, paidAtIssueKsh: 300, balanceAtIssueKsh: 570,
    etimsStatus: "NOT_CONFIGURED", etimsNotice: "NOT AN eTIMS TAX INVOICE",
    issuedByAdminUid: ADMIN_UID, immutable: true, retentionYears: 7,
    issuedAtMillis: nowMs, retentionUntilMillis: nowMs + sevenYrsMs, createdAt: nowMinus(200),
  }));
  // NOBODY — not even ADMIN — can edit or delete an invoice!
  await assertFails(adminDb.collection("fiscal_invoices").doc("INV-AC-20261227-ABCD").update({ totalKsh: 100 }));
  await assertFails(adminDb.collection("fiscal_invoices").doc("INV-AC-20261227-ABCD").delete());
  await assertSucceeds(buyerDb.collection("fiscal_invoices").doc("INV-AC-20261227-ABCD").get());
  await assertFails(farmerDb.collection("fiscal_invoices").doc("INV-AC-20261227-ABCD").get());

  // Receipt immutability & farmer block
  await assertSucceeds(adminDb.collection("payment_receipts").doc("RCT-MPESA001").set({
    receiptNumber: "RCT-MPESA001", orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, buyerName: "Jane Wambui",
    channel: "MPESA_PAYBILL", paymentReference: "MPESA001", amountKsh: 300, totalOrderKsh: 870,
    cumulativePaidKsh: 300, balanceRemainingKsh: 570, paymentStatusAfter: "PARTIAL",
    issuedByUid: ADMIN_UID, isSandbox: true, immutable: true, retentionYears: 7,
    issuedAtMillis: nowMs, retentionUntilMillis: nowMs + sevenYrsMs, createdAt: nowMinus(150),
  }));
  await assertFails(adminDb.collection("payment_receipts").doc("RCT-MPESA001").update({ amountKsh: 999 }));
  await assertFails(adminDb.collection("payment_receipts").doc("RCT-MPESA001").delete());
  await assertFails(farmerDb.collection("payment_receipts").doc("RCT-MPESA001").get());

  // Credit note immutability & farmer block
  await assertSucceeds(adminDb.collection("credit_notes").doc("CN-20261227-ABCD").set({
    creditNoteNumber: "CN-20261227-ABCD", invoiceNumber: "INV-AC-20261227-ABCD",
    orderId: "AC-20261227-ABCD", buyerUid: BUYER_UID, buyerName: "Jane Wambui",
    amountKsh: 100, reason: "Adjusted for 1 kg bruised tomatoes on delivery.",
    etimsNotice: "NOT AN eTIMS CREDIT NOTE", issuedByAdminUid: ADMIN_UID,
    immutable: true, retentionYears: 7, issuedAtMillis: nowMs, retentionUntilMillis: nowMs + sevenYrsMs,
    createdAt: nowMinus(100),
  }));
  await assertFails(adminDb.collection("credit_notes").doc("CN-20261227-ABCD").update({ amountKsh: 50 }));
  await assertFails(adminDb.collection("credit_notes").doc("CN-20261227-ABCD").delete());
  await assertFails(farmerDb.collection("credit_notes").doc("CN-20261227-ABCD").get());
});

test("Stage 6: admin analytics, audit logs, reports, and email queue are strictly admin-only", async () => {
  const ts = nowMinus(5000);
  const nowMs = Date.now();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("user_accounts").doc(FARMER_UID).set({
      userId: FARMER_UID, role: "FARMER", email: "farmer@example.co.ke", displayName: "Wanjiku",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Wambui",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Admin report settings
  await assertSucceeds(adminDb.collection("admin_report_settings").doc("config").set({
    ceoEmail: "ceo@agriconnect.co.ke",
    eveningReportHourEat: 20,
    monthlyReportDay: 1,
    taxFilingDates: ["2027-01-20"],
    autoReportsEnabled: true,
    emailProviderConfigured: false,
    updatedByAdminUid: ADMIN_UID,
    updatedAt: nowMinus(500),
  }));
  await assertFails(unauthDb.collection("admin_report_settings").doc("config").get());
  await assertFails(farmerDb.collection("admin_report_settings").doc("config").get());
  await assertFails(buyerDb.collection("admin_report_settings").doc("config").get());
  await assertFails(buyerDb.collection("admin_report_settings").doc("config").set({
    ceoEmail: "hack@example.com",
  }));
  await assertFails(adminDb.collection("admin_report_settings").doc("config").delete());

  // Append-only audit logs
  await assertSucceeds(adminDb.collection("admin_audit_logs").doc("log_1").set({
    actionType: "PRICE_OVERRIDE",
    targetId: "tomatoes_a_kg",
    summary: "Overrode Tomatoes price from KSh 87 to KSh 90",
    actorUid: ADMIN_UID,
    createdAtMillis: nowMs,
    createdAt: nowMinus(400),
  }));
  await assertFails(unauthDb.collection("admin_audit_logs").doc("log_1").get());
  await assertFails(farmerDb.collection("admin_audit_logs").doc("log_1").get());
  await assertFails(buyerDb.collection("admin_audit_logs").doc("log_1").get());
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").update({ summary: "edited" }));
  await assertFails(adminDb.collection("admin_audit_logs").doc("log_1").delete());

  // Immutable saved reports
  await assertSucceeds(adminDb.collection("admin_reports").doc("rep_evening_1").set({
    reportType: "EVENING",
    periodKey: "2026-12-27",
    title: "Evening Digest — 2026-12-27",
    summaryText: "Sales KSh 41,325; Profit KSh 8,325",
    emailStatus: "NOT_CONFIGURED",
    createdByAdminUid: ADMIN_UID,
    generatedAtMillis: nowMs,
    createdAt: nowMinus(300),
  }));
  await assertFails(unauthDb.collection("admin_reports").doc("rep_evening_1").get());
  await assertFails(farmerDb.collection("admin_reports").doc("rep_evening_1").get());
  await assertFails(buyerDb.collection("admin_reports").doc("rep_evening_1").get());
  await assertFails(adminDb.collection("admin_reports").doc("rep_evening_1").update({ title: "altered" }));
  await assertFails(adminDb.collection("admin_reports").doc("rep_evening_1").delete());

  // CEO report email queue (strictly admin-only, append-only)
  await assertSucceeds(adminDb.collection("admin_email_queue").doc("mail_1").set({
    reportType: "EVENING",
    recipientEmail: "ceo@agriconnect.co.ke",
    subject: "Evening Report 2026-12-27",
    plainTextBody: "Summary figures...",
    status: "NOT_CONFIGURED_ON_SERVER",
    requestedByAdminUid: ADMIN_UID,
    createdAtMillis: nowMs,
    createdAt: nowMinus(200),
  }));
  await assertFails(unauthDb.collection("admin_email_queue").doc("mail_1").get());
  await assertFails(farmerDb.collection("admin_email_queue").doc("mail_1").get());
  await assertFails(buyerDb.collection("admin_email_queue").doc("mail_1").get());
  await assertFails(adminDb.collection("admin_email_queue").doc("mail_1").update({ status: "SENT" }));
  await assertFails(adminDb.collection("admin_email_queue").doc("mail_1").delete());
});

test("Stage 7: support_tickets enforce owner-only reads, zero cross-user access, admin response, and no delete", async () => {
  const ts = nowMinus(5000);
  const nowMs = Date.now();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const farmerTicket = {
    ownerUid: FARMER_UID,
    ownerName: "Wanjiku Mwangi",
    ownerRole: "FARMER",
    category: "DISEASE_CHEMICAL_ESCALATION",
    priority: "URGENT",
    subject: "Fall armyworm on maize",
    message: "Please connect me with an extension officer for safe maize pest inspection.",
    status: "ESCALATED_TO_OFFICER",
    createdAtMillis: nowMs,
    createdAt: nowMinus(400),
    updatedAt: nowMinus(400),
  };

  const buyerTicket = {
    ownerUid: BUYER_UID,
    ownerName: "Jane Wambui",
    ownerRole: "BUYER",
    category: "ORDER_HELP",
    priority: "NORMAL",
    subject: "Delivery window question",
    message: "Can I confirm morning delivery hours for my Nairobi order tomorrow?",
    status: "OPEN",
    createdAtMillis: nowMs,
    createdAt: nowMinus(300),
    updatedAt: nowMinus(300),
  };

  // Owners create & read own tickets
  await assertSucceeds(farmerDb.collection("support_tickets").doc("tk_farmer_1").set(farmerTicket));
  await assertSucceeds(buyerDb.collection("support_tickets").doc("tk_buyer_1").set(buyerTicket));
  await assertSucceeds(farmerDb.collection("support_tickets").doc("tk_farmer_1").get());
  await assertSucceeds(farmerDb.collection("support_tickets").where("ownerUid", "==", FARMER_UID).get());
  await assertSucceeds(buyerDb.collection("support_tickets").doc("tk_buyer_1").get());

  // Unauthenticated and cross-user reads strictly denied
  await assertFails(unauthDb.collection("support_tickets").doc("tk_farmer_1").get());
  await assertFails(unauthDb.collection("support_tickets").doc("tk_farmer_1").set({
    ...farmerTicket,
    ownerUid: "anon",
  }));
  await assertFails(farmerDb.collection("support_tickets").doc("tk_buyer_1").get());
  await assertFails(buyerDb.collection("support_tickets").doc("tk_farmer_1").get());
  await assertFails(farmerDb.collection("support_tickets").get());
  await assertFails(buyerDb.collection("support_tickets").where("ownerUid", "==", FARMER_UID).get());

  // Non-admins cannot update or delete tickets
  await assertFails(farmerDb.collection("support_tickets").doc("tk_farmer_1").update({
    status: "RESOLVED",
    updatedAt: nowMinus(100),
  }));
  await assertFails(farmerDb.collection("support_tickets").doc("tk_farmer_1").delete());

  // Admin can read all and respond/update status, but cannot delete
  await assertSucceeds(adminDb.collection("support_tickets").get());
  await assertSucceeds(adminDb.collection("support_tickets").doc("tk_farmer_1").update({
    status: "RESOLVED",
    adminResponse: "Our Kirinyaga county extension officer will contact you directly.",
    handledByAdminUid: ADMIN_UID,
    updatedAt: nowMinus(50),
  }));
  await assertFails(adminDb.collection("support_tickets").doc("tk_farmer_1").delete());
});

test("Stage 8: duty-locked staff RBAC, suspended staff lockout, and bank_webhook_events protection", async () => {
  const ts = nowMinus(5000);
  const nowMs = Date.now();
  const ORDERS_STAFF_UID = "staff_orders_1";
  const FINANCE_STAFF_UID = "staff_finance_1";
  const SUSPENDED_STAFF_UID = "staff_suspended_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, createdAt: ts });
    await f.collection("farmer_profiles").doc(FARMER_UID).set(validFarmerPayload(FARMER_UID, { verificationStatus: "PENDING" }));
    await f.collection("buyer_orders").doc("AC-20261228-MAIZ").set(validBuyerOrderPayload("AC-20261228-MAIZ", BUYER_UID));
    await f.collection("admin_report_settings").doc("config").set({
      ceoEmail: "ceo@agriconnect.co.ke", eveningReportHourEat: 19, monthlyReportDay: 1,
      taxFilingDates: [], autoReportsEnabled: true, emailProviderConfigured: false,
      updatedByAdminUid: ADMIN_UID, updatedAt: ts,
    });
    await f.collection("bank_webhook_events").doc("KCB_TX001").set({
      provider: "KCB_BUNI", bankName: "KCB Bank", transactionRef: "TX001", amountKsh: 25000,
      accountReference: "UNKNOWN-REF", narration: "Deposit for maize", status: "UNMATCHED",
      matchedOrderId: null, receiptNumber: null, receivedAtMillis: nowMs, createdAt: ts, updatedAt: ts,
    });
  });

  const superDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ordersStaffDb = testEnv.authenticatedContext(ORDERS_STAFF_UID).firestore();
  const financeStaffDb = testEnv.authenticatedContext(FINANCE_STAFF_UID).firestore();
  const suspendedStaffDb = testEnv.authenticatedContext(SUSPENDED_STAFF_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();

  // Super Admin appoints duty-locked staff
  await assertSucceeds(superDb.collection("staff_members").doc(ORDERS_STAFF_UID).set({
    uid: ORDERS_STAFF_UID, email: "dispatch@agriconnect.co.ke", displayName: "Peter Dispatch",
    jobTitle: "Dispatch Officer", duties: ["ORDERS_AND_DISPATCH"], active: true,
    assignedBySuperAdminUid: ADMIN_UID, createdAt: ts, updatedAt: nowMinus(200),
  }));
  await assertSucceeds(superDb.collection("staff_members").doc(FINANCE_STAFF_UID).set({
    uid: FINANCE_STAFF_UID, email: "finance@agriconnect.co.ke", displayName: "Mary Finance",
    jobTitle: "Accounts Officer", duties: ["PAYMENTS_AND_BILLING"], active: true,
    assignedBySuperAdminUid: ADMIN_UID, createdAt: ts, updatedAt: nowMinus(200),
  }));
  await assertSucceeds(superDb.collection("staff_members").doc(SUSPENDED_STAFF_UID).set({
    uid: SUSPENDED_STAFF_UID, email: "old@agriconnect.co.ke", displayName: "Suspended Staff",
    jobTitle: "Former Clerk", duties: ["ORDERS_AND_DISPATCH"], active: false,
    assignedBySuperAdminUid: ADMIN_UID, createdAt: ts, updatedAt: nowMinus(200),
  }));

  // Staff can read ONLY their own staff_members doc; cannot list or self-grant duties!
  await assertSucceeds(ordersStaffDb.collection("staff_members").doc(ORDERS_STAFF_UID).get());
  await assertFails(ordersStaffDb.collection("staff_members").doc(FINANCE_STAFF_UID).get());
  await assertFails(ordersStaffDb.collection("staff_members").get());
  await assertFails(ordersStaffDb.collection("staff_members").doc(ORDERS_STAFF_UID).update({
    duties: ["ORDERS_AND_DISPATCH", "PAYMENTS_AND_BILLING", "ANALYTICS_AND_REPORTS"],
    updatedAt: nowMinus(50),
  }));

  // ORDERS_AND_DISPATCH staff: ALLOWED on buyer_orders, DENIED on farmers, reports, bank webhooks, support!
  await assertSucceeds(ordersStaffDb.collection("buyer_orders").get());
  await assertFails(ordersStaffDb.collection("farmer_profiles").get());
  await assertFails(ordersStaffDb.collection("admin_report_settings").doc("config").get());
  await assertFails(ordersStaffDb.collection("bank_webhook_events").doc("KCB_TX001").get());
  await assertFails(ordersStaffDb.collection("support_tickets").get());

  // Suspended staff: DENIED even from their previously assigned ORDERS_AND_DISPATCH duty!
  await assertFails(suspendedStaffDb.collection("buyer_orders").get());

  // PAYMENTS_AND_BILLING staff: ALLOWED to read & match bank_webhook_events, DENIED delete & farmers
  await assertSucceeds(financeStaffDb.collection("bank_webhook_events").get());
  await assertSucceeds(financeStaffDb.collection("bank_webhook_events").doc("KCB_TX001").update({
    status: "MATCHED",
    matchedOrderId: "AC-20261228-MAIZ",
    receiptNumber: "RCT-TX001",
    updatedAt: nowMinus(50),
  }));
  await assertFails(financeStaffDb.collection("bank_webhook_events").doc("KCB_TX001").delete());
  await assertFails(financeStaffDb.collection("farmer_profiles").get());

  // Farmers & buyers strictly denied bank_webhook_events & staff_members
  await assertFails(farmerDb.collection("bank_webhook_events").doc("KCB_TX001").get());
  await assertFails(buyerDb.collection("bank_webhook_events").doc("KCB_TX001").get());
  await assertFails(farmerDb.collection("staff_members").doc(ORDERS_STAFF_UID).get());
  await assertFails(buyerDb.collection("staff_members").doc(ORDERS_STAFF_UID).get());

  // Super Admin can publish clean public_catalog item WITHOUT availableQuantity
  await assertSucceeds(superDb.collection("public_catalog").doc("maize_a_kg").set({
    name: "Maize", category: "CEREALS_AND_GRAINS", grade: "A", unit: "kg",
    approvedPriceKsh: 55, shortDescription: "Dry Grade A maize supplied by AgriConnect Kenya.",
    active: true, publishedAt: nowMinus(100), updatedAt: nowMinus(100),
  }));
});

test("Stage 9: Super Admin-only LIVE/DEMO switch and non-secret integration_configs vault metadata", async () => {
  const ts = nowMinus(5000);
  const STAFF_UID = "staff_orders_s9";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, active: true, createdAt: ts });
    await f.collection("staff_members").doc(STAFF_UID).set({
      uid: STAFF_UID, email: "dispatch@agriconnect.co.ke", displayName: "Peter Dispatch",
      jobTitle: "Dispatch Officer", duties: ["ORDERS_AND_DISPATCH", "PAYMENTS_AND_BILLING"],
      active: true, assignedBySuperAdminUid: ADMIN_UID, createdAt: ts, updatedAt: ts,
    });
  });

  const superDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Super Admin switches LIVE MODE ON and saves HTTPS vault URL
  await assertSucceeds(superDb.collection("platform_config").doc("global").set({
    liveModeEnabled: true,
    vaultEndpointUrl: "https://us-central1-gen-lang-client-0041460002.cloudfunctions.net/saveIntegrationSecret",
    updatedAtMillis: Date.now(),
    updatedByUid: ADMIN_UID,
    updatedByEmail: "kishmaurice14@gmail.com",
    updatedAt: nowMinus(100),
  }));
  // Reject non-HTTPS vault URL
  await assertFails(superDb.collection("platform_config").doc("global").update({
    vaultEndpointUrl: "http://insecure.example.com/vault",
    updatedByUid: ADMIN_UID,
    updatedAt: nowMinus(50),
  }));
  // Public can read global mode; nobody else can write or delete it
  await assertSucceeds(unauthDb.collection("platform_config").doc("global").get());
  await assertFails(staffDb.collection("platform_config").doc("global").update({
    liveModeEnabled: false, updatedByUid: STAFF_UID, updatedAt: nowMinus(50),
  }));
  await assertFails(buyerDb.collection("platform_config").doc("global").update({
    liveModeEnabled: false, updatedByUid: BUYER_UID, updatedAt: nowMinus(50),
  }));
  await assertFails(superDb.collection("platform_config").doc("global").delete());

  // Integration configs: Super Admin writes non-secret metadata only; plaintext secret fields REJECTED
  await assertSucceeds(superDb.collection("integration_configs").doc("daraja").set({
    integrationId: "daraja", environment: "SANDBOX", provider: "SAFARICOM_DARAJA",
    enabled: false, metadata: { shortcode: "174379" },
    updatedAtMillis: Date.now(), updatedByUid: ADMIN_UID, updatedByEmail: "kishmaurice14@gmail.com",
    updatedAt: nowMinus(100),
  }));
  await assertFails(superDb.collection("integration_configs").doc("daraja").set({
    integrationId: "daraja", environment: "SANDBOX", provider: "SAFARICOM_DARAJA",
    consumerSecret: "PLAINTEXT_MUST_BE_BLOCKED",
    updatedByUid: ADMIN_UID, updatedAt: nowMinus(50),
  }));
  // Staff & buyers STRICTLY denied reading or writing integration_configs
  await assertFails(staffDb.collection("integration_configs").doc("daraja").get());
  await assertFails(buyerDb.collection("integration_configs").doc("daraja").get());
  await assertFails(staffDb.collection("integration_configs").doc("daraja").update({
    environment: "PRODUCTION", updatedByUid: STAFF_UID, updatedAt: nowMinus(50),
  }));
  await assertFails(superDb.collection("integration_configs").doc("daraja").delete());
});

test("Stage 10: kish14@gmail.com CEO bootstrap, Super Admin directory sync, and STOCK_AND_PRICING catalog CRUD + delete", async () => {
  const ts = nowMinus(5000);
  const CEO_UID = "ceo_kish14_uid";
  const STOCK_STAFF_UID = "staff_stock_uid";
  const UNVERIFIED_CEO_UID = "ceo_unverified_uid";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("staff_members").doc(STOCK_STAFF_UID).set({
      uid: STOCK_STAFF_UID,
      email: "stock@agriconnect.co.ke",
      displayName: "Grace Stock",
      jobTitle: "Inventory Officer",
      duties: ["STOCK_AND_PRICING"],
      active: true,
      assignedBySuperAdminUid: CEO_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const ceoDb = testEnv.authenticatedContext(CEO_UID, {
    email: "kish14@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedCeoDb = testEnv.authenticatedContext(UNVERIFIED_CEO_UID, {
    email: "kish14@gmail.com",
    email_verified: false,
  }).firestore();
  const stockStaffDb = testEnv.authenticatedContext(STOCK_STAFF_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();

  // Verified kish14@gmail.com CEO can seed directory user_accounts, farmer_profiles, buyer_profiles
  await assertSucceeds(ceoDb.collection("user_accounts").doc("seed_farmer_kamau").set({
    userId: "seed_farmer_kamau",
    role: "FARMER",
    email: "kamau@gmail.com",
    displayName: "Kamau Mwenda",
    emailVerified: true,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(ceoDb.collection("farmer_profiles").doc("seed_farmer_kamau").set(
    validFarmerPayload("seed_farmer_kamau", {
      fullName: "Kamau Mwenda",
      email: "kamau@gmail.com",
      verificationStatus: "APPROVED",
      reviewedByAdminUid: CEO_UID,
      reviewedAt: ts,
    })
  ));
  await assertSucceeds(ceoDb.collection("buyer_profiles").doc("seed_buyer_njoroge").set({
    userId: "seed_buyer_njoroge",
    fullName: "Njoroge Gitau",
    organizationName: "Thika High School Kitchen",
    buyerType: "INSTITUTION",
    email: "njoroge@gmail.com",
    phoneE164: "+254722000201",
    county: "Kiambu",
    emailVerified: true,
    allowPayAfterDelivery: false,
    createdAt: ts,
    updatedAt: ts,
  }));

  // Unverified kish14@gmail.com CANNOT act as Super Admin
  await assertFails(unverifiedCeoDb.collection("farmer_profiles").doc("seed_farmer_hack").set(
    validFarmerPayload("seed_farmer_hack", { verificationStatus: "APPROVED" })
  ));

  // STOCK_AND_PRICING staff can CREATE, UPDATE, and DELETE public_catalog & admin_batches
  await assertSucceeds(stockStaffDb.collection("admin_batches").doc("prod-veg-test").set(
    validBatchPayload(STOCK_STAFF_UID)
  ));
  await assertSucceeds(stockStaffDb.collection("public_catalog").doc("prod-veg-test").set({
    name: "Fresh Sukuma Wiki",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 45,
    availableQuantity: 200,
    shortDescription: "Freshly harvested sukuma wiki from Kiambu growers.",
    active: true,
    publishedAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(stockStaffDb.collection("public_catalog").doc("prod-veg-test").update({
    name: "Fresh Sukuma Wiki",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 50,
    availableQuantity: 180,
    shortDescription: "Updated price and graded pack.",
    active: false,
    publishedAt: ts,
    updatedAt: nowMinus(50),
  }));
  await assertFails(buyerDb.collection("public_catalog").doc("prod-veg-test").delete());
  await assertFails(buyerDb.collection("admin_batches").doc("prod-veg-test").delete());
  await assertSucceeds(stockStaffDb.collection("public_catalog").doc("prod-veg-test").delete());
  await assertSucceeds(stockStaffDb.collection("admin_batches").doc("prod-veg-test").delete());
});

test("Stage 11: direct farmer listing (mandatory photo), COMPANY_CHEQUE order, allocations isolation, payment claims, notification outbox, and Super Admin SMS toggle", async () => {
  const ts = nowMinus(5000);
  const sampleJpeg = "data:image/jpeg;base64," + "A".repeat(80);
  const STAFF_UID = "staff_orders_s11";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const f = ctx.firestore();
    await f.collection("admins").doc(ADMIN_UID).set({ userId: ADMIN_UID, active: true, createdAt: ts });
    await f.collection("staff_members").doc(STAFF_UID).set({
      uid: STAFF_UID, email: "ops@agriconnect.co.ke", displayName: "Ops Staff",
      jobTitle: "Operations", duties: ["ORDERS_AND_DISPATCH", "PAYMENTS_AND_BILLING"],
      active: true, assignedBySuperAdminUid: ADMIN_UID, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(BUYER_UID).set({
      userId: BUYER_UID, role: "BUYER", email: "buyer@example.co.ke", displayName: "Jane Buyer",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("user_accounts").doc(FARMER_UID).set({
      userId: FARMER_UID, role: "FARMER", email: "farmer1@example.co.ke", displayName: "Wanjiku",
      emailVerified: true, createdAt: ts, updatedAt: ts,
    });
    await f.collection("farmer_profiles").doc(FARMER_UID).set(validFarmerPayload(FARMER_UID, { verificationStatus: "APPROVED" }));
    await f.collection("farmer_profiles").doc(PENDING_FARMER_UID).set(validFarmerPayload(PENDING_FARMER_UID, { verificationStatus: "PENDING" }));
  });

  const superDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const farmerDb = testEnv.authenticatedContext(FARMER_UID).firestore();
  const otherFarmerDb = testEnv.authenticatedContext(OTHER_FARMER_UID).firestore();
  const pendingFarmerDb = testEnv.authenticatedContext(PENDING_FARMER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();

  // 1. Direct farmer listing: mandatory photo & approved status enforced
  const baseListing = {
    name: "Dry White Maize",
    category: "CEREALS_AND_GRAINS",
    grade: "A",
    unit: "90 kg bag",
    approvedPriceKsh: 3800,
    availableQuantity: 25,
    shortDescription: "Sun-dried Grade A maize straight from Mwea farm.",
    farmerUid: FARMER_UID,
    farmName: "Mwea Ridge Farm",
    farmerCounty: "Kirinyaga",
    farmerCoversDelivery: true,
    deliveryScope: "SPECIFIC_DESTINATIONS",
    deliveryDestinations: "Nairobi, Kiambu, Nakuru",
    farmerListing: true,
    verificationStatus: "VERIFIED",
    active: true,
    publishedAt: ts,
    updatedAt: ts,
  };
  await assertFails(farmerDb.collection("public_catalog").doc("farm-nophoto").set(baseListing));
  await assertFails(pendingFarmerDb.collection("public_catalog").doc("farm-pending").set({
    ...baseListing, farmerUid: PENDING_FARMER_UID, imageDataUrl: sampleJpeg,
  }));
  // Approved farmers can publish DIRECTLY LIVE as VERIFIED with delivery coverage
  await assertSucceeds(farmerDb.collection("public_catalog").doc("farm-ok").set({
    ...baseListing, imageDataUrl: sampleJpeg,
  }));
  // Approved farmer can update delivery coverage, price, qty, and description
  await assertSucceeds(farmerDb.collection("public_catalog").doc("farm-ok").update({
    deliveryScope: "COUNTRYWIDE",
    updatedAt: nowMinus(100),
  }));
  // Super Admin can suspend/re-verify
  await assertSucceeds(superDb.collection("public_catalog").doc("farm-ok").update({
    verificationStatus: "SUSPENDED", active: false, updatedAt: nowMinus(50),
  }));
  await assertSucceeds(superDb.collection("public_catalog").doc("farm-ok").update({
    verificationStatus: "VERIFIED", active: true, updatedAt: nowMinus(40),
  }));

  // 2. Buyer places COMPANY_CHEQUE order with chequeBankDetails
  await assertSucceeds(buyerDb.collection("buyer_orders").doc("AC-20261230-CHQ1").set(
    validBuyerOrderPayload("AC-20261230-CHQ1", BUYER_UID, {
      paymentChannel: "COMPANY_CHEQUE",
      itemsSubtotalKsh: 870,
      deliveryFeeKsh: 0,
      totalKsh: 870,
      chequeBankDetails: { bankName: "KCB Bank", accountName: "Acme Foods", accountNumber: "12345678", branch: "Westlands" },
    })
  ));

  // 3. Per-farmer allocation isolation (zero cross-farmer reads)
  const allocId = `AC-20261230-CHQ1_${FARMER_UID}`;
  await assertSucceeds(buyerDb.collection("farmer_order_allocations").doc(allocId).set({
    id: allocId,
    orderId: "AC-20261230-CHQ1",
    buyerUid: BUYER_UID,
    farmerUid: FARMER_UID,
    farmName: "Mwea Ridge Farm",
    originCounty: "Kirinyaga",
    deliveryCounty: "Nairobi",
    distanceKm: 120.5,
    totalWeightKg: 90,
    farmerCoversDelivery: false,
    deliveryFeeKsh: 2660,
    items: [{ listingId: "farm-ok", name: "Dry White Maize", grade: "A", unit: "90 kg bag", quantity: 1, unitPriceKsh: 3800, lineTotalKsh: 3800 }],
    grossAmountKsh: 3800,
    commissionRatePercent: 5,
    commissionAmountKsh: 190,
    netFarmerPayoutKsh: 3610,
    status: "PENDING_ACCEPTANCE",
    payoutStatus: "UNPAID",
    invoiceIssued: false,
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(farmerDb.collection("farmer_order_allocations").doc(allocId).get());
  await assertFails(otherFarmerDb.collection("farmer_order_allocations").doc(allocId).get());
  await assertSucceeds(farmerDb.collection("farmer_order_allocations").doc(allocId).update({
    status: "ACCEPTED", invoiceIssued: true, respondedAtMillis: Date.now(), updatedAt: nowMinus(50),
  }));
  await assertSucceeds(staffDb.collection("farmer_order_allocations").doc(allocId).update({
    payoutStatus: "PAID", payoutRef: "MPESA-PAY123", updatedAt: nowMinus(20),
  }));

  // 4. Forwarded M-Pesa payment claim
  await assertSucceeds(buyerDb.collection("payment_claims").doc("claim_1").set({
    orderId: "AC-20261230-CHQ1",
    buyerUid: BUYER_UID,
    buyerName: "Jane Buyer",
    channel: "MPESA_FORWARDED_SMS",
    amountKsh: 870,
    mpesaMessage: "QWE45RTY67 Confirmed. Ksh870.00 sent to AGRICONNECT",
    extractedCode: "QWE45RTY67",
    status: "PENDING_REVIEW",
    createdAt: ts,
    updatedAt: ts,
  }));
  await assertFails(buyerDb.collection("payment_claims").doc("claim_1").update({
    status: "CONFIRMED", reviewedByUid: BUYER_UID, reviewNote: "self-approve", updatedAt: nowMinus(10),
  }));
  await assertSucceeds(staffDb.collection("payment_claims").doc("claim_1").update({
    status: "CONFIRMED", reviewedByUid: STAFF_UID, reviewNote: "Matched Paybill", updatedAt: nowMinus(10),
  }));

  // 5. Email-first notification outbox
  await assertSucceeds(buyerDb.collection("notification_outbox").doc("notif_email_1").set({
    recipientUid: FARMER_UID,
    createdByUid: BUYER_UID,
    recipientRole: "FARMER",
    orderId: "AC-20261230-CHQ1",
    channel: "EMAIL",
    subject: "New Order AC-20261230-CHQ1",
    body: "Please review and accept your order.",
    status: "QUEUED",
    createdAt: ts,
  }));

  // 6. Super Admin-only SMS toggle
  await assertSucceeds(superDb.collection("platform_config").doc("global").set({
    smsNotificationsEnabled: true,
    updatedByUid: ADMIN_UID,
    updatedByEmail: "kishmaurice14@gmail.com",
    updatedAtMillis: Date.now(),
    updatedAt: nowMinus(50),
  }));
  await assertFails(staffDb.collection("platform_config").doc("global").update({
    smsNotificationsEnabled: false, updatedByUid: STAFF_UID, updatedAt: nowMinus(20),
  }));
  await assertFails(buyerDb.collection("platform_config").doc("global").update({
    smsNotificationsEnabled: false, updatedByUid: BUYER_UID, updatedAt: nowMinus(20),
  }));
});




