import * as admin from "firebase-admin";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

/**
 * Idempotent Firebase Admin seed script for AgriConnect Kenya.
 *
 * Creates in Firebase Auth + Firestore (`ai-studio-android-agriconn-6214abda-6742-491c-a87f-fc0dc6f7ca3e`):
 * - 3 Verified Farmers  (APPROVED, emailVerified: true, phoneVerified: true)
 * - 2 Unverified Farmers (PENDING, emailVerified: false, phoneVerified: false)
 * - 7 Verified Buyers   (emailVerified: true)
 * - 4 Unverified Buyers (emailVerified: false)
 * - 12 LIVE `public_catalog` products matching the Android app's `prod-*` catalog IDs
 * - `platform_config/global` with `liveModeEnabled: true`
 *
 * Naming & login rule (server-side CLI script only; NEVER embedded in the Android APK):
 *   Name "Kish" -> email "kish@gmail.com", password "Kish@<SEED_PASSWORD_YEAR>" (default 2026)
 *
 * Usage (requires Application Default Credentials / GOOGLE_APPLICATION_CREDENTIALS):
 *   cd server/daraja-functions
 *   npm install
 *   CEO_EMAIL=kish14@gmail.com CEO_PASSWORD="<your-password>" SEED_PASSWORD_YEAR=2026 npm run seed
 */

const PROJECT_ID = process.env.GCLOUD_PROJECT || "gen-lang-client-0041460002";
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-agriconn-6214abda-6742-491c-a87f-fc0dc6f7ca3e";
const PASSWORD_YEAR = process.env.SEED_PASSWORD_YEAR || "2026";
const CEO_EMAIL = (process.env.CEO_EMAIL || "kish14@gmail.com").trim().toLowerCase();
const CEO_PASSWORD = process.env.CEO_PASSWORD || "";

if (!admin.apps.length) {
  admin.initializeApp({ projectId: PROJECT_ID });
}

const auth = admin.auth();
const db = getFirestore(DATABASE_ID);

type FarmerSeed = {
  firstName: string;
  fullName: string;
  county: string;
  farmName: string;
  farmSizeAcres: number;
  primaryProduce: string;
  phoneE164: string;
  verified: boolean;
};

type BuyerSeed = {
  firstName: string;
  fullName: string;
  organizationName: string;
  buyerType:
    | "INDIVIDUAL"
    | "COMPANY"
    | "INSTITUTION"
    | "RESTAURANT"
    | "RETAILER"
    | "WHOLESALER"
    | "OTHER";
  county: string;
  phoneE164: string;
  verified: boolean;
};

const FARMERS: FarmerSeed[] = [
  // 3 Verified Farmers
  {
    firstName: "Kamau",
    fullName: "Kamau Mwenda",
    county: "Kiambu",
    farmName: "Green Valley Ridge Farm",
    farmSizeAcres: 12.5,
    primaryProduce: "Tomatoes, Red Onions",
    phoneE164: "+254712000101",
    verified: true,
  },
  {
    firstName: "Wanjiku",
    fullName: "Wanjiku Ndirangu",
    county: "Murang'a",
    farmName: "Kandara Highland Orchards",
    farmSizeAcres: 18,
    primaryProduce: "Hass Avocados, Mangoes",
    phoneE164: "+254712000102",
    verified: true,
  },
  {
    firstName: "Otieno",
    fullName: "Otieno Ochieng",
    county: "Trans Nzoia",
    farmName: "Kitale Maize Cooperative",
    farmSizeAcres: 45,
    primaryProduce: "Dry White Maize, Red Beans",
    phoneE164: "+254712000103",
    verified: true,
  },
  // 2 Unverified Farmers
  {
    firstName: "Mwangi",
    fullName: "Mwangi Kariuki",
    county: "Nyandarua",
    farmName: "Ol Kalou Fresh Tubers",
    farmSizeAcres: 8,
    primaryProduce: "Irish Potatoes",
    phoneE164: "+254712000104",
    verified: false,
  },
  {
    firstName: "Chebet",
    fullName: "Chebet Korir",
    county: "Nakuru",
    farmName: "Rift Dairy & Poultry Farm",
    farmSizeAcres: 6.5,
    primaryProduce: "Cow Milk, Farm Fresh Eggs",
    phoneE164: "+254712000105",
    verified: false,
  },
];

