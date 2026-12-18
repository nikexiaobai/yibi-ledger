package com.yibi.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.HistoryTimePreset
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.LedgerQueries
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.MainTab
import com.yibi.ledger.ui.components.AutoSizeText
import com.yibi.ledger.ui.components.DayGroupHeader
import com.yibi.ledger.ui.components.DottedDivider
import com.yibi.ledger.ui.components.EmptySealComposite
import com.yibi.ledger.ui.components.EntryRow
import com.yibi.ledger.ui.components.Hairline
import com.yibi.ledger.ui.components.IconAction
import com.yibi.ledger.ui.components.LedgerBottomBar
import com.yibi.ledger.ui.components.LedgerChip
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.LedgerTextField
import com.yibi.ledger.ui.components.ModalSheet
import com.yibi.ledger.ui.components.MonthCalendar
import com.yibi.ledger.ui.components.PageTopBar
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.record.RecordRequest
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HistoryScreen(
    vm: LedgerViewModel,
    categories: List<Category>,
    entries: List<LedgerEntry>,
    focusSearch: Boolean,
    onFocusConsumed: () -> Unit,
    onOpenRecord: (RecordRequest) -> Unit,
    onEditEntry: (LedgerEntry) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val filter by vm.historyFilter.collectAsStateWithLifecycle()
    val fromHome by vm.historyFromHome.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val filtered = remember(entries, categories, filter, today) {
        LedgerQueries.filterHistory(entries, categories, filter, today = today)
    }
    val summary = remember(filtered) { LedgerQueries.summarize(filtered) }
    val groups = remember(filtered) { LedgerQueries.groupByDate(filtered) }
    var showFilter by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = maxOf(navBottom + 116.dp, imeBottom + 24.dp)

    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            try {
                searchFocus.requestFocus()
            } catch (_: Throwable) {
            }
            onFocusConsumed()
        }
    }

    BackHandler(enabled = fromHome && !showFilter) {
        vm.leaveHistoryForHome()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(
                title = "明细",
                kicker = "HISTORY",
                onBack = if (fromHome) ({ vm.leaveHistoryForHome() }) else null,
                onSettings = onOpenSettings,
            )
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LedgerTextField(
                        value = filter.query,
                        onValueChange = { vm.updateHistoryFilter(filter.copy(query = it.take(60))) },
                        placeholder = "搜备注、分类或金额",
                        leading = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = colors.inkTertiary,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailing = if (filter.query.isNotEmpty()) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable(role = Role.Button) {
                                            vm.updateHistoryFilter(filter.copy(query = ""))
                                        }
                                        .semantics { contentDescription = "清除搜索" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = null,
                                        tint = colors.inkTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else null,
                        minHeight = 48.dp,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(searchFocus)
                            .semantics { contentDescription = "搜索记录" },
                    )
                    Spacer(Modifier.width(8.dp))
                    FilterButton(
                        activeCount = LedgerQueries.activeFilterCount(filter),
                        onClick = { showFilter = true },
                    )
                }
                val structured = filter.hasStructuredFilter
                if (structured) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val timeLabel = LedgerQueries.historyTimeLabel(filter, today)
                        if (timeLabel != null) {
                            RemovableFilterChip(
                                text = timeLabel,
                                onRemove = {
                                    vm.updateHistoryFilter(filter.copy(startDate = null, endDate = null))
                                },
                            )
                        }
                        if (filter.type != null) {
                            RemovableFilterChip(
                                text = filter.type!!.label,
                                onRemove = { vm.updateHistoryFilter(filter.copy(type = null)) },
                            )
                        }
                        if (filter.categoryId != null) {
                            val catName = if (filter.categoryId!!.isEmpty()) {
                                "未分类"
                            } else {
                                categories.firstOrNull { it.id == filter.categoryId }?.name ?: "未分类"
                            }
                            RemovableFilterChip(
                                text = catName,
                                onRemove = { vm.updateHistoryFilter(filter.copy(categoryId = null)) },
                            )
                        }
                        TextButtonAction(
                            text = "清除全部",
                            onClick = {
                                vm.updateHistoryFilter(
                                    filter.copy(startDate = null, endDate = null, type = null, categoryId = null)
                                )
                            },
                            color = colors.inkSecondary,
                        )
                    }
                } else if (filter.query.isNotBlank() && filtered.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButtonAction(
                            text = "清除搜索",
                            onClick = { vm.updateHistoryFilter(filter.copy(query = "")) },
                            color = colors.inkSecondary,
                        )
                    }
                }
                if (groups.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "共 ${summary.count} 笔",
                            style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.ink,
                            modifier = Modifier.weight(1f),
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            AutoSizeText(
                                text = "支出 ${Money.format(summary.expenseCents)}",
                                style = LedgerType.Label.copy(textAlign = TextAlign.End),
                                color = colors.cinnabarDeep,
                                modifier = Modifier.width(180.dp),
                                minFontSize = 9.sp,
                            )
                            AutoSizeText(
                                text = "收入 ${Money.format(summary.incomeCents)}",
                                style = LedgerType.Label.copy(textAlign = TextAlign.End),
                                color = colors.pine,
                                modifier = Modifier.width(180.dp),
                                minFontSize = 9.sp,
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                if (entries.isEmpty() && !filter.isActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = listBottomPadding + 12.dp),
                    ) {
                        HomeEmptyState(
                            title = "还没有任何记录",
                            message = "记下的每一笔都会按日期排在这里，随时可以搜。",
                            primaryLabel = "说一句，记一笔",
                            onPrimary = { onOpenRecord(RecordRequest.New()) },
                            secondaryLabel = "手动记一笔",
                            onSecondary = { onOpenRecord(RecordRequest.ManualNew) },
                        )
                    }
                } else {
                    SearchEmptyState(
                        query = filter.query.trim(),
                        hasStructuredFilter = filter.hasStructuredFilter,
                        onClearQuery = { vm.updateHistoryFilter(filter.copy(query = "")) },
                        onClearFilters = {
                            vm.updateHistoryFilter(
                                filter.copy(startDate = null, endDate = null, type = null, categoryId = null)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = listBottomPadding),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = listBottomPadding),
                ) {
                    for (group in groups) {
                        item(key = "day-${group.date}") {
                            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                                DayGroupHeader(
                                    date = group.date,
                                    today = today,
                                    expenseCents = group.expenseCents,
                                    incomeCents = group.incomeCents,
                                )
                            }
                        }
                        items(
                            count = group.entries.size,
                            key = { index -> "entry-${group.entries[index].id}" },
                        ) { index ->
                            val entry = group.entries[index]
                            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                                EntryRow(
                                    entry = entry,
                                    category = LedgerQueries.categoryFor(entry.categoryId, categories, entry.type),
                                    today = today,
                                    onClick = { onEditEntry(entry) },
                                )
                                if (index != group.entries.lastIndex) {
                                    DottedDivider()
                                }
                            }
                        }
                    }
                    item(key = "footer") {
                        Text(
                            text = "已显示全部 ${filtered.size} 笔",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp, bottom = 8.dp),
                        )
                    }
                }
            }
        }

        LedgerBottomBar(
            currentTab = MainTab.HISTORY,
            onTabSelected = { vm.selectTab(it) },
            onRecord = { onOpenRecord(RecordRequest.New()) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        if (showFilter) {
            HistoryFilterSheet(
                initial = filter,
                categories = categories,
                today = today,
                onApply = { updated ->
                    vm.updateHistoryFilter(updated)
                },
                onClose = { showFilter = false },
            )
        }
    }
}

