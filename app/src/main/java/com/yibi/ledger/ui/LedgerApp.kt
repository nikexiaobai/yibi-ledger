package com.yibi.ledger.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yibi.ledger.domain.HistoryFilter
import com.yibi.ledger.domain.Money
import com.yibi.ledger.ui.components.LocalDismissSnackbar
import com.yibi.ledger.ui.record.RecordFlowSheet
import com.yibi.ledger.ui.record.RecordRequest
import com.yibi.ledger.ui.screens.CategoriesScreen
import com.yibi.ledger.ui.screens.HistoryScreen
import com.yibi.ledger.ui.screens.HomeScreen
import com.yibi.ledger.ui.screens.SettingsScreen
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class SnackMessage(
    val id: Long,
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

@Composable
fun LedgerApp(vm: LedgerViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val destination by vm.destination.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val entries by vm.allEntries.collectAsStateWithLifecycle()
    val learnedCount by vm.learnedCount.collectAsStateWithLifecycle()
    val pendingPayments by vm.pendingPayments.collectAsStateWithLifecycle()

    LedgerTheme(themeMode = settings.themeMode, fontScale = settings.fontScale) {
        val colors = LedgerTheme.colors
        val scope = rememberCoroutineScope()
        val lifecycleOwner = LocalLifecycleOwner.current
        var recordRequest by remember { mutableStateOf<RecordRequest?>(null) }
        var focusHistorySearch by remember { mutableStateOf(false) }
        var snack by remember { mutableStateOf<SnackMessage?>(null) }
        var snackCounter by remember { mutableLongStateOf(1L) }
        var pendingResetNotice by remember { mutableStateOf(false) }

        fun showSnack(
            message: String,
            actionLabel: String? = null,
            onAction: (() -> Unit)? = null,
        ) {
            snack = SnackMessage(snackCounter++, message, actionLabel, onAction)
        }

        LaunchedEffect(snack?.id) {
            val current = snack ?: return@LaunchedEffect
            delay(if (current.actionLabel != null) 6000L else 3800L)
            if (snack?.id == current.id) snack = null
        }

        LaunchedEffect(destination) {
            if (pendingResetNotice) {
                pendingResetNotice = false
                showSnack("已清空所有数据")
            } else {
                snack = null
            }
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    vm.syncToday()
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val categoryList = categories.orEmpty()
        val entryList = entries.orEmpty()

        CompositionLocalProvider(LocalDismissSnackbar provides { snack = null }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.paper)
        ) {
            when (val dest = destination) {
                is AppDestination.Main -> {
                    if (dest.tab == MainTab.HOME) {
                        HomeScreen(
                            vm = vm,
                            categories = categoryList,
                            entries = entryList,
                            pendingPayments = pendingPayments,
                            onReviewPending = {
                                val latest = vm.pendingPayments.value
                                if (latest.isNotEmpty()) {
                                    snack = null
                                    scope.launch {
                                        val drafts = vm.buildPendingDrafts(latest)
                                        if (drafts.isNotEmpty()) {
                                            recordRequest = RecordRequest.PendingDrafts(drafts, latest)
                                        }
                                    }
                                }
                            },
                            onDismissPending = {
                                val latest = vm.pendingPayments.value
                                if (latest.isNotEmpty()) {
                                    vm.removePendingPayments(latest.map { it.id }.toSet())
                                    showSnack("已忽略 ${latest.size} 笔支付通知")
                                }
                            },
                            onOpenRecord = { request ->
                                snack = null
                                recordRequest = request
                            },
                            onEditEntry = { entry ->
                                snack = null
                                recordRequest = RecordRequest.Edit(entry)
                            },
                            onOpenHistory = { filter -> vm.openHistory(filter) },
                            onOpenCategories = { vm.openCategories(fromSettings = false) },
                            onOpenSettings = { vm.openSettings() },
                            onOpenSearch = {
                                vm.openHistorySearch()
                                focusHistorySearch = true
                            },
                        )
                    } else {
                        HistoryScreen(
                            vm = vm,
                            categories = categoryList,
                            entries = entryList,
                            focusSearch = focusHistorySearch,
                            onFocusConsumed = { focusHistorySearch = false },
                            onOpenRecord = { request ->
                                snack = null
                                recordRequest = request
                            },
                            onEditEntry = { entry ->
                                snack = null
                                recordRequest = RecordRequest.Edit(entry)
                            },
                            onOpenSettings = { vm.openSettings() },
                        )
                    }
                }
                AppDestination.Settings -> {
                    SettingsScreen(
                        vm = vm,
                        categories = categoryList,
                        entries = entryList,
                        learnedCount = learnedCount,
                        onBack = { vm.closeSettings() },
                        onOpenCategories = { vm.openCategories(fromSettings = true) },
                        onOpenRecord = { request ->
                            snack = null
                            recordRequest = request
                        },
                        onMessage = { message -> showSnack(message) },
                        onPerformReset = {
                            pendingResetNotice = true
                            scope.launch { vm.resetAllData() }
                        },
                    )
                }
                is AppDestination.Categories -> {
                    CategoriesScreen(
                        vm = vm,
                        categories = categoryList,
                        entries = entryList,
                        onBack = { vm.closeCategories() },
                        onMessage = { message -> showSnack(message) },
                    )
                }
            }

            val currentSnack = snack
            if (currentSnack != null && recordRequest == null) {
                val bottomPadding = if (destination is AppDestination.Main) navBottom + 96.dp else navBottom + 20.dp
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = bottomPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        shape = RoundedCornerShape(12.dp),
                        color = colors.inverseSurface,
                        contentColor = colors.inverseOnSurface,
                        tonalElevation = 0.dp,
                        shadowElevation = 8.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = currentSnack.text,
                                style = LedgerType.Body.copy(fontWeight = FontWeight.Medium),
                                color = colors.inverseOnSurface,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (currentSnack.actionLabel != null && currentSnack.onAction != null) {
                                Box(
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            val action = currentSnack.onAction
                                            snack = null
                                            action?.invoke()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = currentSnack.actionLabel,
                                        style = LedgerType.Label.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        ),
                                        color = colors.inversePrimary,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val request = recordRequest
            if (request != null && categories != null) {
                key(request) {
                    RecordFlowSheet(
                        request = request,
                        categories = categoryList,
                        vm = vm,
                        onCancel = { recordRequest = null },
                        onSavedBatch = { message, undo ->
                            recordRequest = null
                            showSnack(
                                message = message,
                                actionLabel = "撤销",
                                onAction = {
                                    scope.launch {
                                        undo()
                                        showSnack("已撤销")
                                    }
                                },
                            )
                        },
                        onEdited = { message ->
                            recordRequest = null
                            showSnack(message)
                        },
                        onDeleted = { entry ->
                            recordRequest = null
                            val label = entry.note.ifBlank { "这笔账目" }
                            showSnack(
                                message = "已删除 · $label ${Money.format(entry.amountCents)}",
                                actionLabel = "撤销",
                                onAction = {
                                    scope.launch {
                                        vm.restoreEntry(entry)
                                        showSnack("已恢复")
                                    }
                                },
                            )
                        },
                    )
                }
            }

            // Opaque loading cover until SQLite flows deliver the first snapshot, so the empty state
            // never flashes on cold start.
            if (categories == null || entries == null) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(colors.paper)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.cinnabar),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "笔",
                                style = LedgerType.H2.copy(fontSize = 20.sp),
                                color = colors.onPrimary,
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        Text(text = "一笔", style = LedgerType.H2, color = colors.ink)
                    }
                }
            }
        }
    }
}
}
