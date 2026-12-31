package com.omniagent.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskPlannerTest {
    private val planner = TaskPlanner()

    @Test fun createsBoundedReviewablePlan() {
        val plan = planner.plan("Buat aplikasi catatan sederhana")
        assertEquals(5, plan.steps.size)
        assertEquals(5, plan.steps.map { it.id }.distinct().size)
        assertTrue(plan.render().contains("Verifikasi hasil"))
        assertTrue(plan.steps.none { it.toolId != null })
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankGoal() {
        planner.plan("   ")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizedGoal() {
        planner.plan("x".repeat(501))
    }
}
