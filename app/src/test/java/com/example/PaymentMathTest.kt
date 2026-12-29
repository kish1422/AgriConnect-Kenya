package com.example

import com.example.domain.payment.CallbackDecision
import com.example.domain.payment.ComputedPaymentStatus
import com.example.domain.payment.EtimsPayloadItem
import com.example.domain.payment.FISCAL_RETENTION_YEARS
import com.example.domain.payment.NOT_ETIMS_INVOICE_LABEL
import com.example.domain.payment.PaymentMath
import com.example.domain.payment.SEVEN_YEARS_MILLIS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentMathTest {

    @Test
    fun depositRoundsUpToWholeShilling() {
        assertEquals(300L, PaymentMath.calculateDepositRequiredKsh(totalKsh = 1000L, depositPercent = 30.0))
        // 33.3% of 1001 = 333.333 -> ceil 334
        assertEquals(334L, PaymentMath.calculateDepositRequiredKsh(totalKsh = 1001L, depositPercent = 33.3))
    }

    @Test
    fun partPaymentsFullAndOverpaymentHandledAccurately() {
        val unpaid = PaymentMath.computeLedger(totalKsh = 10_000L, paidSoFarKsh = 0L)
        assertEquals(ComputedPaymentStatus.UNPAID, unpaid.status)
        assertEquals(10_000L, unpaid.balanceDueKsh)

        val partial = PaymentMath.computeLedger(totalKsh = 10_000L, paidSoFarKsh = 3_000L)
        assertEquals(ComputedPaymentStatus.PARTIAL, partial.status)
        assertEquals(7_000L, partial.balanceDueKsh)

        val paid = PaymentMath.computeLedger(totalKsh = 10_000L, paidSoFarKsh = 10_000L)
        assertEquals(ComputedPaymentStatus.PAID, paid.status)
        assertEquals(0L, paid.balanceDueKsh)

        val overpaid = PaymentMath.computeLedger(totalKsh = 10_000L, paidSoFarKsh = 10_500L)
        assertEquals(ComputedPaymentStatus.OVERPAID, overpaid.status)
        assertEquals(0L, overpaid.balanceDueKsh)
    }

    @Test
    fun creditNoteReducesNetPayableWithoutEditingOriginalTotal() {
        val afterCredit = PaymentMath.computeLedger(totalKsh = 10_000L, paidSoFarKsh = 8_000L, creditedKsh = 2_000L)
        assertEquals(10_000L, afterCredit.orderTotalKsh)
        assertEquals(8_000L, afterCredit.netPayableKsh)
        assertEquals(0L, afterCredit.balanceDueKsh)
        assertEquals(ComputedPaymentStatus.PAID, afterCredit.status)
    }

    @Test
    fun callbackEvaluatorBlocksDuplicatesAndFailures() {
        val refs = setOf("SGF12345AB")

        assertEquals(
            CallbackDecision.ACCEPT_PAYMENT,
            PaymentMath.evaluateCallbackDecision(0, 3000L, "SGF99999ZZ", refs, txAlreadyConfirmed = false),
        )
        assertEquals(
            CallbackDecision.IGNORE_DUPLICATE,
            PaymentMath.evaluateCallbackDecision(0, 3000L, "sgf12345ab", refs, txAlreadyConfirmed = false),
        )
        assertEquals(
            CallbackDecision.IGNORE_DUPLICATE,
            PaymentMath.evaluateCallbackDecision(0, 3000L, "SGFNEW001", refs, txAlreadyConfirmed = true),
        )
        assertEquals(
            CallbackDecision.RECORD_FAILURE,
            PaymentMath.evaluateCallbackDecision(1032, 0L, "", refs, txAlreadyConfirmed = false),
        )
    }

    @Test
    fun retentionIsAtLeastSevenYearsAndEtimsDisclaimerIncluded() {
        val issued = 1_700_000_000_000L
        val until = PaymentMath.calculateRetentionUntilMillis(issued)
        val minSevenYears = 7L * 365L * 24L * 60L * 60L * 1000L
        assertEquals(7, FISCAL_RETENTION_YEARS)
        assertTrue((until - issued) >= minSevenYears)
        assertEquals(SEVEN_YEARS_MILLIS, until - issued)

        val json = PaymentMath.buildEtimsInvoicePayloadJson(
            invoiceNumber = "INV-AC-20261227-ABCDE",
            orderId = "AC-20261227-ABCDE",
            buyerName = "Savannah Grocers Ltd",
            totalKsh = 8700L,
            items = listOf(EtimsPayloadItem("Tomatoes", 100.0, 87L, 8700L)),
        )
        assertTrue(json.contains(NOT_ETIMS_INVOICE_LABEL))
        assertTrue(json.contains("NOT_CONFIGURED"))
    }
}
