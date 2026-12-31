package com.omniagent.app.domain

import org.junit.Assert.*
import org.junit.Test

class SequentialAgentRunnerTest {
    @Test fun runsStepsInOrder() {
        val calls = mutableListOf<String>()
        val runner = SequentialAgentRunner(mapOf("safe" to SafeStepHandler { calls += it.id; "ok" }))
        val result = runner.advance(runner.createRun("a", "goal", listOf(
            PlannedStep("1", "one", "", "safe"), PlannedStep("2", "two", "", "safe")
        )))
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(listOf("1", "2"), calls)
    }

    @Test fun approvalStopsExecutionUntilApproved() {
        var called = false
        val runner = SequentialAgentRunner(mapOf("external" to SafeStepHandler { called = true; "sent" }))
        val waiting = runner.advance(runner.createRun("b", "goal", listOf(PlannedStep("send", "Send", "", "external", true))))
        assertEquals(RunStatus.WAITING_APPROVAL, waiting.status)
        assertFalse(called)
        val done = runner.approve(waiting, "send", true)
        assertEquals(RunStatus.COMPLETED, done.status)
        assertTrue(called)
    }

    @Test fun rejectionCancelsWithoutCallingHandler() {
        var called = false
        val runner = SequentialAgentRunner(mapOf("external" to SafeStepHandler { called = true; "sent" }))
        val waiting = runner.advance(runner.createRun("c", "goal", listOf(PlannedStep("send", "Send", "", "external", true))))
        val result = runner.approve(waiting, "send", false)
        assertEquals(RunStatus.CANCELLED, result.status)
        assertFalse(called)
    }

    @Test fun unknownToolFailsClosedAndIsAudited() {
        val runner = SequentialAgentRunner(emptyMap())
        val result = runner.advance(runner.createRun("d", "goal",
            listOf(PlannedStep("x", "X", "", "unknown", maxAttempts = 1))))
        assertEquals(RunStatus.FAILED, result.status)
        assertEquals(1, result.records.single().attempts)
        assertTrue(result.audit.any { it.type == "TOOL_REJECTED" })
        assertTrue(result.audit.any { it.type == "RUN_FAILED" })
    }

    @Test fun retriesFailedStepBeforeMovingToNextStep() {
        var calls = 0
        val runner = SequentialAgentRunner(mapOf("flaky" to SafeStepHandler {
            calls++
            if (calls == 1) error("temporary")
            "recovered"
        }))
        val result = runner.advance(runner.createRun("retry", "goal", listOf(
            PlannedStep("flaky-step", "Flaky", "", "flaky", maxAttempts = 2),
            PlannedStep("next", "Next", "")
        )))
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(2, calls)
        assertEquals(2, result.records.first().attempts)
        assertEquals(StepStatus.SUCCEEDED, result.records.first().status)
    }

    @Test fun auditCapturesApprovalAndExecutionInOrder() {
        val runner = SequentialAgentRunner(mapOf("safe" to SafeStepHandler { "done" }))
        val waiting = runner.advance(runner.createRun("audit", "goal",
            listOf(PlannedStep("step", "Step", "", "safe", requiresApproval = true))))
        assertEquals("APPROVAL_REQUIRED", waiting.audit.last().type)
        val done = runner.approve(waiting, "step", true)
        val types = done.audit.map { it.type }
        assertTrue(types.indexOf("APPROVAL_GRANTED") < types.indexOf("STEP_SUCCEEDED"))
        assertEquals("RUN_COMPLETED", types.last())
        assertEquals(types.size, types.distinct().size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedPlans() {
        SequentialAgentRunner(emptyMap(), 1).createRun("e", "goal",
            listOf(PlannedStep("1", "one", ""), PlannedStep("2", "two", "")))
    }
}
