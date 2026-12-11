package com.incomebalance.core

enum class TransactionType { INCOME, EXPENSE }

/**
 * A job done for Max Advertising. Projects are billed one by one, but the owner pays in
 * occasional lump sums, so no single project is ever marked as paid on its own.
 */
data class Project(
    val id: String,
    val date: String,
    val description: String,
    val amount: Double,
    val imported: Boolean = false,
    val deleted: Boolean = false,
    val updatedAt: Long = 0L,
    val createdAt: Long = 0L
)

/**
 * A lump sum paid by the owner. The owner can record that he paid; only the personal app can
 * verify it against a bank SMS, and a verified payment reduces what is still owed.
 */
data class Payment(
    val id: String,
    val date: String,
    val amount: Double,
    val note: String = "",
    val verified: Boolean = false,
    val createdBy: String = SOURCE_ME,
    val verifiedAt: Long = 0L,
    val deleted: Boolean = false,
    val updatedAt: Long = 0L,
    val createdAt: Long = 0L
)

const val SOURCE_ME = "ME"
const val SOURCE_OWNER = "OWNER"

data class CloudState(
    val schema: Int = 2,
    val agency: String = "Max Advertising",
    val updatedAt: Long = 0L,
    val projects: List<Project> = emptyList(),
    val payments: List<Payment> = emptyList()
) {
    val liveProjects: List<Project> get() = projects.filterNot { it.deleted }
    val livePayments: List<Payment> get() = payments.filterNot { it.deleted }

    /** Everything billed for Max Advertising. */
    val billed: Double get() = liveProjects.sumOf { it.amount }

    /** Money already received and confirmed. */
    val paid: Double get() = livePayments.filter { it.verified }.sumOf { it.amount }

    /** Recorded by the owner but not confirmed by the personal app yet. */
    val awaiting: Double get() = livePayments.filterNot { it.verified }.sumOf { it.amount }

    val due: Double get() = billed - paid
}

fun List<Project>.forMonth(monthKey: String): List<Project> = filter { it.date.take(7) == monthKey }
