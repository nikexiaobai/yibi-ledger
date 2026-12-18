package com.yibi.ledger.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.data.CategorySaveResult
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.MineralPalette
import com.yibi.ledger.ui.components.FieldLabel
import com.yibi.ledger.ui.components.Hairline
import com.yibi.ledger.ui.components.InlineError
import com.yibi.ledger.ui.components.LedgerTextField
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlinx.coroutines.launch

/**
 * Create/edit category form shared by the manage screen and the inline "new category" stage
 * inside the record flow. Fits a tall sheet with a fixed footer.
 */
@Composable
fun CategoryEditorForm(
    type: EntryType,
    editing: Category?,
    existing: List<Category>,
    onCancel: () -> Unit,
    onSave: suspend (name: String, color: Long, keywords: List<String>) -> CategorySaveResult,
    onSaved: (Category) -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
    onSavingChange: (Boolean) -> Unit = {},
) {
    val colors = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(editing?.id) { mutableStateOf(editing?.name.orEmpty()) }
    var color by rememberSaveable(editing?.id) { mutableStateOf(editing?.color ?: defaultColor(type, existing)) }
    var keywordsText by rememberSaveable(editing?.id) {
        mutableStateOf(editing?.keywords?.joinToString("、").orEmpty())
    }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    val builtIn = editing?.isBuiltIn == true
    val parsedKeywords = remember(keywordsText, builtIn, editing) {
        if (builtIn) editing?.keywords.orEmpty() else DefaultCategories.parseKeywords(keywordsText)
    }
    val preview = Category(
        id = editing?.id ?: "preview",
        name = name.trim().ifEmpty { "新分类" },
        type = type,
        glyph = editing?.glyph.orEmpty(),
        color = color,
    )

    Column(modifier = modifier.fillMaxSize()) {
        SheetHeader(
            title = if (editing == null) "新建分类" else "编辑分类",
            subtitle = if (type == EntryType.EXPENSE) "支出分类" else "收入分类",
            onClose = { if (!saving) onCancel() },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = colors.sunken,
                contentColor = colors.ink,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SealBadge(category = preview, size = 48.dp)
                    Spacer(Modifier.size(14.dp))
                    Column {
                        Text(
                            text = name.trim().ifEmpty { "分类预览" },
                            style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.ink,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (builtIn) "字印「${preview.sealChar}」· 内置分类" else "字印取名称首字，自动跟随名称",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            FieldLabel(
                text = "名称",
                trailing = {
                    Text(
                        text = "${name.trim().length}/12",
                        style = LedgerType.Meta,
                        color = colors.inkTertiary,
                    )
                },
            )
            Spacer(Modifier.height(8.dp))
            LedgerTextField(
                value = name,
                onValueChange = { input ->
                    if (input.length <= 12) {
                        name = input
                        error = null
                    }
                },
                placeholder = "例如：宠物、咖啡、副业",
                isError = error != null,
                modifier = Modifier.semantics { contentDescription = "分类名称" },
            )

            Spacer(Modifier.height(18.dp))
            FieldLabel(text = "字印颜色")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in MineralPalette.CHOICES.chunked(5)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (swatch in row) {
                            val selected = swatch == color
                            val mineral = colors.mineral(swatch)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) colors.ink else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .padding(if (selected) 4.dp else 1.dp)
                                    .clip(CircleShape)
                                    .background(mineral)
                                    .clickable(role = Role.RadioButton) {
                                        color = swatch
                                        error = null
                                    }
                                    .semantics {
                                        contentDescription = "选择字印颜色"
                                        this.selected = selected
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            if (builtIn) {
                FieldLabel(text = "自动归类关键词")
                Spacer(Modifier.height(8.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.sunken,
                    contentColor = colors.ink,
                    tonalElevation = 0.dp,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(
                            text = "内置了 ${editing?.keywords?.size ?: 0} 个识别关键词",
                            style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.ink,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = editing?.keywords?.take(8)?.joinToString("、").orEmpty() +
                                if ((editing?.keywords?.size ?: 0) > 8) " 等" else "",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                            lineHeight = 18.sp,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "内置分类的关键词由应用维护，保证“午餐”“打车”这类常见说法能自动归类；你可以自由修改名称、颜色，或者删除这个分类。",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                            lineHeight = 18.sp,
                        )
                    }
                }
            } else {
                FieldLabel(
                    text = "自动归类关键词（可选）",
                    trailing = {
                        Text(
                            text = "${parsedKeywords.size}/20",
                            style = LedgerType.Meta,
                            color = if (parsedKeywords.size > 20) colors.error else colors.inkTertiary,
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                LedgerTextField(
                    value = keywordsText,
                    onValueChange = {
                        keywordsText = it.take(160)
                        error = null
                    },
                    placeholder = "用逗号或空格分隔，如：猫粮、狗粮、猫砂",
                    singleLine = false,
                    maxLines = 3,
                    textStyle = LedgerType.Body,
                    modifier = Modifier.semantics { contentDescription = "分类关键词" },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "说出这些词时，会自动归到「${name.trim().ifEmpty { "该分类" }}」，不用报分类名。",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                    lineHeight = LedgerType.Meta.lineHeight * 1.35f,
                )
            }

            if (error != null) {
                Spacer(Modifier.height(10.dp))
                InlineError(text = error.orEmpty())
            }
            Spacer(Modifier.height(18.dp))
        }

        Hairline()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PrimaryButton(
                text = if (saving) "保存中…" else if (editing == null) "保存" else "保存修改",
                onClick = {
                    if (saving) return@PrimaryButton
                    val trimmed = name.trim()
                    val localError = validateCategoryInput(
                        name = trimmed,
                        keywords = parsedKeywords,
                        existing = existing,
                        type = type,
                        editingId = editing?.id,
                        builtIn = builtIn,
                    )
                    if (localError != null) {
                        error = localError
                        return@PrimaryButton
                    }
                    saving = true
                    onSavingChange(true)
                    error = null
                    scope.launch {
                        when (val result = onSave(trimmed, color, parsedKeywords)) {
                            is CategorySaveResult.Success -> {
                                saving = false
                                onSaved(result.category)
                            }
                            is CategorySaveResult.Error -> {
                                saving = false
                                onSavingChange(false)
                                error = result.message
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (editing != null && onDelete != null) {
                Spacer(Modifier.height(4.dp))
                TextButtonAction(
                    text = "删除分类",
                    onClick = onDelete,
                    color = colors.error,
                )
            }
        }
    }
}

private fun defaultColor(type: EntryType, existing: List<Category>): Long {
    val used = existing.filter { it.type == type }.map { it.color }
    return MineralPalette.nextUnused(used)
}

private fun validateCategoryInput(
    name: String,
    keywords: List<String>,
    existing: List<Category>,
    type: EntryType,
    editingId: String?,
    builtIn: Boolean,
): String? {
    if (name.isEmpty()) return "给分类起个名字吧"
    if (name.length > 12) return "名字最多 12 个字"
    if (name == "未分类") return "「未分类」是系统保留名称，换一个名字试试"
    if (existing.any { it.type == type && it.id != editingId && it.name.equals(name, ignoreCase = true) }) {
        return "已有同名分类，换一个名字试试"
    }
    if (!builtIn) {
        if (keywords.size > 20) return "关键词最多 20 个"
        if (keywords.any { it.length > 12 }) return "单个关键词最多 12 个字"
    }
    return null
}