package com.yibi.ledger.ui.budget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.components.InlineError
import com.yibi.ledger.ui.components.LedgerTextField
import com.yibi.ledger.ui.components.FieldLabel
import com.yibi.ledger.ui.components.ModalSheet
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType

/**
 * Editor for the optional recurring monthly expense budget. Saving pushes the new amount into
 * settings immediately, so every surface showing "remaining this month" recomputes live.
 */
@Composable
fun BudgetEditorSheet(
    currentCents: Long,
    onSave: (Long) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LedgerTheme.colors
    var text by remember { mutableStateOf(Money.inputDisplay(currentCents)) }
    var error by remember { mutableStateOf<String?>(null) }
    val parsed = Money.parseInput(text)

    ModalSheet(onDismiss = onClose, tall = false, showHandle = true) {
        SheetHeader(
            title = "每月预算",
            subtitle = "设定后首页实时显示本月还剩多少",
            onClose = onClose,
        )
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            FieldLabel(text = "预算金额（元）")
            Spacer(Modifier.height(6.dp))
            LedgerTextField(
                value = text,
                onValueChange = {
                    text = Money.sanitizeInput(it)
                    error = null
                },
                placeholder = "比如 3000",
                singleLine = true,
                textStyle = LedgerType.H2.copy(fontSize = 22.sp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = error != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "预算金额" },
            )
            if (error != null) {
                InlineError(text = error.orEmpty())
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton(
                text = "保存预算",
                onClick = {
                    val cents = parsed
                    if (cents == null) {
                        error = "请输入大于 0 的金额，最多两位小数"
                    } else {
                        onSave(cents)
                    }
                },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (currentCents > 0) {
                Spacer(Modifier.height(4.dp))
                TextButtonAction(
                    text = "清除预算（不再显示剩余）",
                    onClick = onClear,
                    color = colors.inkSecondary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "预算只作提醒，不会限制记账。剩余 = 预算 − 当月支出，记账或改预算后都会实时更新。",
                style = LedgerType.Meta,
                color = colors.inkTertiary,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}