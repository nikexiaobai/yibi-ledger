package com.yibi.ledger.domain

import kotlin.math.roundToInt

/**
 * Pure helpers for the optional monthly expense budget.
 *
 * The budget is a single recurring monthly amount (cents). Remaining budget for a month is
 * simply budget minus that month's expense, so it updates live whenever either the budget or
 * the entries change. A budget of 0 means "no budget set".
 */
object Budget {
    const val UNSET: Long = 0L

    fun isSet(budgetCents: Long): Boolean = budgetCents > 0

    /** Remaining = budget - expense. Negative means over budget. */
    fun remaining(budgetCents: Long, expenseCents: Long): Long = budgetCents - expenseCents

    fun isOverBudget(budgetCents: Long, expenseCents: Long): Boolean =
        isSet(budgetCents) && expenseCents > budgetCents

    /** Fraction of the budget consumed, clamped to [0, 1] for progress bars. */
    fun usedFraction(budgetCents: Long, expenseCents: Long): Float =
        if (!isSet(budgetCents)) 0f
        else (expenseCents.toDouble() / budgetCents.toDouble()).coerceIn(0.0, 1.0).toFloat()

    /** Whole-percent of the budget consumed (may exceed 100 when over budget). */
    fun usedPercent(budgetCents: Long, expenseCents: Long): Int =
        if (!isSet(budgetCents)) 0
        else ((expenseCents * 100.0) / budgetCents.toDouble()).roundToInt()
}