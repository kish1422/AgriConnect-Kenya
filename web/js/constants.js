export const COLLECTIONS = {
  ADMINS: "admins",
  USER_ACCOUNTS: "user_accounts",
  FARMER_PROFILES: "farmer_profiles",
  FARMER_SUBMISSIONS: "farmer_submissions",
  BUYER_PROFILES: "buyer_profiles",
  BUYER_ORDERS: "buyer_orders",
  BUYER_NOTIFICATIONS: "buyer_notifications",
  BUYER_COMPLAINTS: "buyer_complaints",
  BUYER_FAVORITES: "buyer_favorites",
  PUBLIC_CATALOG: "public_catalog",
  PUBLIC_PAYMENT_CONFIG: "public_payment_config",
  ADMIN_BATCHES: "admin_batches",
  ADMIN_SETTINGS: "admin_settings",
  STAFF_MEMBERS: "staff_members",
  PAYMENT_RECEIPTS: "payment_receipts",
  PAYMENT_TRANSACTIONS: "payment_transactions",
  CREDIT_NOTES: "credit_notes",
  SUPPORT_TICKETS: "support_tickets",
  PLATFORM_CONFIG: "platform_config",
  ADMIN_AUDIT_LOGS: "admin_audit_logs",
};

export const STAFF_DUTIES = [
  { id: "FARMER_VERIFICATION", label: "Farmer Verification" },
  { id: "STOCK_AND_PRICING", label: "Stock, Pricing & Products" },
  { id: "ORDERS_AND_DISPATCH", label: "Orders & Disputes" },
  { id: "PAYMENTS_AND_BILLING", label: "Payments & Billing" },
  { id: "ANALYTICS_AND_REPORTS", label: "Overview & Analytics" },
  { id: "SUPPORT_AND_EXTENSION", label: "Support & Extension" },
];

export const CATEGORIES = [
  { id: "ALL", label: "All" },
  { id: "VEGETABLES", label: "Vegetables" },
  { id: "FRUITS", label: "Fruits" },
  { id: "CEREALS_AND_GRAINS", label: "Cereals & Grains" },
  { id: "TUBERS", label: "Tubers" },
  { id: "POULTRY", label: "Poultry" },
  { id: "DAIRY", label: "Dairy" },
  { id: "LIVESTOCK", label: "Livestock" },
  { id: "SEEDS_AND_SEEDLINGS", label: "Seeds & Seedlings" },
  { id: "INPUTS", label: "Inputs" },
];

export const GRADES = ["A", "B", "C", "STANDARD"];

export const BUYER_TYPES = [
  { id: "INDIVIDUAL", label: "Individual" },
  { id: "COMPANY", label: "Company" },
  { id: "INSTITUTION", label: "Institution" },
  { id: "RESTAURANT", label: "Restaurant" },
  { id: "RETAILER", label: "Retailer" },
  { id: "WHOLESALER", label: "Wholesaler" },
  { id: "OTHER", label: "Other" },
];

export const ORDER_STATUSES = [
  { id: "ORDER_PLACED", label: "Order Placed" },
  { id: "ORDER_RECEIVED", label: "Received" },
  { id: "CONFIRMED", label: "Confirmed" },
  { id: "PREPARING", label: "Preparing" },
  { id: "READY_FOR_DISPATCH", label: "Ready for Dispatch" },
  { id: "OUT_FOR_DELIVERY", label: "Out for Delivery" },
  { id: "DELIVERED", label: "Delivered" },
  { id: "CANCELLED", label: "Cancelled" },
];

export const COMPLAINT_CATEGORIES = [
  { id: "QUALITY", label: "Produce Quality" },
  { id: "QUANTITY", label: "Missing / Wrong Quantity" },
  { id: "DAMAGED", label: "Damaged Items" },
  { id: "LATE_DELIVERY", label: "Late Delivery" },
  { id: "PAYMENT", label: "Payment / Invoice" },
  { id: "OTHER", label: "Other" },
];

export const KENYAN_COUNTIES = [
  "Baringo", "Bomet", "Bungoma", "Busia", "Elgeyo-Marakwet", "Embu", "Garissa",
  "Homa Bay", "Isiolo", "Kajiado", "Kakamega", "Kericho", "Kiambu", "Kilifi",
  "Kirinyaga", "Kisii", "Kisumu", "Kitui", "Kwale", "Laikipia", "Lamu",
  "Machakos", "Makueni", "Mandera", "Marsabit", "Meru", "Migori", "Mombasa",
  "Murang'a", "Nairobi", "Nakuru", "Nandi", "Narok", "Nyamira", "Nyandarua",
  "Nyeri", "Samburu", "Siaya", "Taita-Taveta", "Tana River", "Tharaka-Nithi",
  "Trans Nzoia", "Turkana", "Uasin Gishu", "Vihiga", "Wajir", "West Pokot",
];

