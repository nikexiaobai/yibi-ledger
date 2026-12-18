package com.yibi.ledger.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Budget
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.CategorySlice
import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.LedgerQueries
import com.yibi.ledger.domain.LedgerSummary
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.PeriodState
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import com.yibi.ledger.ui.components.AutoSizeAmount
import com.yibi.ledger.ui.components.AutoSizeText
import com.yibi.ledger.ui.components.ColorDot
import com.yibi.ledger.ui.components.EmptySealComposite
import com.yibi.ledger.ui.components.Hairline
import com.yibi.ledger.ui.components.IconAction
import com.yibi.ledger.ui.components.LedgerChip
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.MonthCalendar
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.components.formatPercent
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import com.yibi.ledger.ui.theme.isLargeText
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.max

val PeriodType.unitLabel: String
    get() = when (this) {
        PeriodType.DAY -> "日"
        PeriodType.WEEK -> "周"
        PeriodType.MONTH -> "月"
        PeriodType.YEAR -> "年"
    }

fun heroDateLabel(state: PeriodState, today: LocalDate = LocalDate.now()): String {
    val anchor = state.anchor
    return when (state.type) {
        PeriodType.DAY -> {
            if (anchor.year == today.year) "${anchor.monthValue}月${anchor.dayOfMonth}日"
            else "${anchor.year}年${anchor.monthValue}月${anchor.dayOfMonth}日"
        }
        PeriodType.WEEK -> {
            val range = Periods.range(PeriodType.WEEK, anchor)
            val s = range.start
            val e = range.end
            when {
                s.year == e.year && s.year == today.year && s.monthValue == e.monthValue ->
                    "${s.monthValue}月${s.dayOfMonth}日–${e.dayOfMonth}日"
                s.year == e.year && s.year == today.year ->
                    "${s.monthValue}月${s.dayOfMonth}日–${e.monthValue}月${e.dayOfMonth}日"
                s.year == e.year ->
                    "${s.year}年${s.monthValue}月${s.dayOfMonth}日–${e.monthValue}月${e.dayOfMonth}日"
                else -> "${s.year}年${s.monthValue}月${s.dayOfMonth}日–${e.year}年${e.monthValue}月${e.dayOfMonth}日"
            }
        }
        PeriodType.MONTH -> "${anchor.year}年${anchor.monthValue}月"
        PeriodType.YEAR -> "${anchor.year}年"
    }
}

fun periodExpenseKicker(state: PeriodState): String {
    if (!state.followingCurrent) return "该${state.type.unitLabel}支出"
    val label = when (state.type) {
        PeriodType.DAY -> "今日"
        PeriodType.WEEK -> "本周"
        PeriodType.MONTH -> "本月"
        PeriodType.YEAR -> "今年"
    }
    return "${label}支出"
}

private fun sealLabel(state: PeriodState): String = when (state.type) {
    PeriodType.MONTH -> DateTimes.monthChinese(state.anchor.monthValue).toCharArray().joinToString("\n")
    PeriodType.DAY -> if (state.followingCurrent) "今\n日" else "${state.anchor.dayOfMonth}\n日"
    PeriodType.WEEK -> "周\n记"
    PeriodType.YEAR -> "年\n度"
}

