package com.yibi.ledger.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class LedgerSummary(
    val expenseCents: Long = 0L,
    val incomeCents: Long = 0L,
    val count: Int = 0,
) {
    val balanceCents: Long get() = incomeCents - expenseCents
}

data class DayGroup(
    val date: LocalDate,
    val entries: List<LedgerEntry>,
    val expenseCents: Long,
    val incomeCents: Long,
)

data class CategorySlice(
    val category: Category,
    val amountCents: Long,
    val count: Int,
    val percent: Float,
)

object LedgerQueries {
    private fun sortEntries(entries: List<LedgerEntry>): List<LedgerEntry> =
        entries.sortedWith(compareByDescending<LedgerEntry> { it.occurredAt }.thenByDescending { it.id })

    fun summarize(entries: List<LedgerEntry>): LedgerSummary {
        var expense = 0L
        var income = 0L
        for (entry in entries) {
            when (entry.type) {
                EntryType.EXPENSE -> expense += entry.amountCents
                EntryType.INCOME -> income += entry.amountCents
            }
        }
        return LedgerSummary(expenseCents = expense, incomeCents = income, count = entries.size)
    }

    fun entriesInRange(
        entries: List<LedgerEntry>,
        range: DateRange,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<LedgerEntry> = sortEntries(
        entries.filter { range.contains(DateTimes.toLocalDate(it.occurredAt, zone)) }
    )

    fun groupByDate(
        entries: List<LedgerEntry>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<DayGroup> {
        val grouped = linkedMapOf<LocalDate, MutableList<LedgerEntry>>()
        for (entry in sortEntries(entries)) {
            val date = DateTimes.toLocalDate(entry.occurredAt, zone)
            grouped.getOrPut(date) { mutableListOf() }.add(entry)
        }
        return grouped.map { (date, list) ->
            var expense = 0L
            var income = 0L
            for (entry in list) {
                if (entry.type == EntryType.EXPENSE) expense += entry.amountCents else income += entry.amountCents
            }
            DayGroup(date = date, entries = list, expenseCents = expense, incomeCents = income)
        }.sortedByDescending { it.date }
    }

    fun breakdown(
        entries: List<LedgerEntry>,
        categories: List<Category>,
        type: EntryType,
    ): List<CategorySlice> {
        val categoryMap = categories.associateBy { it.id }
        val totals = linkedMapOf<String, Pair<Long, Int>>()
        var grandTotal = 0L
        for (entry in entries) {
            if (entry.type != type) continue
            val current = totals[entry.categoryId]
            totals[entry.categoryId] = (current?.first ?: 0L) + entry.amountCents to (current?.second ?: 0) + 1
            grandTotal += entry.amountCents
        }
        if (grandTotal <= 0L) return emptyList()
        return totals.map { (categoryId, pair) ->
            val category = categoryMap[categoryId] ?: Category.uncategorized(type)
            CategorySlice(
                category = category,
                amountCents = pair.first,
                count = pair.second,
                percent = pair.first.toFloat() / grandTotal.toFloat(),
            )
        }.sortedWith(
            compareByDescending<CategorySlice> { it.amountCents }
                .thenBy { it.category.sortOrder }
                .thenBy { it.category.name }
        )
    }

    fun dailyExpenseByDate(
        entries: List<LedgerEntry>,
        range: DateRange,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Map<LocalDate, Long> {
        val result = mutableMapOf<LocalDate, Long>()
        for (entry in entries) {
            if (entry.type != EntryType.EXPENSE) continue
            val date = DateTimes.toLocalDate(entry.occurredAt, zone)
            if (!range.contains(date)) continue
            result[date] = (result[date] ?: 0L) + entry.amountCents
        }
        return result
    }

    fun monthlyExpense(entries: List<LedgerEntry>, year: Int, zone: ZoneId = ZoneId.systemDefault()): LongArray {
        val result = LongArray(12)
        for (entry in entries) {
            if (entry.type != EntryType.EXPENSE) continue
            val date = DateTimes.toLocalDate(entry.occurredAt, zone)
            if (date.year == year) result[date.monthValue - 1] += entry.amountCents
        }
        return result
    }

    /** Days elapsed in the period for a daily-average: days so far for current periods, full span otherwise. */
    fun averageDailyExpenseCents(expenseCents: Long, range: DateRange, today: LocalDate): Long {
        if (expenseCents <= 0L) return 0L
        val end = if (range.contains(today)) today.coerceAtMost(range.end) else range.end
        val days = (end.toEpochDay() - range.start.toEpochDay() + 1).coerceAtLeast(1L)
        return (expenseCents + days / 2) / days
    }

    fun isUncategorized(entry: LedgerEntry): Boolean = entry.categoryId == Category.UNCATEGORIZED_ID

    fun categoryName(categoryId: String, categories: List<Category>, type: EntryType): String =
        if (categoryId.isEmpty()) "未分类" else categories.firstOrNull { it.id == categoryId }?.name ?: "未分类"

    fun categoryFor(categoryId: String, categories: List<Category>, type: EntryType): Category =
        if (categoryId.isEmpty()) {
            Category.uncategorized(type)
        } else {
            categories.firstOrNull { it.id == categoryId } ?: Category.uncategorized(type)
        }

    // ---------------------------------------------------------------------------------------------
    // History filtering & search
    // ---------------------------------------------------------------------------------------------

    private val WHITESPACE = Regex("\\s+")
    private val AMOUNT_TOKEN = Regex("^[¥￥]?\\d+(?:,\\d{3})*(?:\\.\\d{0,2})?$")

    fun filterHistory(
        entries: List<LedgerEntry>,
        categories: List<Category>,
        filter: HistoryFilter,
        zone: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = DateTimes.today(zone),
    ): List<LedgerEntry> {
        val categoryNames = categories.associate { it.id to it.name }
        val tokens = filter.query.trim().lowercase().split(WHITESPACE).filter { it.isNotEmpty() }
        return sortEntries(
            entries.filter { entry ->
                if (filter.type != null && entry.type != filter.type) return@filter false
                if (filter.categoryId != null && entry.categoryId != filter.categoryId) return@filter false
                val date = DateTimes.toLocalDate(entry.occurredAt, zone)
                if (filter.startDate != null && date.isBefore(filter.startDate)) return@filter false
                if (filter.endDate != null && date.isAfter(filter.endDate)) return@filter false
                if (tokens.isNotEmpty()) {
                    val categoryName = categoryNames[entry.categoryId] ?: "未分类"
                    if (tokens.any { token -> !matchesToken(token, entry, categoryName, date, today) }) return@filter false
                }
                true
            }
        )
    }

    private fun matchesToken(
        token: String,
        entry: LedgerEntry,
        categoryName: String,
        date: LocalDate,
        today: LocalDate,
    ): Boolean {
        if (entry.note.lowercase().contains(token)) return true
        if (entry.rawText.lowercase().contains(token)) return true
        if (categoryName.lowercase().contains(token)) return true
        if (AMOUNT_TOKEN.matches(token)) {
            // Pure numeric tokens are compared against the amount, not against digits inside the
            // date string (otherwise "26" would match the year 2026).
            val clean = token.removePrefix("¥").removePrefix("￥").replace(",", "")
            val tokenInt = clean.substringBefore('.')
            val tokenFrac = clean.substringAfter('.', "")
            val plain = Money.plain(entry.amountCents)
            val intPart = plain.substringBefore('.')
            return if (tokenFrac.isEmpty()) {
                // "28" matches 28.00 and 28.50, but not 128.00
                tokenInt.trimStart('0').ifEmpty { "0" } == intPart
            } else {
                plain == "$tokenInt.${tokenFrac.padEnd(2, '0')}"
            }
        }
        val fullDate = "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        val monthDay = "${date.monthValue}月${date.dayOfMonth}日"
        if (fullDate.contains(token) || monthDay.contains(token)) return true
        if (DateTimes.weekdayShort(date).contains(token)) return true
        val relativeDays = when (token) {
            "今天", "今日" -> 0L
            "昨天", "昨日" -> 1L
            "前天" -> 2L
            else -> null
        }
        if (relativeDays != null && date == today.minusDays(relativeDays)) return true
        return false
    }

    fun activeFilterCount(filter: HistoryFilter): Int {
        var count = 0
        if (filter.startDate != null || filter.endDate != null) count++
        if (filter.type != null) count++
        if (filter.categoryId != null) count++
        return count
    }

    fun historyTimeLabel(filter: HistoryFilter, today: LocalDate): String? {
        val start = filter.startDate
        val end = filter.endDate
        if (start == null && end == null) return null
        val s = start ?: LocalDate.of(2000, 1, 1)
        val e = end ?: today
        val day = Periods.range(PeriodType.DAY, today)
        val week = Periods.range(PeriodType.WEEK, today)
        val month = Periods.range(PeriodType.MONTH, today)
        val year = Periods.range(PeriodType.YEAR, today)
        val prevMonth = YearMonth.from(today).minusMonths(1)
        val prevMonthRange = DateRange(prevMonth.atDay(1), prevMonth.atEndOfMonth())
        return when {
            s == day.start && e == day.end -> "今天"
            s == week.start && e == week.end -> "本周"
            s == month.start && e == month.end -> "本月"
            s == year.start && e == year.end -> "今年"
            s == prevMonthRange.start && e == prevMonthRange.end -> "上月"
            s.dayOfMonth == 1 && e == YearMonth.from(s).atEndOfMonth() && s.year == e.year -> {
                if (s.year == today.year) "${s.monthValue}月" else "${s.year}年${s.monthValue}月"
            }
            s == e -> {
                if (s.year == today.year) "${s.monthValue}月${s.dayOfMonth}日" else DateTimes.fullDate(s)
            }
            s.year == e.year && s.year == today.year -> "${s.monthValue}月${s.dayOfMonth}日–${e.monthValue}月${e.dayOfMonth}日"
            else -> "${s.year}年${s.monthValue}月${s.dayOfMonth}日–${e.year}年${e.monthValue}月${e.dayOfMonth}日"
        }
    }

    fun historyTimePresetRange(preset: HistoryTimePreset, today: LocalDate): DateRange? = when (preset) {
        HistoryTimePreset.ALL -> null
        HistoryTimePreset.TODAY -> Periods.range(PeriodType.DAY, today)
        HistoryTimePreset.THIS_WEEK -> Periods.range(PeriodType.WEEK, today)
        HistoryTimePreset.THIS_MONTH -> Periods.range(PeriodType.MONTH, today)
        HistoryTimePreset.LAST_MONTH -> {
            val ym = YearMonth.from(today).minusMonths(1)
            DateRange(ym.atDay(1), ym.atEndOfMonth())
        }
        HistoryTimePreset.THIS_YEAR -> Periods.range(PeriodType.YEAR, today)
    }
}

enum class HistoryTimePreset(val label: String) {
    ALL("全部时间"),
    TODAY("今天"),
    THIS_WEEK("本周"),
    THIS_MONTH("本月"),
    LAST_MONTH("上月"),
    THIS_YEAR("今年"),
}
