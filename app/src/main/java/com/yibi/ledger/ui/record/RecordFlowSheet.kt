package com.yibi.ledger.ui.record

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntryDraft
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.LedgerEntry
import com.yibi.ledger.domain.Money
import com.yibi.ledger.domain.ParseResult
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.components.Hairline
import com.yibi.ledger.ui.components.InlineError
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.LedgerTextField
import com.yibi.ledger.ui.components.ModalSheet
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private enum class FlowStage { CAPTURE, EDITOR, TRANSCRIPT, CATEGORY_PICKER, DATE_PICKER }

@Composable
fun RecordFlowSheet(
    request: RecordRequest,
    categories: List<Category>,
    vm: LedgerViewModel,
    onCancel: () -> Unit,
    onSavedBatch: (message: String, undo: suspend () -> Unit) -> Unit,
    onEdited: (message: String) -> Unit,
    onDeleted: (entry: LedgerEntry) -> Unit,
) {
    val colors = LedgerTheme.colors
    val scope = rememberCoroutineScope()
    val today = remember { DateTimes.today() }

    val pendingPayments = (request as? RecordRequest.PendingDrafts)?.payments.orEmpty()
    val isPendingReview = request is RecordRequest.PendingDrafts
    val initialDrafts = remember {
        when (request) {
            is RecordRequest.New -> emptyList()
            RecordRequest.ManualNew -> listOf(blankDraft(1L))
            is RecordRequest.Edit -> listOf(draftFromEntry(1L, request.entry))
            is RecordRequest.PendingDrafts -> request.drafts.mapIndexed { index, draft ->
                draftFromParsed(index + 1L, draft, EntrySource.NOTIFICATION)
            }
        }
    }
    var nextUid by remember { mutableStateOf(if (initialDrafts.isNotEmpty()) 2L else 1L) }
    fun newUid(): Long = nextUid++
    val drafts = remember { mutableStateListOf<EditableDraft>().apply { addAll(initialDrafts) } }
    var stage by remember {
        mutableStateOf(if (request is RecordRequest.New) FlowStage.CAPTURE else FlowStage.EDITOR)
    }
    var editingEntry by remember { mutableStateOf((request as? RecordRequest.Edit)?.entry) }
    var initialSnapshot by remember { mutableStateOf(initialDrafts) }
    var transcription by remember { mutableStateOf("") }
    var source by remember {
        mutableStateOf(
            when (request) {
                is RecordRequest.Edit -> request.entry.source
                is RecordRequest.PendingDrafts -> EntrySource.NOTIFICATION
                else -> EntrySource.MANUAL
            }
        )
    }
    var captureStartText by remember { mutableStateOf((request as? RecordRequest.New)?.startInText == true) }

    var pickerDraftUid by remember { mutableStateOf(-1L) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var captureDirty by remember { mutableStateOf(false) }
    var manualFocusConsumed by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var stampText by remember { mutableStateOf<String?>(null) }
    var pendingAfterStamp by remember { mutableStateOf<(() -> Unit)?>(null) }

    val isEditMode = editingEntry != null

    fun updateDraft(uid: Long, transform: (EditableDraft) -> EditableDraft) {
        val index = drafts.indexOfFirst { it.uid == uid }
        if (index >= 0) drafts[index] = transform(drafts[index])
    }

    fun hasUnsavedChanges(): Boolean {
        if (editingEntry != null) return drafts.toList() != initialSnapshot
        return drafts.any {
            it.amountText.isNotBlank() || it.note.isNotBlank() || it.categoryId.isNotEmpty() || it.rawText.isNotBlank()
        }
    }

    fun requestClose() {
        if (saving) return
        when (stage) {
            FlowStage.CAPTURE -> {
                if (captureDirty) showDiscardConfirm = true else onCancel()
            }
            FlowStage.TRANSCRIPT, FlowStage.CATEGORY_PICKER, FlowStage.DATE_PICKER -> {
                stage = FlowStage.EDITOR
                saveError = null
            }
            FlowStage.EDITOR -> {
                // Closing a payment-notification review keeps the pending items in the queue.
                if (isPendingReview || !hasUnsavedChanges()) onCancel() else showDiscardConfirm = true
            }
        }
    }

    fun enterEditorFromParsed(result: ParseResult.Success, parsedSource: EntrySource) {
        captureDirty = false
        drafts.clear()
        for (parsed in result.drafts) {
            drafts.add(draftFromParsed(newUid(), parsed, parsedSource))
        }
        transcription = result.transcript
        source = parsedSource
        initialSnapshot = emptyList()
        saveError = null
        stage = FlowStage.EDITOR
    }

    fun switchToManual() {
        captureDirty = false
        drafts.clear()
        drafts.add(blankDraft(newUid()))
        editingEntry = null
        transcription = ""
        source = EntrySource.MANUAL
        initialSnapshot = drafts.toList()
        saveError = null
        stage = FlowStage.EDITOR
    }

    fun invalidReason(): String? {
        if (drafts.isEmpty()) return "还没有账目"
        val invalid = drafts.count { it.amountInvalid }
        if (invalid == 0) return null
        val blank = drafts.count { it.amountText.isBlank() }
        return when {
            blank == invalid -> "还有 $invalid 笔缺少金额"
            blank > 0 -> "还有 ${invalid - blank} 笔金额无效，${blank} 笔缺少金额"
            else -> "金额需大于 0，最多两位小数"
        }
    }

    fun buildMessage(payload: List<EntryDraft>): String {
        if (payload.size == 1) {
            val entry = payload.single()
            return "已记 1 笔 · ${entry.type.label} ${Money.format(entry.amountCents)}"
        }
        val expense = payload.filter { it.type == EntryType.EXPENSE }.sumOf { it.amountCents }
        val income = payload.filter { it.type == EntryType.INCOME }.sumOf { it.amountCents }
        return buildString {
            append("已记 ${payload.size} 笔")
            if (expense > 0) append(" · 支出 ${Money.format(expense)}")
            if (income > 0) append(" · 收入 ${Money.format(income)}")
        }
    }

    fun save() {
        if (saving) return
        if (invalidReason() != null || drafts.isEmpty()) return
        saving = true
        saveError = null
        val now = System.currentTimeMillis()
        if (editingEntry != null) {
            val draft = drafts.first().toEntryDraft().let {
                it.copy(occurredAt = if (it.occurredAt > 0L) it.occurredAt else now)
            }
            scope.launch {
                try {
                    val ok = vm.updateEntry(draft)
                    if (ok) {
                        saving = false
                        onEdited("已保存修改")
                    } else {
                        saving = false
                        saveError = "保存失败，请再试一次"
                    }
                } catch (_: Exception) {
                    saving = false
                    saveError = "保存失败，请再试一次"
                }
            }
        } else {
            val payload = drafts.map { it.toEntryDraft() }.map {
                it.copy(occurredAt = if (it.occurredAt > 0L) it.occurredAt else now)
            }
            scope.launch {
                try {
                    val outcome = vm.saveDrafts(payload)
                    if (outcome.ids.isEmpty()) {
                        saving = false
                        saveError = "保存失败，请再试一次"
                    } else {
                        if (pendingPayments.isNotEmpty()) {
                            vm.removePendingPayments(pendingPayments.map { it.id }.toSet())
                        }
                        val message = buildMessage(payload)
                        val undo: suspend () -> Unit = {
                            vm.undoInserted(outcome)
                            if (pendingPayments.isNotEmpty()) vm.restorePendingPayments(pendingPayments)
                        }
                        stampText = "已记"
                        pendingAfterStamp = { onSavedBatch(message, undo) }
                    }
                } catch (_: Exception) {
                    saving = false
                    saveError = "保存失败，请再试一次"
                }
            }
        }
    }

    fun deleteEditingEntry() {
        val entry = editingEntry ?: return
        if (saving) return
        saving = true
        saveError = null
        scope.launch {
            try {
                val ok = vm.deleteEntry(entry)
                saving = false
                if (ok) onDeleted(entry) else saveError = "删除失败，请再试一次"
            } catch (_: Exception) {
                saving = false
                saveError = "删除失败，请再试一次"
            }
        }
    }

    LaunchedEffect(stampText) {
        if (stampText != null) {
            delay(520)
            pendingAfterStamp?.invoke()
        }
    }

    val tall = stage != FlowStage.CAPTURE && stage != FlowStage.TRANSCRIPT

    Box(modifier = Modifier.fillMaxSize()) {
        ModalSheet(
            onDismiss = { requestClose() },
            tall = tall,
            showHandle = true,
        ) {
            when (stage) {
                FlowStage.CAPTURE -> {
                    RecordCaptureStage(
                        vm = vm,
                        onParsed = { result, parsedSource -> enterEditorFromParsed(result, parsedSource) },
                        onManual = { switchToManual() },
                        onClose = { requestClose() },
                        startInText = captureStartText,
                        onDirtyChange = { captureDirty = it },
                    )
                }
                FlowStage.TRANSCRIPT -> {
                    TranscriptEditor(
                        original = transcription,
                        onCancel = { stage = FlowStage.EDITOR },
                        parse = { text -> vm.parseUtterance(text, source) },
                        onSuccess = { enterEditorFromParsed(it, source) },
                    )
                }
                FlowStage.EDITOR -> {
                    RecordEditorContent(
                        drafts = drafts,
                        categories = categories,
                        editingEntry = editingEntry,
                        transcription = transcription,
                        pendingReview = isPendingReview,
                        pendingSourceLabel = pendingPayments.map { it.sourceLabel }.distinct().joinToString("、"),
                        onEditTranscript = { stage = FlowStage.TRANSCRIPT },
                        isEditMode = isEditMode,
                        saving = saving,
                        saveError = saveError,
                        invalidReason = invalidReason(),
                        autoFocusAmount = (request is RecordRequest.ManualNew) && !manualFocusConsumed,
                        onAutoFocusConsumed = { manualFocusConsumed = true },
                        onClose = { requestClose() },
                        onUpdate = { uid, transform -> updateDraft(uid, transform) },
                        onDeleteDraft = { uid ->
                            if (drafts.size > 1) drafts.removeAll { it.uid == uid }
                        },
                        onPickCategory = { uid ->
                            pickerDraftUid = uid
                            stage = FlowStage.CATEGORY_PICKER
                        },
                        onPickDate = { uid ->
                            pickerDraftUid = uid
                            stage = FlowStage.DATE_PICKER
                        },
                        onAddAnother = {
                            drafts.add(blankDraft(newUid(), type = drafts.lastOrNull()?.type ?: EntryType.EXPENSE))
                        },
                        onSave = { save() },
                        onDeleteEntry = if (isEditMode) ({ deleteEditingEntry() }) else null,
                        onRequestTypeChange = { uid, newType ->
                            val current = drafts.firstOrNull { it.uid == uid } ?: return@RecordEditorContent
                            if (current.type == newType) return@RecordEditorContent
                            drafts[drafts.indexOf(current)] = current.copy(
                                type = newType,
                                categoryId = "",
                                userPickedCategory = false,
                                autoClassified = false,
                                classificationReason = "",
                                categoryNeedsReview = false,
                            )
                            if (!isEditMode && current.rawText.isNotBlank()) {
                                val sourceText = current.note.ifBlank { current.rawText }
                                scope.launch {
                                    val suggestion = vm.suggestCategory(sourceText, newType, current.source)
                                    val index = drafts.indexOfFirst { it.uid == uid }
                                    if (index >= 0) {
                                        val latest = drafts[index]
                                        if (latest.type == newType && !latest.userPickedCategory) {
                                            drafts[index] = latest.copy(
                                                categoryId = suggestion.categoryId,
                                                autoClassified = suggestion.categoryId.isNotEmpty(),
                                                classificationReason = suggestion.reason,
                                                categoryNeedsReview = suggestion.needsReview,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )
                }
                FlowStage.CATEGORY_PICKER -> {
                    val draft = drafts.firstOrNull { it.uid == pickerDraftUid }
                    if (draft == null) {
                        LaunchedEffect(Unit) { stage = FlowStage.EDITOR }
                    } else {
                        CategoryPickerStage(
                            categories = categories,
                            type = draft.type,
                            selectedId = draft.categoryId,
                            onSelect = { id ->
                                updateDraft(pickerDraftUid) {
                                    it.copy(
                                        categoryId = id,
                                        userPickedCategory = true,
                                        autoClassified = false,
                                        classificationReason = "",
                                        categoryNeedsReview = false,
                                    )
                                }
                                saveError = null
                                stage = FlowStage.EDITOR
                            },
                            onBack = {
                                saveError = null
                                stage = FlowStage.EDITOR
                            },
                            onClose = { requestClose() },
                        )
                    }
                }
                FlowStage.DATE_PICKER -> {
                    val draft = drafts.firstOrNull { it.uid == pickerDraftUid }
                    if (draft == null) {
                        LaunchedEffect(Unit) { stage = FlowStage.EDITOR }
                    } else {
                        DatePickerStage(
                            selectedDate = draft.date,
                            onSelect = { date ->
                                // Re-selecting the day the draft already falls on must not rewrite
                                // its time-of-day (which would mark it dirty and reorder the list).
                                if (date != draft.date) {
                                    updateDraft(pickerDraftUid) {
                                        it.copy(
                                            occurredAt = occurredAtForSelectedDate(date, DateTimes.today()),
                                            dateInferred = false,
                                        )
                                    }
                                }
                                saveError = null
                                stage = FlowStage.EDITOR
                            },
                            onBack = { stage = FlowStage.EDITOR },
                            onClose = { requestClose() },
                        )
                    }
                }
            }
        }

        if (stampText != null) {
            SavedStampOverlay(text = stampText.orEmpty())
        }
    }

    if (showDiscardConfirm) {
        com.yibi.ledger.ui.components.ConfirmDialog(
            title = if (isEditMode) "放弃修改？" else if (drafts.size > 1) "放弃这 ${drafts.size} 笔草稿？" else "放弃这笔草稿？",
            message = "还没有保存，离开后刚才填写的内容会丢失。",
            confirmLabel = "放弃",
            onConfirm = {
                showDiscardConfirm = false
                onCancel()
            },
            onDismiss = { showDiscardConfirm = false },
            dismissLabel = "继续填写",
            destructive = true,
        )
    }
}

@Composable
private fun SavedStampOverlay(text: String) {
    val colors = LedgerTheme.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    val glyphSize = with(density) { 28.dp.toSp() }
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val scale by animateFloatAsState(
        targetValue = if (appeared) 1f else 1.25f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "stampScale",
    )
    val alpha by animateFloatAsState(
        targetValue = if (appeared) 1f else 0f,
        animationSpec = spring(stiffness = 520f, dampingRatio = 0.8f),
        label = "stampAlpha",
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    rotationZ = -7f
                    this.alpha = alpha
                }
                .clip(RoundedCornerShape(20.dp))
                .background(colors.cinnabar)
                .border(2.dp, colors.onPrimary.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .padding(6.dp)
                .border(1.dp, colors.onPrimary.copy(alpha = 0.75f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = LedgerType.H1.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = glyphSize,
                    lineHeight = glyphSize,
                ),
                color = colors.onPrimary,
            )
        }
    }
}

@Composable
private fun RecordEditorContent(
    drafts: List<EditableDraft>,
    categories: List<Category>,
    editingEntry: LedgerEntry?,
    transcription: String,
    pendingReview: Boolean,
    pendingSourceLabel: String,
    onEditTranscript: () -> Unit,
    isEditMode: Boolean,
    saving: Boolean,
    saveError: String?,
    invalidReason: String?,
    autoFocusAmount: Boolean,
    onAutoFocusConsumed: () -> Unit = {},
    onClose: () -> Unit,
    onUpdate: (Long, (EditableDraft) -> EditableDraft) -> Unit,
    onDeleteDraft: (Long) -> Unit,
    onPickCategory: (Long) -> Unit,
    onPickDate: (Long) -> Unit,
    onAddAnother: () -> Unit,
    onSave: () -> Unit,
    onDeleteEntry: (() -> Unit)?,
    onRequestTypeChange: (Long, EntryType) -> Unit,
) {
    val colors = LedgerTheme.colors
    val today = remember { DateTimes.today() }
    val amountFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()

    LaunchedEffect(Unit) {
        if (autoFocusAmount) {
            delay(320)
            try {
                amountFocus.requestFocus()
                keyboardController?.show()
            } catch (_: Throwable) {
            }
            onAutoFocusConsumed()
        }
    }

    val title = when {
        editingEntry != null -> "编辑记录"
        pendingReview && drafts.size > 1 -> "确认这 ${drafts.size} 笔支付？"
        pendingReview -> "确认这笔支付？"
        transcription.isNotBlank() && drafts.size > 1 -> "记这 ${drafts.size} 笔？"
        transcription.isNotBlank() -> "记这一笔？"
        else -> "手动记一笔"
    }
    val subtitle = when {
        editingEntry != null -> "改好之后点保存"
        pendingReview -> {
            val rawFrom = pendingSourceLabel.ifBlank { "系统通知" }
            val from = if (rawFrom.endsWith("通知")) rawFrom else "${rawFrom}通知"
            if (drafts.any { it.categoryNeedsReview }) "来自${from}，有分类待核对，请核对后保存"
            else "来自${from}，请核对金额和分类"
        }
        drafts.any { it.categoryNeedsReview } -> "有分类待核对，点分类可以修改"
        transcription.isNotBlank() -> "请核对金额和分类"
        else -> "记下这一笔"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SheetHeader(title = title, subtitle = subtitle, onClose = onClose)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp),
        ) {
            if (transcription.isNotBlank() && editingEntry == null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = colors.sunken,
                    contentColor = colors.inkSecondary,
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "“$transcription”",
                            style = LedgerType.Body,
                            color = colors.inkSecondary,
                            modifier = Modifier.weight(1f).padding(vertical = 6.dp),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButtonAction("改原文", onClick = onEditTranscript, enabled = !saving)
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            for ((index, draft) in drafts.withIndex()) {
                DraftCard(
                    draft = draft,
                    categories = categories,
                    today = today,
                    canDelete = drafts.size > 1 && !saving,
                    focusRequester = if (index == 0) amountFocus else null,
                    enabled = !saving,
                    onAmountChange = { value ->
                        onUpdate(draft.uid) { it.copy(amountText = value) }
                    },
                    onTypeChange = { newType -> onRequestTypeChange(draft.uid, newType) },
                    onNoteChange = { value ->
                        onUpdate(draft.uid) { it.copy(note = value) }
                    },
                    onPickCategory = { onPickCategory(draft.uid) },
                    onPickDate = { onPickDate(draft.uid) },
                    onDelete = { onDeleteDraft(draft.uid) },
                )
                Spacer(Modifier.height(12.dp))
            }

            if (!isEditMode) {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButtonAction(
                        text = "＋ 再加一笔",
                        onClick = onAddAnother,
                        enabled = !saving,
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (saveError != null) {
                InlineError(text = saveError)
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(4.dp))
        }

        Hairline()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (drafts.isNotEmpty() && !isEditMode) {
                val expense = drafts.sumOf { if (it.type == EntryType.EXPENSE) it.amountCents else 0L }
                val income = drafts.sumOf { if (it.type == EntryType.INCOME) it.amountCents else 0L }
                if (drafts.size > 1 || (expense > 0 && income > 0)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = buildString {
                                append("共 ${drafts.size} 笔")
                                if (expense > 0) append(" · 支出 ${Money.format(expense)}")
                            },
                            style = LedgerType.Label,
                            color = colors.cinnabarDeep,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        if (income > 0) {
                            Text(
                                text = "收入 ${Money.format(income)}",
                                style = LedgerType.Label,
                                color = colors.pine,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
            if (invalidReason != null) {
                Text(
                    text = invalidReason,
                    style = LedgerType.Label,
                    color = colors.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            PrimaryButton(
                text = when {
                    saving -> "保存中…"
                    editingEntry != null -> "保存修改"
                    pendingReview && drafts.size > 1 -> "确认记 ${drafts.size} 笔"
                    pendingReview -> "确认记上"
                    drafts.size > 1 -> "确认记 ${drafts.size} 笔"
                    else -> "记上"
                },
                onClick = onSave,
                enabled = !saving && invalidReason == null && drafts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (onDeleteEntry != null) {
                Spacer(Modifier.height(4.dp))
                TextButtonAction(
                    text = "删除这笔账目",
                    onClick = onDeleteEntry,
                    enabled = !saving,
                    color = colors.error,
                )
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: EditableDraft,
    categories: List<Category>,
    today: LocalDate,
    canDelete: Boolean,
    focusRequester: FocusRequester?,
    enabled: Boolean,
    onAmountChange: (String) -> Unit,
    onTypeChange: (EntryType) -> Unit,
    onNoteChange: (String) -> Unit,
    onPickCategory: () -> Unit,
    onPickDate: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LedgerTheme.colors
    val category = resolveCategory(draft.categoryId, categories, draft.type)
    val isUncategorized = draft.categoryId.isEmpty()
    val amountColor = if (draft.type == EntryType.EXPENSE) colors.cinnabar else colors.pine
    val selectedContainer = if (draft.type == EntryType.EXPENSE) colors.cinnabarSoft else colors.pineSoft
    val selectedContent = if (draft.type == EntryType.EXPENSE) colors.cinnabarDeep else colors.pine
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = colors.card,
        contentColor = colors.ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rule),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LedgerSegmentedControl(
                    options = listOf(EntryType.EXPENSE to "支出", EntryType.INCOME to "收入"),
                    selected = draft.type,
                    onSelect = { if (enabled) onTypeChange(it) },
                    equalWidth = false,
                    selectedContainer = selectedContainer,
                    selectedContent = selectedContent,
                )
                Spacer(Modifier.weight(1f))
                if (canDelete) {
                    TextButtonAction(
                        text = "移除",
                        onClick = onDelete,
                        enabled = enabled,
                        color = colors.inkTertiary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "¥",
                    style = LedgerType.DisplayL.copy(fontFamily = FontFamily.Serif, fontSize = 22.sp, color = colors.inkSecondary),
                    modifier = Modifier.padding(bottom = 7.dp),
                )
                Spacer(Modifier.width(4.dp))
                BasicTextField(
                    value = draft.amountText,
                    onValueChange = { if (enabled) onAmountChange(Money.sanitizeInput(it)) },
                    modifier = Modifier
                        .weight(1f)
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                        .semantics { contentDescription = "金额" },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = LedgerType.DisplayL.copy(
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Medium,
                        color = amountColor,
                    ),
                    cursorBrush = SolidColor(amountColor),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (draft.amountText.isEmpty()) {
                                Text(
                                    text = "0.00",
                                    style = LedgerType.DisplayL.copy(fontSize = 32.sp, fontWeight = FontWeight.Medium),
                                    color = colors.inkTertiary.copy(alpha = 0.6f),
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            if (draft.amountInvalid && draft.amountText.isNotBlank()) {
                InlineError(text = "金额需大于 0，最多两位小数")
            }
            Spacer(Modifier.height(8.dp))
            Hairline(color = colors.rule)
            Spacer(Modifier.height(4.dp))

            // Category row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled, onClick = onPickCategory)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SealBadge(category = category, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = category.name,
                            style = LedgerType.H3.copy(fontWeight = FontWeight.Medium),
                            color = colors.ink,
                        )
                        if (draft.autoClassified && !draft.userPickedCategory && !isUncategorized) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (draft.categoryNeedsReview) colors.ochreSoft else colors.sunken)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = if (draft.categoryNeedsReview) "待核对" else "自动",
                                    style = LedgerType.Meta,
                                    color = if (draft.categoryNeedsReview) colors.ochre else colors.inkSecondary,
                                )
                            }
                        }
                    }
                    val helper = when {
                        draft.userPickedCategory || !draft.autoClassified -> if (isUncategorized) "没认出分类，点这里选一个" else null
                        draft.classificationReason.isNotBlank() -> draft.classificationReason
                        isUncategorized -> "没认出分类，点这里选一个"
                        else -> null
                    }
                    if (helper != null) {
                        Text(
                            text = helper,
                            style = LedgerType.Meta,
                            color = if (isUncategorized || draft.categoryNeedsReview) colors.ochre else colors.inkTertiary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(text = "更改 ›", style = LedgerType.Label, color = colors.cinnabarDeep)
            }

            // Date row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled, onClick = onPickDate)
                    .semantics(mergeDescendants = true) { contentDescription = "更改日期" }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = "日期", style = LedgerType.Label, color = colors.inkSecondary)
                Spacer(Modifier.weight(1f))
                if (draft.dateInferred) {
                    Text(text = "自动识别 · ", style = LedgerType.Meta, color = colors.ochre)
                }
                Text(
                    text = dateLabel(draft.date, today),
                    style = LedgerType.Label.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.ink,
                )
                Spacer(Modifier.width(4.dp))
                Text(text = "›", style = LedgerType.Body, color = colors.inkTertiary)
            }

            Spacer(Modifier.height(4.dp))
            LedgerTextField(
                value = draft.note,
                onValueChange = { if (enabled) onNoteChange(it.take(120)) },
                placeholder = "买了什么？备注（可选）",
                textStyle = LedgerType.Body,
                minHeight = 46.dp,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.semantics { contentDescription = "备注" },
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

private fun dateLabel(date: LocalDate, today: LocalDate): String {
    val base = if (date.year == today.year) "${date.monthValue}月${date.dayOfMonth}日" else DateTimes.fullDate(date)
    val relative = when (date) {
        today -> "今天 · "
        today.minusDays(1) -> "昨天 · "
        today.minusDays(2) -> "前天 · "
        else -> ""
    }
    return relative + base + " " + DateTimes.weekdayShort(date)
}
