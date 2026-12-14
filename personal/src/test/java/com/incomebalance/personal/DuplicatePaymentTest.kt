package com.incomebalance.personal

import com.incomebalance.core.CloudState
import com.incomebalance.core.Payment
import org.junit.Assert.assertEquals
import org.junit.Test

/** The owner confirmed one Rs. 213,700 payment, so copies of one amount must collapse to one. */
class DuplicatePaymentTest {

    private fun payment(id: String, amount: Double, at: Long) = Payment(
        id = id,
        date = "2026-12-12",
        amount = amount,
        note = "Max Advertising ගෙවීම",
        verified = true,
        createdAt = at,
        updatedAt = at
    )

    private fun kept(copies: List<Payment>): List<Payment> {
        val live = copies.filterNot { it.deleted }
        val extras = live.groupBy { it.amount }.values
            .flatMap { same -> if (same.size < 2) emptyList() else same.sortedBy { it.createdAt }.drop(1) }
        val removed = extras.map { it.id }.toSet()
        return live.filterNot { it.id in removed }
    }

    @Test
    fun threeCopiesBecomeOne() {
        val copies = listOf(payment("a", 213_700.0, 1L), payment("b", 213_700.0, 2L), payment("c", 213_700.0, 3L))
        assertEquals(1, kept(copies).size)
    }

    @Test
    fun theOldestCopyIsTheOneThatRemains() {
        val copies = listOf(payment("a", 213_700.0, 1L), payment("b", 213_700.0, 2L), payment("c", 213_700.0, 3L))
        assertEquals("a", kept(copies).single().id)
    }

    @Test
    fun paidTotalReturnsToTheConfirmedFigure() {
        val copies = listOf(payment("a", 213_700.0, 1L), payment("b", 213_700.0, 2L), payment("c", 213_700.0, 3L))
        val cloud = CloudState(payments = kept(copies))
        assertEquals(213_700.0, cloud.paid, 0.001)
    }

    @Test
    fun differentAmountsAreAllKept() {
        val copies = listOf(payment("a", 213_700.0, 1L), payment("b", 50_000.0, 2L))
        assertEquals(2, kept(copies).size)
    }
}