@Composable
fun HeroReceiptCard(
    state: PeriodState,
    range: DateRange,
    summary: LedgerSummary,
    today: LocalDate,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPickPeriod: () -> Unit,
    budgetCents: Long = Budget.UNSET,
    onEditBudget: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val large = isLargeText()
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 6.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 35.dp, end = 18.dp, top = 10.dp, bottom = 16.dp)
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val showSeal = !large && maxWidth >= 300.dp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconAction(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "上一${state.type.unitLabel}",
                            onClick = onPrev,
                            tint = colors.inkSecondary,
                            modifier = Modifier.size(42.dp),
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button, onClickLabel = "选择${state.type.unitLabel}") { onPickPeriod() }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = heroDateLabel(state, today),
                                style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = colors.cinnabar,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        IconAction(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "下一${state.type.unitLabel}",
                            onClick = onNext,
                            tint = colors.inkSecondary,
                            enabled = !state.followingCurrent,
                            modifier = Modifier.size(42.dp),
                        )
                        if (showSeal) {
                            Spacer(Modifier.width(4.dp))
                            PeriodSeal(state = state, today = today, onClick = onPickPeriod)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = periodExpenseKicker(state),
                        style = LedgerType.Eyebrow,
                        color = colors.inkSecondary,
                    )
                    Text(
                        text = " · 共 ${summary.count} 笔",
                        style = LedgerType.Eyebrow,
                        color = colors.inkTertiary,
                    )
                }
                Spacer(Modifier.height(2.dp))
                AutoSizeAmount(
                    cents = summary.expenseCents,
                    maxBaseSp = 40f,
                    minBaseSp = 20f,
                    accessibilityLabel = "${periodExpenseKicker(state)} ${Money.format(summary.expenseCents)}，共 ${summary.count} 笔",
                )

                Spacer(Modifier.height(10.dp))
                Hairline(color = colors.rule)
                Spacer(Modifier.height(10.dp))

                val incomeValue = if (summary.incomeCents > 0) "+${Money.format(summary.incomeCents)}" else Money.format(0)
                val balance = summary.balanceCents
                val balanceValue = if (balance > 0) "+${Money.format(balance)}" else Money.format(balance)
                val thirdLabel = if (state.type == PeriodType.DAY) "笔数" else "日均"
                val thirdValue = if (state.type == PeriodType.DAY) {
                    "${summary.count} 笔"
                } else {
                    Money.format(LedgerQueries.averageDailyExpenseCents(summary.expenseCents, range, today))
                }
                val balanceColor = if (balance < 0) colors.cinnabarDeep else colors.ink

                if (large) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HeroStatRow("收入", incomeValue, colors.pine, colors.pine)
                        Hairline(color = colors.rule.copy(alpha = 0.7f))
                        HeroStatRow("结余", balanceValue, balanceColor, colors.inkSecondary)
                        Hairline(color = colors.rule.copy(alpha = 0.7f))
                        HeroStatRow(thirdLabel, thirdValue, colors.ink, colors.inkSecondary)
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        HeroStatColumn(
                            label = "收入",
                            value = incomeValue,
                            dotColor = colors.pine,
                            valueColor = colors.pine,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.width(1.dp).height(26.dp).background(colors.rule))
                        HeroStatColumn(
                            label = "结余",
                            value = balanceValue,
                            dotColor = colors.cinnabar,
                            valueColor = balanceColor,
                            modifier = Modifier.weight(1f).padding(start = 10.dp),
                        )
                        Box(Modifier.width(1.dp).height(26.dp).background(colors.rule))
                        HeroStatColumn(
                            label = thirdLabel,
                            value = thirdValue,
                            dotColor = colors.inkTertiary,
                            valueColor = colors.ink,
                            modifier = Modifier.weight(1f).padding(start = 10.dp),
                        )
                    }
                }

                if (state.type == PeriodType.MONTH) {
                    Spacer(Modifier.height(12.dp))
                    Hairline(color = colors.rule)
                    Spacer(Modifier.height(10.dp))
                    HeroBudgetBlock(
                        budgetCents = budgetCents,
                        expenseCents = summary.expenseCents,
                        onEdit = onEditBudget,
                    )
                }
            }
            Canvas(modifier = Modifier.matchParentSize()) {
                val x = 20.dp.toPx()
                val inset = 20.dp.toPx()
                drawLine(
                    color = colors.cinnabar.copy(alpha = 0.28f),
                    start = Offset(x, inset),
                    end = Offset(x, size.height - inset),
                    strokeWidth = 1.dp.toPx(),
                )
            }
        }
    }
}