const BUYERS: BuyerSeed[] = [
  // 7 Verified Buyers
  {
    firstName: "Njoroge",
    fullName: "Njoroge Gitau",
    organizationName: "Thika High School Kitchen",
    buyerType: "INSTITUTION",
    county: "Kiambu",
    phoneE164: "+254722000201",
    verified: true,
  },
  {
    firstName: "Akinyi",
    fullName: "Akinyi Omondi",
    organizationName: "Fresh Basket Grocers",
    buyerType: "RETAILER",
    county: "Nairobi",
    phoneE164: "+254722000202",
    verified: true,
  },
  {
    firstName: "Hassan",
    fullName: "Hassan Abdullahi",
    organizationName: "Savannah Hotel Group",
    buyerType: "RESTAURANT",
    county: "Mombasa",
    phoneE164: "+254722000203",
    verified: true,
  },
  {
    firstName: "Kariuki",
    fullName: "Kariuki Maina",
    organizationName: "Ruiru Grain Wholesalers",
    buyerType: "WHOLESALER",
    county: "Kiambu",
    phoneE164: "+254722000204",
    verified: true,
  },
  {
    firstName: "Muthoni",
    fullName: "Muthoni Waithera",
    organizationName: "Juja Academy Catering",
    buyerType: "INSTITUTION",
    county: "Kiambu",
    phoneE164: "+254722000205",
    verified: true,
  },
  {
    firstName: "Barasa",
    fullName: "Barasa Wekesa",
    organizationName: "Metro Foods Kenya Ltd",
    buyerType: "COMPANY",
    county: "Kisumu",
    phoneE164: "+254722000206",
    verified: true,
  },
  {
    firstName: "Zainab",
    fullName: "Zainab Mohamed",
    organizationName: "Westlands Bistro",
    buyerType: "RESTAURANT",
    county: "Nairobi",
    phoneE164: "+254722000207",
    verified: true,
  },
  // 4 Unverified Buyers
  {
    firstName: "Kiprop",
    fullName: "Kiprop Ruto",
    organizationName: "",
    buyerType: "INDIVIDUAL",
    county: "Uasin Gishu",
    phoneE164: "+254722000208",
    verified: false,
  },
  {
    firstName: "Mercy",
    fullName: "Mercy Wambui",
    organizationName: "Mercy Quickmart",
    buyerType: "RETAILER",
    county: "Machakos",
    phoneE164: "+254722000209",
    verified: false,
  },
  {
    firstName: "Omondi",
    fullName: "Omondi Juma",
    organizationName: "Lakeside Kitchens",
    buyerType: "RESTAURANT",
    county: "Kisumu",
    phoneE164: "+254722000210",
    verified: false,
  },
  {
    firstName: "Salome",
    fullName: "Salome Njeri",
    organizationName: "",
    buyerType: "INDIVIDUAL",
    county: "Nakuru",
    phoneE164: "+254722000211",
    verified: false,
  },
];

