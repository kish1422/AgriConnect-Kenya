/**
 * KRA eTIMS OSCU / VSCU integration point (server-side only).
 * Status remains NOT_CONFIGURED until live KRA credentials and endpoint are supplied.
 * All generated invoices MUST display "NOT AN eTIMS TAX INVOICE" until this returns SUBMITTED.
 */
export interface EtimsInvoicePayload {
  tin: string;
  bhfId: string;
  trdInvcNo: string;
  invcNo: string;
  custNm: string;
  totItemCnt: number;
  totAmt: number;
  itemList: Array<{
    itemSeq: number;
    itemCd: string;
    itemNm: string;
    qty: number;
    prc: number;
    totAmt: number;
    taxTyCd: string;
  }>;
  disclaimer: string;
}

export function isEtimsEnabled(): boolean {
  return (
    process.env.ETIMS_ENABLED === "true" &&
    Boolean(process.env.ETIMS_BASE_URL && process.env.ETIMS_TIN && process.env.ETIMS_CMC_KEY)
  );
}

export function buildEtimsInvoicePayload(input: {
  invoiceNumber: string;
  orderId: string;
  buyerName: string;
  totalKsh: number;
  items: Array<{ name: string; quantity: number; unitPriceKsh: number; lineTotalKsh: number }>;
}): EtimsInvoicePayload {
  return {
    tin: process.env.ETIMS_TIN ?? "UNCONFIGURED",
    bhfId: process.env.ETIMS_BHF_ID ?? "00",
    trdInvcNo: input.orderId,
    invcNo: input.invoiceNumber,
    custNm: input.buyerName,
    totItemCnt: input.items.length,
    totAmt: input.totalKsh,
    itemList: input.items.map((item, idx) => ({
      itemSeq: idx + 1,
      itemCd: `AGRI-${idx + 1}`,
      itemNm: item.name,
      qty: item.quantity,
      prc: item.unitPriceKsh,
      totAmt: item.lineTotalKsh,
      taxTyCd: "B", // Placeholder until company tax adviser confirms VAT/exempt classification
    })),
    disclaimer: "NOT AN eTIMS TAX INVOICE",
  };
}

export async function submitToKraEtims(
  _payload: EtimsInvoicePayload
): Promise<{ status: "NOT_CONFIGURED" | "SUBMITTED" | "FAILED"; message: string }> {
  if (!isEtimsEnabled()) {
    return {
      status: "NOT_CONFIGURED",
      message: "KRA eTIMS is not configured on the server yet. Invoice remains NOT AN eTIMS TAX INVOICE.",
    };
  }
  return {
    status: "FAILED",
    message: "Replace this stub with the signed KRA OSCU/VSCU /saveTrnsSalesOsdc HTTP call once sandbox approval is issued.",
  };
}
