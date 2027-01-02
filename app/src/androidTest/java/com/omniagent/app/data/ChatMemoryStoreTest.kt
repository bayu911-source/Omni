package com.omniagent.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChatMemoryStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var store: ChatMemoryStore

    @Before fun setUp() {
        context.deleteDatabase("omniagent_memory.db")
        store = ChatMemoryStore(context)
    }

    @After fun tearDown() {
        if (::store.isInitialized) store.close()
        context.deleteDatabase("omniagent_memory.db")
    }

    @Test fun retainsNewestFiveHundredMessagesInChronologicalOrder() {
        repeat(505) { index -> store.append(if (index % 2 == 0) "user" else "assistant", "message-$index") }
        val messages = store.latest(500)
        assertEquals(500, messages.size)
        assertEquals("message-5", messages.first().content)
        assertEquals("message-504", messages.last().content)
    }

    @Test fun ignoresBlankMessagesAndRejectsUnsupportedRoles() {
        store.append("user", "   ")
        assertTrue(store.latest().isEmpty())
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            store.append("system", "must not be stored")
        }
        assertTrue(store.latest().isEmpty())
    }

    @Test fun truncatesOversizedMessageContent() {
        store.append("user", "x".repeat(20_100))
        assertEquals(20_000, store.latest().single().content.length)
    }

    @Test fun clearRemovesConversationHistory() {
        store.append("user", "question")
        store.append("assistant", "answer")
        store.clear()
        assertTrue(store.latest().isEmpty())
    }

    @Test fun persistsMessagesAcrossStoreReopen() {
        store.append("user", "saved question")
        store.close()
        store = ChatMemoryStore(context)
        val message = store.latest().single()
        assertEquals("user", message.role)
        assertEquals("saved question", message.content)
    }
}