export const BUNDLED_LIVE_CATALOG = [
  {
    id: "prod-veg-tomatoes",
    name: "Fresh Plum Tomatoes",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 87,
    availableQuantity: 475,
    shortDescription: "Sorted firm red tomatoes uploaded by verified growers and packed in ventilated crates.",
    active: true,
  },
  {
    id: "prod-veg-onions",
    name: "Dry Red Bulb Onions",
    category: "VEGETABLES",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 115,
    availableQuantity: 620,
    shortDescription: "Well-cured red onions verified for even sizing and long shelf life.",
    active: true,
  },
  {
    id: "prod-fruit-avocado",
    name: "Hass Avocados",
    category: "FRUITS",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 140,
    availableQuantity: 380,
    shortDescription: "Mature oil-rich Hass avocados sorted for supermarkets and hospitality buyers.",
    active: true,
  },
  {
    id: "prod-fruit-mango",
    name: "Ripe Apple Mangoes",
    category: "FRUITS",
    grade: "B",
    unit: "kg",
    approvedPriceKsh: 95,
    availableQuantity: 290,
    shortDescription: "Sweet aromatic mangoes verified for juice bars, hotels, and grocers.",
    active: true,
  },
  {
    id: "prod-grain-maize",
    name: "Dry White Maize",
    category: "CEREALS_AND_GRAINS",
    grade: "A",
    unit: "90 kg bag",
    approvedPriceKsh: 4150,
    availableQuantity: 45,
    shortDescription: "Cleaned, moisture-tested dry maize ready for milling and institutional kitchens.",
    active: true,
  },
  {
    id: "prod-grain-beans",
    name: "Red Kidney Beans (Wairimu)",
    category: "CEREALS_AND_GRAINS",
    grade: "A",
    unit: "kg",
    approvedPriceKsh: 175,
    availableQuantity: 540,
    shortDescription: "Hand-cleaned dry beans with fast cooking consistency and minimal breakage.",
    active: true,
  },
  {
    id: "prod-tuber-potatoes",
    name: "Shangi Irish Potatoes",
    category: "TUBERS",
    grade: "A",
    unit: "50 kg bag",
    approvedPriceKsh: 2850,
    availableQuantity: 32,
    shortDescription: "Freshly graded medium-large potatoes brushed clean and bagged in standard 50 kg sacks.",
    active: true,
  },
  {
    id: "prod-poultry-eggs",
    name: "Farm Fresh Eggs",
    category: "POULTRY",
    grade: "A",
    unit: "tray (30 eggs)",
    approvedPriceKsh: 430,
    availableQuantity: 110,
    shortDescription: "Candled, uniform eggs delivered in sturdy protective trays for bakeries and retailers.",
    active: true,
  },
  {
    id: "prod-dairy-milk",
    name: "Chilled Raw Cow Milk",
    category: "DAIRY",
    grade: "STANDARD",
    unit: "litre",
    approvedPriceKsh: 62,
    availableQuantity: 850,
    shortDescription: "Quality-tested chilled milk supplied in food-grade cans for processors and caterers.",
    active: true,
  },
  {
    id: "prod-livestock-goat",
    name: "Healthy Meat Goats",
    category: "LIVESTOCK",
    grade: "STANDARD",
    unit: "head",
    approvedPriceKsh: 8200,
    availableQuantity: 18,
    shortDescription: "Vet-checked livestock verified for licensed butcheries and hospitality orders.",
    active: true,
  },
  {
    id: "prod-seeds-maize",
    name: "Certified Hybrid Maize Seed",
    category: "SEEDS_AND_SEEDLINGS",
    grade: "A",
    unit: "2 kg pack",
    approvedPriceKsh: 680,
    availableQuantity: 140,
    shortDescription: "High-germination sealed seed packs suited for highland and mid-altitude zones.",
    active: true,
  },
  {
    id: "prod-inputs-fertilizer",
    name: "Organic Compost Manure",
    category: "INPUTS",
    grade: "STANDARD",
    unit: "50 kg bag",
    approvedPriceKsh: 950,
    availableQuantity: 64,
    shortDescription: "Well-decomposed soil conditioner packed dry to boost moisture retention and yield.",
    active: true,
  },
];

