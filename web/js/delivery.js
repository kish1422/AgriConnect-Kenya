// Automated distance & weight delivery calculator across all 47 Kenyan counties.
// Mirrors com.example.domain.delivery.DeliveryCalculator on Android 1:1.

export const PLATFORM_COMMISSION_RATE = 0.05;
export const PLATFORM_COMMISSION_PERCENT = 5;

const COUNTY_COORDS = {
  'Mombasa': [-4.0435, 39.6682],
  'Kwale': [-4.1737, 39.4521],
  'Kilifi': [-3.6305, 39.8499],
  'Tana River': [-1.5000, 40.0000],
  'Lamu': [-2.2717, 40.9020],
  'Taita Taveta': [-3.3161, 38.4850],
  'Garissa': [-0.4532, 39.6460],
  'Wajir': [1.7471, 40.0573],
  'Mandera': [3.9373, 41.8569],
  'Marsabit': [2.3347, 37.9909],
  'Isiolo': [0.3546, 37.5822],
  'Meru': [0.0515, 37.6456],
  'Tharaka Nithi': [-0.3031, 37.7238],
  'Embu': [-0.5388, 37.4596],
  'Kitui': [-1.3670, 38.0106],
  'Machakos': [-1.5177, 37.2634],
  'Makueni': [-1.8039, 37.6240],
  'Nyandarua': [-0.1804, 36.5230],
  'Nyeri': [-0.4167, 36.9500],
  'Kirinyaga': [-0.6591, 37.3827],
  "Murang'a": [-0.7839, 37.0400],
  'Kiambu': [-1.1714, 36.8356],
  'Turkana': [3.1191, 35.5973],
  'West Pokot': [1.2389, 35.1119],
  'Samburu': [1.1000, 36.7000],
  'Trans Nzoia': [1.0191, 35.0023],
  'Uasin Gishu': [0.5143, 35.2698],
  'Elgeyo Marakwet': [0.6746, 35.5082],
  'Nandi': [0.2000, 35.1000],
  'Baringo': [0.4919, 35.7430],
  'Laikipia': [0.0167, 37.0722],
  'Nakuru': [-0.3031, 36.0800],
  'Narok': [-1.0875, 35.8771],
  'Kajiado': [-1.8524, 36.7768],
  'Kericho': [-0.3689, 35.2863],
  'Bomet': [-0.7813, 35.3416],
  'Kakamega': [0.2827, 34.7519],
  'Vihiga': [0.0768, 34.7223],
  'Bungoma': [0.5635, 34.5606],
  'Busia': [0.4608, 34.1115],
  'Siaya': [0.0612, 34.2881],
  'Kisumu': [-0.0917, 34.7680],
  'Homa Bay': [-0.5273, 34.4571],
  'Migori': [-1.0634, 34.4731],
  'Kisii': [-0.6773, 34.7796],
  'Nyamira': [-0.5633, 34.9358],
  'Nairobi': [-1.2921, 36.8219],
};

function findCoord(county) {
  const clean = String(county || '').trim().toLowerCase();
  const entry = Object.entries(COUNTY_COORDS).find(([k]) => k.toLowerCase() === clean);
  return entry ? entry[1] : COUNTY_COORDS.Nairobi;
}

export function estimateDistanceKm(originCounty, destinationCounty) {
  const origin = String(originCounty || 'Nairobi').trim();
  const dest = String(destinationCounty || 'Nairobi').trim();
  if (origin.toLowerCase() === dest.toLowerCase()) return 12.0;

  const [lat1, lng1] = findCoord(origin);
  const [lat2, lng2] = findCoord(dest);
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2;
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  const roadKm = 6371 * c * 1.25;
  return Math.max(12.0, Math.round(roadKm * 10) / 10);
}

export function estimateUnitWeightKg(unit) {
  const lower = String(unit || '').trim().toLowerCase();
  const m = lower.match(/(\d+(?:\.\d+)?)\s*kg/i);
  if (m) {
    const v = Number(m[1]);
    if (Number.isFinite(v) && v > 0) return v;
  }
  if (lower.includes('tonne') || lower === 'ton' || lower.includes('metric ton')) return 1000;
  if (lower.includes('crate')) return 20;
  if (lower.includes('bale')) return 12;
  if (lower.includes('tray')) return 2;
  if (lower.includes('bag') || lower.includes('sack')) return 50;
  if (lower.includes('bunch')) return 10;
  if (lower.includes('bucket') || lower.includes('debe')) return 18;
  if (lower.includes('litre') || lower === 'l' || lower.includes('liter')) return 1;
  return 1;
}

export function estimateWeightKg(unit, quantity) {
  return estimateUnitWeightKg(unit) * Math.max(0, Number(quantity) || 0);
}

