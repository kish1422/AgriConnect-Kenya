package com.example.domain.payment

import java.math.BigDecimal
import java.math.RoundingMode

const val FISCAL_RETENTION_YEARS = 7
const val SEVEN_YEARS_MILLIS = 7L * 365L * 24L * 60L * 60L * 1000L + 2L * 24L * 60L * 60L * 1000L
const val NOT_ETIMS_INVOICE_LABEL = "NOT AN eTIMS TAX INVOICE"
const val NOT_ETIMS_CREDIT_NOTE_LABEL = "NOT AN eTIMS CREDIT NOTE"

enum class ComputedPaymentStatus(val code: String) {
    UNPAID("UNPAID"),
    PARTIAL("PARTIAL"),
    PAID("PAID"),
    OVERPAID("OVERPAID"),
}

data class PaymentLedgerSummary(
    val orderTotalKsh: Long,
    val cumulativePaidKsh: Long,
    val creditedKsh: Long,
    val netPayableKsh: Long,
    val balanceDueKsh: Long,
    val status: ComputedPaymentStatus,
)

data class EtimsPayloadItem(
    val name: String,
    val quantity: Double,
    val unitPriceKsh: Long,
    val lineTotalKsh: Long,
)

enum class CallbackDecision {
    ACCEPT_PAYMENT,
    IGNORE_DUPLICATE,
    RECORD_FAILURE,
}

object PaymentMath {
    /**
     * Rounds deposit UP to the nearest whole shilling so the company never under-collects a deposit.
     */
    fun calculateDepositRequiredKsh(totalKsh: Long, depositPercent: Double): Long {
        require(totalKsh >= 0L) { "Order total cannot be negative." }
        require(depositPercent > 0.0 && depositPercent < 100.0) {
            "Deposit percentage must be between 1% and 99%."
        }
        return BigDecimal.valueOf(totalKsh)
            .multiply(BigDecimal.valueOf(depositPercent))
            .divide(BigDecimal.valueOf(100), 0, RoundingMode.CEILING)
            .toLong()
            .coerceAtMost(totalKsh)
    }

    /**
     * Computes cumulative paid, net payable after credit notes, remaining balance, and payment status.
     */
    fun computeLedger(
        totalKsh: Long,
        paidSoFarKsh: Long,
        creditedKsh: Long = 0L,
    ): PaymentLedgerSummary {
        val safeTotal = totalKsh.coerceAtLeast(0L)
        val safePaid = paidSoFarKsh.coerceAtLeast(0L)
        val safeCredited = creditedKsh.coerceIn(0L, safeTotal)
        val netPayable = (safeTotal - safeCredited).coerceAtLeast(0L)
        val balance = (netPayable - safePaid).coerceAtLeast(0L)
        val status = when {
            safePaid == 0L && netPayable > 0L -> ComputedPaymentStatus.UNPAID
            safePaid > netPayable -> ComputedPaymentStatus.OVERPAID
            safePaid == netPayable -> ComputedPaymentStatus.PAID
            else -> ComputedPaymentStatus.PARTIAL
        }
        return PaymentLedgerSummary(
            orderTotalKsh = safeTotal,
            cumulativePaidKsh = safePaid,
            creditedKsh = safeCredited,
            netPayableKsh = netPayable,
            balanceDueKsh = balance,
            status = status,
        )
    }

    fun calculateRetentionUntilMillis(issuedAtMillis: Long): Long =
        issuedAtMillis + SEVEN_YEARS_MILLIS

    /**
     * Idempotent decision logic matching the server Daraja callback handler.
     */
    fun evaluateCallbackDecision(
        resultCode: Int,
        amountKsh: Long,
        providerReference: String,
        existingConfirmedReferences: Set<String>,
        txAlreadyConfirmed: Boolean,
    ): CallbackDecision {
        if (txAlreadyConfirmed) return CallbackDecision.IGNORE_DUPLICATE
        val cleanRef = providerReference.trim().uppercase()
        if (resultCode != 0 || amountKsh <= 0L || cleanRef.isBlank()) {
            return CallbackDecision.RECORD_FAILURE
        }
        if (existingConfirmedReferences.any { it.trim().uppercase() == cleanRef }) {
            return CallbackDecision.IGNORE_DUPLICATE
        }
        return CallbackDecision.ACCEPT_PAYMENT
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
    }

    /**
     * Clean KRA eTIMS OSCU/VSCU integration payload builder.
     * Kept ready for server submission once KRA sandbox/live credentials are configured.
     */
    fun buildEtimsInvoicePayloadJson(
        invoiceNumber: String,
        orderId: String,
        buyerName: String,
        totalKsh: Long,
        items: List<EtimsPayloadItem>,
        tin: String = "UNCONFIGURED",
        branchId: String = "00",
    ): String {
        val itemsJson = items.mapIndexed { idx, item ->
            """    {
      "itemSeq": ${idx + 1},
      "itemCd": "AGRI-${idx + 1}",
      "itemNm": "${escapeJson(item.name)}",
      "qty": ${item.quantity},
      "prc": ${item.unitPriceKsh},
      "totAmt": ${item.lineTotalKsh},
      "taxTyCd": "B"
    }"""
        }.joinToString(",\n")

        return """{
  "tin": "${escapeJson(tin)}",
  "bhfId": "${escapeJson(branchId)}",
  "trdInvcNo": "${escapeJson(orderId)}",
  "invcNo": "${escapeJson(invoiceNumber)}",
  "custNm": "${escapeJson(buyerName)}",
  "totItemCnt": ${items.size},
  "totAmt": $totalKsh,
  "itemList": [
$itemsJson
  ],
  "etimsStatus": "NOT_CONFIGURED",
  "disclaimer": "${escapeJson(NOT_ETIMS_INVOICE_LABEL)}"
}"""
    }
}
