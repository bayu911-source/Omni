package com.omniagent.app.domain

class AgentEngine {
    fun localReply(prompt: String): String? {
        val q = prompt.trim().lowercase()
        if (q.isBlank()) return null
        return when {
            q in setOf("halo","hai","hello","hi") -> "Halo! Saya OmniAgent. Saya bisa membantu secara offline untuk tugas dasar, atau menggunakan model cloud jika dikonfigurasi."
            q.contains("bantuan") || q == "help" -> "Saya dapat menjawab pertanyaan melalui model cloud, menyimpan riwayat lokal, dan meminta persetujuan sebelum membuka aplikasi Android."
            q.startsWith("rencanakan ") || q.startsWith("buat rencana") -> "Rencana awal:\n1. Definisikan hasil yang diinginkan.\n2. Pecah menjadi langkah kecil.\n3. Periksa risiko dan izin.\n4. Jalankan langkah yang disetujui.\n5. Verifikasi hasil."
            else -> null
        }
    }
}
