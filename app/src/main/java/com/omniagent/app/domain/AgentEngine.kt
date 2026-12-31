package com.omniagent.app.domain

class AgentEngine(
    private val planner: TaskPlanner = TaskPlanner()
) {
    fun localReply(prompt: String): String? {
        val q = prompt.trim().lowercase()
        if (q.isBlank()) return null
        return when {
            q in setOf("halo", "hai", "hello", "hi") ->
                "Halo! Saya OmniAgent. Saya bisa membantu secara offline untuk tugas dasar, atau menggunakan model cloud jika dikonfigurasi."
            q.contains("bantuan") || q == "help" ->
                "Saya dapat menjawab pertanyaan melalui model cloud, menyimpan riwayat lokal, menyusun rencana tugas offline, dan meminta persetujuan sebelum membuka aplikasi Android."
            q.startsWith("rencanakan ") ->
                runCatching { planner.plan(prompt.substringAfter(' ')).render() }
                    .getOrElse { "Saya belum bisa menyusun rencana: ${it.message}" }
            q.startsWith("buat rencana") ->
                runCatching { planner.plan(prompt.removePrefix("buat rencana").trim().ifBlank { "Tugas umum" }).render() }
                    .getOrElse { "Saya belum bisa menyusun rencana: ${it.message}" }
            else -> null
        }
    }
}
