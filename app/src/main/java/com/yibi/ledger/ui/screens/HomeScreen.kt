package com.yibi.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.LedgerQueries
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.PendingPayment
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.MainTab
import com.yibi.ledger.ui.budget.BudgetEditorSheet
import com.yibi.ledger.ui.components.ColorDot
import com.yibi.ledger.ui.components.DayGroupHeader
import com.yibi.ledger.ui.components.DottedDivider
import com.yibi.ledger.ui.components.EntryRow
import com.yibi.ledger.ui.components.HomeTopBar
import com.yibi.ledger.ui.components.LedgerBottomBar
import com.yibi.ledger.ui.components.LedgerChip
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.record.RecordRequest
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import java.time.LocalDate

@Composable
private fun PendingPaymentsBanner(
    payments: List<PendingPayment>,
    onReview: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val expenseTotal = payments.filter { it.type == EntryType.EXPENSE }.sumOf { it.amountCents }
    val incomeTotal = payments.filter { it.type == EntryType.INCOME }.sumOf { it.amountCents }
    val summary = buildString {
        append("${payments.size} 笔待确认")
        if (expenseTotal > 0) append(" · 支出 ${Money.format(expenseTotal)}")
        if (incomeTotal > 0) append(" · 收入 ${Money.format(incomeTotal)}")
    }
    val sources = payments.map { it.sourceLabel }.distinct().joinToString("、")
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
        color = colors.card,
        contentColor = colors.ink,
        border = BorderStroke(1.dp, colors.cinnabar.copy(alpha = 0.45f)),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.cinnabarSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "付",
                    style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.cinnabar,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "收到 ${payments.size} 笔支付通知",
                    style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                )
                Spacer(Modifier.size(2.dp))
                Text(text = summary, style = LedgerType.Label, color = colors.cinnabarDeep)
                Text(
                    text = "$sources · 核对后再入账",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButtonAction(text = "查看", onClick = onReview)
                TextButtonAction(text = "忽略", onClick = onDismiss, color = colors.inkTertiary)
            }
        }
    }
}

