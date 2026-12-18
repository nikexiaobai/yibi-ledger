package com.yibi.ledger.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yibi.ledger.data.InstallOutcome
import com.yibi.ledger.domain.AppIconStyle
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.FontScaleLimits
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.ThemeMode
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.budget.BudgetEditorSheet
import com.yibi.ledger.ui.components.BrandFooter
import com.yibi.ledger.ui.components.ColorDot
import com.yibi.ledger.ui.components.ConfirmDialog
import com.yibi.ledger.ui.components.LedgerButton
import com.yibi.ledger.ui.components.LedgerChip
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.LedgerSlider
import com.yibi.ledger.ui.components.PageTopBar
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.notify.NotificationAccess
import com.yibi.ledger.ui.record.RecordRequest
import com.yibi.ledger.ui.record.VoiceSupport
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import com.yibi.ledger.ui.theme.LocalBaseFontScale
import com.yibi.ledger.ui.theme.iconBackgroundRes
import com.yibi.ledger.ui.theme.iconForegroundRes
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    vm: LedgerViewModel,
    categories: List<Category>,
    entries: List<LedgerEntry>,
    learnedCount: Int,
    onBack: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenRecord: (RecordRequest) -> Unit,
    onMessage: (String) -> Unit,
    onPerformReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val firstDate = remember(entries) {
        entries.minOfOrNull { it.occurredAt }?.let { DateTimes.toLocalDate(it) }
    }
    val expenseCount = remember(categories) { categories.count { it.type == EntryType.EXPENSE } }
    val incomeCount = remember(categories) { categories.count { it.type == EntryType.INCOME } }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var showClearLearned by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var showBudgetEditor by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var notificationAccessEnabled by remember { mutableStateOf(NotificationAccess.isEnabled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccessEnabled = NotificationAccess.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = !showClearLearned && !showReset && !showBudgetEditor) { onBack() }

    Box(modifier = modifier.fillMaxSize().background(colors.paper)) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(
                title = "设置",
                kicker = "SETTINGS",
                onBack = onBack,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
            ) {
                // Local data summary
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
                    color = colors.card,
                    contentColor = colors.ink,
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colors.cinnabarSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = colors.cinnabar,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "只在这台手机上",
                                style = LedgerType.H3.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.ink,
                            )
                            Spacer(Modifier.size(2.dp))
                            Text(
                                text = if (entries.isEmpty()) {
                                    "还没有记录，开始记第一笔吧"
                                } else {
                                    "已记录 ${entries.size} 笔" +
                                        (firstDate?.let { " · 始于 ${it.year}年${it.monthValue}月" } ?: "")
                                },
                                style = LedgerType.Label,
                                color = colors.inkSecondary,
                            )
                        }
                    }
                }

                SectionLabel("记账")
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .clickable(onClick = onOpenCategories)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategorySealStack(categories)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "分类管理", style = LedgerType.H3.copy(fontWeight = FontWeight.Medium), color = colors.ink)
                            Text(
                                text = "$expenseCount 个支出 · $incomeCount 个收入 · 可自由新建和删除",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = colors.inkTertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    SettingsHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .clickable {
                                onOpenRecord(RecordRequest.New(startInText = false))
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.sunken),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "语音记账", style = LedgerType.H3.copy(fontWeight = FontWeight.Medium), color = colors.ink)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ColorDot(
                                    color = colors.pine,
                                    size = 6.dp,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = VoiceSupport.AVAILABILITY_LABEL,
                                    style = LedgerType.Meta,
                                    color = colors.inkTertiary,
                                )
                            }
                        }
                        TextButtonAction(text = "试说一句", onClick = {
                            onOpenRecord(RecordRequest.New(startInText = false))
                        })
                    }
                    SettingsHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 68.dp)
                            .clickable { showBudgetEditor = true }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(colors.sunken),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Savings,
                                contentDescription = null,
                                tint = colors.inkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "每月预算", style = LedgerType.H3.copy(fontWeight = FontWeight.Medium), color = colors.ink)
                            Text(
                                text = if (settings.monthlyBudgetCents > 0) {
                                    "每月 ${Money.format(settings.monthlyBudgetCents)} · 首页实时显示剩余"
                                } else {
                                    "未设置 · 设定后实时显示本月还剩多少"
                                },
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                        TextButtonAction(
                            text = if (settings.monthlyBudgetCents > 0) "修改" else "设置",
                            onClick = { showBudgetEditor = true },
                        )
                    }
                }

                SectionLabel("自动记账")
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { NotificationAccess.openSettings(context) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (notificationAccessEnabled) colors.pineSoft else colors.sunken),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = if (notificationAccessEnabled) colors.pine else colors.inkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "通知自动记账",
                                style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                                color = colors.ink,
                            )
                            Text(
                                text = if (notificationAccessEnabled) {
                                    "已开启 · 微信支付、支付宝、云闪付及银行付款通知会生成待确认草稿"
                                } else {
                                    "未开启 · 开启后付款通知会自动识别金额和商户，先进入待确认草稿"
                                },
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                            Spacer(Modifier.size(2.dp))
                            Text(
                                text = "仅在本机读取付款通知，不联网、不上传；可随时在系统设置中关闭",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                        TextButtonAction(
                            text = if (notificationAccessEnabled) "管理" else "去开启",
                            onClick = { NotificationAccess.openSettings(context) },
                        )
                    }
                }

                SectionLabel("阅读")
                FontScaleCard(
                    settingsFontScale = settings.fontScale,
                    sampleCategory = categories.firstOrNull { it.type == EntryType.EXPENSE } ?: Category.uncategorized(EntryType.EXPENSE),
                    onCommit = { vm.setFontScale(it) },
                )
                Spacer(Modifier.size(12.dp))
                SettingsCard {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(text = "外观", style = LedgerType.H3.copy(fontWeight = FontWeight.Medium), color = colors.ink)
                        Spacer(Modifier.size(2.dp))
                        Text(text = "暖纸朱印与夜墨两套配色，默认跟随系统", style = LedgerType.Meta, color = colors.inkTertiary)
                        Spacer(Modifier.size(10.dp))
                        LedgerSegmentedControl(
                            options = ThemeMode.entries.map { it to it.label },
                            selected = settings.themeMode,
                            onSelect = { vm.setThemeMode(it) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))
                SettingsCard {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                        Text(text = "应用图标", style = LedgerType.H3.copy(fontWeight = FontWeight.Medium), color = colors.ink)
                        Spacer(Modifier.size(2.dp))
                        Text(
                            text = "换一套桌面图标配色，不影响账本界面；切换后桌面图标会稍后更新",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                        )
                        Spacer(Modifier.size(10.dp))
                        AppIconPicker(
                            selected = settings.iconStyle,
                            onSelect = { style ->
                                if (style != settings.iconStyle) {
                                    vm.setIconStyle(style)
                                    onMessage("已切换桌面图标为「${style.label}」")
                                }
                            },
                        )
                    }
                }

                SectionLabel("数据与隐私")
                SettingsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = colors.inkSecondary,
                            modifier = Modifier.padding(top = 2.dp).size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "所有账目、分类和设置只保存在这台手机；无需登录，不上传云端，不含广告、统计或追踪 SDK。",
                                style = LedgerType.Label,
                                color = colors.inkSecondary,
                                lineHeight = 20.sp,
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "语音识别、通知解析和记账都在本机完成，不保存录音、不上传账本；应用仅在检查更新和下载升级包时访问 GitHub。卸载应用或清除数据会丢失账目。",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                    SettingsHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "语音自动归类记忆",
                                style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                                color = colors.ink,
                            )
                            Text(
                                text = if (learnedCount > 0) {
                                    "已记住 $learnedCount 条分类习惯，下次说同样的话会自动归类"
                                } else {
                                    "保存过账目后，会记住你为备注选过的分类"
                                },
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                        TextButtonAction(
                            text = "清除",
                            onClick = { showClearLearned = true },
                            enabled = learnedCount > 0,
                            color = colors.inkSecondary,
                        )
                    }
                    SettingsHairline()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 58.dp)
                            .clickable { showReset = true }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "清空所有数据",
                                style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                                color = colors.error,
                            )
                            Text(
                                text = "删除全部账目和自建分类，恢复默认分类与显示设置",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                    }
                }

                SectionLabel("关于与更新")
                UpdateCard(
                    state = updateState,
                    onCheck = { vm.checkForUpdate() },
                    onDownload = { vm.downloadUpdate() },
                    onInstall = {
                        when (vm.installUpdate()) {
                            InstallOutcome.NEED_PERMISSION ->
                                onMessage("请允许「一笔记账」安装未知应用，返回后再点安装更新")
                            InstallOutcome.FAILED -> onMessage("无法打开系统安装程序，请重试")
                            InstallOutcome.INSTALLER_OPENED -> Unit
                        }
                    },
                )

                BrandFooter()
                Spacer(Modifier.size(12.dp))
            }
        }

        if (showClearLearned) {
            ConfirmDialog(
                title = "清除语音归类记忆？",
                message = "已记住的 $learnedCount 条分类习惯会被清除，不影响已有账目。之后需要重新选择分类。",
                confirmLabel = "清除记忆",
                onConfirm = {
                    showClearLearned = false
                    scope.launch {
                        vm.clearLearnedHabits()
                        onMessage("已清除语音归类记忆")
                    }
                },
                onDismiss = { showClearLearned = false },
                dismissLabel = "取消",
                destructive = true,
            )
        }

        if (showReset) {
            ConfirmDialog(
                title = "清空所有数据？",
                message = "将删除全部 ${entries.size} 笔记录和所有自建分类，恢复默认分类，并把显示大小、外观、应用图标与每月预算恢复默认。此操作不可撤销。",
                confirmLabel = if (resetting) "正在清空…" else "清空所有数据",
                onConfirm = {
                    if (resetting) return@ConfirmDialog
                    resetting = true
                    showReset = false
                    onPerformReset()
                },
                onDismiss = { if (!resetting) showReset = false },
                dismissLabel = "取消",
                destructive = true,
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
private fun AppIconPicker(
    selected: AppIconStyle,
    onSelect: (AppIconStyle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        AppIconStyle.entries.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { style ->
                    IconStyleOption(
                        style = style,
                        selected = style == selected,
                        onClick = { onSelect(style) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun IconStyleOption(
    style: AppIconStyle,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LedgerTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics {
                this.selected = selected
                contentDescription = "应用图标 ${style.label}"
            }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) colors.cinnabar else colors.rule,
                    shape = shape,
                )
                .padding(3.dp)
                .clip(RoundedCornerShape(13.dp)),
        ) {
            Image(
                painter = painterResource(style.iconBackgroundRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painterResource(style.iconForegroundRes),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = style.label,
            style = LedgerType.Label.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (selected) colors.cinnabarDeep else colors.inkSecondary,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = LedgerType.Eyebrow,
        color = LedgerTheme.colors.inkTertiary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val colors = LedgerTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column { content() }
    }
}

@Composable
private fun SettingsHairline() {
    com.yibi.ledger.ui.components.Hairline(
        color = LedgerTheme.colors.rule.copy(alpha = 0.8f),
        modifier = Modifier.padding(start = 54.dp, end = 14.dp),
    )
}

@Composable
private fun CategorySealStack(categories: List<Category>) {
    val shown = remember(categories) {
        if (categories.isEmpty()) listOf(Category.uncategorized(EntryType.EXPENSE)) else categories.take(3)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        shown.forEach { category ->
            SealBadge(category = category, size = 26.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontScaleCard(
    settingsFontScale: Float,
    sampleCategory: Category,
    onCommit: (Float) -> Unit,
) {
    val colors = LedgerTheme.colors
    val density = LocalDensity.current
    val baseSystemFontScale = LocalBaseFontScale.current
    var previewScale by remember { mutableStateOf(settingsFontScale) }
    LaunchedEffect(settingsFontScale) {
        previewScale = settingsFontScale
    }
    val previewPercent = (previewScale * 100f).roundToInt()
    val committedPercent = (settingsFontScale * 100f).roundToInt()

    fun commit(target: Float) {
        val clamped = target.coerceIn(FontScaleLimits.MIN, FontScaleLimits.MAX)
        val rounded = (clamped * 100f).roundToInt() / 100f
        previewScale = rounded
        onCommit(rounded)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = "显示大小", style = LedgerType.H2, color = colors.ink)
                    Spacer(Modifier.size(2.dp))
                    Text(
                        text = "拖动到舒服的大小，实时预览，松手后全应用生效。",
                        style = LedgerType.Label,
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${previewPercent}%",
                    style = LedgerType.NumeralM.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                    color = colors.cinnabarDeep,
                )
            }
            Spacer(Modifier.size(8.dp))
            LedgerSlider(
                value = previewScale,
                onValueChange = { raw ->
                    previewScale = ((raw * 100f).roundToInt() / 100f)
                        .coerceIn(FontScaleLimits.MIN, FontScaleLimits.MAX)
                },
                onValueChangeFinished = { onCommit(previewScale) },
                valueRange = FontScaleLimits.MIN..FontScaleLimits.MAX,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "显示大小滑块，当前 ${previewPercent}%" },
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val ticks = listOf("80%", "100%", "120%", "140%", "160%")
                ticks.forEach { label ->
                    Text(text = label, style = LedgerType.Meta, color = colors.inkTertiary)
                }
            }
            Spacer(Modifier.size(10.dp))

            // Live preview sits below the slider so its reflow never shifts the control under the finger.
            val previewDensity = Density(density.density, baseSystemFontScale * previewScale)
            CompositionLocalProvider(LocalDensity provides previewDensity) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.sunken,
                    contentColor = colors.ink,
                    tonalElevation = 0.dp,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SealBadge(category = sampleCategory, size = 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "牛肉面",
                                    style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                                    color = colors.ink,
                                )
                                Text(
                                    text = "餐饮 · 12:40",
                                    style = LedgerType.Label,
                                    color = colors.inkTertiary,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "−¥32.00",
                                style = LedgerType.NumeralS.copy(fontSize = 15.sp),
                                color = colors.cinnabar,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "预览 · ${previewPercent}%",
                            style = LedgerType.Meta,
                            color = colors.inkTertiary,
                        )
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val presets = listOf(1.0f to "标准 100%", 1.2f to "舒适 120%", 1.4f to "大字 140%", 1.6f to "特大 160%")
                for ((value, label) in presets) {
                    LedgerChip(
                        text = label,
                        selected = abs(settingsFontScale - value) < 0.005f,
                        onClick = { commit(value) },
                    )
                }
            }
            Spacer(Modifier.size(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LedgerButton(
                    text = "−5%",
                    onClick = { commit(settingsFontScale - 0.05f) },
                    enabled = settingsFontScale > FontScaleLimits.MIN + 0.001f,
                    container = Color.Transparent,
                    content = colors.ink,
                    border = colors.ruleStrong,
                    minHeight = 40.dp,
                )
                Spacer(Modifier.width(8.dp))
                LedgerButton(
                    text = "+5%",
                    onClick = { commit(settingsFontScale + 0.05f) },
                    enabled = settingsFontScale < FontScaleLimits.MAX - 0.001f,
                    container = Color.Transparent,
                    content = colors.ink,
                    border = colors.ruleStrong,
                    minHeight = 40.dp,
                )
                Spacer(Modifier.weight(1f))
                TextButtonAction(
                    text = "恢复 100%",
                    onClick = { commit(1.0f) },
                    enabled = abs(committedPercent - 100) > 0,
                    color = colors.inkSecondary,
                )
            }
        }
    }
}
