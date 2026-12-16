package com.incomebalance.personal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.incomebalance.core.Payment
import com.incomebalance.core.Project

class PersonalDb(context: Context) : SQLiteOpenHelper(context.applicationContext, NAME, null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(CREATE_LEDGER)
        db.execSQL(CREATE_BANK_MESSAGES)
        db.execSQL("CREATE INDEX idx_msg_time ON bank_messages(received_at)")
        db.execSQL(CREATE_PROJECTS)
        db.execSQL(CREATE_PAYMENTS)
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            // Payments are their own ledger now, so projects no longer carry a payment status.
            // A device that never actually upgraded keeps its old projects, so only recreate the
            // table when it still has the old shape.
            val legacyProjects = legacyColumnExists(db, "projects", "payment_id")
            if (!tableExists(db, "projects") || legacyProjects) {
                db.execSQL("DROP TABLE IF EXISTS projects")
            }
            db.execSQL(CREATE_PROJECTS)
            db.execSQL(CREATE_PAYMENTS)
            db.execSQL("DELETE FROM settings WHERE key IN ('imported_projects', 'last_sync')")
            db.execSQL("UPDATE bank_messages SET matched_payment_id=NULL")
        }
        if (oldVersion < 3) {
            db.execSQL(CREATE_LEDGER)
            // Old "other incomes" had no confirmation step. They are imported unconfirmed, so the
            // bank balance only moves once I confirm them. Old bank/manual rows already counted.
            if (tableExists(db, "transactions")) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO ledger (id, type, grp, date, title, category, note, amount, confirmed, bank, confirmed_at, created_at, updated_at, sms_id, payment_id)
                    SELECT id, type, CASE WHEN linked_payment_id IS NOT NULL THEN 'MAX' ELSE 'OTHER' END,
                        date(occurred_at / 1000, 'unixepoch', 'localtime'), description, category, '', amount, 1, bank,
                        occurred_at, created_at, occurred_at, sms_id, linked_payment_id FROM transactions
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS transactions")
            }
            if (tableExists(db, "other_incomes")) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO ledger (id, type, grp, date, title, category, note, amount, confirmed, bank, confirmed_at, created_at, updated_at, sms_id, payment_id)
                    SELECT id, 'INCOME', 'OTHER', date, source, '', description, amount, 0, NULL, 0, created_at, updated_at, NULL, NULL FROM other_incomes
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS other_incomes")
            }
        }
    }

    private fun tableExists(db: SQLiteDatabase, name: String): Boolean =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(name)).use { it.moveToFirst() }

    private fun legacyColumnExists(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use {
            if (!it.moveToFirst()) return false
            db.rawQuery("PRAGMA table_info(" + table + ")", null).use { c ->
                var found = false
                while (c.moveToNext()) {
                    if (c.getString(c.getColumnIndexOrThrow("name")) == column) found = true
                }
                found
            }
        }

    // ---------------------------------------------------------------- settings

    fun getSetting(key: String, default: String = ""): String {
        readableDatabase.query("settings", arrayOf("value"), "key=?", arrayOf(key), null, null, null).use { c ->
            return if (c.moveToFirst()) c.getString(0) else default
        }
    }

    fun setSetting(key: String, value: String) {
        writableDatabase.insertWithOnConflict("settings", null, ContentValues().apply {
            put("key", key)
            put("value", value)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // ---------------------------------------------------------------- ledger

    fun upsertLedgerItem(item: LedgerItem) {
        writableDatabase.insertWithOnConflict("ledger", null, ContentValues().apply {
            put("id", item.id)
            put("type", item.type)
            put("grp", item.group)
            put("date", item.date)
            put("title", item.title)
            put("category", item.category)
            put("note", item.note)
            put("amount", item.amount)
            put("confirmed", if (item.confirmed) 1 else 0)
            put("bank", item.bank)
            put("confirmed_at", item.confirmedAt)
            put("created_at", item.createdAt)
            put("updated_at", item.updatedAt)
            put("sms_id", item.smsId)
            put("payment_id", item.paymentId)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteLedgerItem(id: String) {
        writableDatabase.delete("ledger", "id=?", arrayOf(id))
    }

    fun getLedger(): List<LedgerItem> {
        readableDatabase.query("ledger", null, null, null, null, null, "date DESC, created_at DESC").use { c ->
            val out = ArrayList<LedgerItem>(c.count)
            while (c.moveToNext()) out.add(c.toLedgerItem())
            return out
        }
    }

    fun getLedgerItem(id: String): LedgerItem? {
        readableDatabase.query("ledger", null, "id=?", arrayOf(id), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toLedgerItem() else null
        }
    }

    /** The Max income entry that a verified payment created, if any. */
    fun getLedgerItemForPayment(paymentId: String): LedgerItem? {
        readableDatabase.query("ledger", null, "payment_id=?", arrayOf(paymentId), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toLedgerItem() else null
        }
    }

    fun linkLedgerItemToPayment(ledgerId: String, paymentId: String) {
        writableDatabase.execSQL("UPDATE ledger SET payment_id=? WHERE id=?", arrayOf(paymentId, ledgerId))
    }

    /** The proposal that a bank SMS created, used so a verified payment never doubles up. */
    /** Drops every manual and confirmed entry, used when the books are rebuilt from scratch. */
    fun clearLedger() {
        writableDatabase.delete("ledger", null, null)
    }

    fun clearBankMessages() {
        writableDatabase.delete("bank_messages", null, null)
    }

    fun wipeProjects() {
        writableDatabase.delete("projects", null, null)
    }

    fun wipePayments() {
        writableDatabase.delete("payments", null, null)
    }

    fun getLedgerItemForSms(smsId: String): LedgerItem? {
        readableDatabase.query("ledger", null, "sms_id=?", arrayOf(smsId), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toLedgerItem() else null
        }
    }

    fun deleteLedgerItemsForSms(smsId: String) {
        writableDatabase.delete("ledger", "sms_id=?", arrayOf(smsId))
    }

    /** Removing a Max payment also removes the income entry it produced. */
    fun pruneMaxLedger() {
        writableDatabase.execSQL(
            "DELETE FROM ledger WHERE grp='MAX' AND payment_id IS NOT NULL AND payment_id NOT IN (SELECT id FROM payments WHERE deleted=0)"
        )
    }

    // ---------------------------------------------------------------- bank messages

    fun insertBankMessage(msg: BankMessage): Boolean {
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("sender", msg.sender)
            put("body", msg.body)
            put("received_at", msg.receivedAt)
            put("parsed_type", msg.parsedType)
            put("amount", msg.amount)
            put("balance", msg.balance)
            put("bank", msg.bank)
            put("reference", msg.reference)
            put("matched_payment_id", msg.matchedPaymentId)
        }
        return writableDatabase.insertWithOnConflict("bank_messages", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun getBankMessages(): List<BankMessage> {
        readableDatabase.query("bank_messages", null, null, null, null, null, "received_at DESC").use { c ->
            val out = ArrayList<BankMessage>(c.count)
            while (c.moveToNext()) out.add(c.toBankMessage())
            return out
        }
    }

    fun getBankMessage(id: String): BankMessage? {
        readableDatabase.query("bank_messages", null, "id=?", arrayOf(id), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toBankMessage() else null
        }
    }

    fun updateMessageMatch(messageId: String, paymentId: String?) {
        writableDatabase.execSQL("UPDATE bank_messages SET matched_payment_id=? WHERE id=?", arrayOf(paymentId, messageId))
    }

    fun deleteBankMessage(id: String) {
        writableDatabase.delete("bank_messages", "id=?", arrayOf(id))
    }

    /** Drops every entry that a bank SMS produced, keeping my own rows. */
    fun clearSmsLedger() {
        writableDatabase.delete("ledger", "sms_id IS NOT NULL", null)
    }    /** Every ledger row a bank SMS produced. */
    fun getLedgerItemsForSms(smsId: String): List<LedgerItem> {
        readableDatabase.query("ledger", null, "sms_id=?", arrayOf(smsId), null, null, null).use { c ->
            val out = ArrayList<LedgerItem>(c.count)
            while (c.moveToNext()) out.add(c.toLedgerItem())
            return out
        }
    }

    // ---------------------------------------------------------------- projects

    fun upsertProject(p: Project) {
        writableDatabase.insertWithOnConflict("projects", null, ContentValues().apply {
            put("id", p.id)
            put("date", p.date)
            put("description", p.description)
            put("amount", p.amount)
            put("imported", if (p.imported) 1 else 0)
            put("deleted", if (p.deleted) 1 else 0)
            put("updated_at", p.updatedAt)
            put("created_at", p.createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getProjects(): List<Project> {
        readableDatabase.query("projects", null, null, null, null, null, "date DESC, created_at DESC").use { c ->
            val out = ArrayList<Project>(c.count)
            while (c.moveToNext()) out.add(c.toProject())
            return out
        }
    }

    fun getProject(id: String): Project? {
        readableDatabase.query("projects", null, "id=?", arrayOf(id), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toProject() else null
        }
    }

    // ---------------------------------------------------------------- payments

    fun upsertPayment(p: Payment) {
        writableDatabase.insertWithOnConflict("payments", null, ContentValues().apply {
            put("id", p.id)
            put("date", p.date)
            put("amount", p.amount)
            put("note", p.note)
            put("verified", if (p.verified) 1 else 0)
            put("created_by", p.createdBy)
            put("verified_at", p.verifiedAt)
            put("deleted", if (p.deleted) 1 else 0)
            put("updated_at", p.updatedAt)
            put("created_at", p.createdAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getPayments(): List<Payment> {
        readableDatabase.query("payments", null, null, null, null, null, "date DESC, created_at DESC").use { c ->
            val out = ArrayList<Payment>(c.count)
            while (c.moveToNext()) out.add(c.toPayment())
            return out
        }
    }

    fun getPayment(id: String): Payment? {
        readableDatabase.query("payments", null, "id=?", arrayOf(id), null, null, null).use { c ->
            return if (c.moveToFirst()) c.toPayment() else null
        }
    }

    fun deletePayment(id: String) {
        writableDatabase.delete("payments", "id=?", arrayOf(id))
    }

    // ---------------------------------------------------------------- cursors

    private fun Cursor.toLedgerItem() = LedgerItem(
        id = getString(getColumnIndexOrThrow("id")),
        type = getString(getColumnIndexOrThrow("type")),
        group = getString(getColumnIndexOrThrow("grp")),
        date = getString(getColumnIndexOrThrow("date")),
        title = getString(getColumnIndexOrThrow("title")),
        category = getString(getColumnIndexOrThrow("category")),
        note = getString(getColumnIndexOrThrow("note")),
        amount = getDouble(getColumnIndexOrThrow("amount")),
        confirmed = getInt(getColumnIndexOrThrow("confirmed")) == 1,
        bank = getString(getColumnIndexOrThrow("bank")),
        confirmedAt = getLong(getColumnIndexOrThrow("confirmed_at")),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
        smsId = getString(getColumnIndexOrThrow("sms_id")),
        paymentId = getString(getColumnIndexOrThrow("payment_id"))
    )

    private fun Cursor.toBankMessage() = BankMessage(
        id = getString(getColumnIndexOrThrow("id")),
        sender = getString(getColumnIndexOrThrow("sender")),
        body = getString(getColumnIndexOrThrow("body")),
        receivedAt = getLong(getColumnIndexOrThrow("received_at")),
        parsedType = getString(getColumnIndexOrThrow("parsed_type")),
        amount = if (isNull(getColumnIndexOrThrow("amount"))) null else getDouble(getColumnIndexOrThrow("amount")),
        balance = if (isNull(getColumnIndexOrThrow("balance"))) null else getDouble(getColumnIndexOrThrow("balance")),
        bank = getString(getColumnIndexOrThrow("bank")),
        reference = getString(getColumnIndexOrThrow("reference")),
        matchedPaymentId = getString(getColumnIndexOrThrow("matched_payment_id"))
    )

    private fun Cursor.toProject() = Project(
        id = getString(getColumnIndexOrThrow("id")),
        date = getString(getColumnIndexOrThrow("date")),
        description = getString(getColumnIndexOrThrow("description")),
        amount = getDouble(getColumnIndexOrThrow("amount")),
        imported = getInt(getColumnIndexOrThrow("imported")) == 1,
        deleted = getInt(getColumnIndexOrThrow("deleted")) == 1,
        updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    private fun Cursor.toPayment() = Payment(
        id = getString(getColumnIndexOrThrow("id")),
        date = getString(getColumnIndexOrThrow("date")),
        amount = getDouble(getColumnIndexOrThrow("amount")),
        note = getString(getColumnIndexOrThrow("note")),
        verified = getInt(getColumnIndexOrThrow("verified")) == 1,
        createdBy = getString(getColumnIndexOrThrow("created_by")),
        verifiedAt = getLong(getColumnIndexOrThrow("verified_at")),
        deleted = getInt(getColumnIndexOrThrow("deleted")) == 1,
        updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    companion object {
        private const val NAME = "income_balance.db"

        private val CREATE_LEDGER = """
            CREATE TABLE IF NOT EXISTS ledger (
                id TEXT PRIMARY KEY,
                type TEXT NOT NULL,
                grp TEXT NOT NULL,
                date TEXT NOT NULL,
                title TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT '',
                note TEXT NOT NULL DEFAULT '',
                amount REAL NOT NULL,
                confirmed INTEGER NOT NULL DEFAULT 0,
                bank TEXT,
                confirmed_at INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                sms_id TEXT,
                payment_id TEXT
            )
        """.trimIndent()

        private val CREATE_BANK_MESSAGES = """
            CREATE TABLE IF NOT EXISTS bank_messages (
                id TEXT PRIMARY KEY,
                sender TEXT NOT NULL,
                body TEXT NOT NULL,
                received_at INTEGER NOT NULL,
                parsed_type TEXT,
                amount REAL,
                balance REAL,
                bank TEXT NOT NULL,
                reference TEXT,
                matched_payment_id TEXT
            )
        """.trimIndent()

        private val CREATE_PROJECTS = """
            CREATE TABLE IF NOT EXISTS projects (
                id TEXT PRIMARY KEY,
                date TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL,
                imported INTEGER NOT NULL DEFAULT 0,
                deleted INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
        """.trimIndent()

        private val CREATE_PAYMENTS = """
            CREATE TABLE IF NOT EXISTS payments (
                id TEXT PRIMARY KEY,
                date TEXT NOT NULL,
                amount REAL NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                verified INTEGER NOT NULL DEFAULT 0,
                created_by TEXT NOT NULL,
                verified_at INTEGER NOT NULL DEFAULT 0,
                deleted INTEGER NOT NULL DEFAULT 0,
                updated_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
        """.trimIndent()
    }
}
