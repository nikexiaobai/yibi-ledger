package com.yibi.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.categories.CategoryEditorForm
import com.yibi.ledger.ui.components.BrandFooter
import com.yibi.ledger.ui.components.ConfirmDialog
import com.yibi.ledger.ui.components.EmptySealComposite
import com.yibi.ledger.ui.components.Hairline
import com.yibi.ledger.ui.components.IconAction
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.ModalSheet
import com.yibi.ledger.ui.components.PageTopBar
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlinx.coroutines.launch

@Composable
fun CategoriesScreen(
    vm: LedgerViewModel,
    categories: List<Category>,
    entries: List<LedgerEntry>,
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(EntryType.EXPENSE) }
    var showNewEditor by remember { mutableStateOf(false) }
    var editorFor by remember { mutableStateOf<Category?>(null) }
    var deleteTarget by remember { mutableStateOf<Category?>(null) }
    var deleteBusy by remember { mutableStateOf(false) }
    var editorBusy by remember { mutableStateOf(false) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val counts = remember(entries) { entries.groupingBy { it.categoryId }.eachCount() }
    val typeCategories = remember(categories, tab) {
        categories.filter { it.type == tab }.sortedBy { it.sortOrder }
    }
    val sheetOpen = showNewEditor || editorFor != null

    BackHandler(enabled = !sheetOpen && deleteTarget == null) {
        onBack()
    }

    Box(modifier = modifier.fillMaxSize().background(colors.paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(
                title = "分类",
                kicker = "CATEGORIES",
                onBack = onBack,
                trailing = {
                    IconAction(
                        icon = Icons.Rounded.Add,
                        contentDescription = "新建分类",
                        onClick = {
                            editorFor = null
                            showNewEditor = true
                        },
                        tint = colors.cinnabarDeep,
                    )
                },
            )
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                LedgerSegmentedControl(
                    options = listOf(EntryType.EXPENSE to "支出", EntryType.INCOME to "收入"),
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(12.dp))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
            ) {
                if (typeCategories.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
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
                            EmptySealComposite(char = "类", size = 64.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = "还没有${tab.label}分类",
                                style = LedgerType.H2,
                                color = colors.ink,
                            )
                            Spacer(Modifier.size(4.dp))
                            Text(
                                text = "仍可以直接记到「未分类」，随时可以新建分类。",
                                style = LedgerType.Body,
                                color = colors.inkSecondary,
                            )
                            Spacer(Modifier.size(16.dp))
                            PrimaryButton(
                                text = "新建${tab.label}分类",
                                onClick = {
                                    editorFor = null
                                    showNewEditor = true
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
                        color = colors.card,
                        contentColor = colors.ink,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp,
                    ) {
                        Column {
                            typeCategories.forEachIndexed { index, category ->
                                val count = counts[category.id] ?: 0
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 66.dp)
                                        .clickable {
                                            showNewEditor = false
                                            editorFor = category
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    SealBadge(category = category, size = 36.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = category.name,
                                            style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                                            color = colors.ink,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val keywordsPreview = if (category.keywords.isEmpty()) {
                                            "未设置关键词"
                                        } else {
                                            val shown = category.keywords.take(3).joinToString("、")
                                            if (category.keywords.size > 3) "$shown 等 ${category.keywords.size} 个" else shown
                                        }
                                        Text(
                                            text = if (category.keywords.isEmpty()) keywordsPreview else "关键字：$keywordsPreview",
                                            style = LedgerType.Meta,
                                            color = colors.inkTertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "$count 笔",
                                        style = LedgerType.Label,
                                        color = colors.inkTertiary,
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.inkTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                if (index != typeCategories.lastIndex) {
                                    Hairline(
                                        color = colors.rule.copy(alpha = 0.8f),
                                        modifier = Modifier.padding(start = 52.dp, end = 14.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.size(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = colors.sunken.copy(alpha = 0.7f),
                    contentColor = colors.ink,
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SealBadge(category = Category.uncategorized(tab), size = 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "未分类", style = LedgerType.H3, color = colors.inkSecondary)
                            Text(
                                text = "系统保留；已删除分类的记录会留在这里，可重新归类",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${counts[""] ?: 0} 笔",
                            style = LedgerType.Label,
                            color = colors.inkTertiary,
                        )
                    }
                }

                Spacer(Modifier.size(16.dp))
                PrimaryButton(
                    text = "＋ 新建${tab.label}分类",
                    onClick = {
                        editorFor = null
                        showNewEditor = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(8.dp))
                BrandFooter(text = "所有分类都可以自由编辑和删除；删除分类不会删除账目")
                Spacer(Modifier.size(12.dp))
            }
        }

        if (sheetOpen) {
            val editing = editorFor
            ModalSheet(
                onDismiss = {
                    if (!deleteBusy && !editorBusy) {
                        showNewEditor = false
                        editorFor = null
                    }
                },
                tall = true,
            ) {
                CategoryEditorForm(
                    type = editing?.type ?: tab,
                    editing = editing,
                    existing = categories,
                    onCancel = {
                        if (!editorBusy) {
                            showNewEditor = false
                            editorFor = null
                        }
                    },
                    onSave = { name, color, keywords ->
                        if (editing != null) {
                            vm.updateCategory(editing.id, name, color, keywords)
                        } else {
                            vm.addCategory(name, tab, color, keywords)
                        }
                    },
                    onSaved = { saved ->
                        editorBusy = false
                        showNewEditor = false
                        editorFor = null
                        if (saved.type != tab) tab = saved.type
                    },
                    onSavingChange = { editorBusy = it },
                    onDelete = editing?.let { category ->
                        {
                            editorBusy = false
                            editorFor = null
                            showNewEditor = false
                            deleteTarget = category
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        val target = deleteTarget
        if (target != null) {
            val targetEntries = remember(target, entries) { entries.filter { it.categoryId == target.id } }
            val total = remember(targetEntries) { targetEntries.sumOf { it.amountCents } }
            ConfirmDialog(
                title = "删除分类「${target.name}」？",
                message = if (targetEntries.isEmpty()) {
                    "该分类下没有记录。删除后可以随时重新创建。"
                } else {
                    "该分类下有 ${targetEntries.size} 笔记录，共 ${Money.format(total)}。删除后记录仍会保留，并移到「未分类」。"
                },
                confirmLabel = if (targetEntries.isEmpty()) "删除分类" else "删除并移到未分类",
                onConfirm = {
                    if (deleteBusy) return@ConfirmDialog
                    deleteBusy = true
                    scope.launch {
                        val moved = vm.deleteCategory(target.id)
                        deleteBusy = false
                        deleteTarget = null
                        onMessage(
                            if (moved > 0) "已删除分类「${target.name}」，$moved 笔记录移到未分类"
                            else "已删除分类「${target.name}」"
                        )
                    }
                },
                onDismiss = {
                    if (!deleteBusy) deleteTarget = null
                },
                dismissLabel = "取消",
                destructive = true,
            )
        }
    }
}