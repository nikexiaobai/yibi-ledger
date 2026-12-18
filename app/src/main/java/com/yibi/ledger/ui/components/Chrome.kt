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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.BuildConfig
import com.yibi.ledger.ui.MainTab
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import java.time.LocalDate

@Composable
fun LedgerBottomBar(
    currentTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    onRecord: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.card)
    ) {
        Hairline(color = colors.rule)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .heightIn(min = 64.dp)
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BottomTab(
                label = "账本",
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                selected = currentTab == MainTab.HOME,
                onClick = { onTabSelected(MainTab.HOME) },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(88.dp))
            BottomTab(
                label = "明细",
                icon = Icons.AutoMirrored.Rounded.List,
                selected = currentTab == MainTab.HISTORY,
                onClick = { onTabSelected(MainTab.HISTORY) },
                modifier = Modifier.weight(1f),
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-18).dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(colors.cinnabar.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.cinnabar)
                        .clickable(role = Role.Button, onClick = onRecord)
                        .semantics {
                            contentDescription = "记一笔，语音记账，也可以打字"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(1.dp))
                    Text(
                        text = "记一笔",
                        style = LedgerType.Label.copy(fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold),
                        color = colors.onPrimary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val tint = if (selected) colors.ink else colors.inkTertiary
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = label
            }
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) colors.cinnabar else androidx.compose.ui.graphics.Color.Transparent)
        )
        Spacer(Modifier.size(3.dp))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.size(2.dp))
        Text(
            text = label,
            style = LedgerType.Label.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
            color = tint,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun HomeTopBar(
    today: LocalDate,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 64.dp)
            .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(colors.cinnabar),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "笔",
                color = colors.onPrimary,
                style = LedgerType.Label.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 16.sp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "一笔",
                style = LedgerType.H3.copy(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp),
                color = colors.ink,
            )
            Text(
                text = "${DateTimes.monthDay(today)} ${DateTimes.weekdayShort(today)}",
                style = LedgerType.Meta,
                color = colors.inkTertiary,
            )
        }
        IconAction(
            icon = Icons.Rounded.Search,
            contentDescription = "搜索明细",
            onClick = onSearch,
            tint = colors.inkSecondary,
        )
        IconAction(
            icon = Icons.Rounded.Settings,
            contentDescription = "设置",
            onClick = onSettings,
            tint = colors.inkSecondary,
        )
    }
}

@Composable
fun PageTopBar(
    title: String,
    kicker: String? = null,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = LedgerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .heightIn(min = 60.dp)
            .padding(start = if (onBack != null) 6.dp else 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconAction(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                onClick = onBack,
                tint = colors.ink,
            )
            Spacer(Modifier.width(2.dp))
        }
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(text = title, style = LedgerType.H1, color = colors.ink)
            if (!kicker.isNullOrBlank()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = kicker,
                    style = LedgerType.Kicker,
                    color = colors.inkTertiary,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
            }
        }
        if (trailing != null) trailing()
        if (onSettings != null) {
            IconAction(
                icon = Icons.Rounded.Settings,
                contentDescription = "设置",
                onClick = onSettings,
                tint = colors.inkSecondary,
            )
        }
    }
}

@Composable
fun BrandFooter(modifier: Modifier = Modifier, text: String = "一笔 v${BuildConfig.VERSION_NAME} · 无广告 · 无追踪 · 离线可用") {
    Text(
        text = text,
        style = LedgerType.Kicker,
        color = LedgerTheme.colors.inkTertiary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(vertical = 20.dp),
    )
}
