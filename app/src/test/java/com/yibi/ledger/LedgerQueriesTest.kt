package com.yibi.ledger

import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.HistoryTimePreset
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.LedgerQueries
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class LedgerQueriesTest {
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today: LocalDate = LocalDate.of(2026, 12, 15)

    private fun at(date: LocalDate, hour: Int = 12): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun entry(
        id: Long,
        type: EntryType,
        cents: Long,
        categoryId: String,
        note: String,
        date: LocalDate,
        hour: Int = 12,
        rawText: String = "",
    ) = LedgerEntry(
        id = id,
        type = type,
        amountCents = cents,
        categoryId = categoryId,
        note = note,
        occurredAt = at(date, hour),
        createdAt = at(date, hour),
        source = EntrySource.TEXT,
        rawText = rawText,
    )

    private val entries = listOf(
        entry(1, EntryType.EXPENSE, 2500, DefaultCategories.EXPENSE_FOOD, "午饭", today, 9, "昨天午饭花了25块"),
        entry(2, EntryType.EXPENSE, 1850, DefaultCategories.EXPENSE_TRANSPORT, "打车", today, 18, "打车18.5"),
        entry(3, EntryType.INCOME, 800000, DefaultCategories.INCOME_SALARY, "工资", today, 10, "工资到账8000"),
        entry(4, EntryType.EXPENSE, 4500, DefaultCategories.EXPENSE_STUDY, "买书", LocalDate.of(2026, 12, 1)),
        entry(5, EntryType.EXPENSE, 4000, DefaultCategories.EXPENSE_FOOD, "买菜", today.minusDays(2)),
        entry(6, EntryType.EXPENSE, 1200, "", "杂项", LocalDate.of(2026, 11, 30)),
        entry(7, EntryType.INCOME, 500, DefaultCategories.INCOME_OTHER, "退款", LocalDate.of(2026, 11, 30)),
    )

    @Test
    fun summaryAndGrouping() {
        val summary = LedgerQueries.summarize(entries)
        assertEquals(7, summary.count)
        assertEquals(2500L + 1850L + 4500L + 4000L + 1200L, summary.expenseCents)
        assertEquals(800000L + 500L, summary.incomeCents)
        assertEquals(summary.incomeCents - summary.expenseCents, summary.balanceCents)

        val monthRange = Periods.range(PeriodType.MONTH, today)
        val month = LedgerQueries.entriesInRange(entries, monthRange, zone)
        assertEquals(5, month.size)
        assertEquals(listOf(2L, 3L, 1L), month.take(3).map { it.id }) // 18:00, 10:00, 09:00
        assertTrue(month.none { it.id == 6L || it.id == 7L })

        val groups = LedgerQueries.groupByDate(month, zone)
        assertEquals(listOf(today, today.minusDays(2), LocalDate.of(2026, 12, 1)), groups.map { it.date })
        assertEquals(4350L, groups[0].expenseCents)
        assertEquals(800000L, groups[0].incomeCents)
        assertEquals(3, groups[0].entries.size)
    }

    @Test
    fun rangeBoundariesAreLocalDays() {
        val startDay = today.minusDays(1)
        val e1 = entry(10, EntryType.EXPENSE, 100, "", "边界开始", startDay, 0)
        val e2 = entry(11, EntryType.EXPENSE, 200, "", "边界结束", today, 23)
        val e3 = entry(12, EntryType.EXPENSE, 300, "", "结束之后", today.plusDays(1), 0)
        val range = DateRange(startDay, today)
        val filtered = LedgerQueries.entriesInRange(listOf(e1, e2, e3), range, zone)
        assertEquals(listOf(11L, 10L), filtered.map { it.id })
    }

    @Test
    fun breakdownUsesCategoryMetadataAndUncategorizedFallback() {
        val month = LedgerQueries.entriesInRange(entries, Periods.range(PeriodType.MONTH, today), zone)
        val expenseSlices = LedgerQueries.breakdown(month, DefaultCategories.DEFAULT_CATEGORIES, EntryType.EXPENSE)
        assertEquals(listOf(DefaultCategories.EXPENSE_FOOD, DefaultCategories.EXPENSE_STUDY, DefaultCategories.EXPENSE_TRANSPORT), expenseSlices.map { it.category.id })
        assertEquals(listOf(6500L, 4500L, 1850L), expenseSlices.map { it.amountCents })
        assertEquals(listOf(2, 1, 1), expenseSlices.map { it.count })
        assertEquals(1f, expenseSlices.sumOf { it.percent.toDouble() }.toFloat(), 0.001f)

        val nov = LedgerQueries.entriesInRange(entries, Periods.range(PeriodType.MONTH, LocalDate.of(2026, 11, 15)), zone)
        val novSlices = LedgerQueries.breakdown(nov, DefaultCategories.DEFAULT_CATEGORIES, EntryType.EXPENSE)
        assertEquals(1, novSlices.size)
        assertEquals("未分类", novSlices[0].category.name)
        assertEquals(1200L, novSlices[0].amountCents)

        val incomeSlices = LedgerQueries.breakdown(entries, DefaultCategories.DEFAULT_CATEGORIES, EntryType.INCOME)
        assertEquals(listOf(DefaultCategories.INCOME_SALARY, DefaultCategories.INCOME_OTHER), incomeSlices.map { it.category.id })
    }

    @Test
    fun dailyMonthlyAndAverageCalculations() {
        val monthRange = Periods.range(PeriodType.MONTH, today)
        val daily = LedgerQueries.dailyExpenseByDate(entries, monthRange, zone)
        assertEquals(4350L, daily[today])
        assertEquals(4000L, daily[today.minusDays(2)])
        assertEquals(4500L, daily[LocalDate.of(2026, 12, 1)])
        assertNull(daily[today.minusDays(1)])

        val monthly = LedgerQueries.monthlyExpense(entries, 2026, zone)
        assertEquals(12850L, monthly[11])
        assertEquals(1200L, monthly[10])
        assertEquals(0L, monthly[0])

        // Current month: 15 elapsed days.
        assertEquals((12850L + 7) / 15, LedgerQueries.averageDailyExpenseCents(12850L, monthRange, today))
        // Past month: full 30 days in November.
        val novRange = Periods.range(PeriodType.MONTH, LocalDate.of(2026, 11, 10))
        assertEquals(40L, LedgerQueries.averageDailyExpenseCents(1200L, novRange, today))
        assertEquals(0L, LedgerQueries.averageDailyExpenseCents(0L, monthRange, today))
        val dayRange = Periods.range(PeriodType.DAY, today)
        assertEquals(4350L, LedgerQueries.averageDailyExpenseCents(4350L, dayRange, today))
    }

    @Test
    fun historyFiltersByTypeCategoryAndRange() {
        val categories = DefaultCategories.DEFAULT_CATEGORIES
        val todayOnly = LedgerQueries.filterHistory(
            entries, categories,
            HistoryFilter(startDate = today, endDate = today),
            zone,
        )
        assertEquals(3, todayOnly.size)

        val todayExpense = LedgerQueries.filterHistory(
            entries, categories,
            HistoryFilter(type = EntryType.EXPENSE, startDate = today, endDate = today),
            zone,
        )
        assertEquals(setOf(1L, 2L), todayExpense.map { it.id }.toSet())

        val food = LedgerQueries.filterHistory(
            entries, categories,
            HistoryFilter(categoryId = DefaultCategories.EXPENSE_FOOD),
            zone,
        )
        assertEquals(setOf(1L, 5L), food.map { it.id }.toSet())

        val uncategorized = LedgerQueries.filterHistory(entries, categories, HistoryFilter(categoryId = ""), zone)
        assertEquals(listOf(6L), uncategorized.map { it.id })

        val november = LedgerQueries.filterHistory(
            entries, categories,
            HistoryFilter(startDate = LocalDate.of(2026, 11, 1), endDate = LocalDate.of(2026, 11, 30)),
            zone,
        )
        assertEquals(2, november.size)
    }

    @Test
    fun historySearchRules() {
        val categories = DefaultCategories.DEFAULT_CATEGORIES
        fun search(query: String, filter: HistoryFilter = HistoryFilter(query = query)) =
            LedgerQueries.filterHistory(entries, categories, filter, zone, today)

        assertEquals(listOf(1L), search("午饭").map { it.id })
        assertEquals(listOf(1L), search("昨天").map { it.id }) // matches rawText even though occurredAt is today
        assertEquals(setOf(1L, 5L), search("餐饮").map { it.id }.toSet())
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), search("12月").map { it.id }.toSet())
        assertEquals(listOf(4L), search("12月1日").map { it.id })
        assertEquals(listOf(3L), search("8000").map { it.id })
        assertEquals(listOf(1L), search("25").map { it.id }) // integer prefix 25 -> 25.00, not 125.00
        assertEquals(listOf(2L), search("18.5").map { it.id })
        assertEquals(listOf(2L), search("¥18.50").map { it.id })
        assertEquals(listOf(5L), search("周日").map { it.id }) // weekday text search
        assertTrue(search("午饭 25").map { it.id } == listOf(1L))
        assertTrue(search("午饭 26").isEmpty())
        assertTrue(search("工资 支出").isEmpty()) // tokens AND across fields

        // Numeric token must not match a larger amount by substring.
        val big = listOf(entry(20, EntryType.EXPENSE, 12800, DefaultCategories.EXPENSE_FOOD, "大额", today))
        assertEquals(1, LedgerQueries.filterHistory(big, categories, HistoryFilter(query = "128"), zone).size)
        assertEquals(0, LedgerQueries.filterHistory(big, categories, HistoryFilter(query = "28"), zone).size)
    }

    @Test
    fun relativeDaySearchMatchesTodayAndYesterday() {
        val categories = DefaultCategories.DEFAULT_CATEGORIES
        val plain = listOf(
            entry(30, EntryType.EXPENSE, 1000, DefaultCategories.EXPENSE_FOOD, "早饭", today),
            entry(31, EntryType.EXPENSE, 2000, DefaultCategories.EXPENSE_FOOD, "夜宵", today.minusDays(1)),
        )
        val todayHits = LedgerQueries.filterHistory(plain, categories, HistoryFilter(query = "今天"), zone, today)
        assertEquals(listOf(30L), todayHits.map { it.id })
        val yesterdayHits = LedgerQueries.filterHistory(plain, categories, HistoryFilter(query = "昨天"), zone, today)
        assertEquals(listOf(31L), yesterdayHits.map { it.id })
    }

    @Test
    fun historyLabelsAndPresets() {
        assertEquals("今天", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = today, endDate = today), today))
        val week = Periods.range(PeriodType.WEEK, today)
        assertEquals("本周", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = week.start, endDate = week.end), today))
        val month = Periods.range(PeriodType.MONTH, today)
        assertEquals("本月", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = month.start, endDate = month.end), today))
        assertEquals("今年", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = LocalDate.of(2026, 1, 1), endDate = LocalDate.of(2026, 12, 31)), today))
        assertEquals("上月", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = LocalDate.of(2026, 11, 1), endDate = LocalDate.of(2026, 11, 30)), today))
        assertEquals("12月1日–12月5日", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = LocalDate.of(2026, 12, 1), endDate = LocalDate.of(2026, 12, 5)), today))
        assertEquals("12月3日", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = LocalDate.of(2026, 12, 3), endDate = LocalDate.of(2026, 12, 3)), today))
        assertEquals("10月", LedgerQueries.historyTimeLabel(HistoryFilter(startDate = LocalDate.of(2026, 10, 1), endDate = LocalDate.of(2026, 10, 31)), today))
        assertNull(LedgerQueries.historyTimeLabel(HistoryFilter(), today))

        assertEquals(3, LedgerQueries.activeFilterCount(HistoryFilter(query = "x", type = EntryType.EXPENSE, categoryId = "a", startDate = today, endDate = today)))
        assertEquals(0, LedgerQueries.activeFilterCount(HistoryFilter(query = "x")))
    }

    @Test
    fun categoryHelpers() {
        val categories = DefaultCategories.DEFAULT_CATEGORIES
        assertEquals("餐饮", LedgerQueries.categoryName(DefaultCategories.EXPENSE_FOOD, categories, EntryType.EXPENSE))
        assertEquals("未分类", LedgerQueries.categoryName("", categories, EntryType.EXPENSE))
        assertEquals("未分类", LedgerQueries.categoryName("missing", categories, EntryType.EXPENSE))
        assertEquals("餐饮", LedgerQueries.categoryFor(DefaultCategories.EXPENSE_FOOD, categories, EntryType.EXPENSE).name)
        assertEquals("未分类", LedgerQueries.categoryFor("missing", categories, EntryType.EXPENSE).name)
        assertEquals(EntryType.INCOME, LedgerQueries.categoryFor("", categories, EntryType.INCOME).type)
    }
}
