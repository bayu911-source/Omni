package com.omniagent.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.omniagent.app.domain.AuditEvent

data class StoredAuditEvent(
    val runId: String,
    val sequence: Long,
    val type: String,
    val stepId: String?,
    val detail: String,
    val createdAt: Long
)

/**
 * Local-only, bounded audit persistence for the sequential agent runtime.
 *
 * Callers must pass concise, redacted details: prompts, credentials and other
 * secrets must never be written to the audit log.
 */
class AgentAuditStore(context: Context) :
    SQLiteOpenHelper(context, "omniagent_audit.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE agent_audit (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                run_id TEXT NOT NULL,
                sequence INTEGER NOT NULL,
                event_type TEXT NOT NULL,
                step_id TEXT,
                detail TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                UNIQUE(run_id, sequence)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_agent_audit_run ON agent_audit(run_id, sequence)")
        db.execSQL("CREATE INDEX idx_agent_audit_created ON agent_audit(created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    @Synchronized
    fun append(runId: String, event: AuditEvent) {
        require(runId.isNotBlank()) { "runId must not be blank." }
        require(event.sequence > 0L) { "Audit sequence must be positive." }
        require(event.type.isNotBlank()) { "Audit type must not be blank." }

        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertOrThrow(
                "agent_audit",
                null,
                ContentValues().apply {
                    put("run_id", runId.take(128))
                    put("sequence", event.sequence)
                    put("event_type", event.type.take(64))
                    put("step_id", event.stepId?.take(128))
                    put("detail", event.detail.take(2_000))
                    put("created_at", System.currentTimeMillis())
                }
            )
            db.execSQL(
                """
                DELETE FROM agent_audit
                WHERE id NOT IN (
                    SELECT id FROM agent_audit ORDER BY id DESC LIMIT $MAX_EVENTS
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun latest(runId: String, limit: Int = 100): List<StoredAuditEvent> {
        require(runId.isNotBlank()) { "runId must not be blank." }
        val rows = mutableListOf<StoredAuditEvent>()
        readableDatabase.rawQuery(
            """
            SELECT run_id, sequence, event_type, step_id, detail, created_at
            FROM agent_audit
            WHERE run_id = ?
            ORDER BY sequence DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(runId, limit.coerceIn(1, MAX_EVENTS).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += StoredAuditEvent(
                    runId = cursor.getString(0),
                    sequence = cursor.getLong(1),
                    type = cursor.getString(2),
                    stepId = if (cursor.isNull(3)) null else cursor.getString(3),
                    detail = cursor.getString(4),
                    createdAt = cursor.getLong(5)
                )
            }
        }
        return rows.asReversed()
    }


    @Synchronized
    fun latestAll(limit: Int = 100): List<StoredAuditEvent> {
        val rows = mutableListOf<StoredAuditEvent>()
        readableDatabase.rawQuery(
            """
            SELECT run_id, sequence, event_type, step_id, detail, created_at
            FROM agent_audit
            ORDER BY id DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.coerceIn(1, MAX_EVENTS).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += StoredAuditEvent(
                    runId = cursor.getString(0),
                    sequence = cursor.getLong(1),
                    type = cursor.getString(2),
                    stepId = if (cursor.isNull(3)) null else cursor.getString(3),
                    detail = cursor.getString(4),
                    createdAt = cursor.getLong(5)
                )
            }
        }
        return rows.asReversed()
    }

    @Synchronized
    fun clearRun(runId: String) {
        require(runId.isNotBlank()) { "runId must not be blank." }
        writableDatabase.delete("agent_audit", "run_id = ?", arrayOf(runId))
    }

    private companion object {
        const val MAX_EVENTS = 500
    }
}
