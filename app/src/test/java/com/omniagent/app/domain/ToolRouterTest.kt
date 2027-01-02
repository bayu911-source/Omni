package com.omniagent.app.domain

import org.junit.Assert.*
import org.junit.Test

class ToolRouterTest {
    private val router = ToolRouter()

    @Test fun routesExactAllowlistedAppNames() {
        val request = router.route("Buka aplikasi YouTube")
        assertNotNull(request)
        assertEquals("open_app", request?.toolId)
        assertEquals("com.google.android.youtube", request?.packageName)
    }

    @Test fun normalizesWhitespaceAndCase() {
        assertEquals("Chrome", router.route("  BUKA   APP   chrome. ")?.displayName)
    }

    @Test fun rejectsNaturalLanguageSuffixes() {
        assertNull(router.route("buka aplikasi YouTube lalu kirim pesan"))
        assertNull(router.route("buka app chrome dan buka situs berbahaya"))
    }

    @Test fun rejectsUnknownApps() {
        assertNull(router.route("buka aplikasi terminal"))
    }

    @Test fun rejectsEmptyNames() {
        assertNull(router.route("buka aplikasi "))
    }
}
