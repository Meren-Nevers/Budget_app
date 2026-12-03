package com.merennevers.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BudgetMathTest {

    @Test
    fun `remaining to allocate subtracts charges and planned savings`() {
        assertEquals(125000L, BudgetMath.remainingToAllocate(320000L, 145000L, 50000L))
    }

    @Test
    fun `remaining can be negative`() {
        assertEquals(-10000L, BudgetMath.remainingToAllocate(100000L, 80000L, 30000L))
    }

    @Test
    fun `alert level thresholds at 80 and 100 percent`() {
        assertEquals(AlertLevel.OK, BudgetMath.alertLevel(7999L, 10000L))
        assertEquals(AlertLevel.WARNING, BudgetMath.alertLevel(8000L, 10000L))
        assertEquals(AlertLevel.WARNING, BudgetMath.alertLevel(9999L, 10000L))
        assertEquals(AlertLevel.CRITICAL, BudgetMath.alertLevel(10000L, 10000L))
        assertEquals(AlertLevel.CRITICAL, BudgetMath.alertLevel(12000L, 10000L))
    }

    @Test
    fun `alert level with zero allocation`() {
        assertEquals(AlertLevel.OK, BudgetMath.alertLevel(0L, 0L))
        assertEquals(AlertLevel.CRITICAL, BudgetMath.alertLevel(100L, 0L))
    }

    @Test
    fun `variance computes amount and percent`() {
        val v = BudgetMath.variance(11000L, 10000L)
        assertEquals(1000L, v.amount)
        assertEquals(10.0, v.percent!!, 0.0001)
    }

    @Test
    fun `variance with zero base has null percent`() {
        val v = BudgetMath.variance(500L, 0L)
        assertEquals(500L, v.amount)
        assertNull(v.percent)
    }

    @Test
    fun `savings rate is null when no income`() {
        assertNull(BudgetMath.savingsRate(50000L, 0L))
        assertEquals(0.25, BudgetMath.savingsRate(50000L, 200000L)!!, 0.0001)
    }

    @Test
    fun `monthly effort for goal divides remaining by months left`() {
        assertEquals(100000L, BudgetMath.monthlyEffortForGoal(300000L, 0L, 3))
        assertEquals(33334L, BudgetMath.monthlyEffortForGoal(100000L, 0L, 3))
        assertEquals(0L, BudgetMath.monthlyEffortForGoal(100000L, 100000L, 3))
        assertEquals(100000L, BudgetMath.monthlyEffortForGoal(100000L, 0L, 0))
    }

    @Test
    fun `projection compounds monthly contributions`() {
        val p = BudgetMath.project(0L, 10000L, 0.0, 1)
        assertEquals(120000L, p)
        val p2 = BudgetMath.project(1200000L, 0L, 6.0, 10)
        assertTrue("expected growth, got $p2", p2 > 1200000L)
        val expected = (1200000.0 * Math.pow(1.005, 120.0)).let { it.toLong() }
        assertEquals(expected, p2)
    }

    @Test
    fun `projection with zero years returns principal`() {
        assertEquals(500L, BudgetMath.project(500L, 1000L, 5.0, 0))
    }

    @Test
    fun `best and worst month by savings rate`() {
        val months = listOf(
            MonthTotals(2025, 1, incomes = 300000L, fixedCharges = 0L, expenses = 0L, savings = 30000L),
            MonthTotals(2025, 2, incomes = 300000L, fixedCharges = 0L, expenses = 0L, savings = 90000L),
            MonthTotals(2025, 3, incomes = 300000L, fixedCharges = 0L, expenses = 0L, savings = 10000L),
        )
        val (best, worst) = BudgetMath.bestWorstMonth(months)
        assertEquals(2, best!!.month)
        assertEquals(3, worst!!.month)
    }

    @Test
    fun `top movers sorts by absolute variance`() {
        val current = mapOf("a" to 15000L, "b" to 5000L, "c" to 8000L)
        val base = mapOf("a" to 10000L, "b" to 9000L, "c" to 8000L)
        val movers = BudgetMath.topMovers(current, base, 2)
        assertEquals(2, movers.size)
        assertEquals("b", movers[0].first)
        assertEquals("a", movers[1].first)
    }

    @Test
    fun `aggregate year sums months and categories`() {
        val months = listOf(
            MonthTotals(2025, 1, 100000L, 50000L, 20000L, 10000L, mapOf("courses" to 10000L)),
            MonthTotals(2025, 2, 100000L, 50000L, 30000L, 10000L, mapOf("courses" to 20000L)),
            MonthTotals(2024, 12, 90000L, 50000L, 25000L, 5000L, mapOf("courses" to 25000L)),
        )
        val year = BudgetMath.aggregateYear(months, 2025)
        assertEquals(200000L, year.incomes)
        assertEquals(50000L, year.expenses)
        assertEquals(30000L, year.byCategory["courses"])
        assertEquals(2, year.month)
    }

    @Test
    fun `month totals derived values`() {
        val m = MonthTotals(2025, 10, 320000L, 145000L, 40000L, 50000L)
        assertEquals(125000L, m.remainingToAllocate)
        assertEquals(85000L, m.livingLeft)
        assertTrue(abs(m.remainingToAllocate - 125000L) < 0.5)
    }
}
