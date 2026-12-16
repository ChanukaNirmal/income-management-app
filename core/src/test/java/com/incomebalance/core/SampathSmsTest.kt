package com.incomebalance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every Sampath alert the owner showed arrives as an income or an expense with an amount and a
 * description, and the footer that merely mentions OTP never hides it.
 */
class SampathSmsTest {

    private fun parse(body: String) = SmsParser.parse("SAMPATH TXN", body)

    private val creditOctober =
        "LKR 5,700.00 credited to AC **6620 for october\n" +
            "14/12/2026 09:33:32\nTo Inq Call 0112303050\nGet protected -Do not Share OTP"

    private val creditApp =
        "LKR 3,500.00 credited to AC **6620 for App\n" +
            "13/12/2026 20:59:44\nTo Inq Call 0112303050\nGet protected -Do not Share OTP"

    private val debitAtm =
        "LKR 2,030.00 debited from AC **6620 via ATM at ICBS CASH SET\n" +
            "15/12/2026 13:33:50\nTo Inq Call 0112303050\nGet protected -Do not Share OTP"

    private val debitPos =
        "LKR 1,100.00 debited from AC **6620 via POS at HUTCHISON TELECOM LANKA 76131020\n" +
            "13/12/2026 20:58:22\nTo Inq Call 0112303050\nGet protected -Do not Share OTP"

    @Test
    fun creditedBecomesIncomeWithAmountAndReason() {
        val sms = parse(creditOctober)
        assertTrue(sms.isBank)
        assertEquals(TransactionType.INCOME, sms.type)
        assertEquals(5700.0, sms.amount ?: 0.0, 0.001)
        assertEquals("Sampath Bank", sms.bank)
        assertTrue((sms.description ?: "").contains("october"))
    }

    @Test
    fun secondCreditAlsoBecomesIncome() {
        val sms = parse(creditApp)
        assertEquals(TransactionType.INCOME, sms.type)
        assertEquals(3500.0, sms.amount ?: 0.0, 0.001)
        assertTrue((sms.description ?: "").contains("App"))
    }

    @Test
    fun debitBecomesExpenseWithAmount() {
        val sms = parse(debitAtm)
        assertEquals(TransactionType.EXPENSE, sms.type)
        assertEquals(2030.0, sms.amount ?: 0.0, 0.001)
    }

    @Test
    fun debitNamesWhereTheMoneyWent() {
        val sms = parse(debitPos)
        assertEquals(TransactionType.EXPENSE, sms.type)
        assertEquals(1100.0, sms.amount ?: 0.0, 0.001)
        assertTrue((sms.description ?: "").contains("HUTCHISON TELECOM LANKA"))
    }

    @Test
    fun atmWithdrawalNamesTheCashMachine() {
        val sms = parse(debitAtm)
        assertTrue((sms.description ?: "").contains("ICBS CASH SET"))
    }

    @Test
    fun theOtpFooterDoesNotHideATransaction() {
        assertTrue(parse(creditOctober).isBank)
        assertTrue(parse(debitAtm).isBank)
    }

    @Test
    fun aRealOneTimePasswordIsStillIgnored() {
        val sms = parse("Your OTP for the payment is 482913. Do not share it with anyone.")
        assertFalse(sms.isBank)
        assertNull(sms.type)
    }

    @Test
    fun nothingElseIsFiledFromTheFooter() {
        // The whole message is parsed once: the date, phone number and OTP footer add no amounts.
        assertEquals(5700.0, parse(creditOctober).amount ?: 0.0, 0.001)
        assertEquals(2030.0, parse(debitAtm).amount ?: 0.0, 0.001)
    }
}
