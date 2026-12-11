package com.incomebalance.personal.data

import android.content.Context
import android.provider.Telephony
import com.incomebalance.core.CloudStore
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.core.SOURCE_ME
import com.incomebalance.core.SmsParser
import com.incomebalance.core.TransactionType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs

data class SyncStatus(
    val syncing: Boolean = false,
    val error: String? = null,
    val lastSyncAt: Long = 0L
)

class PersonalRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val db = PersonalDb(appContext)

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private val _sync = MutableStateFlow(SyncStatus())
    val sync: StateFlow<SyncStatus> = _sync.asStateFlow()

    fun snapshot(): PersonalSnapshot {
        val initial = db.getSetting("initial_balance", "0").toDoubleOrNull() ?: 0.0
        val txns = db.getTransactions()
        val income = txns.filter { it.type == "INCOME" }.sumOf { it.amount }
        val expense = txns.filter { it.type == "EXPENSE" }.sumOf { it.amount }
        val projects = db.getProjects().filterNot { it.deleted }
        val payments = db.getPayments().filterNot { it.deleted }
        val billed = projects.sumOf { it.amount }
        val paid = payments.filter { it.verified }.sumOf { it.amount }
        return PersonalSnapshot(
            initialBalance = initial,
            setupComplete = db.getSetting("setup_complete", "0") == "1",
            transactions = txns,
            messages = db.getBankMessages(),
            projects = projects,
            payments = payments,
            otherIncomes = db.getOtherIncomes(),
            bankBalance = initial + income - expense,
            billed = billed,
            paid = paid,
            due = billed - paid,
            lastSyncAt = db.getSetting("last_sync", "0").toLongOrNull() ?: 0L
        )
    }

    fun completeSetup(balance: Double) {
        val now = System.currentTimeMillis()
        db.setSetting("initial_balance", balance.toString())
        db.setSetting("setup_complete", "1")
        db.setSetting("setup_at", now.toString())
        bump()
    }

    fun updateOpeningBalance(balance: Double) {
        db.setSetting("initial_balance", balance.toString())
        bump()
    }

    fun addManualTransaction(type: String, amount: Double, description: String, category: String) {
        val now = System.currentTimeMillis()
        db.insertTransaction(
            Txn(
                id = UUID.randomUUID().toString(),
                type = type,
                amount = amount,
                description = description.ifBlank { if (type == "INCOME") "Manual income" else "Manual payment" },
                category = category.ifBlank { "Manual" },
                source = "MANUAL",
                smsId = null,
                bank = null,
                occurredAt = now,
                createdAt = now,
                linkedPaymentId = null
            )
        )
        bump()
    }

    fun addOtherIncome(date: String, source: String, description: String, amount: Double) {
        val now = System.currentTimeMillis()
        db.insertOtherIncome(
            OtherIncome(
                id = UUID.randomUUID().toString(),
                date = date,
                source = source.ifBlank { "Other income" },
                description = description.ifBlank { source.ifBlank { "Other income" } },
                amount = amount,
                createdAt = now,
                updatedAt = now
            )
        )
        bump()
    }

    fun deleteOtherIncome(id: String) {
        db.deleteOtherIncome(id)
        bump()
    }

    fun addProject(date: String, description: String, amount: Double): Project {
        val now = System.currentTimeMillis()
        val project = Project(
            id = UUID.randomUUID().toString(),
            date = date,
            description = description,
            amount = amount,
            updatedAt = now,
            createdAt = now
        )
        db.upsertProject(project)
        bump()
        return project
    }

    fun updateProject(id: String, date: String, description: String, amount: Double) {
        val old = db.getProject(id) ?: return
        db.upsertProject(old.copy(date = date, description = description, amount = amount, updatedAt = System.currentTimeMillis()))
        bump()
    }

    /** Keeps a tombstone so the deletion also reaches the owner's phone. */
    fun deleteProject(id: String) {
        val old = db.getProject(id) ?: return
        db.upsertProject(old.copy(deleted = true, updatedAt = System.currentTimeMillis()))
        bump()
    }

    fun addPayment(date: String, amount: Double, note: String, verified: Boolean, createdBy: String = SOURCE_ME): Payment {
        val now = System.currentTimeMillis()
        val payment = Payment(
            id = UUID.randomUUID().toString(),
            date = date,
            amount = amount,
            note = note,
            verified = verified,
            createdBy = createdBy,
            verifiedAt = if (verified) now else 0L,
            updatedAt = now,
            createdAt = now
        )
        db.upsertPayment(payment)
        bump()
        return payment
    }

    fun updatePayment(id: String, date: String, amount: Double, note: String) {
        val old = db.getPayment(id) ?: return
        db.upsertPayment(old.copy(date = date, amount = amount, note = note, updatedAt = System.currentTimeMillis()))
        bump()
    }

    fun deletePayment(id: String) {
        val old = db.getPayment(id) ?: return
        db.upsertPayment(old.copy(deleted = true, updatedAt = System.currentTimeMillis()))
        bump()
    }

    suspend fun syncCloud(): Result<Unit> {
        _sync.value = _sync.value.copy(syncing = true, error = null)
        return try {
            val remote = CloudStore.fetch()
            val localProjects = db.getProjects()
            val localPayments = db.getPayments()
            val newerProjects = localProjects.filter { lp ->
                val rp = remote.projects.firstOrNull { it.id == lp.id }
                rp == null || lp.updatedAt > rp.updatedAt
            }
            val newerPayments = localPayments.filter { lp ->
                val rp = remote.payments.firstOrNull { it.id == lp.id }
                rp == null || lp.updatedAt > rp.updatedAt
            }
            val merged = if (newerProjects.isEmpty() && newerPayments.isEmpty()) remote else CloudStore.update { current ->
                val projects = current.projects.associateBy { it.id }.toMutableMap()
                newerProjects.forEach { lp ->
                    val rp = projects[lp.id]
                    if (rp == null || lp.updatedAt > rp.updatedAt) projects[lp.id] = lp
                }
                val payments = current.payments.associateBy { it.id }.toMutableMap()
                newerPayments.forEach { lp ->
                    val rp = payments[lp.id]
                    if (rp == null || lp.updatedAt > rp.updatedAt) payments[lp.id] = lp
                }
                current.copy(
                    projects = projects.values.sortedWith(compareByDescending<Project> { it.date }.thenByDescending { it.createdAt }),
                    payments = payments.values.sortedWith(compareByDescending<Payment> { it.date }.thenByDescending { it.createdAt })
                )
            }
            merged.projects.forEach { rp ->
                val local = db.getProject(rp.id)
                if (local == null || rp.updatedAt >= local.updatedAt) db.upsertProject(rp)
            }
            merged.payments.forEach { rp ->
                val local = db.getPayment(rp.id)
                if (local == null || rp.updatedAt >= local.updatedAt) db.upsertPayment(rp)
            }
            val now = System.currentTimeMillis()
            db.setSetting("last_sync", now.toString())
            _sync.value = SyncStatus(syncing = false, error = null, lastSyncAt = now)
            bump()
            Result.success(Unit)
        } catch (e: Exception) {
            val message = e.message ?: "Sync failed"
            _sync.value = SyncStatus(syncing = false, error = message)
            Result.failure(e)
        }
    }

    fun processSms(sender: String, body: String, receivedAt: Long, stableId: String): Boolean {
        val parsed = SmsParser.parse(sender, body)
        // Never persist ordinary personal SMS. Keep known bank senders and messages that look
        // like a bank alert even when the sender ID is masked or unfamiliar.
        if (!parsed.isBank && !SmsParser.looksLikeBank(sender, body)) return false
        val msg = BankMessage(
            id = stableId,
            sender = sender,
            body = body,
            receivedAt = receivedAt,
            parsedType = parsed.type?.name,
            amount = parsed.amount,
            balance = parsed.balance,
            bank = parsed.bank,
            reference = parsed.reference,
            matchedPaymentId = null
        )
        if (!db.insertBankMessage(msg)) return false
        if (db.getSetting("setup_complete", "0") != "1" || !parsed.isBank || parsed.type == null || parsed.amount == null) {
            bump()
            return true
        }
        val now = System.currentTimeMillis()
        val parsedType = parsed.type ?: return true
        val parsedAmount = parsed.amount ?: return true
        val isIncome = parsedType == TransactionType.INCOME
        db.insertTransaction(
            Txn(
                id = UUID.randomUUID().toString(),
                type = parsedType.name,
                amount = parsedAmount,
                description = if (isIncome) "${parsed.bank} • Bank credit" else "${parsed.bank} • Bank debit",
                category = "Bank SMS",
                source = "SMS",
                smsId = stableId,
                bank = parsed.bank,
                occurredAt = receivedAt,
                createdAt = now,
                linkedPaymentId = null
            )
        )
        if (isIncome) {
            val claim = findPaymentForAmount(parsedAmount, receivedAt)
            if (claim != null) db.updateMessageMatch(stableId, claim.id)
        }
        bump()
        return true
    }

    /** A payment the owner recorded that matches this bank credit, if one is waiting. */
    private fun findPaymentForAmount(amount: Double, receivedAt: Long): Payment? = db.getPayments()
        .filter { !it.deleted && !it.verified && abs(it.amount - amount) < 0.01 }
        .filter { receivedAt >= paymentAnchor(it) - 3 * 86_400_000L }
        .minByOrNull { abs(paymentAnchor(it) - receivedAt) }

    private fun paymentAnchor(p: Payment): Long = p.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()

    fun matchingMessage(payment: Payment): BankMessage? {
        val linked = db.getBankMessages().firstOrNull { it.matchedPaymentId == payment.id }
        if (linked != null) return linked
        return db.getBankMessages()
            .filter { it.parsedType == "INCOME" && it.amount != null && abs(it.amount - payment.amount) < 0.01 }
            .filter { it.matchedPaymentId == null }
            .filter { abs(it.receivedAt - paymentAnchor(payment)) <= 5 * 86_400_000L }
            .minByOrNull { abs(it.receivedAt - paymentAnchor(payment)) }
    }

    /** Only I can confirm a payment, and that is what moves the owner's due/paid figures. */
    suspend fun verifyPayment(paymentId: String, smsId: String?, allowWithoutSms: Boolean = false): Result<Unit> {
        val payment = db.getPayment(paymentId) ?: return Result.failure(IllegalStateException("Payment not found"))
        if (payment.verified) return Result.success(Unit)
        val message = smsId?.let { db.getBankMessage(it) }
        if (message == null && !allowWithoutSms) return Result.failure(IllegalStateException("A matching bank SMS is required"))
        val now = System.currentTimeMillis()
        val verified = payment.copy(verified = true, verifiedAt = now, updatedAt = now)
        db.upsertPayment(verified)
        if (message != null) {
            db.updateMessageMatch(message.id, payment.id)
            db.updateTransactionLink(message.id, payment.id)
        } else {
            db.insertTransaction(
                Txn(
                    id = UUID.randomUUID().toString(),
                    type = "INCOME",
                    amount = payment.amount,
                    description = "Max Advertising • " + payment.note.ifBlank { "Payment" },
                    category = "Project payment",
                    source = "PROJECT_VERIFY",
                    smsId = null,
                    bank = "Max Advertising",
                    occurredAt = now,
                    createdAt = now,
                    linkedPaymentId = payment.id
                )
            )
        }
        bump()
        return runCatching {
            CloudStore.update { state ->
                val payments = state.payments.associateBy { it.id }.toMutableMap()
                val remote = payments[payment.id]
                if (remote == null || verified.updatedAt >= remote.updatedAt) payments[payment.id] = verified
                state.copy(payments = payments.values.sortedByDescending { it.date })
            }
            db.setSetting("last_sync", System.currentTimeMillis().toString())
            _sync.value = SyncStatus(lastSyncAt = System.currentTimeMillis())
            Unit
        }
    }

    fun scanInbox(days: Int = 30): Int {
        val setupAt = db.getSetting("setup_at", "0").toLongOrNull() ?: 0L
        val since = maxOf(setupAt, System.currentTimeMillis() - days * 86_400_000L)
        var imported = 0
        appContext.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf("_id", "address", "body", "date"),
            "date>=?",
            arrayOf(since.toString()),
            "date DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val sender = c.getString(1) ?: "Bank"
                val body = c.getString(2) ?: ""
                val date = c.getLong(3)
                if (processSms(sender, body, date, "provider_$id")) imported++
                if (imported >= 200) break
            }
        }
        return imported
    }

    /** Past Max projects from the owner spreadsheet, plus the payments already received. */
    fun importPastProjects(): Int {
        if (db.getSetting("imported_projects", "0") == "1") return 0
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        val rows = ImportedProjects.ALL.filter { !LocalDate.parse(it.date).isAfter(today) }
        rows.forEachIndexed { index, entry ->
            val id = "imp_" + entry.date + "_" + index
            if (db.getProject(id) == null) {
                db.upsertProject(
                    Project(
                        id = id,
                        date = entry.date,
                        description = entry.name,
                        amount = entry.income.toDouble(),
                        imported = true,
                        updatedAt = IMPORT_BASE + index,
                        createdAt = IMPORT_BASE + index
                    )
                )
            }
        }
        val paidTotal = rows.sumOf { it.paid }.toDouble()
        if (paidTotal > 0.0 && db.getPayment(HISTORY_PAYMENT_ID) == null) {
            db.upsertPayment(
                Payment(
                    id = HISTORY_PAYMENT_ID,
                    date = "2026-11-30",
                    amount = paidTotal,
                    note = "මේ වසරේ project වලට ලැබුණු මුදල් (spreadsheet)",
                    verified = true,
                    verifiedAt = now,
                    updatedAt = now,
                    createdAt = now
                )
            )
        }
        db.setSetting("imported_projects", "1")
        bump()
        return rows.size
    }

    private fun bump() { _revision.value = _revision.value + 1 }

    companion object {
        private const val IMPORT_BASE = 1_600_000_000_000L
        private const val HISTORY_PAYMENT_ID = "pay_spreadsheet_history"
        @Volatile private var instance: PersonalRepository? = null
        fun get(context: Context): PersonalRepository = instance ?: synchronized(this) {
            instance ?: PersonalRepository(context).also { instance = it }
        }
    }
}
