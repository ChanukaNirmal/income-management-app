package com.incomebalance.personal.data

import android.content.Context
import android.provider.Telephony
import com.incomebalance.core.CloudStore
import com.incomebalance.core.DateLabels
import com.incomebalance.core.Money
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

    /** My ledger plus the Max Advertising books. Every total is derived, never stored. */
    fun snapshot(): PersonalSnapshot {
        val initial = openingBalance()
        return PersonalSnapshot(
            initialBalance = initial,
            setupComplete = db.getSetting("setup_complete", "0") == "1",
            ledger = db.getLedger(),
            messages = db.getBankMessages(),
            projects = db.getProjects().filterNot { it.deleted },
            payments = db.getPayments().filterNot { it.deleted },
            lastSyncAt = db.getSetting("last_sync", "0").toLongOrNull() ?: 0L
        )
    }

    fun openingBalance(): Double = db.getSetting("initial_balance", "0").toDoubleOrNull() ?: 0.0

    fun completeSetup(balance: Double) {
        db.setSetting("baseline_balance_amount", balance.toString())
        db.setSetting("initial_balance", balance.toString())
        db.setSetting("setup_complete", "1")
        db.setSetting("setup_at", System.currentTimeMillis().toString())
        bump()
    }

    /**
     * Changing the balance keeps the same figure the owner typed even after expenses, so the new
     * figure is stored as the target and the opening balance is worked back from it.
     */
    fun updateOpeningBalance(balance: Double) {
        db.setSetting("baseline_balance_amount", balance.toString())
        db.setSetting("initial_balance", (balance + currentExpenseTotal()).toString())
        bump()
    }

    // ================================================================ my entries

    /**
     * Adds one of my incomes or expenses. A new entry waits for confirmation unless I confirm it
     * right away, which is what moves the bank balance.
     */
    fun addEntry(
        type: String,
        date: String,
        title: String,
        category: String,
        note: String,
        amount: Double,
        confirmed: Boolean
    ): LedgerItem {
        val now = System.currentTimeMillis()
        val item = LedgerItem(
            id = UUID.randomUUID().toString(),
            type = type,
            group = GROUP_OTHER,
            date = date,
            title = title.ifBlank { if (type == "INCOME") "ආදායම" else "වියදම" },
            category = category.ifBlank { if (type == "INCOME") "ආදායම" else "වියදම" },
            note = note,
            amount = amount,
            confirmed = confirmed,
            bank = null,
            confirmedAt = if (confirmed) now else 0L,
            createdAt = now,
            updatedAt = now
        )
        db.upsertLedgerItem(item)
        bump()
        return item
    }

    fun updateEntry(id: String, date: String, title: String, category: String, note: String, amount: Double) {
        val old = db.getLedgerItem(id) ?: return
        db.upsertLedgerItem(
            old.copy(
                date = date, title = title, category = category, note = note, amount = amount,
                updatedAt = System.currentTimeMillis()
            )
        )
        bump()
    }

    fun deleteEntry(id: String) {
        db.deleteLedgerItem(id)
        bump()
    }

    /** Ela kiyala confirm karanawa: income bank ekata ekathu wenawa, expense bank eken adu wenawa. */
    fun confirmEntry(id: String) {
        val old = db.getLedgerItem(id) ?: return
        if (old.confirmed) return
        val now = System.currentTimeMillis()
        db.upsertLedgerItem(old.copy(confirmed = true, confirmedAt = now, updatedAt = now))
        bump()
    }

    fun confirmAll(ids: List<String>) {
        ids.forEach { confirmEntry(it) }
    }

    // ================================================================ Max Advertising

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

    /** A payment the owner says he made. It only reaches the bank once I confirm it. */
    fun addPayment(date: String, amount: Double, note: String, createdBy: String = SOURCE_ME): Payment {
        val now = System.currentTimeMillis()
        val payment = Payment(
            id = UUID.randomUUID().toString(),
            date = date,
            amount = amount,
            note = note,
            verified = false,
            createdBy = createdBy,
            verifiedAt = 0L,
            updatedAt = now,
            createdAt = now
        )
        db.upsertPayment(payment)
        bump()
        return payment
    }

    /**
     * Editing a verified payment also updates the income entry it created, otherwise the bank
     * balance would keep reflecting the old amount.
     */
    fun updatePayment(id: String, date: String, amount: Double, note: String) {
        val old = db.getPayment(id) ?: return
        val now = System.currentTimeMillis()
        db.upsertPayment(old.copy(date = date, amount = amount, note = note, updatedAt = now))
        db.getLedgerItemForPayment(id)?.let { linked ->
            db.upsertLedgerItem(
                linked.copy(
                    date = date,
                    amount = amount,
                    title = note.ifBlank { linked.title },
                    updatedAt = now
                )
            )
        }
        bump()
    }

    /** Deleting a Max payment also withdraws the income it had added to the bank. */
    fun deletePayment(id: String) {
        val old = db.getPayment(id) ?: return
        db.upsertPayment(old.copy(deleted = true, updatedAt = System.currentTimeMillis()))
        db.pruneMaxLedger()
        bump()
    }

    /**
     * The same payment was once recorded three times because every tap added a new row. The owner
     * confirmed a single Rs. 213,700 payment, so repeat copies of one amount are kept as one and
     * the extras are deleted here and in the shared books the agency app reads.
     */
    private suspend fun dedupePayments(merged: List<Payment>) {
        val duplicates = merged.filterNot { it.deleted }
            .groupBy { it.amount }
            .values
            .flatMap { same -> if (same.size < 2) emptyList() else same.sortedBy { it.createdAt }.drop(1) }
        if (duplicates.isEmpty()) return
        val now = System.currentTimeMillis()
        duplicates.forEach { db.upsertPayment(it.copy(deleted = true, updatedAt = now)) }
        CloudStore.update { state ->
            val ids = duplicates.map { it.id }.toSet()
            state.copy(payments = state.payments.map { if (it.id in ids) it.copy(deleted = true, updatedAt = now) else it })
        }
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
            dedupePayments(merged.payments)
            db.pruneMaxLedger()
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

    // ================================================================ bank SMS

    /** sms කියවා ස්වයංක්‍රීයව ඇතුළත් කිරීම. On by default: the owner asked for it. */
    fun autoSmsEnabled(): Boolean = db.getSetting(AUTO_SMS_KEY, "1") == "1"

    fun setAutoSms(enabled: Boolean) {
        db.setSetting(AUTO_SMS_KEY, if (enabled) "1" else "0")
        bump()
    }

    /** Undo an automatically created entry (its matched payment, ledger row and bank message). */
    fun removeAutoSms(smsId: String) {
        val msg = db.getBankMessage(smsId)
        msg?.matchedPaymentId?.let { db.deletePayment(it) }
        db.deleteLedgerItemsForSms(smsId)
        db.deleteBankMessage(smsId)
        bump()
    }

    /**
     * Every SMS the phone already had was part of the balance I confirmed, so the first scan only
     * records them as a log. This returns true once, and until the seeding scan is finished no
     * message is filed as an entry.
     */
    fun seedSmsBaseline(): Boolean {
        if (db.getSetting(SMS_SEED_KEY, "0") == "1") return false
        db.setSetting(SMS_SEED_KEY, "seeding")
        bump()
        return true
    }

    private fun seedingSms(): Boolean = db.getSetting(SMS_SEED_KEY, "0") == "seeding"

    /** Called right after the seeding scan: past messages stay a log, not ledger entries. */
    fun clearSmsEntries() {
        db.clearSmsLedger()
        db.setSetting(SMS_SEED_KEY, "1")
        bump()
    }

    /**
     * A bank SMS becomes an income or an expense the moment it arrives, with no confirmation:
     * "credited" adds to my incomes, "debited" adds to my expenses, and the amount is read from
     * the message. The only exception is a credit that belongs to a Max payment the owner already
     * recorded, which would otherwise be counted twice.
     */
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
        if (!autoSmsEnabled() || seedingSms()) {
            bump()
            return true
        }
        if (db.getSetting("setup_complete", "0") != "1") {
            bump()
            return true
        }
        val parsedType = parsed.type
        val parsedAmount = parsed.amount
        if (parsed.isBank && parsedType != null && parsedAmount != null && db.getLedgerItemForSms(stableId) == null) {
            if (parsedType == TransactionType.INCOME) {
                val claim = findPaymentForAmount(parsedAmount, receivedAt)
                if (claim != null) {
                    // The owner's payment is already waiting, so the SMS belongs to it.
                    db.updateMessageMatch(stableId, claim.id)
                    bump()
                    return true
                }
            }
            val now = System.currentTimeMillis()
            val isIncome = parsedType == TransactionType.INCOME
            db.upsertLedgerItem(
                LedgerItem(
                    id = UUID.randomUUID().toString(),
                    type = parsedType.name,
                    group = GROUP_OTHER,
                    date = DateLabels.isoDate(receivedAt),
                    title = parsed.description?.ifBlank { null }
                        ?: if (isIncome) "${parsed.bank} • බැංකුවට ලැබීම" else "${parsed.bank} • බැංකුවෙන් ගෙවීම",
                    category = parsed.description?.ifBlank { null }
                        ?: if (isIncome) "බැංකු ලැබීම" else "බැංකු ගෙවීම",
                    note = "",
                    amount = parsedAmount,
                    confirmed = true,
                    bank = parsed.bank,
                    confirmedAt = now,
                    createdAt = now,
                    updatedAt = now,
                    smsId = stableId
                )
            )
        }
        bump()
        return true
    }

    /** The income or expense a bank SMS just created, for the notification. */
    fun autoEntryFor(smsId: String): LedgerItem? = db.getLedgerItemForSms(smsId)

    /** The Max payment a bank credit belongs to, when the SMS was filed against it. */
    fun matchedPaymentFor(smsId: String): Payment? {
        val message = db.getBankMessage(smsId) ?: return null
        val id = message.matchedPaymentId ?: return null
        return db.getPayment(id)?.takeIf { !it.deleted }
    }

    /** A payment the owner recorded that matches this bank credit, if one is waiting. */
    private fun findPaymentForAmount(amount: Double, receivedAt: Long): Payment? = db.getPayments()
        .filter { !it.deleted && !it.verified && abs(it.amount - amount) < 0.01 }
        .filter { receivedAt >= paymentAnchor(it) - 3 * DAY_MS }
        .minByOrNull { abs(paymentAnchor(it) - receivedAt) }

    private fun paymentAnchor(p: Payment): Long = p.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()

    fun matchingMessage(payment: Payment): BankMessage? {
        val linked = db.getBankMessages().firstOrNull { it.matchedPaymentId == payment.id }
        if (linked != null) return linked
        return db.getBankMessages()
            .filter { it.parsedType == "INCOME" && it.amount != null && abs(it.amount - payment.amount) < 0.01 }
            .filter { it.matchedPaymentId == null }
            .filter { abs(it.receivedAt - paymentAnchor(payment)) <= 5 * DAY_MS }
            .minByOrNull { abs(it.receivedAt - paymentAnchor(payment)) }
    }

    /**
     * Confirming a Max payment is what adds it to the bank balance. It writes an already
     * confirmed Max income entry, replacing any proposal the bank SMS had made.
     */
    suspend fun verifyPayment(paymentId: String, smsId: String?, allowWithoutSms: Boolean = false): Result<Unit> {
        val payment = db.getPayment(paymentId) ?: return Result.failure(IllegalStateException("ගෙවීම හමු නොවීය"))
        if (payment.verified) return Result.success(Unit)
        val message = smsId?.let { db.getBankMessage(it) }
        if (message == null && !allowWithoutSms) return Result.failure(IllegalStateException("ගැළපෙන බැංකු SMS එකක් අවශ්‍යයි"))
        val now = System.currentTimeMillis()
        val verified = payment.copy(verified = true, verifiedAt = now, updatedAt = now)
        db.upsertPayment(verified)
        if (message != null) {
            db.updateMessageMatch(message.id, payment.id)
            db.deleteLedgerItemsForSms(message.id)
        }
        val existing = db.getLedgerItemForPayment(payment.id)
        if (existing != null) db.deleteLedgerItem(existing.id)
        db.upsertLedgerItem(
            LedgerItem(
                id = if (existing != null) existing.id else UUID.randomUUID().toString(),
                type = "INCOME",
                group = GROUP_MAX,
                date = payment.date,
                title = "Max Advertising • " + payment.note.ifBlank { "ගෙවීම" },
                category = GROUP_MAX,
                note = payment.note,
                amount = payment.amount,
                confirmed = true,
                bank = "Max Advertising",
                confirmedAt = now,
                createdAt = payment.createdAt.takeIf { it > 0L } ?: now,
                updatedAt = now,
                paymentId = payment.id
            )
        )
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

    /**
     * Reads the bank SMS already on the phone and returns the entries it filed, newest first.
     * Messages already filed are skipped by their provider id, so nothing is ever counted twice.
     */
    fun scanInbox(days: Int = 30): List<LedgerItem> {
        val floor = System.currentTimeMillis() - days * DAY_MS
        val filed = ArrayList<LedgerItem>()
        appContext.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf("_id", "address", "body", "date"),
            "date>?",
            arrayOf(floor.toString()),
            "date DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val sender = c.getString(1) ?: "Bank"
                val body = c.getString(2) ?: ""
                val date = c.getLong(3)
                val smsId = "provider_$id"
                if (processSms(sender, body, date, smsId)) {
                    db.getLedgerItemForSms(smsId)?.let { filed.add(it) }
                }
                if (filed.size >= 200) break
            }
        }
        return filed
    }

    /**
     * One-time rebuild of the books from the owner spreadsheet.
     *
     * Every previous transaction is cleared so the figures are exactly the ones on the spreadsheet:
     * Rs. 213,700 paid by Max Advertising and Rs. 57,800 still owed out of Rs. 271,500 billed.
     * Max money is not one of my incomes, so the opening balance is what makes the bank balance
     * read Rs. 9,612.26 once my own expenses are taken away, and keeps reading the same figure
     * after each expense is confirmed.
     */
    fun applyBaseline(): Boolean {
        if (db.getSetting(BASELINE_KEY, "0") == "1") return false
        db.clearLedger()
        db.setSetting("baseline_balance_amount", BASELINE_BALANCE.toString())
        db.wipeProjects()
        db.wipePayments()
        db.setSetting("imported_projects", "0")
        importPastProjects()
        // Written after the import so the balance is exactly the figure the owner confirmed.
        db.setSetting("initial_balance", baselineOpening().toString())
        db.setSetting("baseline_applied_at", System.currentTimeMillis().toString())
        db.setSetting(BASELINE_KEY, "1")
        bump()
        return true
    }

    /** True until the rebuilt books have replaced the copy the agency app reads. */
    fun baselinePublished(): Boolean = db.getSetting("baseline_published", "0") == "1"

    /**
     * Replaces the shared Max books with the rebuilt ones, so the agency app shows exactly the
     * same projects and payments instead of keeping whatever it had before.
     */
    suspend fun publishBaseline(): Result<Unit> {
        return try {
            // Repeat copies of one payment go first, otherwise a copy that is only in the cloud
            // would come back on the next sync and refill the books with deleted rows.
            dedupePayments(CloudStore.fetch().payments)
            val projects = db.getProjects().filterNot { it.deleted }
            val payments = CloudStore.fetch().payments.filterNot { it.deleted }
            CloudStore.update { it.copy(projects = projects, payments = payments) }
            val now = System.currentTimeMillis()
            db.setSetting("last_sync", now.toString())
            db.setSetting("baseline_published", "1")
            _sync.value = SyncStatus(syncing = false, error = null, lastSyncAt = now)
            bump()
            Result.success(Unit)
        } catch (e: Exception) {
            _sync.value = SyncStatus(syncing = false, error = e.message ?: "Sync failed")
            Result.failure(e)
        }
    }

    /** The bank balance now that nothing else moves it: Max money minus what I already spent. */
    fun baselineOpening(): Double {
        val saved = db.getSetting("baseline_balance_amount", "").toDoubleOrNull() ?: BASELINE_BALANCE
        return saved + currentExpenseTotal()
    }

    private fun currentExpenseTotal(): Double =
        db.getLedger().filter { it.type == "EXPENSE" && it.confirmed }.sumOf { it.amount }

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
            val historical = Payment(
                id = HISTORY_PAYMENT_ID,
                date = "2026-11-30",
                amount = paidTotal,
                note = "මේ වසරේ project වලට ලැබුණු මුදල් (spreadsheet)",
                verified = true,
                verifiedAt = now,
                updatedAt = now,
                createdAt = now
            )
            // Money received in past years is already inside the bank balance the owner confirmed,
            // so it is recorded as a Payment only. A new payment still adds a ledger income.
            db.upsertPayment(historical)
        }
        db.setSetting("imported_projects", "1")
        bump()
        return rows.size
    }

    private fun bump() { _revision.value = _revision.value + 1 }

    companion object {
        private const val DAY_MS = 86_400_000L
        private const val IMPORT_BASE = 1_600_000_000_000L
        private const val HISTORY_PAYMENT_ID = "pay_spreadsheet_history"
        private const val BASELINE_KEY = "baseline_2026_12"
        private const val AUTO_SMS_KEY = "auto_sms_enabled"
        private const val SMS_SEED_KEY = "sms_baseline_seeded"
        /** The bank balance the owner confirmed for the rebuilt books. */
        private const val BASELINE_BALANCE = 9_612.26

        @Volatile private var instance: PersonalRepository? = null
        fun get(context: Context): PersonalRepository = instance ?: synchronized(this) {
            instance ?: PersonalRepository(context).also { instance = it }
        }
    }
}