package com.incomebalance.personal.data

import android.content.Context
import android.provider.Telephony
import com.incomebalance.core.CloudStore
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
import com.incomebalance.core.Payment
import com.incomebalance.core.Project
import com.incomebalance.core.ProjectStatus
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
        return PersonalSnapshot(
            initialBalance = initial,
            setupComplete = db.getSetting("setup_complete", "0") == "1",
            transactions = txns,
            messages = db.getBankMessages(),
            projects = db.getProjects(),
            otherIncomes = db.getOtherIncomes(),
            bankBalance = initial + income - expense,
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
            status = ProjectStatus.DUE,
            updatedAt = now,
            createdAt = now
        )
        db.upsertProject(project)
        bump()
        return project
    }

    fun updateProject(id: String, date: String, description: String, amount: Double) {
        val old = db.getProject(id) ?: return
        if (old.status != ProjectStatus.DUE) return
        db.upsertProject(old.copy(date = date, description = description, amount = amount, updatedAt = System.currentTimeMillis()))
        bump()
    }

    suspend fun syncCloud(): Result<Unit> {
        _sync.value = _sync.value.copy(syncing = true, error = null)
        return try {
            var remote = CloudStore.fetch()
            val local = db.getProjects()
            val localNewer = local.filter { lp ->
                val rp = remote.projects.firstOrNull { it.id == lp.id }
                rp == null || lp.updatedAt > rp.updatedAt
            }
            if (localNewer.isNotEmpty()) {
                remote = CloudStore.update { current ->
                    val map = current.projects.associateBy { it.id }.toMutableMap()
                    localNewer.forEach { lp ->
                        val rp = map[lp.id]
                        if (rp == null || lp.updatedAt > rp.updatedAt) map[lp.id] = lp
                    }
                    val projects = map.values.sortedWith(compareByDescending<Project> { it.date }.thenByDescending { it.createdAt })
                    current.copy(projects = projects, payments = rebuildPayments(projects))
                }
            }
            remote.projects.forEach { db.upsertProject(it) }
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

    private fun rebuildPayments(projects: List<Project>): List<Payment> {
        return projects.filter { it.status != ProjectStatus.DUE }.map { p ->
            Payment(
                id = "pay_${p.id}",
                projectId = p.id,
                amount = p.amount,
                status = p.status,
                claimedAt = p.claimedAt,
                verifiedAt = p.verifiedAt,
                verifiedSmsId = p.verificationSmsId,
                updatedAt = p.updatedAt
            )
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
            val claim = findClaimForAmount(parsedAmount, receivedAt)
            if (claim != null) db.updateMessageMatch(stableId, "pay_${claim.id}")
        }
        bump()
        return true
    }

    private fun findClaimForAmount(amount: Double, receivedAt: Long): Project? {
        return db.getProjects()
            .filter { it.status == ProjectStatus.CLAIMED && abs(it.amount - amount) < 0.01 }
            .filter { receivedAt >= it.claimedAt - 86_400_000L }
            .minByOrNull { abs(it.claimedAt - receivedAt) }
    }

    fun matchingMessage(project: Project): BankMessage? {
        val linked = db.getBankMessages().firstOrNull { it.matchedPaymentId == "pay_${project.id}" }
        if (linked != null) return linked
        return db.getBankMessages()
            .filter { it.parsedType == "INCOME" && it.amount != null && abs(it.amount - project.amount) < 0.01 }
            .filter { it.receivedAt >= project.claimedAt - 86_400_000L }
            .filter { it.matchedPaymentId == null }
            .minByOrNull { abs(it.receivedAt - project.claimedAt) }
    }

    suspend fun verifyProject(projectId: String, smsId: String?, allowWithoutSms: Boolean = false): Result<Unit> {
        val project = db.getProject(projectId) ?: return Result.failure(IllegalStateException("Project not found"))
        if (project.status != ProjectStatus.CLAIMED) return Result.failure(IllegalStateException("This payment is not awaiting verification"))
        val message = smsId?.let { db.getBankMessage(it) }
        if (message == null && !allowWithoutSms) return Result.failure(IllegalStateException("A matching bank SMS is required"))
        val now = System.currentTimeMillis()
        val verified = project.copy(
            status = ProjectStatus.VERIFIED,
            verifiedAt = now,
            verificationSmsId = message?.id,
            updatedAt = now
        )
        db.upsertProject(verified)
        if (message != null) {
            db.updateMessageMatch(message.id, "pay_${project.id}")
            db.updateTransactionLink(message.id, "pay_${project.id}")
        } else {
            db.insertTransaction(
                Txn(
                    id = UUID.randomUUID().toString(),
                    type = "INCOME",
                    amount = project.amount,
                    description = "Max Advertising • ${project.description}",
                    category = "Project payment",
                    source = "PROJECT_VERIFY",
                    smsId = null,
                    bank = "Max Advertising",
                    occurredAt = now,
                    createdAt = now,
                    linkedPaymentId = "pay_${project.id}"
                )
            )
        }
        bump()
        return runCatching {
            CloudStore.update { state ->
                val projects = state.projects.toMutableList()
                val pidx = projects.indexOfFirst { it.id == project.id }
                if (pidx >= 0) projects[pidx] = verified else projects.add(verified)
                val payments = state.payments.toMutableList()
                val idx = payments.indexOfFirst { it.projectId == project.id }
                val payment = Payment(
                    id = "pay_${project.id}",
                    projectId = project.id,
                    amount = project.amount,
                    status = ProjectStatus.VERIFIED,
                    claimedAt = project.claimedAt,
                    verifiedAt = now,
                    verifiedSmsId = message?.id,
                    updatedAt = now
                )
                if (idx >= 0) payments[idx] = payment else payments.add(payment)
                state.copy(projects = projects, payments = payments)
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

    /** Past Max projects from the owner spreadsheet. Runs once and never touches the cloud. */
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
                        status = ProjectStatus.VERIFIED,
                        verifiedAt = now,
                        updatedAt = IMPORT_BASE + index,
                        createdAt = Long.MIN_VALUE
                    )
                )
            }
        }
        db.setSetting("imported_projects", "1")
        bump()
        return rows.size
    }

    fun importedTotals(): ImportedTotals {
        val rows = ImportedProjects.ALL.filter { !LocalDate.parse(it.date).isAfter(LocalDate.now()) }
        return ImportedTotals(rows.size, rows.sumOf { it.income }, rows.sumOf { it.paid })
    }

    private fun bump() { _revision.value = _revision.value + 1 }

    companion object {
        private const val IMPORT_BASE = 1_600_000_000_000L
        @Volatile private var instance: PersonalRepository? = null
        fun get(context: Context): PersonalRepository = instance ?: synchronized(this) {
            instance ?: PersonalRepository(context).also { instance = it }
        }
    }
}
