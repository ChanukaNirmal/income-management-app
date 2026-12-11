package com.incomebalance.personal.data

import com.incomebalance.core.Payment
import com.incomebalance.core.Project

data class Txn(
    val id: String,
    val type: String,
    val amount: Double,
    val description: String,
    val category: String,
    val source: String,
    val smsId: String?,
    val bank: String?,
    val occurredAt: Long,
    val createdAt: Long,
    val linkedPaymentId: String?
)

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

data class OtherIncome(
    val id: String,
    val date: String,
    val source: String,
    val description: String,
    val amount: Double,
    val createdAt: Long,
    val updatedAt: Long
)

data class PersonalSnapshot(
    val initialBalance: Double,
    val setupComplete: Boolean,
    val transactions: List<Txn>,
    val messages: List<BankMessage>,
    val projects: List<Project>,
    val payments: List<Payment>,
    val otherIncomes: List<OtherIncome>,
    val bankBalance: Double,
    /** Total billed for Max Advertising. */
    val billed: Double,
    /** Money received and confirmed. */
    val paid: Double,
    /** Still owed by the owner. */
    val due: Double,
    val lastSyncAt: Long
) {
    val awaitingPayments: List<Payment> get() = payments.filterNot { it.verified }
    val confirmedPayments: List<Payment> get() = payments.filter { it.verified }
}
