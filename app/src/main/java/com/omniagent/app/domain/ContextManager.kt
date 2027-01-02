package com.omniagent.app.domain

import com.omniagent.app.data.StoredMessage

class ContextManager(private val maxTurns: Int = 12, private val maxCharsPerMessage: Int = 4000) {
    fun buildContext(history: List<StoredMessage>): List<Pair<String,String>> =
        history.asSequence()
            .filter { it.role == "user" || it.role == "assistant" }
            .toList()
            .takeLast(maxTurns.coerceIn(1,30) * 2)
            .map { it.role to it.content.take(maxCharsPerMessage.coerceIn(256,8000)) }
}