@Composable
private fun PeriodSeal(state: PeriodState, today: LocalDate, onClick: () -> Unit) {
    val colors = LedgerTheme.colors
    val density = LocalDensity.current
    val glyphSize = with(density) { 9.5.dp.toSp() }
    val lineHeight = with(density) { 10.5.dp.toSp() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) { onClick() }
            .semantics { contentDescription = "选择${state.type.unitLabel}，当前${heroDateLabel(state, today)}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .rotate(-2f)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.card)
                .border(1.5.dp, colors.cinnabar, RoundedCornerShape(6.dp))
                .padding(3.dp)
                .border(1.dp, colors.cinnabar.copy(alpha = 0.4f), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = sealLabel(state),
                color = colors.cinnabar,
                fontSize = glyphSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HeroBudgetBlock(
    budgetCents: Long,
    expenseCents: Long,
    onEdit: () -> Unit,
) {
    val colors = LedgerTheme.colors
    if (!Budget.isSet(budgetCents)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClickLabel = "设置每月预算", onClick = onEdit)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Savings,
                contentDescription = null,
                tint = colors.inkTertiary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "设置每月预算", style = LedgerType.Label, color = colors.inkSecondary)
                Text(text = "实时显示本月还剩多少", style = LedgerType.Meta, color = colors.inkTertiary)
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.inkTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
        return
    }

    val remaining = Budget.remaining(budgetCents, expenseCents)
    val over = Budget.isOverBudget(budgetCents, expenseCents)
    val accent = if (over) colors.cinnabarDeep else colors.pine
    val fraction = Budget.usedFraction(budgetCents, expenseCents)
    val percent = Budget.usedPercent(budgetCents, expenseCents)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = "修改每月预算", onClick = onEdit),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = "本月预算", style = LedgerType.Eyebrow, color = colors.inkSecondary)
            Spacer(Modifier.weight(1f))
            Text(text = Money.format(budgetCents), style = LedgerType.Label, color = colors.ink)
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = null,
                tint = colors.inkTertiary,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = if (over) "超支" else "还剩",
                style = LedgerType.Eyebrow,
                color = accent,
            )
            Spacer(Modifier.width(8.dp))
            AutoSizeText(
                text = Money.format(remaining),
                style = LedgerType.H2.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
                color = accent,
                modifier = Modifier.weight(1f),
                minFontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(colors.sunken),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (over) colors.cinnabar else colors.pine),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (over) {
                "已用 $percent% · 超出 ${Money.format(-remaining)} · 点按改预算"
            } else {
                "已用 $percent% · 点按改预算"
            },
            style = LedgerType.Meta,
            color = colors.inkTertiary,
        )
    }
}

@Composable
private fun HeroStatColumn(
    label: String,
    value: String,
    dotColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ColorDot(color = dotColor, size = 6.dp)
            Spacer(Modifier.width(5.dp))
            Text(text = label, style = LedgerType.Meta, color = colors.inkSecondary)
        }
        Spacer(Modifier.height(2.dp))
        AutoSizeText(
            text = value,
            style = LedgerType.NumeralS.copy(fontSize = 15.sp, lineHeight = 22.sp),
            color = valueColor,
            modifier = Modifier.fillMaxWidth(),
            minFontSize = 9.sp,
        )
    }
}

@Composable
private fun HeroStatRow(label: String, value: String, valueColor: Color, labelColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = LedgerType.Label, color = labelColor, modifier = Modifier.weight(1f))
        AutoSizeText(
            text = value,
            style = LedgerType.NumeralS.copy(fontSize = 15.sp, textAlign = TextAlign.End),
            color = valueColor,
            modifier = Modifier.weight(1.2f),
            minFontSize = 10.sp,
        )
    }
}

