package com.incomebalance.personal.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.incomebalance.core.Project
import com.incomebalance.core.ProjectStatus

class PersonalDb(context: Context) : SQLiteOpenHelper(context.applicationContext, NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE transactions (
                id TEXT PRIMARY KEY,
                type TEXT NOT NULL,
                amount REAL NOT NULL,
                description TEXT NOT NULL,
                category TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL,
                sms_id TEXT,
                bank TEXT,
                occurred_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                linked_payment_id TEXT
            )
        """.trimIndent())
        db.execSQL("CREATE UNIQUE INDEX idx_txn_sms ON transactions(sms_id) WHERE sms_id IS NOT NULL")
        db.execSQL("CREATE INDEX idx_txn_time ON transactions(occurred_at)")
        db.execSQL("""
            CREATE TABLE bank_messages (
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
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_msg_time ON bank_messages(received_at)")
        db.execSQL("""
            CREATE TABLE projects (
                id TEXT PRIMARY KEY,
                date TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL,
                status TEXT NOT NULL,
                claimed_at INTEGER NOT NULL DEFAULT 0,
                verified_at INTEGER NOT NULL DEFAULT 0,
                verification_sms_id TEXT,
                updated_at INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE other_incomes (
                id TEXT PRIMARY KEY,
                date TEXT NOT NULL,
                source TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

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

    fun insertTransaction(txn: Txn): Boolean {
        val cv = ContentValues().apply {
            put("id", txn.id)
            put("type", txn.type)
            put("amount", txn.amount)
            put("description", txn.description)
            put("category", txn.category)
            put("source", txn.source)
            put("sms_id", txn.smsId)
            put("bank", txn.bank)
            put("occurred_at", txn.occurredAt)
            put("created_at", txn.createdAt)
            put("linked_payment_id", txn.linkedPaymentId)
        }
        return writableDatabase.insertWithOnConflict("transactions", null, cv, SQLiteDatabase.CONFLICT_IGNORE) != -1L
    }

    fun updateTransactionLink(smsId: String, paymentId: String) {
        writableDatabase.execSQL("UPDATE transactions SET linked_payment_id=? WHERE sms_id=?", arrayOf(paymentId, smsId))
    }

    fun getTransactions(): List<Txn> {
        readableDatabase.query("transactions", null, null, null, null, null, "occurred_at DESC").use { c ->
            val out = ArrayList<Txn>(c.count)
            while (c.moveToNext()) out.add(c.toTxn())
            return out
        }
    }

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

    fun upsertProject(p: Project) {
        writableDatabase.insertWithOnConflict("projects", null, ContentValues().apply {
            put("id", p.id)
            put("date", p.date)
            put("description", p.description)
            put("amount", p.amount)
            put("status", p.status.name)
            put("claimed_at", p.claimedAt)
            put("verified_at", p.verifiedAt)
            put("verification_sms_id", p.verificationSmsId)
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

    fun insertOtherIncome(item: OtherIncome) {
        writableDatabase.insertWithOnConflict("other_incomes", null, ContentValues().apply {
            put("id", item.id)
            put("date", item.date)
            put("source", item.source)
            put("description", item.description)
            put("amount", item.amount)
            put("created_at", item.createdAt)
            put("updated_at", item.updatedAt)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteOtherIncome(id: String) {
        writableDatabase.delete("other_incomes", "id=?", arrayOf(id))
    }

    fun getOtherIncomes(): List<OtherIncome> {
        readableDatabase.query("other_incomes", null, null, null, null, null, "date DESC, created_at DESC").use { c ->
            val out = ArrayList<OtherIncome>(c.count)
            while (c.moveToNext()) out.add(c.toOtherIncome())
            return out
        }
    }

    private fun Cursor.toTxn() = Txn(
        id = getString(getColumnIndexOrThrow("id")),
        type = getString(getColumnIndexOrThrow("type")),
        amount = getDouble(getColumnIndexOrThrow("amount")),
        description = getString(getColumnIndexOrThrow("description")),
        category = getString(getColumnIndexOrThrow("category")),
        source = getString(getColumnIndexOrThrow("source")),
        smsId = getString(getColumnIndexOrThrow("sms_id")),
        bank = getString(getColumnIndexOrThrow("bank")),
        occurredAt = getLong(getColumnIndexOrThrow("occurred_at")),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        linkedPaymentId = getString(getColumnIndexOrThrow("linked_payment_id"))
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
        status = runCatching { ProjectStatus.valueOf(getString(getColumnIndexOrThrow("status"))) }.getOrDefault(ProjectStatus.DUE),
        claimedAt = getLong(getColumnIndexOrThrow("claimed_at")),
        verifiedAt = getLong(getColumnIndexOrThrow("verified_at")),
        verificationSmsId = getString(getColumnIndexOrThrow("verification_sms_id")),
        updatedAt = getLong(getColumnIndexOrThrow("updated_at")),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    private fun Cursor.toOtherIncome() = OtherIncome(
        id = getString(getColumnIndexOrThrow("id")),
        date = getString(getColumnIndexOrThrow("date")),
        source = getString(getColumnIndexOrThrow("source")),
        description = getString(getColumnIndexOrThrow("description")),
        amount = getDouble(getColumnIndexOrThrow("amount")),
        createdAt = getLong(getColumnIndexOrThrow("created_at")),
        updatedAt = getLong(getColumnIndexOrThrow("updated_at"))
    )

    companion object { private const val NAME = "income_balance.db" }
}
