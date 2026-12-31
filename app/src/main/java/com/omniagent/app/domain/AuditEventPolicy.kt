package com.omniagent.app.domain

/** Shared validation and size limits for locally persisted audit events. */
data class PreparedAuditEvent(val runId: String, val sequence: Long, val type: String, val stepId: String?, val detail: String)

object AuditEventPolicy {
    const val MAX_EVENTS = 500
    const val MAX_RUN_ID_LENGTH = 128
    const val MAX_TYPE_LENGTH = 64
    const val MAX_STEP_ID_LENGTH = 128
    const val MAX_DETAIL_LENGTH = 2_000

    fun normalizeRunId(runId: String): String {
        require(runId.isNotBlank()) { "runId must not be blank." }
        return runId.take(MAX_RUN_ID_LENGTH)
    }

    fun prepare(runId: String, event: AuditEvent): PreparedAuditEvent {
        val normalizedRunId = normalizeRunId(runId)
        require(event.sequence > 0L) { "Audit sequence must be positive." }
        require(event.type.isNotBlank()) { "Audit type must not be blank." }
        return PreparedAuditEvent(normalizedRunId, event.sequence, event.type.take(MAX_TYPE_LENGTH),
            event.stepId?.take(MAX_STEP_ID_LENGTH), event.detail.take(MAX_DETAIL_LENGTH))
    }
}