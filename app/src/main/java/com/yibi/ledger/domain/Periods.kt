package com.yibi.ledger.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object DateTimes {
    fun today(zone: ZoneId = ZoneId.systemDefault(), now: Long = System.currentTimeMillis()): LocalDate =
        Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    fun toLocalDate(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

    fun startOfDayMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun endExclusiveMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun atNoonMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

    fun atStartOfDayMillis(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun timeLabel(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val time = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
        return "%02d:%02d".format(time.hour, time.minute)
    }

    fun weekdayShort(date: LocalDate): String = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }

    fun monthChinese(month: Int): String = when (month) {
        1 -> "一月"
        2 -> "二月"
        3 -> "三月"
        4 -> "四月"
        5 -> "五月"
        6 -> "六月"
        7 -> "七月"
        8 -> "八月"
        9 -> "九月"
        10 -> "十月"
        11 -> "十一月"
        12 -> "十二月"
        else -> "${month}月"
    }

    fun fullDate(date: LocalDate): String = "${date.year}年${date.monthValue}月${date.dayOfMonth}日"

    fun monthDay(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"

    /** Header label for a day group in transaction lists. */
    fun dateHeader(date: LocalDate, today: LocalDate): String {
        val base = if (date.year != today.year) {
            "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
        } else {
            "${date.monthValue}月${date.dayOfMonth}日"
        }
        val weekday = weekdayShort(date)
        val relative = when (ChronoUnit.DAYS.between(date, today)) {
            0L -> "今天"
            1L -> "昨天"
            2L -> "前天"
            else -> null
        }
        return if (relative != null) "$relative · $base $weekday" else "$base $weekday"
    }

    fun relativeDayLabel(date: LocalDate, today: LocalDate): String = when (ChronoUnit.DAYS.between(date, today)) {
        0L -> "今天"
        1L -> "昨天"
        2L -> "前天"
        -1L -> "明天"
        else -> if (date.year == today.year) monthDay(date) else fullDate(date)
    }
}

object Periods {
    fun range(type: PeriodType, anchor: LocalDate): DateRange = when (type) {
        PeriodType.DAY -> DateRange(anchor, anchor)
        PeriodType.WEEK -> {
            val monday = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            DateRange(monday, monday.plusDays(6))
        }
        PeriodType.MONTH -> {
            val ym = YearMonth.from(anchor)
            DateRange(ym.atDay(1), ym.atEndOfMonth())
        }
        PeriodType.YEAR -> DateRange(
            LocalDate.of(anchor.year, 1, 1),
            LocalDate.of(anchor.year, 12, 31),
        )
    }

    fun normalized(type: PeriodType, anchor: LocalDate, today: LocalDate): PeriodState {
        val range = range(type, anchor)
        return if (range.contains(today)) {
            PeriodState(type = type, anchor = today, followingCurrent = true)
        } else {
            PeriodState(type = type, anchor = anchor, followingCurrent = false)
        }
    }

    fun initial(today: LocalDate): PeriodState = PeriodState(
        type = PeriodType.MONTH,
        anchor = today,
        followingCurrent = true,
    )

    fun switchType(state: PeriodState, newType: PeriodType, today: LocalDate): PeriodState {
        val anchor = if (state.followingCurrent) today else state.anchor
        return normalized(newType, anchor, today)
    }

    fun shift(state: PeriodState, delta: Int, today: LocalDate): PeriodState {
        if (delta == 0) return state
        val anchor = when (state.type) {
            PeriodType.DAY -> state.anchor.plusDays(delta.toLong())
            PeriodType.WEEK -> state.anchor.plusWeeks(delta.toLong())
            PeriodType.MONTH -> state.anchor.plusMonths(delta.toLong())
            PeriodType.YEAR -> state.anchor.plusYears(delta.toLong())
        }
        return normalized(state.type, anchor, today)
    }

    fun resetToCurrent(type: PeriodType, today: LocalDate): PeriodState =
        PeriodState(type = type, anchor = today, followingCurrent = true)

    /** Refreshes a "following current" view when the calendar day has changed. */
    fun syncWithToday(state: PeriodState, today: LocalDate): PeriodState =
        if (state.followingCurrent) PeriodState(state.type, today, true) else state

    /** Human label for the current navigation state, e.g. 2026年12月 / 12月14日 – 20日 / 2026年. */
    fun title(state: PeriodState, today: LocalDate): String = when (state.type) {
        PeriodType.DAY -> {
            val d = state.anchor
            if (d.year == today.year) "${d.monthValue}月${d.dayOfMonth}日" else DateTimes.fullDate(d)
        }
        PeriodType.WEEK -> weekRangeLabel(range(state.type, state.anchor), today)
        PeriodType.MONTH -> {
            val d = state.anchor
            if (d.year == today.year) DateTimes.monthChinese(d.monthValue)
            else "${d.year}年${d.monthValue}月"
        }
        PeriodType.YEAR -> "${state.anchor.year}年"
    }

    fun eyebrow(state: PeriodState, today: LocalDate): String = when (state.type) {
        PeriodType.DAY -> {
            val d = state.anchor
            if (d.year == today.year) "${d.year}年 · ${DateTimes.weekdayShort(d)}" else "${DateTimes.weekdayShort(d)}"
        }
        PeriodType.WEEK -> {
            val range = range(PeriodType.WEEK, state.anchor)
            val year = range.start.year
            "${year}年 · ${DateTimes.monthDay(range.start)}至${DateTimes.monthDay(range.end)}"
        }
        PeriodType.MONTH -> "${state.anchor.year}年 · 月度账本"
        PeriodType.YEAR -> "年度账本"
    }

    fun subtitle(state: PeriodState, today: LocalDate): String = when (state.type) {
        PeriodType.DAY -> {
            val d = state.anchor
            buildString {
                append(DateTimes.weekdayShort(d))
                if (d == today) append(" · 今天")
                else append(" · ").append(DateTimes.relativeDayLabel(d, today))
            }
        }
        PeriodType.WEEK -> {
            val range = range(PeriodType.WEEK, state.anchor)
            if (range.contains(today)) "本周 · 周一至周日" else "周一至周日 · 共 7 天"
        }
        PeriodType.MONTH -> {
            val range = range(PeriodType.MONTH, state.anchor)
            val current = YearMonth.from(today) == YearMonth.from(state.anchor)
            val suffix = if (current) "本月" else "共 ${range.days} 天"
            "${range.start.monthValue}月1日 – ${range.end.monthValue}月${range.end.dayOfMonth}日 · $suffix"
        }
        PeriodType.YEAR -> {
            val year = state.anchor.year
            if (year == today.year) "今年 · 1月至12月" else "1月至12月 · 共 12 个月"
        }
    }

    private fun weekRangeLabel(range: DateRange, today: LocalDate): String {
        val start = range.start
        val end = range.end
        return when {
            start.monthValue == end.monthValue && start.year == end.year ->
                "${start.monthValue}月${start.dayOfMonth}日 – ${end.dayOfMonth}日"
            start.year == end.year ->
                "${start.monthValue}月${start.dayOfMonth}日 – ${end.monthValue}月${end.dayOfMonth}日"
            else ->
                "${start.year}年${start.monthValue}月${start.dayOfMonth}日 – ${end.year}年${end.monthValue}月${end.dayOfMonth}日"
        }
    }

    fun currentBadge(state: PeriodState): String? = if (state.followingCurrent) state.type.currentLabel else null

    fun weekDays(range: DateRange): List<LocalDate> =
        (0..6).map { range.start.plusDays(it.toLong()) }

    fun yearMonths(year: Int): List<YearMonth> = (1..12).map { YearMonth.of(year, it) }
}