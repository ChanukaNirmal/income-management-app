package com.incomebalance.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentLedgerTest {

    private fun imported() = Project(
        id = "imp_1",
        date = "2025-07-29",
        description = "Algo Trading",
        amount = 2000.0,
        imported = true,
        createdAt = 1L,
        updatedAt = 1L
    )

    private fun historyPayment(amount: Double) = Payment(
        id = "pay_spreadsheet_history",
        date = "2026-11-30",
        amount = amount,
        note = "spreadsheet",
        verified = true,
        verifiedAt = 5L,
        createdAt = 5L,
        updatedAt = 5L
    )

    @Test
    fun importedProjectsAreVisibleInTheirMonth() {
        val state = CloudState(projects = listOf(imported()))
        assertEquals(1, state.liveProjects.forMonth("2025-07").size)
        assertEquals(0, state.liveProjects.forMonth("2026-07").size)
        assertTrue(state.liveProjects[0].imported)
    }

    @Test
    fun oneLumpPaymentCoversManyProjects() {
        val projects = listOf(imported(), imported().copy(id = "imp_2", date = "2025-08-02"))
        val state = CloudState(projects = projects, payments = listOf(historyPayment(3000.0)))
        assertEquals(4000.0, state.billed, 0.001)
        assertEquals(3000.0, state.paid, 0.001)
        assertEquals(1000.0, state.due, 0.001)
    }

    @Test
    fun importedRowsStaySeparateWhenNamesRepeat() {
        val projects = listOf(imported(), imported().copy(id = "imp_2", date = "2025-08-02"))
        assertEquals(2, projects.distinctBy { it.id }.size)
    }

    @Test
    fun importedProjectsAndPaymentsReachTheCloud() {
        val state = CloudState(projects = listOf(imported()), payments = listOf(historyPayment(2000.0)))
        val json = JSONObject(JsonCodec.cloudToJson(state).toString())
        assertEquals(1, json.getJSONArray("projects").length())
        assertEquals(1, json.getJSONArray("payments").length())
        val copy = JsonCodec.cloudFromJson(json)
        assertTrue(copy.projects[0].imported)
        assertTrue(copy.payments[0].verified)
        assertEquals("2026-11-30", copy.payments[0].date)
    }

    @Test
    fun legacyProjectStatusIsConvertedToAPayment() {
        val json = JSONObject()
        json.put("schema", 1)
        json.put("updatedAt", 10L)
        json.put("projects", org.json.JSONArray().put(JSONObject().put("id", "p1").put("description", "Old job").put("amount", 5000.0).put("status", "VERIFIED").put("verifiedAt", 1_700_000_000_000L).put("updatedAt", 10L)))
        json.put("payments", org.json.JSONArray())
        val state = JsonCodec.cloudFromJson(json)
        assertEquals(1, state.projects.size)
        assertEquals(1, state.payments.size)
        assertEquals(5000.0, state.paid, 0.001)
    }
}
