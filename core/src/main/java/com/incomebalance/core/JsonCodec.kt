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
        // Imported past records stay on the personal device and are never uploaded.
        state.projects.filterNot { it.isImported() }.forEach { projects.put(projectToJson(it)) }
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
        put("status", p.status.name)
        put("claimedAt", p.claimedAt)
        put("verifiedAt", p.verifiedAt)
        put("updatedAt", p.updatedAt)
        put("createdAt", p.createdAt)
    }

    fun projectFromJson(o: JSONObject): Project = Project(
        id = o.optString("id"),
        date = o.optString("date"),
        description = o.optString("description"),
        amount = o.optDouble("amount", 0.0),
        status = runCatching { ProjectStatus.valueOf(o.optString("status", "DUE")) }.getOrDefault(ProjectStatus.DUE),
        claimedAt = o.optLong("claimedAt", 0L),
        verifiedAt = o.optLong("verifiedAt", 0L),
        verificationSmsId = null,
        updatedAt = o.optLong("updatedAt", 0L),
        createdAt = o.optLong("createdAt", 0L)
    )

    fun paymentToJson(p: Payment): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("projectId", p.projectId)
        put("amount", p.amount)
        put("status", p.status.name)
        put("claimedAt", p.claimedAt)
        put("verifiedAt", p.verifiedAt)
        put("updatedAt", p.updatedAt)
    }

    fun paymentFromJson(o: JSONObject): Payment = Payment(
        id = o.optString("id"),
        projectId = o.optString("projectId"),
        amount = o.optDouble("amount", 0.0),
        status = runCatching { ProjectStatus.valueOf(o.optString("status", "CLAIMED")) }.getOrDefault(ProjectStatus.CLAIMED),
        claimedAt = o.optLong("claimedAt", 0L),
        verifiedAt = o.optLong("verifiedAt", 0L),
        verifiedSmsId = null,
        updatedAt = o.optLong("updatedAt", 0L)
    )
}
