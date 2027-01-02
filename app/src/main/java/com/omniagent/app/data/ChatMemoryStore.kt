package com.omniagent.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class StoredMessage(val role: String, val content: String, val createdAt: Long)

/** Local-only conversation history. Secrets are deliberately not persisted. */
class ChatMemoryStore(context: Context) : SQLiteOpenHelper(context, "omniagent_memory.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT NOT NULL CHECK(role IN ('user','assistant')), content TEXT NOT NULL, created_at INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX idx_messages_created_at ON messages(created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** Insert and retention pruning are one transaction so concurrent writes cannot expose partial retention. */
    fun append(role: String, content: String) {
        require(role == "user" || role == "assistant") { "Unsupported message role." }
        if (content.isBlank()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.insertOrThrow("messages", null, ContentValues().apply {
                put("role", role)
                put("content", content.take(MAX_CONTENT_LENGTH))
                put("created_at", System.currentTimeMillis())
            })
            db.execSQL("DELETE FROM messages WHERE id NOT IN (SELECT id FROM messages ORDER BY id DESC LIMIT $MAX_MESSAGES)")
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun latest(limit: Int = 100): List<StoredMessage> {
        val rows = mutableListOf<StoredMessage>()
        readableDatabase.rawQuery(
            "SELECT role,content,created_at FROM messages ORDER BY id DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, MAX_MESSAGES).toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                rows += StoredMessage(cursor.getString(0), cursor.getString(1), cursor.getLong(2))
            }
        }
        return rows.asReversed()
    }

    fun clear() {
        writableDatabase.delete("messages", null, null)
    }

    private companion object {
        const val MAX_MESSAGES = 500
        const val MAX_CONTENT_LENGTH = 20_000
    }
}
