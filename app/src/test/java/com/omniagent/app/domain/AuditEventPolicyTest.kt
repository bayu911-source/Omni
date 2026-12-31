package com.omniagent.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuditEventPolicyTest {
    @Test fun preparesBoundedAuditFields() {
        val prepared = AuditEventPolicy.prepare("r".repeat(140),
            AuditEvent(1, "T".repeat(80), "s".repeat(140), "d".repeat(2_100)))
        assertEquals(128, prepared.runId.length)
        assertEquals(64, prepared.type.length)
        assertEquals(128, prepared.stepId?.length)
        assertEquals(2_000, prepared.detail.length)
        assertEquals(1L, prepared.sequence)
    }

    @Test fun preservesOptionalStepIdAsNull() {
        val prepared = AuditEventPolicy.prepare("run", AuditEvent(1, "START", null, "started"))
        assertNull(prepared.stepId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankRunId() { AuditEventPolicy.normalizeRunId("  ") }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveSequence() { AuditEventPolicy.prepare("run", AuditEvent(0, "START", null, "started")) }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankEventType() { AuditEventPolicy.prepare("run", AuditEvent(1, " ", null, "started")) }
}