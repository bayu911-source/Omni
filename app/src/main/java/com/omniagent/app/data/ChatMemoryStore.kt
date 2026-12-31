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
    fun append(role: String, content: String) {
        require(role == "user" || role == "assistant")
        if (content.isBlank()) return
        writableDatabase.insertOrThrow("messages", null, ContentValues().apply {
            put("role", role); put("content", content.take(20_000)); put("created_at", System.currentTimeMillis())
        })
        writableDatabase.execSQL("DELETE FROM messages WHERE id NOT IN (SELECT id FROM messages ORDER BY id DESC LIMIT 500)")
    }
    fun latest(limit: Int = 100): List<StoredMessage> {
        val rows = mutableListOf<StoredMessage>()
        readableDatabase.rawQuery("SELECT role,content,created_at FROM messages ORDER BY id DESC LIMIT ?", arrayOf(limit.coerceIn(1,500).toString())).use { c ->
            while (c.moveToNext()) rows += StoredMessage(c.getString(0), c.getString(1), c.getLong(2))
        }
        return rows.asReversed()
    }
    fun clear() { writableDatabase.delete("messages", null, null) }
}
