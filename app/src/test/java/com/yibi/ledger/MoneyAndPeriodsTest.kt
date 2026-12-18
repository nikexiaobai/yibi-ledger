package com.yibi.ledger

import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.PeriodState
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class MoneyAndPeriodsTest {
    @Test
    fun moneyFormatting() {
        assertEquals("¥0.00", Money.format(0))
        assertEquals("¥0.05", Money.format(5))
        assertEquals("¥12.50", Money.format(1250))
        assertEquals("¥1,234.56", Money.format(123456))
        assertEquals("¥1,234,567.89", Money.format(123456789))
        assertEquals("−¥1,234.56", Money.format(-123456))
        assertEquals("−¥1,234.56", Money.formatSigned(-123456))
        assertEquals("+¥1,234.56", Money.formatSigned(123456))
        assertEquals("¥0.00", Money.formatSigned(0))
        assertEquals("¥1,234.56", Money.formatAbs(-123456))
        assertEquals("1234.56", Money.plain(123456))
        assertEquals("-1234.56", Money.plainSigned(-123456))
        assertEquals("1,234", Money.groupDigits("1234"))
        assertEquals("123", Money.groupDigits("123"))
        assertEquals("12,345,678", Money.groupDigits("12345678"))
    }

    @Test
    fun moneyInputParsing() {
        assertEquals(1250L, Money.parseInput("12.5"))
        assertEquals(1250L, Money.parseInput("12.50"))
        assertEquals(1200L, Money.parseInput("12"))
        assertEquals(1200L, Money.parseInput("12."))
        assertEquals(8800L, Money.parseInput("¥ 88"))
        assertEquals(123450L, Money.parseInput("1,234.50"))
        assertNull(Money.parseInput(""))
        assertNull(Money.parseInput("0"))
        assertNull(Money.parseInput("0.00"))
        assertNull(Money.parseInput("12.345"))
        assertNull(Money.parseInput("abc"))
        assertNull(Money.parseInput("-12"))
        assertNull(Money.parseInput("1234567890"))
        assertEquals("12.34", Money.sanitizeInput("12.345"))
        assertEquals("12.3", Money.sanitizeInput("1a2.3b"))
        assertEquals("12.", Money.sanitizeInput("12."))
        assertEquals("1.23", Money.sanitizeInput("1.2.3"))
        assertEquals("12.5", Money.inputDisplay(1250))
        assertEquals("12", Money.inputDisplay(1200))
        assertEquals("", Money.inputDisplay(0))
    }

    @Test
    fun periodRanges() {
        val today = LocalDate.of(2026, 12, 15) // Tuesday
        assertEquals(DateRange(today, today), Periods.range(PeriodType.DAY, today))
        assertEquals(
            DateRange(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)),
            Periods.range(PeriodType.WEEK, today),
        )
        assertEquals(
            DateRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)),
            Periods.range(PeriodType.MONTH, today),
        )
        assertEquals(
            DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)),
            Periods.range(PeriodType.YEAR, today),
        )
        // Monday belongs to the same week; Sunday ends it.
        assertEquals(
            DateRange(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)),
            Periods.range(PeriodType.WEEK, LocalDate.of(2026, 12, 14)),
        )
        assertEquals(
            DateRange(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20)),
            Periods.range(PeriodType.WEEK, LocalDate.of(2026, 12, 20)),
        )
        // Leap year February.
        assertEquals(
            DateRange(LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29)),
            Periods.range(PeriodType.MONTH, LocalDate.of(2028, 2, 10)),
        )
    }

    @Test
    fun initialHomeDefaultsToCurrentMonth() {
        val today = LocalDate.of(2026, 12, 15)
        val state = Periods.initial(today)
        assertEquals(PeriodType.MONTH, state.type)
        assertEquals(today, state.anchor)
        assertTrue(state.followingCurrent)
        assertTrue(Periods.range(state.type, state.anchor).contains(today))
        assertEquals("十二月", Periods.title(state, today))
        assertEquals("2026年 · 月度账本", Periods.eyebrow(state, today))
        assertEquals("12月1日 – 12月31日 · 本月", Periods.subtitle(state, today))
        assertEquals("本月", Periods.currentBadge(state))
    }

    @Test
    fun shiftingAndSwitchingPeriods() {
        val today = LocalDate.of(2026, 12, 15)
        val initial = Periods.initial(today)

        val nextMonth = Periods.shift(initial, 1, today)
        assertEquals(LocalDate.of(2027, 1, 15), nextMonth.anchor)
        assertFalse(nextMonth.followingCurrent)
        assertEquals("2027年1月", Periods.title(nextMonth, today))
        assertNull(Periods.currentBadge(nextMonth))

        val backToCurrent = Periods.shift(nextMonth, -1, today)
        assertTrue(backToCurrent.followingCurrent)
        assertEquals(today, backToCurrent.anchor)
        assertEquals(PeriodType.MONTH, backToCurrent.type)

        val week = Periods.switchType(initial, PeriodType.WEEK, today)
        assertEquals(PeriodType.WEEK, week.type)
        assertTrue(week.followingCurrent)
        assertEquals("12月14日 – 20日", Periods.title(week, today))
        assertEquals("本周", Periods.currentBadge(week))

        val day = Periods.switchType(initial, PeriodType.DAY, today)
        assertEquals("12月15日", Periods.title(day, today))
        assertEquals("2026年 · 周二", Periods.eyebrow(day, today))
        assertEquals("周二 · 今天", Periods.subtitle(day, today))

        val year = Periods.switchType(initial, PeriodType.YEAR, today)
        assertEquals("2026年", Periods.title(year, today))
        assertEquals("今年 · 1月至12月", Periods.subtitle(year, today))

        // From a past month, switching to day keeps the same calendar day; switching to year shows current year.
        val pastMonth = Periods.shift(initial, -1, today)
        assertEquals(LocalDate.of(2026, 11, 15), pastMonth.anchor)
        val pastDay = Periods.switchType(pastMonth, PeriodType.DAY, today)
        assertEquals("11月15日", Periods.title(pastDay, today))
        assertFalse(pastDay.followingCurrent)
        val pastYear = Periods.switchType(pastMonth, PeriodType.YEAR, today)
        assertTrue(pastYear.followingCurrent)

        val previousYear = Periods.shift(Periods.switchType(initial, PeriodType.YEAR, today), -1, today)
        assertEquals("2025年", Periods.title(previousYear, today))
        assertFalse(previousYear.followingCurrent)
        val reset = Periods.resetToCurrent(PeriodType.YEAR, today)
        assertTrue(reset.followingCurrent)
        assertEquals(today, reset.anchor)
    }

    @Test
    fun syncWithTodayOnlyMovesFollowingViews() {
        val today = LocalDate.of(2026, 12, 15)
        val following = Periods.initial(today)
        val synced = Periods.syncWithToday(following, LocalDate.of(2027, 1, 1))
        assertEquals(PeriodType.MONTH, synced.type)
        assertEquals(LocalDate.of(2027, 1, 1), synced.anchor)
        assertTrue(synced.followingCurrent)

        val browsing = Periods.shift(following, -1, today)
        val unchanged = Periods.syncWithToday(browsing, LocalDate.of(2027, 1, 1))
        assertEquals(browsing, unchanged)
    }

    @Test
    fun dateHelpersAndHistoryFilter() {
        val today = LocalDate.of(2026, 12, 15)
        assertEquals("今天 · 12月15日 周二", DateTimes.dateHeader(today, today))
        assertEquals("昨天 · 12月14日 周一", DateTimes.dateHeader(today.minusDays(1), today))
        assertEquals("12月10日 周四", DateTimes.dateHeader(today.minusDays(5), today))
        assertEquals("2025年12月31日 周三", DateTimes.dateHeader(LocalDate.of(2025, 12, 31), today))
        assertEquals("今天", DateTimes.relativeDayLabel(today, today))
        assertEquals("昨天", DateTimes.relativeDayLabel(today.minusDays(1), today))
        assertEquals("12月1日", DateTimes.relativeDayLabel(LocalDate.of(2026, 12, 1), today))
        assertEquals("2025年12月1日", DateTimes.relativeDayLabel(LocalDate.of(2025, 12, 1), today))
        assertEquals("十二月", DateTimes.monthChinese(12))
        assertEquals("01:05", DateTimes.timeLabel(
            LocalDate.of(2026, 12, 15).atTime(1, 5).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli(),
            ZoneId.of("Asia/Shanghai"),
        ))

        assertFalse(HistoryFilter().isActive)
        assertTrue(HistoryFilter(query = "奶茶").isActive)
        assertTrue(HistoryFilter(type = com.yibi.ledger.domain.EntryType.EXPENSE).hasStructuredFilter)
        assertFalse(HistoryFilter(query = "奶茶").hasStructuredFilter)
    }

    @Test
    fun periodStateDataClassDefaults() {
        val state = PeriodState()
        assertEquals(PeriodType.MONTH, state.type)
        assertTrue(state.followingCurrent)
    }
}