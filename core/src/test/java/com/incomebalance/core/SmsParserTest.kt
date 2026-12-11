package com.incomebalance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {

    @Test
    fun parsesCommercialBankDebit() {
        val sms = SmsParser.parse(
            "COMBANK",
            "Your A/C 1234 has been debited LKR 1,250.00 on 11/12/26. Available balance LKR 25,000.00. Ref 998877"
        )
        assertTrue(sms.isBank)
        assertEquals(TransactionType.EXPENSE, sms.type)
        assertEquals(1250.0, sms.amount ?: 0.0, 0.001)
        assertEquals(25000.0, sms.balance ?: 0.0, 0.001)
        assertEquals("Commercial Bank", sms.bank)
    }

    @Test
    fun parsesSampathCredit() {
        val sms = SmsParser.parse(
            "SAMPATH",
            "Your account has been credited with LKR 5,000.00. Balance Rs. 15,000.00."
        )
        assertEquals(TransactionType.INCOME, sms.type)
        assertEquals(5000.0, sms.amount ?: 0.0, 0.001)
    }

    @Test
    fun parsesSinhalaDebit() {
        val sms = SmsParser.parse(
            "BOC",
            "ඔබගේ ගිණුමෙන් රු. 1,000.00 ක් උපුටා ගෙන ඇත. ශේෂය රු. 9,000.00"
        )
        assertTrue(sms.isBank)
        assertEquals(TransactionType.EXPENSE, sms.type)
        assertEquals(1000.0, sms.amount ?: 0.0, 0.001)
    }

    @Test
    fun ignoresOtp() {
        val sms = SmsParser.parse("COMBANK", "Your OTP is 123456. Do not share it. LKR 0.00")
        assertFalse(sms.isBank)
        assertEquals(null, sms.type)
    }

    @Test
    fun ignoresUnknownPersonalMessage() {
        val sms = SmsParser.parse("+94770000000", "Hello, see you at 5pm")
        assertFalse(sms.isBank)
        assertEquals(null, sms.amount)
        assertFalse(SmsParser.looksLikeBank("+94770000000", "Hello, see you at 5pm"))
    }

    @Test
    fun detectsBankFromBodyWhenAddressIsMasked() {
        val sms = SmsParser.parse(
            "Alert",
            "Commercial Bank: LKR 200.00 has been debited from your account. Available balance LKR 800.00"
        )
        assertTrue(sms.isBank)
        assertEquals("Commercial Bank", sms.bank)
        assertNotNull(sms.amount)
    }

    @Test
    fun parsesMaskedSenderUsingBankingKeywords() {
        val sms = SmsParser.parse(
            "Alert",
            "Your A/C 9988 has been debited LKR 250.00. Available balance LKR 750.00."
        )
        assertTrue(sms.isBank)
        assertEquals("Bank", sms.bank)
        assertEquals(TransactionType.EXPENSE, sms.type)
        assertEquals(250.0, sms.amount ?: 0.0, 0.001)
    }
}
