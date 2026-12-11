package com.incomebalance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonCodecTest {

    private fun sample(): CloudState {
        val now = 1_700_000_000_000L
        val project = Project(
            id = "p1",
            date = "2026-12-11",
            description = "Social media campaign",
            amount = 12500.0,
            status = ProjectStatus.CLAIMED,
            claimedAt = now,
            verifiedAt = 0L,
            verificationSmsId = "sms_secret_123",
            updatedAt = now,
            createdAt = now - 1000L
        )
        val payment = Payment(
            id = "pay_p1",
            projectId = "p1",
            amount = 12500.0,
            status = ProjectStatus.CLAIMED,
            claimedAt = now,
            verifiedAt = 0L,
            verifiedSmsId = "sms_secret_123",
            updatedAt = now
        )
        return CloudState(1, "Max Advertising", now, listOf(project), listOf(payment))
    }

    @Test
    fun roundTripKeepsProjectAndPayment() {
        val state = sample()
        val copy = JsonCodec.cloudFromJson(JsonCodec.cloudToJson(state))
        assertEquals(1, copy.projects.size)
        assertEquals("p1", copy.projects[0].id)
        assertEquals(12500.0, copy.projects[0].amount, 0.001)
        assertEquals(ProjectStatus.CLAIMED, copy.projects[0].status)
        assertEquals(1, copy.payments.size)
        assertEquals("pay_p1", copy.payments[0].id)
    }

    @Test
    fun cloudJsonNeverContainsSmsIds() {
        val json = JsonCodec.cloudToJson(sample()).toString()
        assertFalse(json.contains("sms_secret_123"))
        assertFalse(json.contains("verificationSmsId"))
        assertFalse(json.contains("verifiedSmsId"))
        assertTrue(json.contains("Social media campaign"))
    }

    @Test
    fun mergePrefersNewerProject() {
        val old = sample().projects[0]
        val newer = old.copy(status = ProjectStatus.VERIFIED, updatedAt = old.updatedAt + 1000L)
        val merged = CloudStore.mergeProjects(listOf(old), listOf(newer))
        assertEquals(1, merged.size)
        assertEquals(ProjectStatus.VERIFIED, merged[0].status)
    }
}