const LIVE_CATALOG = [
  {
    id: "prod-veg-tomatoes",
    name: "Fresh Plum Tomatoes",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 87,
    availableQuantity: 475,
    shortDescription:
      "Sorted firm red tomatoes uploaded by verified growers and packed in ventilated crates.",
  },
  {
    id: "prod-veg-onions",
    name: "Dry Red Bulb Onions",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 115,
    availableQuantity: 620,
    shortDescription:
      "Well-cured red onions verified for even sizing and long shelf life.",
  },
  {
    id: "prod-fruit-avocado",
    name: "Hass Avocados",
    category: "FRUITS",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 140,
    availableQuantity: 380,
    shortDescription:
      "Mature oil-rich Hass avocados sorted for supermarkets and hospitality buyers.",
  },
  {
    id: "prod-fruit-mango",
    name: "Ripe Apple Mangoes",
    category: "FRUITS",
    grade: "B",
    unit: "kg",
    approvedPriceKsh: 95,
    availableQuantity: 290,
    shortDescription:
      "Sweet aromatic mangoes verified for juice bars, hotels, and grocers.",
  },
  {
    id: "prod-grain-maize",
    name: "Dry White Maize",
    category: "CEREALS_AND_GRAINS",
    grade: "A",
    unit: "90 kg bag",
    approvedPriceKsh: 4150,
    availableQuantity: 45,
    shortDescription:
      "Cleaned, moisture-tested dry maize ready for milling and institutional kitchens.",
  },
  {
    id: "prod-grain-beans",
    name: "Red Kidney Beans (Wairimu)",
    category: "CEREALS_AND_GRAINS",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 175,
    availableQuantity: 540,
    shortDescription:
      "Hand-cleaned dry beans with fast cooking consistency and minimal breakage.",
  },
  {
    id: "prod-tuber-potatoes",
    name: "Shangi Irish Potatoes",
    category: "TUBERS",
    grade: "A",
    unit: "50 kg bag",
    approvedPriceKsh: 2850,
    availableQuantity: 32,
    shortDescription:
      "Freshly graded medium-large potatoes brushed clean and bagged in standard 50 kg sacks.",
  },
  {
    id: "prod-poultry-eggs",
    name: "Farm Fresh Eggs",
    category: "POULTRY",
    grade: "A",
    unit: "tray (30 eggs)",
    approvedPriceKsh: 430,
    availableQuantity: 110,
    shortDescription:
      "Candled, uniform eggs delivered in sturdy protective trays for bakeries and retailers.",
  },
  {
    id: "prod-dairy-milk",
    name: "Chilled Raw Cow Milk",
    category: "DAIRY",
    grade: "STANDARD",
    unit: "litre",
    approvedPriceKsh: 62,
    availableQuantity: 850,
    shortDescription:
      "Quality-tested chilled milk supplied in food-grade cans for processors and caterers.",
  },
  {
    id: "prod-livestock-goat",
    name: "Healthy Meat Goats",
    category: "LIVESTOCK",
    grade: "STANDARD",
    unit: "head",
    approvedPriceKsh: 8200,
    availableQuantity: 18,
    shortDescription:
      "Vet-checked livestock verified for licensed butcheries and hospitality orders.",
  },
  {
    id: "prod-seeds-maize",
    name: "Certified Hybrid Maize Seed",
    category: "SEEDS_AND_SEEDLINGS",
    grade: "A",
    unit: "2 kg pack",
    approvedPriceKsh: 680,
    availableQuantity: 140,
    shortDescription:
      "High-germination sealed seed packs suited for highland and mid-altitude zones.",
  },
  {
    id: "prod-inputs-fertilizer",
    name: "Organic Compost Manure",
    category: "INPUTS",
    grade: "STANDARD",
    unit: "50 kg bag",
    approvedPriceKsh: 950,
    availableQuantity: 64,
    shortDescription:
      "Well-decomposed soil conditioner packed dry to boost moisture retention and yield.",
  },
];

function formatCredentials(firstName: string): { email: string; password: string } {
  const clean = firstName.trim();
  const email = `${clean.toLowerCase()}@gmail.com`;
  const capitalized = clean.charAt(0).toUpperCase() + clean.slice(1).toLowerCase();
  const password = `${capitalized}@${PASSWORD_YEAR}`;
  return { email, password };
}

async function upsertAuthUser(
  email: string,
  password: string,
  displayName: string,
  emailVerified: boolean,
  phoneNumber?: string
): Promise<admin.auth.UserRecord> {
  try {
    const existing = await auth.getUserByEmail(email);
    return await auth.updateUser(existing.uid, {
      displayName,
      emailVerified,
      password,
      ...(phoneNumber ? { phoneNumber } : {}),
    });
  } catch (err: any) {
    if (err?.code === "auth/user-not-found") {
      return await auth.createUser({
        email,
        password,
        displayName,
        emailVerified,
        ...(phoneNumber ? { phoneNumber } : {}),
      });
    }
    throw err;
  }
}

