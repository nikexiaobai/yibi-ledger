package com.yibi.ledger

import com.yibi.ledger.domain.Budget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetTest {
    @Test
    fun unsetBudgetHasNoRemainingOrProgress() {
        assertFalse(Budget.isSet(Budget.UNSET))
        assertEquals(0f, Budget.usedFraction(Budget.UNSET, 5000), 0.0001f)
        assertEquals(0, Budget.usedPercent(Budget.UNSET, 5000))
        assertFalse(Budget.isOverBudget(Budget.UNSET, 5000))
    }

    @Test
    fun remainingIsBudgetMinusExpense() {
        assertEquals(200000L, Budget.remaining(300000L, 100000L))
        assertEquals(300000L, Budget.remaining(300000L, 0L))
        assertEquals(-5000L, Budget.remaining(300000L, 305000L))
    }

    @Test
    fun overBudgetDetectionAndClampedProgress() {
        assertFalse(Budget.isOverBudget(300000L, 300000L))
        assertTrue(Budget.isOverBudget(300000L, 300001L))
        assertEquals(1f, Budget.usedFraction(300000L, 900000L), 0.0001f)
        assertEquals(0.5f, Budget.usedFraction(300000L, 150000L), 0.0001f)
        assertEquals(300, Budget.usedPercent(300000L, 900000L))
        assertEquals(50, Budget.usedPercent(300000L, 150000L))
    }
}