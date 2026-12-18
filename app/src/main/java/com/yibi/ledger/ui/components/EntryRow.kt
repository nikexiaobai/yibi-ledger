package com.yibi.ledger.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import com.yibi.ledger.ui.theme.isLargeText
import java.time.LocalDate

@Composable
fun EntryRow(
    entry: LedgerEntry,
    category: Category,
    today: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val large = isLargeText()
    val title = entry.note.ifBlank { category.name }
    val meta = buildMeta(entry, category, today)
    val rowSemantics = Modifier.clickable(onClickLabel = "编辑这笔记录", onClick = onClick)

    if (!large) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .then(rowSemantics)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SealBadge(category = category, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                    color = colors.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = meta,
                        style = LedgerType.Label,
                        color = colors.inkTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            MoneyAmountText(cents = entry.amountCents, type = entry.type, style = LedgerType.NumeralS)
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .then(rowSemantics)
                .padding(vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                SealBadge(category = category, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                        color = colors.ink,
                    )
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.size(2.dp))
                        Text(text = meta, style = LedgerType.Label, color = colors.inkTertiary)
                    }
                }
            }
            Spacer(Modifier.size(4.dp))
            MoneyAmountText(
                cents = entry.amountCents,
                type = entry.type,
                style = LedgerType.NumeralS,
                modifier = Modifier.padding(start = 48.dp),
            )
        }
    }
}

private fun buildMeta(entry: LedgerEntry, category: Category, today: LocalDate): String {
    val parts = mutableListOf<String>()
    if (entry.note.isNotBlank() && entry.note != category.name) {
        parts.add(category.name)
    }
    val isToday = DateTimes.toLocalDate(entry.occurredAt) == today
    if (isToday) {
        parts.add(DateTimes.timeLabel(entry.occurredAt))
    }
    return parts.joinToString(" · ")
}

@Composable
fun DayGroupHeader(
    date: LocalDate,
    today: LocalDate,
    expenseCents: Long,
    incomeCents: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val totalText = when {
        expenseCents > 0 -> "支出 ${Money.format(expenseCents)}"
        incomeCents > 0 -> "收入 ${Money.format(incomeCents)}"
        else -> null
    }
    val large = isLargeText()
    if (!large) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.cinnabar)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = DateTimes.dateHeader(date, today),
                style = LedgerType.Label.copy(fontWeight = FontWeight.Medium),
                color = colors.inkSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (totalText != null) {
                Text(text = totalText, style = LedgerType.KickerSerif, color = colors.inkTertiary)
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.cinnabar)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = DateTimes.dateHeader(date, today),
                    style = LedgerType.Label.copy(fontWeight = FontWeight.Medium),
                    color = colors.inkSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
            if (totalText != null) {
                Spacer(Modifier.size(2.dp))
                Text(
                    text = totalText,
                    style = LedgerType.KickerSerif,
                    color = colors.inkTertiary,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
        }
    }
}

@Composable
fun EntryTypeBadge(type: EntryType, modifier: Modifier = Modifier) {
    val colors = LedgerTheme.colors
    val bg = if (type == EntryType.EXPENSE) colors.cinnabarSoft else colors.pineSoft
    val fg = if (type == EntryType.EXPENSE) colors.cinnabarDeep else colors.pine
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = type.label, style = LedgerType.Meta.copy(fontSize = 11.sp), color = fg)
    }
}