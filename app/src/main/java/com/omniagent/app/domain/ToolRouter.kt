package com.omniagent.app.domain

data class ToolRequest(val toolId: String, val displayName: String, val packageName: String, val explanation: String)

/**
 * Maps only exact, explicitly supported app names to Android package IDs.
 * Natural-language suffixes or additional instructions are rejected.
 */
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
        val normalized = prompt.trim().lowercase().replace(Regex("\\s+"), " ")
            .removeSuffix(".").trim()
        val prefix = listOf("buka aplikasi ", "buka app ", "jalankan aplikasi ")
            .firstOrNull(normalized::startsWith) ?: return null
        val requested = normalized.removePrefix(prefix).trim()
        if (requested.isBlank() || requested.any { !it.isLetter() && !it.isWhitespace() }) return null
        val match = apps[requested] ?: return null
        return ToolRequest(
            "open_app",
            match.second,
            match.first,
            "Android akan diminta membuka ${match.second}. OmniAgent tidak membaca atau mengubah data aplikasi."
        )
    }
}
