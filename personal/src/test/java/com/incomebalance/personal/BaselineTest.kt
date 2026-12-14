package com.incomebalance.personal

import com.incomebalance.core.CloudState
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.personal.data.ImportedProjects
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Checks the rebuilt Max books against the figures the owner confirmed with Max Advertising. */
class BaselineTest {

    private val rows = ImportedProjects.ALL.filter { !LocalDate.parse(it.date).isAfter(LocalDate.now()) }

    private fun cloud() = CloudState(
        projects = rows.mapIndexed { i, r ->
            Project(id = "imp_" + i, date = r.date, description = r.name, amount = r.income.toDouble())
        },
        payments = listOf(
            Payment(
                id = "pay_spreadsheet_history",
                date = "2026-11-30",
                amount = rows.sumOf { it.paid }.toDouble(),
                note = "history",
                verified = true
            )
        )
    )

    @Test
    fun projectsBillExactlyTheConfirmedTotal() {
        assertEquals(271_500.0, cloud().billed, 0.001)
    }

    @Test
    fun paymentsMatchTheMoneyMaxAdvertisingPaid() {
        assertEquals(213_700.0, cloud().paid, 0.001)
    }

    @Test
    fun whatIsStillOwedMatchesTheConfirmedFigure() {
        assertEquals(57_800.0, cloud().due, 0.001)
    }

    @Test
    fun noPaymentIsLeftWaitingForConfirmation() {
        assertEquals(0.0, cloud().awaiting, 0.001)
    }
}