export function calculateDeliveryFee(distanceKm, totalWeightKg, farmerCoversDelivery) {
  const safeDist = Math.max(0.5, Number(distanceKm) || 12);
  const safeWeight = Math.max(0.1, Number(totalWeightKg) || 1);
  const loadUnits = Math.max(1, Math.ceil(safeWeight / 90));

  let baseSingleLoad = 100;
  if (safeDist <= 15) {
    baseSingleLoad = Math.max(100, Math.ceil(safeDist / 2.5) * 100);
  } else if (safeDist <= 100) {
    baseSingleLoad = 600 + (safeDist - 15) * 18;
  } else {
    baseSingleLoad = 600 + 85 * 18 + (safeDist - 100) * 8;
  }

  const weightAdjusted = baseSingleLoad * (1 + (loadUnits - 1) * 0.35);
  const bulkDiscountPercent = Math.min(35, (loadUnits - 1) * 5);
  const rawFeeKsh = Math.max(
    100,
    Math.ceil((weightAdjusted * (1 - bulkDiscountPercent / 100)) / 10) * 10
  );
  const buyerDeliveryFeeKsh = farmerCoversDelivery ? 0 : rawFeeKsh;
  return { rawFeeKsh, buyerDeliveryFeeKsh, loadUnits, bulkDiscountPercent };
}

export function calculateCommissionKsh(grossItemTotalKsh) {
  return Math.round(Math.max(0, Number(grossItemTotalKsh) || 0) * PLATFORM_COMMISSION_RATE);
}

export function calculateCartDelivery(cartItems, destinationCounty) {
  if (!Array.isArray(cartItems) || cartItems.length === 0) {
    return {
      groups: [],
      itemsSubtotalKsh: 0,
      totalBuyerDeliveryFeeKsh: 0,
      totalCommissionKsh: 0,
      grandTotalKsh: 0,
    };
  }
  const byFarmer = new Map();
  for (const item of cartItems) {
    const key = (item.farmerUid && String(item.farmerUid).trim()) || 'agriconnect_hub';
    if (!byFarmer.has(key)) byFarmer.set(key, []);
    byFarmer.get(key).push(item);
  }
  const groups = [];
  for (const [key, items] of byFarmer.entries()) {
    const first = items[0];
    const originCounty = first.farmerCounty || 'Nairobi';
    const farmerCoversDelivery = items.every((i) => Boolean(i.farmerCoversDelivery));
    const distanceKm = estimateDistanceKm(originCounty, destinationCounty);
    const totalWeightKg = items.reduce(
      (sum, i) => sum + estimateWeightKg(i.unit, i.quantity),
      0
    );
    const { rawFeeKsh, buyerDeliveryFeeKsh, loadUnits, bulkDiscountPercent } =
      calculateDeliveryFee(distanceKm, totalWeightKg, farmerCoversDelivery);
    const itemsSubtotalKsh = items.reduce(
      (sum, i) => sum + Math.round(Number(i.unitPriceKsh || 0) * Number(i.quantity || 0)),
      0
    );
    const commissionKsh = calculateCommissionKsh(itemsSubtotalKsh);
    const netFarmerPayoutKsh = Math.max(0, itemsSubtotalKsh - commissionKsh);
    groups.push({
      farmerKey: key,
      farmerUid: first.farmerUid || null,
      farmName: first.farmName || 'AgriConnect Kenya Hub',
      originCounty,
      destinationCounty: destinationCounty || 'Nairobi',
      distanceKm,
      totalWeightKg: Math.round(totalWeightKg * 10) / 10,
      loadUnits,
      bulkDiscountPercent,
      farmerCoversDelivery,
      rawFeeKsh,
      buyerDeliveryFeeKsh,
      itemsSubtotalKsh,
      commissionKsh,
      netFarmerPayoutKsh,
      items,
    });
  }
  const itemsSubtotalKsh = groups.reduce((s, g) => s + g.itemsSubtotalKsh, 0);
  const totalBuyerDeliveryFeeKsh = groups.reduce((s, g) => s + g.buyerDeliveryFeeKsh, 0);
  const totalCommissionKsh = groups.reduce((s, g) => s + g.commissionKsh, 0);
  return {
    groups,
    itemsSubtotalKsh,
    totalBuyerDeliveryFeeKsh,
    totalCommissionKsh,
    grandTotalKsh: itemsSubtotalKsh + totalBuyerDeliveryFeeKsh,
  };
}

export function extractMpesaCode(rawMessage) {
  const upper = String(rawMessage || '').toUpperCase();
  const matches = upper.match(/\b[A-Z0-9]{10}\b/g) || [];
  return matches.find((tok) => /[A-Z]/.test(tok) && /\d/.test(tok)) || null;
}
