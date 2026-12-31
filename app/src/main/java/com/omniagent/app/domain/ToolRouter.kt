package com.omniagent.app.domain

data class ToolRequest(val toolId: String, val displayName: String, val packageName: String, val explanation: String)

class ToolRouter {
    private val apps = linkedMapOf(
        "google maps" to ("com.google.android.apps.maps" to "Google Maps"),
        "youtube" to ("com.google.android.youtube" to "YouTube"),
        "chrome" to ("com.android.chrome" to "Chrome"),
        "gmail" to ("com.google.android.gm" to "Gmail"),
        "settings" to ("com.android.settings" to "Settings"),
        "pengaturan" to ("com.android.settings" to "Settings"),
        "camera" to ("com.android.camera" to "Camera"),
        "kamera" to ("com.android.camera" to "Camera")
    )
    fun route(prompt: String): ToolRequest? {
        val q = prompt.trim().lowercase()
        val prefix = listOf("buka aplikasi ", "buka app ", "jalankan aplikasi ").firstOrNull(q::startsWith) ?: return null
        val requested = q.removePrefix(prefix).trim().removeSuffix(".")
        val match = apps.entries.firstOrNull { requested == it.key || requested.contains(it.key) } ?: return null
        return ToolRequest("open_app", match.value.second, match.value.first,
            "Android akan diminta membuka ${match.value.second}. OmniAgent tidak membaca atau mengubah data aplikasi.")
    }
}