@Composable
private fun FilterButton(activeCount: Int, onClick: () -> Unit) {
    val colors = LedgerTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.card)
            .border(1.dp, colors.rule, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = if (activeCount > 0) "筛选，已选 $activeCount 项" else "筛选"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Tune,
            contentDescription = null,
            tint = colors.ink,
            modifier = Modifier.size(21.dp),
        )
        if (activeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(colors.cinnabar),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeCount.toString(),
                    style = LedgerType.Meta.copy(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold),
                    color = colors.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun RemovableFilterChip(text: String, onRemove: () -> Unit) {
    val colors = LedgerTheme.colors
    Row(
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cinnabarSoft)
            .border(1.5.dp, colors.cinnabar, RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = "移除筛选 $text" }
            .padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = text,
            style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
            color = colors.cinnabarDeep,
            maxLines = 2,
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = null,
            tint = colors.cinnabarDeep,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
private fun SearchEmptyState(
    query: String,
    hasStructuredFilter: Boolean,
    onClearQuery: () -> Unit,
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    Column(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptySealComposite(char = "空", size = 68.dp)
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (query.isNotBlank()) "没找到“$query”" else "没有符合条件的记录",
            style = LedgerType.H2.copy(fontSize = 19.sp),
            color = colors.ink,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "换个关键词，或者放宽筛选条件。",
            style = LedgerType.Body,
            color = colors.inkSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        if (hasStructuredFilter) {
            PrimaryButton(
                text = "清除全部筛选",
                onClick = onClearFilters,
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                TextButtonAction(text = "清除搜索", onClick = onClearQuery, color = colors.inkSecondary)
            }
        } else {
            PrimaryButton(
                text = "清除搜索",
                onClick = onClearQuery,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryFilterSheet(
    initial: HistoryFilter,
    categories: List<Category>,
    today: LocalDate,
    onApply: (HistoryFilter) -> Unit,
    onClose: () -> Unit,
) {
    val colors = LedgerTheme.colors
    var draft by remember(initial) { mutableStateOf(initial) }
    var customStage by remember { mutableStateOf(false) }
    var pickedStart by remember { mutableStateOf<LocalDate?>(initial.startDate ?: today.withDayOfMonth(1)) }
    var pickedEnd by remember { mutableStateOf<LocalDate?>(initial.endDate ?: today) }

    ModalSheet(
        onDismiss = { if (customStage) customStage = false else onClose() },
        tall = true,
    ) {
        if (customStage) {
            var calMonth by remember { mutableStateOf(YearMonth.from(pickedEnd ?: today)) }
            SheetHeader(
                title = "自定义日期",
                subtitle = "先点开始日期，再点结束日期（含起止当天）",
                onClose = onClose,
                leading = {
                    TextButtonAction(
                        text = "返回",
                        onClick = { customStage = false },
                        color = colors.inkSecondary,
                    )
                },
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                val start = pickedStart
                val end = pickedEnd
                val rangeText = when {
                    start != null && end != null -> {
                        val s = if (start <= end) start else end
                        val e = if (start <= end) end else start
                        "${DateTimes.fullDate(s)} – ${DateTimes.fullDate(e)}"
                    }
                    start != null -> "开始：${DateTimes.fullDate(start)}，再选结束日期"
                    else -> "点一天作为开始日期"
                }
                Text(
                    text = rangeText,
                    style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                MonthCalendar(
                    month = calMonth,
                    onMonthChange = { calMonth = it },
                    today = today,
                    maxDate = today,
                    selectedStart = start,
                    selectedEnd = end,
                    highlightRange = if (start != null && end != null) DateRange(if (start <= end) start else end, if (start <= end) end else start) else null,
                    onDayClick = { date ->
                        if (pickedStart == null || pickedEnd != null) {
                            pickedStart = date
                            pickedEnd = null
                        } else {
                            val s = pickedStart!!
                            if (date < s) {
                                pickedStart = date
                                pickedEnd = s
                            } else {
                                pickedEnd = date
                            }
                        }
                    },
                )
                Spacer(Modifier.height(16.dp))
            }
            Hairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButtonAction(
                    text = "取消",
                    onClick = { customStage = false },
                    color = colors.inkSecondary,
                )
                Spacer(Modifier.width(12.dp))
                PrimaryButton(
                    text = "应用日期",
                    onClick = {
                        val s = pickedStart
                        val e = pickedEnd
                        if (s != null && e != null) {
                            draft = draft.copy(startDate = if (s <= e) s else e, endDate = if (s <= e) e else s)
                        }
                        customStage = false
                    },
                    enabled = pickedStart != null && pickedEnd != null,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            SheetHeader(
                title = "筛选",
                subtitle = "时间、类型、分类可以组合",
                onClose = onClose,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                FilterSectionLabel("时间")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val detectedPreset = detectPreset(draft, today)
                    val presets = listOf(
                        HistoryTimePreset.ALL,
                        HistoryTimePreset.TODAY,
                        HistoryTimePreset.THIS_WEEK,
                        HistoryTimePreset.THIS_MONTH,
                        HistoryTimePreset.LAST_MONTH,
                        HistoryTimePreset.THIS_YEAR,
                    )
                    for (preset in presets) {
                        LedgerChip(
                            text = preset.label,
                            selected = detectedPreset == preset,
                            onClick = {
                                val range = LedgerQueries.historyTimePresetRange(preset, today)
                                draft = draft.copy(startDate = range?.start, endDate = range?.end)
                            },
                        )
                    }
                    LedgerChip(
                        text = if (detectedPreset == null) {
                            LedgerQueries.historyTimeLabel(draft, today) ?: "自定义日期"
                        } else {
                            "自定义日期"
                        },
                        selected = detectedPreset == null,
                        onClick = {
                            if (draft.startDate != null && draft.endDate != null && detectedPreset == null) {
                                pickedStart = draft.startDate
                                pickedEnd = draft.endDate
                            } else {
                                pickedStart = today.withDayOfMonth(1)
                                pickedEnd = today
                            }
                            customStage = true
                        },
                    )
                }

                Spacer(Modifier.height(18.dp))
                FilterSectionLabel("类型")
                LedgerSegmentedControl(
                    options = listOf<Pair<EntryType?, String>>(
                        null to "全部",
                        EntryType.EXPENSE to "支出",
                        EntryType.INCOME to "收入",
                    ),
                    selected = draft.type,
                    onSelect = { newType ->
                        val categoryType = draft.categoryId?.let { id ->
                            categories.firstOrNull { it.id == id }?.type
                        }
                        val categoryCompatible = draft.categoryId == "" || draft.categoryId == null ||
                            newType == null || categoryType == null || categoryType == newType
                        draft = draft.copy(
                            type = newType,
                            categoryId = if (categoryCompatible) draft.categoryId else null,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(18.dp))
                FilterSectionLabel("分类")
                val visibleCategories = remember(categories, draft.type) {
                    if (draft.type == null) categories else categories.filter { it.type == draft.type }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LedgerChip(
                        text = "全部分类",
                        selected = draft.categoryId == null,
                        onClick = { draft = draft.copy(categoryId = null) },
                    )
                    for (category in visibleCategories) {
                        LedgerChip(
                            text = category.name,
                            selected = draft.categoryId == category.id,
                            onClick = {
                                draft = draft.copy(
                                    categoryId = if (draft.categoryId == category.id) null else category.id,
                                )
                            },
                            leading = { SealBadge(category = category, size = 20.dp) },
                        )
                    }
                    if (draft.type == null) {
                        val uncategorized = Category.uncategorized(EntryType.EXPENSE)
                        LedgerChip(
                            text = "未分类",
                            selected = draft.categoryId == Category.UNCATEGORIZED_ID,
                            onClick = {
                                draft = draft.copy(
                                    categoryId = if (draft.categoryId == Category.UNCATEGORIZED_ID) null else Category.UNCATEGORIZED_ID,
                                )
                            },
                            leading = { SealBadge(category = uncategorized, size = 20.dp) },
                        )
                    } else {
                        val uncategorized = Category.uncategorized(draft.type!!)
                        LedgerChip(
                            text = "未分类",
                            selected = draft.categoryId == Category.UNCATEGORIZED_ID,
                            onClick = {
                                draft = draft.copy(
                                    categoryId = if (draft.categoryId == Category.UNCATEGORIZED_ID) null else Category.UNCATEGORIZED_ID,
                                )
                            },
                            leading = { SealBadge(category = uncategorized, size = 20.dp) },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            Hairline()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButtonAction(
                    text = "重置",
                    onClick = { draft = HistoryFilter(query = initial.query) },
                    color = colors.inkSecondary,
                )
                Spacer(Modifier.width(12.dp))
                PrimaryButton(
                    text = "应用筛选",
                    onClick = {
                        onApply(draft.copy(query = initial.query))
                        onClose()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    Text(
        text = text,
        style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
        color = LedgerTheme.colors.inkSecondary,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

private fun detectPreset(filter: HistoryFilter, today: LocalDate): HistoryTimePreset? {
    if (filter.startDate == null && filter.endDate == null) return HistoryTimePreset.ALL
    val candidates = listOf(
        HistoryTimePreset.TODAY,
        HistoryTimePreset.THIS_WEEK,
        HistoryTimePreset.THIS_MONTH,
        HistoryTimePreset.LAST_MONTH,
        HistoryTimePreset.THIS_YEAR,
    )
    for (preset in candidates) {
        val range = LedgerQueries.historyTimePresetRange(preset, today) ?: continue
        if (filter.startDate == range.start && filter.endDate == range.end) return preset
    }
    return null
}