// Directory seed rows matching AdminSeedRepository.kt & seedProductionData.ts (ZERO passwords!)
export const STARTER_FARMERS = [
  { id: "seed_farmer_kamau", email: "kamau@gmail.com", fullName: "Kamau Mwenda", county: "Kiambu", farmName: "Green Valley Ridge Farm", farmSizeAcres: 12.5, primaryProduce: "Tomatoes, Red Onions", phoneE164: "+254712000101", verified: true },
  { id: "seed_farmer_wanjiku", email: "wanjiku@gmail.com", fullName: "Wanjiku Ndirangu", county: "Murang'a", farmName: "Kandara Highland Orchards", farmSizeAcres: 18.0, primaryProduce: "Hass Avocados, Mangoes", phoneE164: "+254712000102", verified: true },
  { id: "seed_farmer_otieno", email: "otieno@gmail.com", fullName: "Otieno Ochieng", county: "Trans Nzoia", farmName: "Kitale Maize Cooperative", farmSizeAcres: 45.0, primaryProduce: "Dry White Maize, Red Beans", phoneE164: "+254712000103", verified: true },
  { id: "seed_farmer_mwangi", email: "mwangi@gmail.com", fullName: "Mwangi Kariuki", county: "Nyandarua", farmName: "Ol Kalou Fresh Tubers", farmSizeAcres: 8.0, primaryProduce: "Irish Potatoes", phoneE164: "+254712000104", verified: false },
  { id: "seed_farmer_chebet", email: "chebet@gmail.com", fullName: "Chebet Korir", county: "Nakuru", farmName: "Rift Dairy & Poultry Farm", farmSizeAcres: 6.5, primaryProduce: "Cow Milk, Farm Fresh Eggs", phoneE164: "+254712000105", verified: false },
];

export const STARTER_BUYERS = [
  { id: "seed_buyer_njoroge", email: "njoroge@gmail.com", fullName: "Njoroge Gitau", organizationName: "Thika High School Kitchen", buyerType: "INSTITUTION", county: "Kiambu", phoneE164: "+254722000201", verified: true },
  { id: "seed_buyer_akinyi", email: "akinyi@gmail.com", fullName: "Akinyi Omondi", organizationName: "Fresh Basket Grocers", buyerType: "RETAILER", county: "Nairobi", phoneE164: "+254722000202", verified: true },
  { id: "seed_buyer_hassan", email: "hassan@gmail.com", fullName: "Hassan Abdullahi", organizationName: "Savannah Hotel Group", buyerType: "RESTAURANT", county: "Mombasa", phoneE164: "+254722000203", verified: true },
  { id: "seed_buyer_kariuki", email: "kariuki@gmail.com", fullName: "Kariuki Maina", organizationName: "Ruiru Grain Wholesalers", buyerType: "WHOLESALER", county: "Kiambu", phoneE164: "+254722000204", verified: true },
  { id: "seed_buyer_muthoni", email: "muthoni@gmail.com", fullName: "Muthoni Waithera", organizationName: "Juja Academy Catering", buyerType: "INSTITUTION", county: "Kiambu", phoneE164: "+254722000205", verified: true },
  { id: "seed_buyer_barasa", email: "barasa@gmail.com", fullName: "Barasa Wekesa", organizationName: "Metro Foods Kenya Ltd", buyerType: "COMPANY", county: "Kisumu", phoneE164: "+254722000206", verified: true },
  { id: "seed_buyer_zainab", email: "zainab@gmail.com", fullName: "Zainab Mohamed", organizationName: "Westlands Bistro", buyerType: "RESTAURANT", county: "Nairobi", phoneE164: "+254722000207", verified: true },
  { id: "seed_buyer_kiprop", email: "kiprop@gmail.com", fullName: "Kiprop Ruto", organizationName: null, buyerType: "INDIVIDUAL", county: "Uasin Gishu", phoneE164: "+254722000208", verified: false },
  { id: "seed_buyer_mercy", email: "mercy@gmail.com", fullName: "Mercy Wambui", organizationName: "Mercy Quickmart", buyerType: "RETAILER", county: "Machakos", phoneE164: "+254722000209", verified: false },
  { id: "seed_buyer_omondi", email: "omondi@gmail.com", fullName: "Omondi Juma", organizationName: "Lakeside Kitchens", buyerType: "RESTAURANT", county: "Kisumu", phoneE164: "+254722000210", verified: false },
  { id: "seed_buyer_salome", email: "salome@gmail.com", fullName: "Salome Njeri", organizationName: null, buyerType: "INDIVIDUAL", county: "Nakuru", phoneE164: "+254722000211", verified: false },
];

export function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export function categoryLabel(category) {
  return CATEGORIES.find((c) => c.id === category)?.label || String(category || "").replace(/_/g, " ");
}

