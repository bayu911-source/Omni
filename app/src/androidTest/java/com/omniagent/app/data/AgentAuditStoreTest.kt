package com.omniagent.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.omniagent.app.domain.AuditEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentAuditStoreTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var store: AgentAuditStore

    @Before fun setUp() {
        context.deleteDatabase("omniagent_audit.db")
        store = AgentAuditStore(context)
    }

    @After fun tearDown() {
        if (::store.isInitialized) store.close()
        context.deleteDatabase("omniagent_audit.db")
    }

    @Test fun retainsOnlyNewestFiveHundredEventsInInsertionOrder() {
        repeat(505) { index ->
            store.append("retention-run", AuditEvent(index + 1L, "EVENT", null, "event-$index"))
        }
        val rows = store.latestAll(500)
        assertEquals(500, rows.size)
        assertEquals(6L, rows.first().sequence)
        assertEquals(505L, rows.last().sequence)
        assertEquals("event-5", rows.first().detail)
    }

    @Test fun returnsRunEventsInAscendingSequenceOrder() {
        store.append("ordered-run", AuditEvent(3, "THIRD", null, "third"))
        store.append("ordered-run", AuditEvent(1, "FIRST", null, "first"))
        store.append("ordered-run", AuditEvent(2, "SECOND", null, "second"))
        assertEquals(listOf(1L, 2L, 3L), store.latest("ordered-run").map { it.sequence })
    }

    @Test fun rejectsDuplicateSequenceForSameRun() {
        store.append("duplicate-run", AuditEvent(1, "START", null, "first"))
        assertThrows(SQLiteConstraintException::class.java) {
            store.append("duplicate-run", AuditEvent(1, "DUPLICATE", null, "duplicate"))
        }
        assertEquals(1, store.latest("duplicate-run").size)
    }

    @Test fun persistsEventsAcrossStoreReopen() {
        store.append("persist-run", AuditEvent(1, "START", "step-a", "saved"))
        store.close()
        store = AgentAuditStore(context)
        val event = store.latest("persist-run").single()
        assertEquals("START", event.type)
        assertEquals("step-a", event.stepId)
        assertEquals("saved", event.detail)
    }
}