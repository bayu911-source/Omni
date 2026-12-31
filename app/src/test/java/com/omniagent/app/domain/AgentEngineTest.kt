package com.omniagent.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentEngineTest {
    private val engine = AgentEngine()

    @Test fun respondsToGreetingWithoutCloud() {
        assertTrue(engine.localReply("Halo")!!.contains("OmniAgent"))
    }

    @Test fun respondsToHelpWithoutCloud() {
        assertTrue(engine.localReply("bantuan")!!.contains("riwayat lokal"))
    }

    @Test fun returnsNullForUnsupportedOfflinePrompt() {
        assertNull(engine.localReply("Jelaskan teori relativitas secara rinci"))
    }

    @Test fun createsOfflinePlanForPlanningPrompt() {
        val reply = engine.localReply("rencanakan membuat aplikasi catatan")
        assertTrue(reply!!.contains("Perjelas hasil"))
        assertTrue(reply.contains("Verifikasi hasil"))
    }

    @Test fun normalizesWhitespaceForGreeting() {
        assertTrue(engine.localReply("  HALO  ")!!.contains("OmniAgent"))
    }
}