export function categoryImage(category) {
  if (category === "VEGETABLES") return "assets/veg.jpg";
  if (category === "FRUITS") return "assets/fruit.jpg";
  if (category === "CEREALS_AND_GRAINS" || category === "SEEDS_AND_SEEDLINGS") return "assets/grain.jpg";
  return "assets/hero.jpg";
}

export function orderStatusLabel(status) {
  return ORDER_STATUSES.find((s) => s.id === status)?.label || status || "Order Placed";
}

export function formatKsh(amount) {
  const num = Number(amount || 0);
  if (!Number.isFinite(num)) return "0";
  return Math.round(num).toLocaleString("en-KE");
}

export function formatQty(value) {
  const num = Number(value || 0);
  if (!Number.isFinite(num)) return "0";
  return num % 1 === 0 ? num.toLocaleString("en-KE") : num.toLocaleString("en-KE", { maximumFractionDigits: 2 });
}

export function normalizeKenyanPhone(raw) {
  const digits = String(raw || "").trim().replace(/[\s\-()]/g, "");
  if (/^\+254(7|1)\d{8}$/.test(digits)) return digits;
  if (/^254(7|1)\d{8}$/.test(digits)) return `+${digits}`;
  if (/^0(7|1)\d{8}$/.test(digits)) return `+254${digits.slice(1)}`;
  return null;
}

export function slugifyBatchKey(name, grade, unit) {
  const clean = (s) =>
    String(s || "")
      .trim()
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, "_")
      .replace(/^_+|_+$/g, "");
  return `${clean(name)}__${clean(grade)}__${clean(unit)}`;
}

export function generateOrderId() {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  let suffix = "";
  const buf = new Uint8Array(4);
  if (globalThis.crypto?.getRandomValues) {
    globalThis.crypto.getRandomValues(buf);
    for (let i = 0; i < 4; i++) suffix += chars[buf[i] % chars.length];
  } else {
    for (let i = 0; i < 4; i++) suffix += chars[Math.floor(Math.random() * chars.length)];
  }
  return `AC-${y}${m}${day}-${suffix}`;
}

export function calculateProductPricing({
  stockQty,
  buyingUnitCost,
  transport = 0,
  labour = 0,
  packaging = 0,
  storage = 0,
  paymentCharges = 0,
  other = 0,
  spoilagePercent = 5,
  targetMarginPercent = 20,
  overrideSellingPrice = null,
}) {
  const qty = Math.max(0, Number(stockQty) || 0);
  const unitCost = Math.max(0, Number(buyingUnitCost) || 0);
  const totalExpenses =
    Math.max(0, Number(transport) || 0) +
    Math.max(0, Number(labour) || 0) +
    Math.max(0, Number(packaging) || 0) +
    Math.max(0, Number(storage) || 0) +
    Math.max(0, Number(paymentCharges) || 0) +
    Math.max(0, Number(other) || 0);
  const spoilage = Math.min(99, Math.max(0, Number(spoilagePercent) || 0));
  const margin = Math.min(99, Math.max(0, Number(targetMarginPercent) || 0));

  if (qty <= 0) return null;

  const produceCost = qty * unitCost;
  const totalCost = produceCost + totalExpenses;
  const sellableQty = Number((qty * (1 - spoilage / 100)).toFixed(4));
  if (sellableQty <= 0) return null;

  const landedCostExact = totalCost / sellableQty;
  const landedCostDisplay = Number(landedCostExact.toFixed(2));
  const suggestedPrice = Math.max(1, Math.ceil(landedCostExact / (1 - margin / 100)));
  const activePrice =
    overrideSellingPrice && Number(overrideSellingPrice) > 0
      ? Math.round(Number(overrideSellingPrice))
      : suggestedPrice;
  const estimatedRevenue = Math.round(sellableQty * activePrice);
  const estimatedProfit = Math.round(estimatedRevenue - totalCost);
  const actualMarginPercent =
    estimatedRevenue > 0 ? Number(((estimatedProfit / estimatedRevenue) * 100).toFixed(1)) : 0;

  return {
    totalQuantity: qty,
    produceCost: Number(produceCost.toFixed(2)),
    totalExpenses: Number(totalExpenses.toFixed(2)),
    totalCost: Number(totalCost.toFixed(2)),
    sellableQuantity: sellableQty,
    landedCostPerUnit: landedCostDisplay,
    suggestedPriceKsh: suggestedPrice,
    activePriceKsh: activePrice,
    estimatedRevenueKsh: estimatedRevenue,
    estimatedProfitKsh: estimatedProfit,
    actualMarginPercent,
    isBelowCost: activePrice < landedCostExact,
  };
}
