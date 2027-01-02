package com.omniagent.app.domain

data class TaskPlan(
    val goal: String,
    val steps: List<PlannedStep>
) {
    init {
        require(goal.isNotBlank())
        require(steps.size in 3..8)
        require(steps.map { it.id }.distinct().size == steps.size)
    }

    fun render(): String = buildString {
        appendLine("Rencana untuk: $goal")
        steps.forEachIndexed { index, step ->
            appendLine("${index + 1}. ${step.title} — ${step.description}")
        }
        append("Periksa hasil setiap langkah sebelum melanjutkan. Tindakan perangkat tetap memerlukan persetujuan.")
    }
}

/** Offline planner: creates reviewable steps only; it never executes tools. */
class TaskPlanner {
    fun plan(goal: String): TaskPlan {
        val normalized = goal.trim().replace(Regex("\\s+"), " ")
        require(normalized.length in 4..500) { "Tujuan harus berisi 4–500 karakter." }
        return TaskPlan(
            goal = normalized,
            steps = listOf(
                PlannedStep("clarify", "Perjelas hasil", "Tentukan hasil akhir dan kriteria keberhasilan."),
                PlannedStep("scope", "Tentukan ruang lingkup", "Identifikasi batasan, sumber daya, dan hal yang tidak boleh dilakukan."),
                PlannedStep("prepare", "Siapkan kebutuhan", "Kumpulkan informasi, akses, dan bahan yang diperlukan."),
                PlannedStep("execute", "Laksanakan bertahap", "Kerjakan satu langkah pada satu waktu; minta persetujuan sebelum tindakan eksternal atau perangkat."),
                PlannedStep("verify", "Verifikasi hasil", "Bandingkan hasil dengan kriteria keberhasilan dan catat kekurangannya.")
            )
        )
    }
}
