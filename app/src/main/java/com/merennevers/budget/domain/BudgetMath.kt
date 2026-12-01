package com.merennevers.budget.domain

import kotlin.math.ceil
import kotlin.math.roundToLong

enum class AlertLevel { OK, WARNING, CRITICAL }

data class Variance(val amount: Cents, val percent: Double?)

data class MonthTotals(
    val year: Int,
    val month: Int,
    val incomes: Cents,
    val fixedCharges: Cents,
    val expenses: Cents,
    val savings: Cents,
    val byCategory: Map<String, Cents> = emptyMap(),
) {
    val remainingToAllocate: Cents get() = incomes - fixedCharges - savings
    val livingLeft: Cents get() = remainingToAllocate - expenses
}

data class PeriodComparison(
    val label: String,
    val current: MonthTotals,
    val base: MonthTotals?,
) {
    val expenseVariance: Variance? get() = base?.let { BudgetMath.variance(current.expenses, it.expenses) }
    val incomeVariance: Variance? get() = base?.let { BudgetMath.variance(current.incomes, it.incomes) }
    val savingsRate: Double? get() = if (current.incomes <= 0) null else current.savings.toDouble() / current.incomes.toDouble()
    val baseSavingsRate: Double? get() = base?.let { b -> if (b.incomes <= 0) null else b.savings.toDouble() / b.incomes.toDouble() }
}

data class YearComparison(
    val year: Int,
    val baseYear: Int?,
    val totals: MonthTotals,
    val baseTotals: MonthTotals?,
) {
    val expenseVariance: Variance? get() = baseTotals?.let { BudgetMath.variance(totals.expenses, it.expenses) }
    val savingsRate: Double? get() = if (totals.incomes <= 0) null else totals.savings.toDouble() / totals.incomes.toDouble()
    val baseSavingsRate: Double? get() = baseTotals?.let { b -> if (b.incomes <= 0) null else b.savings.toDouble() / b.incomes.toDouble() }
    val monthlyAverageExpenses: Cents get() = if (totals.month > 0) totals.expenses / totals.month else 0L
}

object BudgetMath {

    fun remainingToAllocate(incomes: Cents, fixedCharges: Cents, plannedSavings: Cents): Cents =
        incomes - fixedCharges - plannedSavings

    fun alertLevel(spent: Cents, allocated: Cents): AlertLevel {
        if (allocated <= 0) return if (spent > 0) AlertLevel.CRITICAL else AlertLevel.OK
        val ratio = spent.toDouble() / allocated.toDouble()
        return when {
            ratio >= 1.0 -> AlertLevel.CRITICAL
            ratio >= 0.8 -> AlertLevel.WARNING
            else -> AlertLevel.OK
        }
    }

    fun variance(current: Cents, base: Cents): Variance {
        val amount = current - base
        val percent = if (base == 0L) null else amount.toDouble() / base.toDouble() * 100.0
        return Variance(amount, percent)
    }

    fun savingsRate(saved: Cents, incomes: Cents): Double? =
        if (incomes <= 0) null else saved.toDouble() / incomes.toDouble()

    fun monthlyEffortForGoal(target: Cents, currentAmount: Cents, monthsLeft: Int): Cents {
        val remaining = target - currentAmount
        if (remaining <= 0) return 0L
        val months = monthsLeft.coerceAtLeast(1)
        return ceil(remaining.toDouble() / months.toDouble()).roundToLong()
    }

    fun project(principal: Cents, monthlyContribution: Cents, annualRatePct: Double, years: Int): Cents {
        if (years <= 0) return principal
        val monthlyRate = annualRatePct / 100.0 / 12.0
        var balance = principal.toDouble()
        repeat(years * 12) {
            balance = balance * (1.0 + monthlyRate) + monthlyContribution.toDouble()
        }
        return balance.roundToLong()
    }

    fun bestWorstMonth(totals: List<MonthTotals>): Pair<MonthTotals?, MonthTotals?> {
        if (totals.isEmpty()) return null to null
        val sortedBySavingsRate = totals.filter { it.incomes > 0 }
            .sortedByDescending { it.savings.toDouble() / it.incomes.toDouble() }
        val best = sortedBySavingsRate.firstOrNull()
        val worst = sortedBySavingsRate.lastOrNull()
        return best to worst
    }

    fun topMovers(current: Map<String, Cents>, base: Map<String, Cents>, limit: Int = 3): List<Pair<String, Variance>> {
        val keys = (current.keys + base.keys).toSet()
        return keys.map { key -> key to variance(current[key] ?: 0L, base[key] ?: 0L) }
            .filter { it.second.amount != 0L }
            .sortedByDescending { kotlin.math.abs(it.second.amount) }
            .take(limit)
    }

    fun aggregateYear(months: List<MonthTotals>, year: Int): MonthTotals {
        val inYear = months.filter { it.year == year }
        val byCategory = inYear.flatMap { it.byCategory.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
        return MonthTotals(
            year = year,
            month = inYear.size,
            incomes = inYear.sumOf { it.incomes },
            fixedCharges = inYear.sumOf { it.fixedCharges },
            expenses = inYear.sumOf { it.expenses },
            savings = inYear.sumOf { it.savings },
            byCategory = byCategory,
        )
    }
}