@Composable
fun HomeScreen(
    vm: LedgerViewModel,
    categories: List<Category>,
    entries: List<LedgerEntry>,
    pendingPayments: List<PendingPayment>,
    onReviewPending: () -> Unit,
    onDismissPending: () -> Unit,
    onOpenRecord: (RecordRequest) -> Unit,
    onEditEntry: (LedgerEntry) -> Unit,
    onOpenHistory: (HistoryFilter) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val period by vm.homePeriod.collectAsStateWithLifecycle()
    val backStack by vm.homeBackStack.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()

    val range = remember(period) { Periods.range(period.type, period.anchor) }
    val periodEntries = remember(entries, range) { LedgerQueries.entriesInRange(entries, range) }
    val summary = remember(periodEntries) { LedgerQueries.summarize(periodEntries) }
    val hasExpense = summary.expenseCents > 0L
    val hasIncome = summary.incomeCents > 0L
    val anyEntries = entries.isNotEmpty()
    var compOverride by remember(period) { mutableStateOf<EntryType?>(null) }
    val compType = when {
        compOverride == EntryType.EXPENSE && hasExpense -> EntryType.EXPENSE
        compOverride == EntryType.INCOME && hasIncome -> EntryType.INCOME
        hasExpense -> EntryType.EXPENSE
        else -> EntryType.INCOME
    }
    var showPicker by remember { mutableStateOf(false) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackHandler(enabled = backStack.isNotEmpty() && !showPicker && !showBudgetEditor) {
        vm.popPeriodBack()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HomeTopBar(
                today = today,
                onSearch = onOpenSearch,
                onSettings = onOpenSettings,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = navBottom + 116.dp),
            ) {
                item(key = "period-control") {
                    PeriodControl(
                        period = period,
                        backStack = backStack,
                        onSelectType = { vm.setPeriodType(it) },
                        onPopBack = { vm.popPeriodBack() },
                        onResetCurrent = { vm.resetToCurrentPeriod() },
                    )
                }
                if (pendingPayments.isNotEmpty()) {
                    item(key = "pending-payments") {
                        PendingPaymentsBanner(
                            payments = pendingPayments,
                            onReview = onReviewPending,
                            onDismiss = onDismissPending,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        )
                    }
                }
                item(key = "hero") {
                    HeroReceiptCard(
                        state = period,
                        range = range,
                        summary = summary,
                        today = today,
                        onPrev = { vm.shiftPeriod(-1) },
                        onNext = { vm.shiftPeriod(1) },
                        onPickPeriod = { showPicker = true },
                        budgetCents = settings.monthlyBudgetCents,
                        onEditBudget = { showBudgetEditor = true },
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }

                when (period.type) {
                    PeriodType.WEEK -> {
                        item(key = "week-strip") {
                            WeekStripCard(
                                range = range,
                                anchor = period.anchor,
                                entries = periodEntries,
                                today = today,
                                onDayClick = { vm.drillIntoDay(it) },
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            )
                        }
                        if (periodEntries.isNotEmpty()) {
                            item(key = "composition") {
                                CompositionCard(
                                    entries = periodEntries,
                                    categories = categories,
                                    type = compType,
                                    showTypeToggle = hasExpense && hasIncome,
                                    onTypeChange = { compOverride = it },
                                    onCategoryClick = { slice ->
                                        onOpenHistory(
                                            HistoryFilter(
                                                type = compType,
                                                categoryId = slice.category.id,
                                                startDate = range.start,
                                                endDate = range.end,
                                            )
                                        )
                                    },
                                    onManage = onOpenCategories,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    PeriodType.MONTH -> {
                        if (periodEntries.isNotEmpty()) {
                            item(key = "composition") {
                                CompositionCard(
                                    entries = periodEntries,
                                    categories = categories,
                                    type = compType,
                                    showTypeToggle = hasExpense && hasIncome,
                                    onTypeChange = { compOverride = it },
                                    onCategoryClick = { slice ->
                                        onOpenHistory(
                                            HistoryFilter(
                                                type = compType,
                                                categoryId = slice.category.id,
                                                startDate = range.start,
                                                endDate = range.end,
                                            )
                                        )
                                    },
                                    onManage = onOpenCategories,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    PeriodType.YEAR -> {
                        if (periodEntries.isNotEmpty()) {
                            item(key = "year-bars") {
                                YearBarsCard(
                                    year = period.anchor.year,
                                    entries = periodEntries,
                                    today = today,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                            item(key = "composition") {
                                CompositionCard(
                                    entries = periodEntries,
                                    categories = categories,
                                    type = compType,
                                    showTypeToggle = hasExpense && hasIncome,
                                    onTypeChange = { compOverride = it },
                                    onCategoryClick = { slice ->
                                        onOpenHistory(
                                            HistoryFilter(
                                                type = compType,
                                                categoryId = slice.category.id,
                                                startDate = range.start,
                                                endDate = range.end,
                                            )
                                        )
                                    },
                                    onManage = onOpenCategories,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                            item(key = "year-months") {
                                YearMonthListCard(
                                    year = period.anchor.year,
                                    entries = periodEntries,
                                    today = today,
                                    onMonthClick = { month -> vm.drillIntoMonth(period.anchor.year, month) },
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                    PeriodType.DAY -> Unit
                }

                if (period.type == PeriodType.YEAR) {
                    if (periodEntries.isEmpty()) {
                        item(key = "empty") {
                            EmptyStateForPeriod(
                                periodType = period.type,
                                isCurrent = period.followingCurrent,
                                anyEntries = anyEntries,
                                periodTitle = heroDateLabel(period, today),
                                padding = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                onOpenRecord = onOpenRecord,
                                onResetCurrent = { vm.resetToCurrentPeriod() },
                                onOpenAllHistory = { onOpenHistory(HistoryFilter()) },
                            )
                        }
                    }
                } else if (periodEntries.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateForPeriod(
                            periodType = period.type,
                            isCurrent = period.followingCurrent,
                            anyEntries = anyEntries,
                            periodTitle = heroDateLabel(period, today),
                            padding = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            onOpenRecord = onOpenRecord,
                            onResetCurrent = { vm.resetToCurrentPeriod() },
                            onOpenAllHistory = { onOpenHistory(HistoryFilter()) },
                        )
                    }
                } else {
                    item(key = "entries") {
                        EntriesSection(
                            periodType = period.type,
                            isCurrentPeriod = period.followingCurrent,
                            anchor = period.anchor,
                            entries = periodEntries,
                            categories = categories,
                            today = today,
                            rangeStart = range.start,
                            rangeEnd = range.end,
                            onEditEntry = onEditEntry,
                            onOpenHistory = onOpenHistory,
                        )
                    }
                }
            }
        }

        LedgerBottomBar(
            currentTab = MainTab.HOME,
            onTabSelected = { vm.selectTab(it) },
            onRecord = { onOpenRecord(RecordRequest.New()) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (showPicker) {
            PeriodPickerSheet(
                state = period,
                today = today,
                onSelectDate = { date ->
                    vm.navigateToPeriod(period.type, date)
                    showPicker = false
                },
                onSelectMonth = { year, month ->
                    val anchor = if (year == today.year && month == today.monthValue) {
                        today
                    } else {
                        LocalDate.of(year, month, 1)
                    }
                    vm.navigateToPeriod(PeriodType.MONTH, anchor)
                    showPicker = false
                },
                onSelectYear = { year ->
                    val anchor = if (year == today.year) today else LocalDate.of(year, 1, 1)
                    vm.navigateToPeriod(PeriodType.YEAR, anchor)
                    showPicker = false
                },
                onClose = { showPicker = false },
            )
        }

        if (showBudgetEditor) {
            BudgetEditorSheet(
                currentCents = settings.monthlyBudgetCents,
                onSave = {
                    vm.setMonthlyBudget(it)
                    showBudgetEditor = false
                },
                onClear = {
                    vm.setMonthlyBudget(0L)
                    showBudgetEditor = false
                },
                onClose = { showBudgetEditor = false },
            )
        }
    }
}

@Composable
private fun PeriodControl(
    period: com.yibi.ledger.domain.PeriodState,
    backStack: List<com.yibi.ledger.domain.PeriodState>,
    onSelectType: (PeriodType) -> Unit,
    onPopBack: () -> Unit,
    onResetCurrent: () -> Unit,
) {
    val colors = LedgerTheme.colors
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        LedgerSegmentedControl(
            options = listOf(
                PeriodType.DAY to "日",
                PeriodType.WEEK to "周",
                PeriodType.MONTH to "月",
                PeriodType.YEAR to "年",
            ),
            selected = period.type,
            onSelect = onSelectType,
            modifier = Modifier.fillMaxWidth(),
        )
        if (backStack.isNotEmpty() || !period.followingCurrent) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (backStack.isNotEmpty()) {
                    val parent = backStack.last()
                    TextButtonAction(
                        text = "‹ 返回${parent.type.unitLabel}视图",
                        onClick = onPopBack,
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!period.followingCurrent) {
                    LedgerChip(
                        text = "回到${period.type.currentLabel}",
                        selected = false,
                        onClick = onResetCurrent,
                        leading = { ColorDot(color = colors.cinnabar, size = 6.dp) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EntriesSection(
    periodType: PeriodType,
    isCurrentPeriod: Boolean,
    anchor: LocalDate,
    entries: List<LedgerEntry>,
    categories: List<Category>,
    today: LocalDate,
    rangeStart: LocalDate,
    rangeEnd: LocalDate,
    onEditEntry: (LedgerEntry) -> Unit,
    onOpenHistory: (HistoryFilter) -> Unit,
) {
    val colors = LedgerTheme.colors
    val allLink = {
        onOpenHistory(HistoryFilter(startDate = rangeStart, endDate = rangeEnd))
    }
    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        if (periodType == PeriodType.DAY) {
            Spacer(Modifier.height(6.dp))
            entries.forEachIndexed { index, entry ->
                EntryRow(
                    entry = entry,
                    category = LedgerQueries.categoryFor(entry.categoryId, categories, entry.type),
                    today = today,
                    onClick = { onEditEntry(entry) },
                )
                if (index != entries.lastIndex) DottedDivider()
            }
        } else {
            // Group from the complete period list so each day header keeps the full day total even
            // when the month view caps the number of rendered rows at 8.
            val groups = remember(entries, periodType) {
                val allGroups = LedgerQueries.groupByDate(entries)
                if (periodType != PeriodType.MONTH) {
                    allGroups
                } else {
                    var remaining = 8
                    allGroups.mapNotNull { group ->
                        if (remaining <= 0) {
                            null
                        } else {
                            val shown = group.entries.take(remaining)
                            remaining -= shown.size
                            group.copy(entries = shown)
                        }
                    }
                }
            }
            val visibleCount = groups.sumOf { it.entries.size }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (periodType == PeriodType.WEEK) {
                        if (isCurrentPeriod) "本周流水" else "该周流水"
                    } else {
                        "最近账目"
                    },
                    style = LedgerType.H2,
                    color = colors.ink,
                )
                Spacer(Modifier.weight(1f))
                TextButtonAction(
                    text = if (entries.size > visibleCount) "全部 ${entries.size} 笔 ›" else "在明细中查看 ›",
                    onClick = allLink,
                )
            }
            for (group in groups) {
                DayGroupHeader(
                    date = group.date,
                    today = today,
                    expenseCents = group.expenseCents,
                    incomeCents = group.incomeCents,
                )
                group.entries.forEachIndexed { index, entry ->
                    EntryRow(
                        entry = entry,
                        category = LedgerQueries.categoryFor(entry.categoryId, categories, entry.type),
                        today = today,
                        onClick = { onEditEntry(entry) },
                    )
                    if (index != group.entries.lastIndex) DottedDivider()
                }
                Spacer(Modifier.height(8.dp))
            }
            if (periodType == PeriodType.MONTH && entries.size > 8) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButtonAction(
                        text = "查看全部 ${entries.size} 笔",
                        onClick = allLink,
                    )
                }
            }
            if (periodType == PeriodType.MONTH) {
                Text(
                    text = "第 ${anchor.monthValue} 页 · ${DateTimes.monthChinese(anchor.monthValue)}",
                    style = LedgerType.Kicker,
                    color = colors.inkTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyStateForPeriod(
    periodType: PeriodType,
    isCurrent: Boolean,
    anyEntries: Boolean,
    periodTitle: String,
    padding: Modifier,
    onOpenRecord: (RecordRequest) -> Unit,
    onResetCurrent: () -> Unit,
    onOpenAllHistory: () -> Unit,
) {
    val primaryRecordLabel = "说一句，记一笔"
    val recordRequest = RecordRequest.New()
    if (isCurrent) {
        val brandNew = !anyEntries
        HomeEmptyState(
            title = if (brandNew && periodType == PeriodType.MONTH) "这一页还空着" else "${currentLabel(periodType)}还没有记账",
            message = if (brandNew) {
                "说一句“午饭牛肉面 28”，自动归类、自动分收支；也可以直接打字或手动填写。"
            } else {
                "说一句或手动记一笔，几秒就好。"
            },
            primaryLabel = if (brandNew) primaryRecordLabel else "记一笔",
            onPrimary = { onOpenRecord(recordRequest) },
            secondaryLabel = if (brandNew) "手动记一笔" else "查看全部明细",
            onSecondary = if (brandNew) ({ onOpenRecord(RecordRequest.ManualNew) }) else onOpenAllHistory,
            modifier = padding,
        )
    } else {
        HomeEmptyState(
            title = "${periodTitle}没有记录",
            message = "这段时间还没有账目，可以回到${currentLabel(periodType)}看看。",
            primaryLabel = "回到${currentLabel(periodType)}",
            onPrimary = onResetCurrent,
            secondaryLabel = "记一笔",
            onSecondary = { onOpenRecord(recordRequest) },
            modifier = padding,
        )
    }
}

private fun currentLabel(type: PeriodType): String = when (type) {
    PeriodType.DAY -> "今天"
    PeriodType.WEEK -> "本周"
    PeriodType.MONTH -> "本月"
    PeriodType.YEAR -> "今年"
}