@Composable
fun CompositionCard(
    entries: List<LedgerEntry>,
    categories: List<Category>,
    type: EntryType,
    showTypeToggle: Boolean,
    onTypeChange: (EntryType) -> Unit,
    onCategoryClick: (CategorySlice) -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val slices = remember(entries, categories, type) { LedgerQueries.breakdown(entries, categories, type) }
    if (slices.isEmpty()) return
    var expanded by remember(slices.first().category.id, type, slices.size) { mutableStateOf(false) }
    val total = slices.sumOf { it.amountCents }.coerceAtLeast(1L)
    val top = slices.take(5)
    val rest = slices.drop(5)
    val restAmount = rest.sumOf { it.amountCents }
    val restCount = rest.sumOf { it.count }
    val maxAmount = slices.maxOf { it.amountCents }.coerceAtLeast(1L)
    val large = isLargeText()
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    val selectedContainer = if (type == EntryType.EXPENSE) colors.cinnabar else colors.pine

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "分类构成", style = LedgerType.H2, color = colors.ink)
                    Text(
                        text = if (type == EntryType.EXPENSE) "花在了哪里" else "钱从哪里来",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                }
                TextButtonAction(text = "管理", onClick = onManage, color = colors.inkSecondary)
            }
            if (showTypeToggle) {
                Spacer(Modifier.height(4.dp))
                LedgerSegmentedControl(
                    options = listOf(EntryType.EXPENSE to "支出", EntryType.INCOME to "收入"),
                    selected = type,
                    onSelect = onTypeChange,
                    equalWidth = false,
                    selectedContainer = selectedContainer,
                    selectedContent = colors.onPrimary,
                )
            }
            Spacer(Modifier.height(12.dp))

            // Stacked composition bar
            val barSlices = top.toMutableList()
            if (rest.isNotEmpty()) {
                barSlices.add(
                    CategorySlice(
                        category = Category.uncategorized(type),
                        amountCents = restAmount,
                        count = restCount,
                        percent = restAmount.toFloat() / total.toFloat(),
                    )
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics {
                        contentDescription = "分类构成图，前 ${top.size} 类"
                    }
            ) {
                val gap = 3.dp.toPx()
                val usable = size.width - gap * (barSlices.size - 1).coerceAtLeast(0)
                var x = 0f
                for (slice in barSlices) {
                    val fraction = slice.amountCents.toFloat() / total.toFloat()
                    val width = max(3.dp.toPx(), usable * fraction)
                    val color = if (slice.category.id.isEmpty()) {
                        colors.inkTertiary
                    } else {
                        colors.mineral(slice.category.color)
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(width.coerceAtMost((size.width - x).coerceAtLeast(0f)), size.height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                    x += width + gap
                }
            }
            Spacer(Modifier.height(8.dp))

            for (slice in top) {
                CompositionRow(
                    slice = slice,
                    maxAmount = maxAmount,
                    large = large,
                    onClick = { onCategoryClick(slice) },
                )
            }
            if (expanded) {
                for (slice in rest) {
                    CompositionRow(
                        slice = slice,
                        maxAmount = maxAmount,
                        large = large,
                        onClick = { onCategoryClick(slice) },
                    )
                }
            }
            if (rest.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { expanded = !expanded }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(colors.sunken),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = "+${rest.size}", style = LedgerType.KickerSerif, color = colors.inkSecondary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (expanded) "收起其余分类" else "其余 ${rest.size} 个分类",
                        style = LedgerType.Label,
                        color = colors.inkSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Money.format(restAmount),
                        style = LedgerType.NumeralS.copy(fontSize = 14.sp),
                        color = colors.inkSecondary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = colors.inkTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CompositionRow(
    slice: CategorySlice,
    maxAmount: Long,
    large: Boolean,
    onClick: () -> Unit,
) {
    val colors = LedgerTheme.colors
    val mineral = if (slice.category.id.isEmpty()) colors.inkTertiary else colors.mineral(slice.category.color)
    val fraction = (slice.amountCents.toFloat() / maxAmount.toFloat()).coerceIn(0.03f, 1f)
    if (!large) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "查看该分类明细", onClick = onClick)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SealBadge(category = slice.category, size = 28.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = slice.category.name,
                        style = LedgerType.H3,
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = formatPercent(slice.percent), style = LedgerType.KickerSerif, color = colors.inkTertiary)
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.sunken)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(mineral)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                AutoSizeText(
                    text = Money.format(slice.amountCents),
                    style = LedgerType.NumeralS.copy(fontSize = 15.sp, textAlign = TextAlign.End),
                    color = colors.ink,
                    modifier = Modifier.width(104.dp),
                    minFontSize = 10.sp,
                )
                Text(
                    text = "${slice.count} 笔",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                )
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClickLabel = "查看该分类明细", onClick = onClick)
                .padding(vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SealBadge(category = slice.category, size = 30.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = slice.category.name,
                    style = LedgerType.H3,
                    color = colors.ink,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                )
                Spacer(Modifier.width(8.dp))
                AutoSizeText(
                    text = Money.format(slice.amountCents),
                    style = LedgerType.NumeralS.copy(fontSize = 15.sp, textAlign = TextAlign.End),
                    color = colors.ink,
                    modifier = Modifier.width(130.dp),
                    minFontSize = 10.sp,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.padding(start = 40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.sunken)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(mineral)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${formatPercent(slice.percent)} · ${slice.count} 笔",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                )
            }
        }
    }
}

