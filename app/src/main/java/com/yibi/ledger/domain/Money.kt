package com.yibi.ledger.domain

import java.math.BigDecimal
import java.math.RoundingMode

object Money {
    const val MAX_CENTS: Long = 99_999_999_999L // ¥999,999,999.99

    /** Formats cents as, e.g., ¥1,234.50. Negative values receive a leading minus sign. */
    fun format(cents: Long, symbol: Boolean = true, grouping: Boolean = true): String {
        val negative = cents < 0
        val abs = if (cents == Long.MIN_VALUE) Long.MAX_VALUE else kotlin.math.abs(cents)
        val whole = abs / 100
        val frac = abs % 100
        val wholeText = whole.toString().let { if (grouping) groupDigits(it) else it }
        val body = buildString {
            if (negative) append('−')
            if (symbol) append('¥')
            append(wholeText)
            append('.')
            append(frac.toString().padStart(2, '0'))
        }
        return body
    }

    /** ¥1,234.50 without sign; useful in tight chips. */
    fun formatAbs(cents: Long, symbol: Boolean = true, grouping: Boolean = true): String =
        format(kotlin.math.abs(cents), symbol = symbol, grouping = grouping)

    fun formatSigned(cents: Long, symbol: Boolean = true, grouping: Boolean = true): String = when {
        cents > 0 -> "+" + format(cents, symbol = symbol, grouping = grouping)
        cents < 0 -> format(cents, symbol = symbol, grouping = grouping)
        else -> if (symbol) "¥0.00" else "0.00"
    }

    /** Plain amount without grouping or symbol, e.g. "1234.50". */
    fun plain(cents: Long): String {
        val abs = kotlin.math.abs(cents)
        return "${abs / 100}.${(abs % 100).toString().padStart(2, '0')}"
    }

    fun plainSigned(cents: Long): String = if (cents < 0) "-${plain(cents)}" else plain(cents)

    /** Splits a formatted amount into integer and fractional display parts. */
    fun splitForDisplay(cents: Long): Triple<Boolean, String, String> {
        val negative = cents < 0
        val abs = kotlin.math.abs(cents)
        val whole = groupDigits((abs / 100).toString())
        return Triple(negative, whole, (abs % 100).toString().padStart(2, '0'))
    }

    fun groupDigits(digits: String): String {
        if (digits.length <= 3) return digits
        val builder = StringBuilder()
        val first = digits.length % 3
        if (first > 0) builder.append(digits, 0, first)
        var index = first
        while (index < digits.length) {
            if (builder.isNotEmpty()) builder.append(',')
            builder.append(digits, index, index + 3)
            index += 3
        }
        return builder.toString()
    }

    fun fromYuan(yuan: Double): Long = BigDecimal.valueOf(yuan)
        .movePointRight(2)
        .setScale(0, RoundingMode.HALF_UP)
        .longValueExact()

    fun fromDecimal(value: BigDecimal): Long? {
        val cents = value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
        return cents.takeIf { it in 1..MAX_CENTS }
    }

    /**
     * Parses direct keyboard input (digits with optional thousands separators and up to 2 decimals).
     * Returns null when the input is empty, malformed, zero, or too large.
     */
    fun parseInput(raw: String): Long? {
        val cleaned = raw.trim()
            .replace("¥", "")
            .replace("￥", "")
            .replace(",", "")
            .replace("，", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (!Regex("^\\d{1,9}(\\.\\d{0,2})?$").matches(cleaned)) return null
        return try {
            val value = BigDecimal(cleaned)
            val cents = value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
            cents.takeIf { it in 1..MAX_CENTS }
        } catch (_: Exception) {
            null
        }
    }

    /** Input filter for the amount text field: digits plus one dot, max two decimals. */
    fun sanitizeInput(raw: String): String {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        val firstDot = filtered.indexOf('.')
        val singleDot = if (firstDot == -1) filtered else {
            filtered.substring(0, firstDot + 1) + filtered.substring(firstDot + 1).replace(".", "")
        }
        val parts = singleDot.split('.', limit = 2)
        val whole = parts[0].take(9)
        return if (parts.size == 2) {
            val frac = parts[1].take(2)
            if (frac.isEmpty() && raw.endsWith(".")) "$whole." else "$whole.$frac"
        } else {
            whole
        }
    }

    fun inputDisplay(cents: Long): String {
        if (cents <= 0) return ""
        val whole = cents / 100
        val frac = cents % 100
        return when {
            frac == 0L -> whole.toString()
            frac % 10L == 0L -> "$whole.${frac / 10}"
            else -> "$whole.${frac.toString().padStart(2, '0')}"
        }
    }
}