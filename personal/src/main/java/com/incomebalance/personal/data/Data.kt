package com.incomebalance.personal.data

import com.incomebalance.core.Payment
import com.incomebalance.core.Project

/** A bank event. Bank SMS only informs me; the bank balance moves on what I confirm. */
data class BankMessage(
    val id: String,
    val sender: String,
    val body: String,
    val receivedAt: Long,
    val parsedType: String?,
    val amount: Double?,
    val balance: Double?,
    val bank: String,
    val reference: String?,
    val matchedPaymentId: String?
)

/**
 * One entry of my own ledger: either a Max Advertising income (linked to a [Payment] of the
 * agency) or one of my other incomes and expenses. Nothing reaches the bank balance until it is
 * confirmed by me.
 */
data class LedgerItem(
    val id: String,
    /** INCOME or EXPENSE. */
    val type: String,
    /** GROUP_MAX for Max Advertising income, GROUP_OTHER for my other incomes and expenses. */
    val group: String,
    val date: String,
    val title: String,
    val category: String,
    val note: String,
    val amount: Double,
    val confirmed: Boolean,
    val bank: String?,
    val confirmedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val smsId: String? = null,
    val paymentId: String? = null
)

data class PersonalSnapshot(
    val initialBalance: Double,
    val setupComplete: Boolean,
    val ledger: List<LedgerItem>,
    val messages: List<BankMessage>,
    val projects: List<Project>,
    val payments: List<Payment>,
    val lastSyncAt: Long
) {
    // ---- Max Advertising ----
    val maxPayments: List<Payment> get() = payments.filter { it.verified }
    val awaitingPayments: List<Payment> get() = payments.filterNot { it.verified }
    /** Money confirmed by me; this is what lands in the bank. */
    val paid: Double get() = maxPayments.sumOf { it.amount }
    /** Paid by the owner but not confirmed by me yet. */
    val unconfirmedMax: Double get() = awaitingPayments.sumOf { it.amount }
    /** Everything billed for Max Advertising. */
    val billed: Double get() = projects.sumOf { it.amount }
    /** Still owed by the owner. */
    val due: Double get() = billed - paid

    // ---- My entries ----
    /** Incomes and expenses the phone read from a bank SMS; they never wait for confirmation. */
    val autoEntries: List<LedgerItem> get() = ledger.filter { it.smsId != null }
    val myIncomes: List<LedgerItem> get() = ledger.filter { it.group == GROUP_OTHER && it.type == "INCOME" }
    val expenses: List<LedgerItem> get() = ledger.filter { it.type == "EXPENSE" }
    val confirmedIncomes: List<LedgerItem> get() = ledger.filter { it.type == "INCOME" && it.confirmed }
    val confirmedExpenses: List<LedgerItem> get() = ledger.filter { it.type == "EXPENSE" && it.confirmed }
    val unconfirmed: List<LedgerItem> get() = ledger.filterNot { it.confirmed }

    val confirmedIncome: Double get() = confirmedIncomes.sumOf { it.amount }
    val confirmedExpense: Double get() = confirmedExpenses.sumOf { it.amount }

    /**
     * The opening balance is the bank balance I confirmed, so it already holds every SMS the phone
     * read before that moment. Only what happened afterwards moves it: later SMS and my own entries.
     */
    val bankBalance: Double get() = initialBalance + confirmedIncome - confirmedExpense

    fun ofMonth(monthKey: String): List<LedgerItem> = ledger.filter { it.date.take(7) == monthKey }
}

const val GROUP_MAX = "MAX"
const val GROUP_OTHER = "OTHER"