@Composable
fun WeekStripCard(
    range: DateRange,
    anchor: LocalDate,
    entries: List<LedgerEntry>,
    today: LocalDate,
    onDayClick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val days = remember(range) { Periods.weekDays(range) }
    val daily = remember(entries, range) { LedgerQueries.dailyExpenseByDate(entries, range) }
    val maxExpense = days.maxOfOrNull { daily[it] ?: 0L } ?: 0L
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "七日支出", style = LedgerType.H2, color = colors.ink)
                Spacer(Modifier.weight(1f))
                Text(text = "点某天看当天", style = LedgerType.Meta, color = colors.inkTertiary)
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (date in days) {
                    val enabled = !date.isAfter(today)
                    val amount = daily[date] ?: 0L
                    val isToday = date == today
                    val isAnchor = date == anchor
                    val weekday = DateTimes.weekdayShort(date).removePrefix("周")
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 104.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isAnchor && enabled) colors.cinnabarSoft else Color.Transparent)
                            .clickable(enabled = enabled, role = Role.Button) { onDayClick(date) }
                            .semantics {
                                contentDescription = "${DateTimes.fullDate(date)} ${DateTimes.weekdayShort(date)}，支出 ${Money.format(amount)}" +
                                    if (enabled) "" else "，还未到"
                                selected = isAnchor
                            }
                            .padding(vertical = 8.dp, horizontal = 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = weekday,
                            style = LedgerType.Meta,
                            color = when {
                                !enabled -> colors.inkTertiary.copy(alpha = 0.4f)
                                isToday -> colors.cinnabarDeep
                                else -> colors.inkSecondary
                            },
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(colors.rule)
                                    .align(Alignment.BottomCenter)
                            )
                            if (amount > 0 && maxExpense > 0) {
                                val ratio = (amount.toFloat() / maxExpense.toFloat()).coerceIn(0.12f, 1f)
                                Box(
                                    modifier = Modifier
                                        .width(10.dp)
                                        .height((40f * ratio).dp)
                                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                        .background(if (isToday) colors.cinnabar else colors.ink.copy(alpha = 0.55f))
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = date.dayOfMonth.toString(),
                            style = LedgerType.NumeralS.copy(
                                fontSize = 14.sp,
                                fontWeight = if (isToday || isAnchor) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = when {
                                !enabled -> colors.inkTertiary.copy(alpha = 0.4f)
                                isToday -> colors.cinnabarDeep
                                else -> colors.ink
                            },
                        )
                        if (isToday) {
                            Spacer(Modifier.height(2.dp))
                            Box(Modifier.size(4.dp).clip(CircleShape).background(colors.cinnabar))
                        } else {
                            Spacer(Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun YearBarsCard(
    year: Int,
    entries: List<LedgerEntry>,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val monthly = remember(entries, year) { LedgerQueries.monthlyExpense(entries, year) }
    val maxValue = monthly.maxOrNull() ?: 0L
    val currentMonthIndex = if (year == today.year) today.monthValue - 1 else -1
    val lastAvailableIndex = if (year == today.year) today.monthValue - 1 else 11
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "十二个月", style = LedgerType.H2, color = colors.ink)
                    Text(text = "月度支出", style = LedgerType.Meta, color = colors.inkTertiary)
                }
                if (maxValue > 0) {
                    Text(
                        text = "最高 ${Money.format(maxValue)}",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp)
                    .semantics {
                        contentDescription = "${year}年各月支出柱图，最高 ${Money.format(maxValue)}"
                    }
            ) {
                val baselineY = size.height - 2.dp.toPx()
                val maxBarHeight = size.height - 12.dp.toPx()
                val slot = size.width / 12f
                val barWidth = (slot * 0.44f).coerceAtLeast(4.dp.toPx())
                drawLine(
                    color = colors.rule,
                    start = Offset(0f, baselineY),
                    end = Offset(size.width, baselineY),
                    strokeWidth = 1.dp.toPx(),
                )
                for (i in 0 until 12) {
                    if (i > lastAvailableIndex) continue
                    val value = monthly[i]
                    if (value <= 0 || maxValue <= 0) continue
                    val height = max(3.dp.toPx(), maxBarHeight * (value.toFloat() / maxValue.toFloat()))
                    val x = slot * i + (slot - barWidth) / 2f
                    val barColor = if (i == currentMonthIndex) colors.cinnabar else colors.ink.copy(alpha = 0.55f)
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(x, baselineY - height),
                        size = Size(barWidth, height),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until 12) {
                    val future = i > lastAvailableIndex
                    val isCurrent = i == currentMonthIndex
                    Text(
                        text = "${i + 1}",
                        style = LedgerType.KickerSerif.copy(
                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = when {
                            future -> colors.inkTertiary.copy(alpha = 0.35f)
                            isCurrent -> colors.cinnabarDeep
                            else -> colors.inkSecondary
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
fun YearMonthListCard(
    year: Int,
    entries: List<LedgerEntry>,
    today: LocalDate,
    onMonthClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val stats = remember(entries, year) {
        val map = mutableMapOf<Int, Triple<Int, Long, Long>>()
        for (entry in entries) {
            val date = DateTimes.toLocalDate(entry.occurredAt)
            if (date.year != year) continue
            val current = map[date.monthValue]
            val count = (current?.first ?: 0) + 1
            val expense = (current?.second ?: 0L) + if (entry.type == EntryType.EXPENSE) entry.amountCents else 0L
            val income = (current?.third ?: 0L) + if (entry.type == EntryType.INCOME) entry.amountCents else 0L
            map[date.monthValue] = Triple(count, expense, income)
        }
        map
    }
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = "按月查看", style = LedgerType.H2, color = colors.ink)
                Spacer(Modifier.weight(1f))
                Text(text = "点月份进入当月", style = LedgerType.Meta, color = colors.inkTertiary)
            }
            Spacer(Modifier.height(6.dp))
            for (month in 1..12) {
                val future = year == today.year && month > today.monthValue
                val isCurrent = year == today.year && month == today.monthValue
                val pair = stats[month]
                val count = pair?.first ?: 0
                val expense = pair?.second ?: 0L
                val income = pair?.third ?: 0L
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCurrent) colors.cinnabarSoft.copy(alpha = 0.55f) else Color.Transparent)
                        .clickable(enabled = !future, role = Role.Button, onClickLabel = "查看${month}月") {
                            onMonthClick(month)
                        }
                        .semantics {
                            contentDescription = buildString {
                                append("${year}年${month}月")
                                if (future) append("，还未到")
                                else append("，${count}笔，支出 ${Money.format(expense)}，收入 ${Money.format(income)}")
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(0.42f)) {
                        Text(
                            text = DateTimes.monthChinese(month),
                            style = LedgerType.H3.copy(
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (future) colors.inkTertiary.copy(alpha = 0.45f) else colors.ink,
                        )
                        Text(
                            text = if (future) "还未到" else if (count > 0) "$count 笔" else "暂无记录",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(0.58f),
                        horizontalAlignment = Alignment.End,
                    ) {
                        if (future) {
                            Text(text = "—", style = LedgerType.NumeralS, color = colors.inkTertiary.copy(alpha = 0.45f))
                        } else {
                            if (expense > 0) {
                                AutoSizeText(
                                    text = "支 ${Money.format(expense)}",
                                    style = LedgerType.NumeralS.copy(fontSize = 15.sp, textAlign = TextAlign.End),
                                    color = colors.cinnabarDeep,
                                    modifier = Modifier.fillMaxWidth(),
                                    minFontSize = 10.sp,
                                )
                            } else {
                                Text(
                                    text = "支 ¥0.00",
                                    style = LedgerType.KickerSerif,
                                    color = colors.inkTertiary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            if (income > 0) {
                                Text(
                                    text = "收 ${Money.format(income)}",
                                    style = LedgerType.KickerSerif,
                                    color = colors.pine,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    if (!future) {
                        Spacer(Modifier.width(4.dp))
                        Text(text = "›", style = LedgerType.Body, color = colors.inkTertiary)
                    }
                }
                if (month != 12) {
                    Hairline(color = colors.rule.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
fun HomeEmptyState(
    title: String,
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    val colors = LedgerTheme.colors
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            EmptySealComposite(char = "空", size = 76.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = LedgerType.H2.copy(fontSize = 20.sp),
                color = colors.ink,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = LedgerType.Body,
                color = colors.inkSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            PrimaryButton(
                text = primaryLabel,
                onClick = onPrimary,
                modifier = Modifier.fillMaxWidth(),
            )
            if (secondaryLabel != null && onSecondary != null) {
                Spacer(Modifier.height(4.dp))
                TextButtonAction(
                    text = secondaryLabel,
                    onClick = onSecondary,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}

@Composable
fun PeriodPickerSheet(
    state: PeriodState,
    today: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onSelectMonth: (Int, Int) -> Unit,
    onSelectYear: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LedgerTheme.colors
    com.yibi.ledger.ui.components.ModalSheet(onDismiss = onClose, tall = true) {
        val title = when (state.type) {
            PeriodType.DAY, PeriodType.WEEK -> "选择日期"
            PeriodType.MONTH -> "选择月份"
            PeriodType.YEAR -> "选择年份"
        }
        val subtitle = if (state.type == PeriodType.WEEK) "选一天，查看所在周（周一至周日）" else null
        SheetHeader(title = title, subtitle = subtitle, onClose = onClose)
        when (state.type) {
            PeriodType.DAY, PeriodType.WEEK -> {
                var month by remember(state.anchor) { mutableStateOf(YearMonth.from(state.anchor)) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LedgerChip(
                            text = if (state.type == PeriodType.WEEK) "回到本周" else "今天",
                            selected = state.followingCurrent,
                            onClick = { onSelectDate(today) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    MonthCalendar(
                        month = month,
                        onMonthChange = { month = it },
                        today = today,
                        maxDate = today,
                        selectedStart = state.anchor,
                        highlightRange = if (state.type == PeriodType.WEEK) Periods.range(PeriodType.WEEK, state.anchor) else null,
                        onDayClick = { onSelectDate(it) },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
            PeriodType.MONTH -> {
                var year by remember(state.anchor) { mutableStateOf(state.anchor.year) }
                val maxYear = today.year
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconAction(
                            icon = Icons.Rounded.ChevronLeft,
                            contentDescription = "上一年",
                            onClick = { if (year > 2000) year -= 1 },
                            tint = colors.inkSecondary,
                        )
                        Text(
                            text = "${year}年",
                            style = LedgerType.H2,
                            color = colors.ink,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        IconAction(
                            icon = Icons.Rounded.ChevronRight,
                            contentDescription = "下一年",
                            onClick = { if (year < maxYear) year += 1 },
                            tint = colors.inkSecondary,
                            enabled = year < maxYear,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (!(year == today.year && state.anchor.year == today.year && state.anchor.monthValue == today.monthValue)) {
                        LedgerChip(
                            text = "回到本月",
                            selected = false,
                            onClick = { onSelectMonth(today.year, today.monthValue) },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (rowMonths in (1..12).toList().chunked(3)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (month in rowMonths) {
                                    val future = year == today.year && month > today.monthValue
                                    val selected = state.anchor.year == year && state.anchor.monthValue == month
                                    val isCurrentMonth = year == today.year && month == today.monthValue
                                    val cellShape = RoundedCornerShape(12.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 58.dp)
                                            .clip(cellShape)
                                            .background(
                                                when {
                                                    selected -> colors.cinnabar
                                                    future -> colors.sunken.copy(alpha = 0.5f)
                                                    else -> colors.card
                                                }
                                            )
                                            .border(
                                                width = if (isCurrentMonth && !selected) 1.5.dp else 1.dp,
                                                color = when {
                                                    selected -> colors.cinnabar
                                                    isCurrentMonth -> colors.cinnabar
                                                    else -> colors.rule
                                                },
                                                shape = cellShape,
                                            )
                                            .clickable(enabled = !future, role = Role.Button) {
                                                onSelectMonth(year, month)
                                            }
                                            .semantics {
                                                contentDescription = "${year}年${month}月"
                                                this.selected = selected
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${month}月",
                                            style = LedgerType.H3.copy(
                                                fontWeight = if (selected || isCurrentMonth) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = when {
                                                selected -> colors.onPrimary
                                                future -> colors.inkTertiary.copy(alpha = 0.35f)
                                                isCurrentMonth -> colors.cinnabarDeep
                                                else -> colors.ink
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            PeriodType.YEAR -> {
                val years = remember(today.year) { (today.year downTo 2000).toList() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                ) {
                    if (state.anchor.year != today.year) {
                        LedgerChip(
                            text = "回到今年",
                            selected = false,
                            onClick = { onSelectYear(today.year) },
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (rowYears in years.chunked(3)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                for (year in rowYears) {
                                    val selected = state.anchor.year == year
                                    val isCurrent = year == today.year
                                    val cellShape = RoundedCornerShape(12.dp)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 54.dp)
                                            .clip(cellShape)
                                            .background(if (selected) colors.cinnabar else colors.card)
                                            .border(
                                                width = if (isCurrent && !selected) 1.5.dp else 1.dp,
                                                color = when {
                                                    selected -> colors.cinnabar
                                                    isCurrent -> colors.cinnabar
                                                    else -> colors.rule
                                                },
                                                shape = cellShape,
                                            )
                                            .clickable(role = Role.Button) { onSelectYear(year) }
                                            .semantics {
                                                contentDescription = "${year}年"
                                                this.selected = selected
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${year}年",
                                            style = LedgerType.NumeralS.copy(
                                                fontWeight = if (selected || isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = when {
                                                selected -> colors.onPrimary
                                                isCurrent -> colors.cinnabarDeep
                                                else -> colors.ink
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}