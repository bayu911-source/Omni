package com.omniagent.app.domain

enum class StepStatus { PENDING, WAITING_APPROVAL, SUCCEEDED, FAILED, SKIPPED }
enum class RunStatus { READY, RUNNING, WAITING_APPROVAL, COMPLETED, FAILED, CANCELLED }

data class PlannedStep(
    val id: String,
    val title: String,
    val description: String,
    val toolId: String? = null,
    val requiresApproval: Boolean = false,
    val maxAttempts: Int = 2
) {
    init { require(id.isNotBlank()); require(maxAttempts in 1..3) { "maxAttempts must be 1..3" } }
}

data class StepRecord(
    val step: PlannedStep,
    val status: StepStatus = StepStatus.PENDING,
    val attempts: Int = 0,
    val output: String? = null,
    val error: String? = null
)

data class AuditEvent(
    val sequence: Long,
    val type: String,
    val stepId: String? = null,
    val detail: String
)

data class RunSnapshot(
    val id: String,
    val goal: String,
    val status: RunStatus,
    val records: List<StepRecord>,
    val activeStepId: String? = null,
    val revision: Long = 0,
    val audit: List<AuditEvent> = emptyList()
)

fun interface SafeStepHandler { fun execute(step: PlannedStep): String }

/** Bounded sequential runner. Only registered handlers run; approval gates pause the workflow. */
class SequentialAgentRunner(
    private val handlers: Map<String, SafeStepHandler>,
    private val maxSteps: Int = 12
) {
    init { require(maxSteps in 1..50) }

    fun createRun(id: String, goal: String, steps: List<PlannedStep>): RunSnapshot {
        require(id.isNotBlank() && goal.isNotBlank())
        require(steps.isNotEmpty()) { "Plan must contain at least one step." }
        require(steps.size <= maxSteps) { "Plan exceeds safe step limit." }
        require(steps.map { it.id }.distinct().size == steps.size) { "Step IDs must be unique." }
        return RunSnapshot(id, goal, RunStatus.READY, steps.map(::StepRecord))
            .event("RUN_CREATED", detail = "Created run with ${steps.size} steps.")
    }

    fun advance(snapshot: RunSnapshot): RunSnapshot {
        if (snapshot.status in setOf(RunStatus.COMPLETED, RunStatus.FAILED, RunStatus.CANCELLED)) return snapshot
        var current = snapshot.copy(status = RunStatus.RUNNING, revision = snapshot.revision + 1)
        while (true) {
            val index = current.records.indexOfFirst { it.status != StepStatus.SUCCEEDED && it.status != StepStatus.SKIPPED }
            if (index < 0) return current.copy(status = RunStatus.COMPLETED, activeStepId = null, revision = current.revision + 1)
                .event("RUN_COMPLETED", detail = "All steps reached a terminal successful or skipped state.")
            val record = current.records[index]
            if (record.status == StepStatus.FAILED && record.attempts >= record.step.maxAttempts)
                return current.copy(status = RunStatus.FAILED, activeStepId = record.step.id, revision = current.revision + 1)
                    .event("RUN_FAILED", record.step.id, "Retry limit reached.")
            if (record.step.requiresApproval) {
                if (record.status == StepStatus.WAITING_APPROVAL)
                    return current.copy(status = RunStatus.WAITING_APPROVAL, activeStepId = record.step.id)
                return current.replace(index, record.copy(status = StepStatus.WAITING_APPROVAL), RunStatus.WAITING_APPROVAL)
                    .event("APPROVAL_REQUIRED", record.step.id, "Waiting for explicit user approval.")
            }
            current = executeAt(current, index)
            val after = current.records[index]
            if (after.status == StepStatus.FAILED && after.attempts >= after.step.maxAttempts)
                return current.copy(status = RunStatus.FAILED, activeStepId = after.step.id)
                    .event("RUN_FAILED", after.step.id, "Retry limit reached.")
            // Failed but retryable: retry this same step before advancing.
        }
    }

    fun approve(snapshot: RunSnapshot, stepId: String, approved: Boolean): RunSnapshot {
        val index = snapshot.records.indexOfFirst { it.step.id == stepId }
        require(index >= 0) { "Step not found." }
        val record = snapshot.records[index]
        require(snapshot.status == RunStatus.WAITING_APPROVAL && record.status == StepStatus.WAITING_APPROVAL) {
            "Step is not awaiting approval."
        }
        if (!approved) return snapshot.replace(index,
            record.copy(status = StepStatus.SKIPPED, output = "Rejected by user."), RunStatus.CANCELLED)
            .event("APPROVAL_REJECTED", stepId, "User rejected the step; run cancelled.")
        val ready = record.copy(step = record.step.copy(requiresApproval = false), status = StepStatus.PENDING)
        return advance(snapshot.replace(index, ready, RunStatus.RUNNING)
            .event("APPROVAL_GRANTED", stepId, "User approved the step."))
    }

    fun cancel(snapshot: RunSnapshot): RunSnapshot =
        if (snapshot.status in setOf(RunStatus.COMPLETED, RunStatus.FAILED, RunStatus.CANCELLED)) snapshot
        else snapshot.copy(status = RunStatus.CANCELLED, revision = snapshot.revision + 1)
            .event("RUN_CANCELLED", snapshot.activeStepId, "Run cancelled.")

    private fun executeAt(snapshot: RunSnapshot, index: Int): RunSnapshot {
        val record = snapshot.records[index]
        val tool = record.step.toolId
        if (tool == null) return snapshot.replace(index,
            record.copy(status = StepStatus.SUCCEEDED, output = "Planning step completed."), RunStatus.RUNNING)
            .event("STEP_COMPLETED", record.step.id, "Planning-only step completed.")
        val handler = handlers[tool]
        if (handler == null) return snapshot.replace(index,
            record.copy(status = StepStatus.FAILED, attempts = record.attempts + 1, error = "Unregistered tool: $tool"), RunStatus.RUNNING)
            .event("TOOL_REJECTED", record.step.id, "Unregistered tool: $tool")
        return try {
            snapshot.replace(index,
                record.copy(status = StepStatus.SUCCEEDED, attempts = record.attempts + 1,
                    output = handler.execute(record.step), error = null), RunStatus.RUNNING)
                .event("STEP_SUCCEEDED", record.step.id, "Registered handler completed.")
        } catch (error: Exception) {
            snapshot.replace(index,
                record.copy(status = StepStatus.FAILED, attempts = record.attempts + 1,
                    error = error.message ?: "Execution failed"), RunStatus.RUNNING)
                .event("STEP_FAILED", record.step.id, error.message ?: "Execution failed")
        }
    }

    private fun RunSnapshot.replace(index: Int, record: StepRecord, status: RunStatus): RunSnapshot =
        copy(records = records.toMutableList().also { it[index] = record }, status = status,
            activeStepId = record.step.id, revision = revision + 1)

    private fun RunSnapshot.event(type: String, stepId: String? = null, detail: String): RunSnapshot {
        val next = (audit.lastOrNull()?.sequence ?: 0L) + 1L
        return copy(audit = (audit + AuditEvent(next, type, stepId, detail)).takeLast(MAX_AUDIT_EVENTS))
    }

    private companion object { const val MAX_AUDIT_EVENTS = 100 }
}
