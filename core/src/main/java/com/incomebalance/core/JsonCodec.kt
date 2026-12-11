package com.incomebalance.core

import org.json.JSONArray
import org.json.JSONObject

object JsonCodec {
    fun cloudToJson(state: CloudState): JSONObject {
        val root = JSONObject()
        root.put("schema", state.schema)
        root.put("agency", state.agency)
        root.put("updatedAt", state.updatedAt)
        val projects = JSONArray()
        state.projects.forEach { projects.put(projectToJson(it)) }
        root.put("projects", projects)
        val payments = JSONArray()
        state.payments.forEach { payments.put(paymentToJson(it)) }
        root.put("payments", payments)
        return root
    }

    fun cloudFromJson(root: JSONObject): CloudState {
        val projects = mutableListOf<Project>()
        val pj = root.optJSONArray("projects")
        if (pj != null) for (i in 0 until pj.length()) {
            val o = pj.optJSONObject(i)
            if (o != null) projects.add(projectFromJson(o))
        }
        val payments = mutableListOf<Payment>()
        val payj = root.optJSONArray("payments")
        if (payj != null) for (i in 0 until payj.length()) {
            val o = payj.optJSONObject(i)
            if (o != null) payments.add(paymentFromJson(o))
        }
        // Schema 1 marked each project as DUE / CLAIMED / VERIFIED. Those flags become payments so
        // old payloads still add up correctly.
        val legacy = root.optJSONArray("projects")
        if (legacy != null && root.optInt("schema", 1) < 2) {
            for (i in 0 until legacy.length()) {
                val o = legacy.optJSONObject(i) ?: continue
                val status = o.optString("status")
                if (status != "CLAIMED" && status != "VERIFIED") continue
                val amount = o.optDouble("amount", 0.0)
                if (amount <= 0.0) continue
                val at = if (status == "VERIFIED") o.optLong("verifiedAt", 0L) else o.optLong("claimedAt", 0L)
                if (payments.any { it.id == "pay_" + o.optString("id") }) continue
                payments.add(
                    Payment(
                        id = "pay_" + o.optString("id"),
                        date = DateLabels.isoDate(if (at > 0L) at else o.optLong("updatedAt", 0L)),
                        amount = amount,
                        note = o.optString("description"),
                        verified = status == "VERIFIED",
                        createdBy = SOURCE_OWNER,
                        verifiedAt = if (status == "VERIFIED") at else 0L,
                        updatedAt = o.optLong("updatedAt", 0L),
                        createdAt = at
                    )
                )
            }
        }
        return CloudState(
            schema = root.optInt("schema", 1),
            agency = root.optString("agency", "Max Advertising"),
            updatedAt = root.optLong("updatedAt", 0L),
            projects = projects,
            payments = payments
        )
    }

    fun projectToJson(p: Project): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("date", p.date)
        put("description", p.description)
        put("amount", p.amount)
        put("imported", p.imported)
        put("deleted", p.deleted)
        put("updatedAt", p.updatedAt)
        put("createdAt", p.createdAt)
    }

    fun projectFromJson(o: JSONObject): Project = Project(
        id = o.optString("id"),
        date = o.optString("date"),
        description = o.optString("description"),
        amount = o.optDouble("amount", 0.0),
        imported = o.optBoolean("imported", false),
        deleted = o.optBoolean("deleted", false),
        updatedAt = o.optLong("updatedAt", 0L),
        createdAt = o.optLong("createdAt", 0L)
    )

    fun paymentToJson(p: Payment): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("date", p.date)
        put("amount", p.amount)
        put("note", p.note)
        put("verified", p.verified)
        put("createdBy", p.createdBy)
        put("verifiedAt", p.verifiedAt)
        put("deleted", p.deleted)
        put("updatedAt", p.updatedAt)
        put("createdAt", p.createdAt)
    }

    fun paymentFromJson(o: JSONObject): Payment = Payment(
        id = o.optString("id"),
        // Older payloads stored a millisecond timestamp instead of a date.
        date = o.optString("date").ifBlank {
            DateLabels.isoDate(
                o.optLong("verifiedAt", 0L).takeIf { it > 0L } ?: o.optLong("claimedAt", 0L).takeIf { it > 0L } ?: o.optLong("updatedAt", 0L)
            )
        },
        amount = o.optDouble("amount", 0.0),
        note = o.optString("note"),
        verified = o.optBoolean("verified", o.optString("status") == "VERIFIED"),
        createdBy = o.optString("createdBy", SOURCE_ME),
        verifiedAt = o.optLong("verifiedAt", 0L),
        deleted = o.optBoolean("deleted", false),
        updatedAt = o.optLong("updatedAt", 0L),
        createdAt = o.optLong("createdAt", o.optLong("updatedAt", 0L))
    )
}
