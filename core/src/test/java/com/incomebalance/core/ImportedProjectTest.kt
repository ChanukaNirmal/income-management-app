package com.incomebalance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test

class ImportedProjectTest {

    private fun project() = Project(
        id = "imp_1",
        date = "2025-07-29",
        description = "Algo Trading",
        amount = 2000.0,
        status = ProjectStatus.VERIFIED,
        createdAt = Long.MIN_VALUE,
        updatedAt = 1L
    )

    @Test
    fun importedProjectIsSettled() {
        assertTrue(project().isImported())
        assertTrue(project().isSettled())
    }

    @Test
    fun importedProjectsNeverReachTheCloud() {
        val state = CloudState(
            projects = listOf(project(), Project("live", "2026-12-10", "Live", 2000.0, updatedAt = 2L, createdAt = 2L)),
            payments = emptyList()
        )
        val json = JSONObject(JsonCodec.cloudToJson(state).toString())
        assertEquals(1, json.getJSONArray("projects").length())
        assertFalse(json.toString().contains("Algo Trading"))
    }
}
