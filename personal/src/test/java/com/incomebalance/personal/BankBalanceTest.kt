package com.incomebalance.personal

import com.incomebalance.personal.data.GROUP_MAX
import com.incomebalance.personal.data.GROUP_OTHER
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** The bank balance must read the confirmed Rs. 9,612.26 after the books are rebuilt. */
class BankBalanceTest {

    private fun snapshot(ledger: List<LedgerItem>, opening: Double) = PersonalSnapshot(
        initialBalance = opening,
        setupComplete = true,
        ledger = ledger,
        messages = emptyList(),
        projects = emptyList(),
        payments = emptyList(),
        lastSyncAt = 0L
    )

    private fun expense(amount: Double, confirmed: Boolean = true) = LedgerItem(
        id = "e" + amount,
        type = "EXPENSE",
        group = GROUP_OTHER,
        date = LocalDate.now().toString(),
        title = "ඉන්ධන",
        category = "ඉන්ධන",
        note = "",
        amount = amount,
        confirmed = confirmed,
        bank = null,
        confirmedAt = 0L,
        createdAt = 0L,
        updatedAt = 0L
    )

    @Test
    fun rebuiltBooksShowTheConfirmedBalance() {
        // No ledger rows are created for the spreadsheet payments, so only the opening balance counts.
        assertEquals(9_612.26, snapshot(emptyList(), 9_612.26).bankBalance, 0.001)
    }

    @Test
    fun confirmedExpenseTakesMoneyOut() {
        assertEquals(8_612.26, snapshot(listOf(expense(1_000.0)), 9_612.26).bankBalance, 0.001)
    }

    @Test
    fun unconfirmedExpenseChangesNothing() {
        assertEquals(9_612.26, snapshot(listOf(expense(1_000.0, confirmed = false)), 9_612.26).bankBalance, 0.001)
    }

    @Test
    fun aNewMaxPaymentStillAddsToTheBankWhenConfirmed() {
        val payment = LedgerItem(
            id = "m1", type = "INCOME", group = GROUP_MAX, date = LocalDate.now().toString(),
            title = "Max Advertising", category = GROUP_MAX, note = "", amount = 20_000.0,
            confirmed = true, bank = "Max Advertising", confirmedAt = 0L, createdAt = 0L, updatedAt = 0L
        )
        assertEquals(29_612.26, snapshot(listOf(payment), 9_612.26).bankBalance, 0.001)
    }
}
