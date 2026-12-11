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
            updatedAt = now,
            createdAt = now - 1000L
        )
        val payment = Payment(
            id = "pay_p1",
            date = "2026-12-15",
            amount = 25000.0,
            note = "First installment",
            verified = true,
            createdBy = SOURCE_ME,
            verifiedAt = now,
            updatedAt = now
        )
        return CloudState(2, "Max Advertising", now, listOf(project), listOf(payment))
    }

    @Test
    fun roundTripKeepsProjectAndPayment() {
        val state = sample()
        val copy = JsonCodec.cloudFromJson(JsonCodec.cloudToJson(state))
        assertEquals(1, copy.projects.size)
        assertEquals("p1", copy.projects[0].id)
        assertEquals("2026-12-11", copy.projects[0].date)
        assertEquals(12500.0, copy.projects[0].amount, 0.001)
        assertEquals(1, copy.payments.size)
        assertEquals("pay_p1", copy.payments[0].id)
        assertEquals(25000.0, copy.payments[0].amount, 0.001)
        assertTrue(copy.payments[0].verified)
        assertEquals(SOURCE_ME, copy.payments[0].createdBy)
        assertEquals("First installment", copy.payments[0].note)
    }

    @Test
    fun cloudJsonNeverContainsBankSecrets() {
        val json = JsonCodec.cloudToJson(sample()).toString()
        assertFalse(json.contains("sms_secret_123"))
        assertFalse(json.contains("verificationSmsId"))
        assertFalse(json.contains("verifiedSmsId"))
        assertTrue(json.contains("Social media campaign"))
    }

    @Test
    fun mergePrefersNewerProject() {
        val old = sample().projects[0]
        val newer = old.copy(description = "Edited name", updatedAt = old.updatedAt + 1000L)
        val merged = CloudStore.mergeProjects(listOf(old), listOf(newer))
        assertEquals(1, merged.size)
        assertEquals("Edited name", merged[0].description)
    }

    @Test
    fun deletedProjectsAreHiddenButStillSerialized() {
        val state = sample().let { it.copy(projects = it.projects + it.projects[0].copy(id = "p2", deleted = true, updatedAt = it.updatedAt + 1)) }
        assertEquals(1, state.liveProjects.size)
        val copy = JsonCodec.cloudFromJson(JsonCodec.cloudToJson(state))
        assertEquals(2, copy.projects.size)
        assertEquals(1, copy.liveProjects.size)
    }

    @Test
    fun dueIsBilledMinusVerifiedPayments() {
        val other = sample().projects[0].copy(id = "p2", amount = 100_000.0, updatedAt = 1L)
        val state = sample().copy(projects = sample().projects + other)
        assertEquals(112_500.0, state.billed, 0.001)
        assertEquals(25_000.0, state.paid, 0.001)
        assertEquals(87_500.0, state.due, 0.001)
    }

    @Test
    fun ownerRecordedPaymentIsAwaitingUntilVerified() {
        val pending = Payment(id = "pay_owner", date = "2026-12-20", amount = 50_000.0, verified = false, createdBy = SOURCE_OWNER, updatedAt = 2L)
        val state = sample().copy(payments = sample().payments + pending)
        assertEquals(25_000.0, state.paid, 0.001)
        assertEquals(50_000.0, state.awaiting, 0.001)
    }
}
