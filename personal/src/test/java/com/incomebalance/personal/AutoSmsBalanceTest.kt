package com.incomebalance.personal

import com.incomebalance.personal.data.GROUP_OTHER
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * Automatic entries are already confirmed, so they move the bank balance right away, the same way
 * a manually confirmed entry does.
 */
class AutoSmsBalanceTest {

    private fun row(type: String, amount: Double, smsId: String? = "sms_1") = LedgerItem(
        id = type + amount,
        type = type,
        group = GROUP_OTHER,
        date = LocalDate.now().toString(),
        title = "HUTCHISON TELECOM LANKA",
        category = "HUTCHISON TELECOM LANKA",
        note = "",
        amount = amount,
        confirmed = true,
        bank = "Sampath Bank",
        confirmedAt = 0L,
        createdAt = 0L,
        updatedAt = 0L,
        smsId = smsId
    )

    private fun snapshot(ledger: List<LedgerItem>) = PersonalSnapshot(
        initialBalance = 9_612.26,
        setupComplete = true,
        ledger = ledger,
        messages = emptyList(),
        projects = emptyList(),
        payments = emptyList(),
        lastSyncAt = 0L
    )

    @Test
    fun aBankDebitLowersTheBalanceStraightAway() {
        val after = snapshot(listOf(row("EXPENSE", 1_100.0))).bankBalance
        assertEquals(9_612.26 - 1_100.0, after, 0.001)
    }

    @Test
    fun aBankCreditRaisesTheBalanceStraightAway() {
        val after = snapshot(listOf(row("INCOME", 5_700.0))).bankBalance
        assertEquals(9_612.26 + 5_700.0, after, 0.001)
    }

    @Test
    fun smsEntriesAreNeverWaitingForConfirmation() {
        val snap = snapshot(listOf(row("EXPENSE", 2_030.0)))
        assertEquals(0, snap.unconfirmed.size)
        assertEquals(1, snap.autoEntries.size)
    }

    @Test
    fun bothSamplesFromThePhoneAddUpTogether() {
        val snap = snapshot(listOf(row("INCOME", 5_700.0, "a"), row("EXPENSE", 2_030.0, "b"), row("EXPENSE", 1_100.0, "c")))
        assertEquals(9_612.26 + 5_700.0 - 2_030.0 - 1_100.0, snap.bankBalance, 0.001)
    }
}
