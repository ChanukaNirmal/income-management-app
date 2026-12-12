package com.incomebalance.personal

import com.incomebalance.personal.advice.Advisor
import com.incomebalance.personal.advice.Verdict
import com.incomebalance.personal.data.GROUP_MAX
import com.incomebalance.personal.data.GROUP_OTHER
import com.incomebalance.personal.data.LedgerItem
import com.incomebalance.personal.data.PersonalSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AdvisorTest {

    private val today: LocalDate = LocalDate.now()

    private fun entry(
        id: String,
        type: String,
        amount: Double,
        date: String,
        confirmed: Boolean = true,
        group: String = GROUP_OTHER
    ) = LedgerItem(
        id = id, type = type, group = group, date = date, title = "t", category = "c", note = "",
        amount = amount, confirmed = confirmed, bank = "", confirmedAt = 0L,
        createdAt = 0L, updatedAt = 0L
    )

    private fun snapshot(ledger: List<LedgerItem>, opening: Double = 0.0) = PersonalSnapshot(
        initialBalance = opening,
        setupComplete = true,
        ledger = ledger,
        messages = emptyList(),
        projects = emptyList(),
        payments = emptyList(),
        lastSyncAt = 0L
    )

    @Test
    fun onlyConfirmedEntriesMoveTheBalance() {
        val s = snapshot(
            listOf(
                entry("a", "INCOME", 100_000.0, today.minusMonths(1).toString()),
                entry("b", "EXPENSE", 25_000.0, today.toString()),
                entry("c", "INCOME", 50_000.0, today.toString(), confirmed = false),
                entry("d", "EXPENSE", 10_000.0, today.toString(), confirmed = false)
            ),
            opening = 5_000.0
        )
        assertEquals(5_000.0 + 100_000.0 - 25_000.0, s.bankBalance, 0.001)
        assertEquals(2, s.unconfirmed.size)
    }

    @Test
    fun maxAndOtherIncomeShareOneBalance() {
        val s = snapshot(
            listOf(
                entry("m", "INCOME", 40_000.0, today.toString(), group = GROUP_MAX),
                entry("o", "INCOME", 15_000.0, today.toString())
            )
        )
        assertEquals(55_000.0, s.bankBalance, 0.001)
        assertEquals(15_000.0, s.otherIncomesSum(), 0.001)
    }

    private fun PersonalSnapshot.otherIncomesSum() = myIncomes.filter { it.confirmed }.sumOf { it.amount }

    @Test
    fun spendingSuggestionKeepsTheReserveIntact() {
        val s = snapshot(
            listOf(
                entry("i1", "INCOME", 60_000.0, today.minusMonths(1).toString()),
                entry("i2", "INCOME", 60_000.0, today.minusMonths(2).toString()),
                entry("e1", "EXPENSE", 20_000.0, today.minusMonths(1).toString())
            )
        )
        val advice = Advisor.advise(s)
        assertEquals(60_000.0, advice.monthlyIncome, 0.001)
        // Balance is 100 000 and one month of income (60 000) must stay reserved.
        assertEquals(60_000.0, advice.reserve, 0.001)
        assertTrue(advice.suggestedSpend <= 40_000.0 + 0.001)
        assertTrue(advice.perDay > 0.0)
        assertTrue(advice.tips.isNotEmpty())
    }

    @Test
    fun noIncomeYetIsFlaggedAsWatch() {
        val advice = Advisor.advise(snapshot(emptyList()))
        assertEquals(Verdict.WATCH, advice.verdict)
        assertTrue(advice.headline.isNotBlank())
    }

    @Test
    fun spendingMoreThanEarningIsRisk() {
        val s = snapshot(
            listOf(
                entry("i", "INCOME", 50_000.0, today.minusMonths(1).toString()),
                entry("e", "EXPENSE", 70_000.0, today.minusMonths(1).toString())
            ),
            opening = 100_000.0
        )
        assertEquals(Verdict.RISK, Advisor.advise(s).verdict)
    }
}