async function run() {
  console.log(`Seeding AgriConnect Kenya on project=${PROJECT_ID}, db=${DATABASE_ID}`);

  // 0. CEO / Super Admin account (password strictly supplied via CEO_PASSWORD env var)
  if (CEO_PASSWORD.length >= 6) {
    const ceoUser = await upsertAuthUser(
      CEO_EMAIL,
      CEO_PASSWORD,
      "AgriConnect CEO",
      true
    );
    await db.collection("admins").doc(ceoUser.uid).set(
      {
        userId: ceoUser.uid,
        email: CEO_EMAIL,
        role: "SUPER_ADMIN",
        active: true,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    await db.collection("user_accounts").doc(ceoUser.uid).set(
      {
        userId: ceoUser.uid,
        role: "BUYER",
        email: CEO_EMAIL,
        displayName: "AgriConnect CEO",
        emailVerified: true,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    console.log(`CEO / Super Admin configured: <${CEO_EMAIL}> (uid=${ceoUser.uid})`);
  } else {
    console.log(
      `Skipped CEO Auth user creation for <${CEO_EMAIL}> (set CEO_PASSWORD env var >= 6 chars to provision).`
    );
  }

  // 1. Live mode platform flag
  await db.collection("platform_config").doc("global").set(
    {
      liveModeEnabled: true,
      updatedAtMillis: Date.now(),
      updatedByEmail: "seed-script@agriconnect.local",
    },
    { merge: true }
  );

  // 2. Farmers (3 verified + 2 unverified)
  for (const farmer of FARMERS) {
    const { email, password } = formatCredentials(farmer.firstName);
    const user = await upsertAuthUser(
      email,
      password,
      farmer.fullName,
      farmer.verified,
      farmer.verified ? farmer.phoneE164 : undefined
    );

    await db.collection("user_accounts").doc(user.uid).set(
      {
        userId: user.uid,
        role: "FARMER",
        email,
        displayName: farmer.fullName,
        emailVerified: farmer.verified,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await db.collection("farmer_profiles").doc(user.uid).set(
      {
        userId: user.uid,
        fullName: farmer.fullName,
        email,
        phoneE164: farmer.phoneE164,
        county: farmer.county,
        farmName: farmer.farmName,
        farmSizeAcres: farmer.farmSizeAcres,
        primaryProduce: farmer.primaryProduce,
        idDocumentRef: null,
        farmPhotoRef: null,
        idDocumentStatus: "NOT_UPLOADED",
        farmPhotoStatus: "NOT_UPLOADED",
        emailVerified: farmer.verified,
        phoneVerified: farmer.verified,
        verificationStatus: farmer.verified ? "APPROVED" : "PENDING",
        rejectionReason: null,
        reviewedByAdminUid: null,
        reviewedAt: farmer.verified ? FieldValue.serverTimestamp() : null,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    console.log(
      `Farmer (${farmer.verified ? "VERIFIED" : "UNVERIFIED"}): ${farmer.fullName} <${email}>`
    );
  }

  // 3. Buyers (7 verified + 4 unverified)
  for (const buyer of BUYERS) {
    const { email, password } = formatCredentials(buyer.firstName);
    const user = await upsertAuthUser(
      email,
      password,
      buyer.fullName,
      buyer.verified
    );

    await db.collection("user_accounts").doc(user.uid).set(
      {
        userId: user.uid,
        role: "BUYER",
        email,
        displayName: buyer.fullName,
        emailVerified: buyer.verified,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await db.collection("buyer_profiles").doc(user.uid).set(
      {
        userId: user.uid,
        fullName: buyer.fullName,
        organizationName: buyer.organizationName || null,
        buyerType: buyer.buyerType,
        email,
        phoneE164: buyer.phoneE164,
        county: buyer.county,
        emailVerified: buyer.verified,
        allowPayAfterDelivery: false,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    console.log(
      `Buyer (${buyer.verified ? "VERIFIED" : "UNVERIFIED"}): ${buyer.fullName} <${email}>`
    );
  }

  // 4. Live Public Catalog Products (matching Android prod-* IDs)
  for (const item of LIVE_CATALOG) {
    await db.collection("public_catalog").doc(item.id).set(
      {
        name: item.name,
        category: item.category,
        grade: item.grade,
        unit: item.unit,
        approvedPriceKsh: item.approvedPriceKsh,
        availableQuantity: item.availableQuantity,
        shortDescription: item.shortDescription,
        active: true,
        publishedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
  console.log(`Seeded ${LIVE_CATALOG.length} LIVE public_catalog products.`);
  console.log("Seeding complete.");
}

run().catch((err) => {
  console.error("Seed failed:", err);
  process.exit(1);
});
