package com.yibi.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import java.time.LocalDate
import java.time.YearMonth

private val WEEKDAYS = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * Month calendar with Monday-first weeks. Supports single selection plus a highlighted range,
 * used for period picking, entry date picking and history custom ranges.
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    today: LocalDate,
    maxDate: LocalDate = today,
    selectedStart: LocalDate? = null,
    selectedEnd: LocalDate? = null,
    highlightRange: DateRange? = null,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val monthEnd = YearMonth.from(maxDate)
    val firstOfMonth = month.atDay(1)
    val daysInMonth = month.lengthOfMonth()
    val leading = firstOfMonth.dayOfWeek.value - 1 // Monday = 0
    val totalCells = ((leading + daysInMonth + 6) / 7) * 7
    val rows = totalCells / 7

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "上个月",
                onClick = { onMonthChange(month.minusMonths(1)) },
                tint = colors.inkSecondary,
            )
            Text(
                text = "${month.year}年${month.monthValue}月",
                style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconAction(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "下个月",
                onClick = { onMonthChange(month.plusMonths(1)) },
                tint = colors.inkSecondary,
                enabled = month < monthEnd,
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            for (label in WEEKDAYS) {
                Text(
                    text = label,
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                )
            }
        }
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (col in 0 until 7) {
                    val cellIndex = row * 7 + col
                    val dayNumber = cellIndex - leading + 1
                    if (dayNumber !in 1..daysInMonth) {
                        Spacer(modifier = Modifier.weight(1f).height(48.dp))
                        continue
                    }
                    val date = firstOfMonth.withDayOfMonth(dayNumber)
                    val enabled = !date.isAfter(maxDate)
                    val isStart = date == selectedStart
                    val isEnd = date == selectedEnd
                    val isBoundary = isStart || isEnd
                    val inRange = highlightRange?.contains(date) == true
                    val isToday = date == today
                    val shape = RoundedCornerShape(10.dp)
                    val bg = when {
                        isBoundary -> colors.cinnabar
                        inRange -> colors.cinnabarSoft
                        else -> androidx.compose.ui.graphics.Color.Transparent
                    }
                    val fg = when {
                        !enabled -> colors.inkTertiary.copy(alpha = 0.35f)
                        isBoundary -> colors.onPrimary
                        isToday -> colors.cinnabarDeep
                        else -> colors.ink
                    }
                    val borderModifier = if (isToday && !isBoundary) {
                        Modifier.border(1.5.dp, colors.cinnabar, shape)
                    } else {
                        Modifier
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .padding(2.dp)
                            .clip(shape)
                            .background(bg, shape)
                            .then(borderModifier)
                            .clickable(enabled = enabled, role = Role.Button) { onDayClick(date) }
                            .semantics {
                                contentDescription = "${DateTimes.fullDate(date)} ${DateTimes.weekdayShort(date)}"
                                selected = isBoundary
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = dayNumber.toString(),
                            style = LedgerType.NumeralS.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isBoundary || isToday) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = fg,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}