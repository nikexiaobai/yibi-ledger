package com.yibi.ledger.ui.record

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.animation.ValueAnimator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.yibi.ledger.domain.Category
import com.yibi.ledger.domain.DateRange
import com.yibi.ledger.domain.DateTimes
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.EntryType
import com.yibi.ledger.domain.ParseResult
import com.yibi.ledger.domain.PeriodType
import com.yibi.ledger.domain.Periods
import com.yibi.ledger.ui.LedgerViewModel
import com.yibi.ledger.ui.components.InlineError
import com.yibi.ledger.ui.components.LedgerChip
import com.yibi.ledger.ui.components.LedgerSegmentedControl
import com.yibi.ledger.ui.components.LedgerTextField
import com.yibi.ledger.ui.components.MonthCalendar
import com.yibi.ledger.ui.components.PrimaryButton
import com.yibi.ledger.ui.components.SealBadge
import com.yibi.ledger.ui.components.SecondaryButton
import com.yibi.ledger.ui.components.SheetHeader
import com.yibi.ledger.ui.components.TextButtonAction
import com.yibi.ledger.ui.theme.LedgerTheme
import com.yibi.ledger.ui.theme.LedgerType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private enum class CaptureMode { VOICE, TEXT }

private sealed interface VoiceUiState {
    data object Idle : VoiceUiState
    data object Preparing : VoiceUiState
    data object Listening : VoiceUiState
    data object Processing : VoiceUiState
    data class Failed(val message: String) : VoiceUiState
}

private fun Context.findActivity(): android.app.Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

private fun hasRecordPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private val VOICE_EXAMPLES = listOf("午饭牛肉面 28", "昨天打车 28", "发工资 8200", "猫粮 80")
private val TEXT_EXAMPLES = listOf("午饭 28", "打车 18.5", "昨天买菜 45", "发工资 8200")

/** A cancelled or unsuccessful edit must leave every existing draft unchanged. */
@Composable
internal fun TranscriptEditor(
    original: String,
    onCancel: () -> Unit,
    parse: suspend (String) -> ParseResult,
    onSuccess: (ParseResult.Success) -> Unit,
) {
    var text by rememberSaveable(original) { mutableStateOf(original) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val colors = LedgerTheme.colors

    fun submit() {
        val input = text.trim()
        if (busy || input.isEmpty() || input == original) return
        focusManager.clearFocus()
        busy = true
        scope.launch {
            val result = parse(input)
            busy = false
            if (text.trim() != input) return@launch
            when (result) {
                is ParseResult.Failure -> error = result.message
                is ParseResult.Success -> onSuccess(result)
            }
        }
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        SheetHeader("修改原文", onClose = onCancel)
        Column(Modifier.padding(horizontal = 20.dp)) {
            LedgerTextField(
                value = text,
                onValueChange = {
                    text = it.take(maxOf(200, original.length))
                    error = null
                },
                placeholder = "例如，午饭 25，打车 18",
                singleLine = false,
                minHeight = 100.dp,
                maxLines = 6,
                textStyle = LedgerType.Body.copy(fontSize = 16.sp, lineHeight = 24.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                isError = error != null,
                modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "记账原文" },
            )
            error?.let { InlineError(it) }
            Text(
                text = "重新整理会替换当前草稿，包括手动修改的内容。确认后才会记账。",
                style = LedgerType.Label,
                color = colors.inkSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            PrimaryButton(
                text = if (busy) "正在整理…" else "重新整理",
                onClick = { submit() },
                enabled = !busy && text.isNotBlank() && text.trim() != original,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButtonAction("返回原草稿", onClick = onCancel, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun RecordCaptureStage(
    vm: LedgerViewModel,
    onParsed: (ParseResult.Success, EntrySource) -> Unit,
    onManual: () -> Unit,
    onClose: () -> Unit,
    startInText: Boolean = false,
    initialText: String = "",
    initialError: String? = null,
    onDirtyChange: (Boolean) -> Unit = {},
) {
    val colors = LedgerTheme.colors
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable {
        mutableStateOf(if (startInText) CaptureMode.TEXT else CaptureMode.VOICE)
    }
    var text by rememberSaveable { mutableStateOf(initialText) }
    var textNotice by rememberSaveable { mutableStateOf(initialError.orEmpty()) }
    var textError by remember { mutableStateOf<String?>(null) }
    var parsing by remember { mutableStateOf(false) }
    var hasAudioPermission by remember { mutableStateOf(hasRecordPermission(context)) }
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by remember { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf<VoiceUiState>(VoiceUiState.Idle) }
    var partial by remember { mutableStateOf("") }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var activeRecognizer by remember { mutableStateOf<VoiceRecognizer?>(null) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var autoStarted by remember { mutableStateOf(false) }
    var beginListening: () -> Unit = {}
    var requestStop: () -> Unit = {}

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasRequestedPermission = true
        hasAudioPermission = granted
        if (granted) {
            permissionDenied = false
            beginListening()
        } else {
            permissionDenied = true
            voiceState = VoiceUiState.Idle
            voiceError = "没有麦克风权限，可以直接打字记账"
        }
    }

    fun cancelTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    fun releaseRecognizer() {
        cancelTimer()
        try {
            activeRecognizer?.cancel()
        } catch (_: Throwable) {
        }
        activeRecognizer = null
    }

    fun startListenTimer() {
        cancelTimer()
        timerJob = scope.launch {
            delay(30_000)
            if (voiceState == VoiceUiState.Listening) {
                requestStop()
            }
        }
    }

    fun finishVoiceText(raw: String) {
        val trimmed = raw.trim()
        releaseRecognizer()
        if (trimmed.isEmpty()) {
            voiceState = VoiceUiState.Failed("没听清，再说一次")
            voiceError = "没听清，再说一次"
            return
        }
        voiceState = VoiceUiState.Processing
        scope.launch {
            when (val result = vm.parseUtterance(trimmed, EntrySource.VOICE)) {
                is ParseResult.Success -> {
                    voiceState = VoiceUiState.Idle
                    onParsed(result, EntrySource.VOICE)
                }
                is ParseResult.Failure -> {
                    voiceState = VoiceUiState.Idle
                    mode = CaptureMode.TEXT
                    text = trimmed
                    textError = result.message
                    textNotice = "已保留听到的原文，改好后再整理"
                }
            }
        }
    }

    fun startProcessingFallback() {
        cancelTimer()
        timerJob = scope.launch {
            delay(8_000)
            if (voiceState == VoiceUiState.Processing) {
                val fallback = partial.trim()
                if (fallback.isNotEmpty()) finishVoiceText(fallback)
                else {
                    releaseRecognizer()
                    voiceState = VoiceUiState.Failed("没听清，再说一次")
                    voiceError = "没听清，再说一次"
                }
            }
        }
    }

    fun handleVoiceEvent(event: VoiceEvent) {
        when (event) {
            VoiceEvent.Preparing -> {
                if (voiceState == VoiceUiState.Idle || voiceState == VoiceUiState.Preparing) {
                    voiceState = VoiceUiState.Preparing
                }
            }
            VoiceEvent.Ready -> {
                if (voiceState == VoiceUiState.Preparing) {
                    voiceState = VoiceUiState.Listening
                    startListenTimer()
                }
            }
            is VoiceEvent.Final -> {
                cancelTimer()
                val best = event.text.ifBlank { partial }
                finishVoiceText(best)
            }
            is VoiceEvent.Error -> {
                cancelTimer()
                val kept = partial.trim()
                when {
                    event.permission -> {
                        releaseRecognizer()
                        hasAudioPermission = false
                        permissionDenied = true
                        voiceState = VoiceUiState.Idle
                        voiceError = event.message
                    }
                    kept.isNotEmpty() -> {
                        releaseRecognizer()
                        mode = CaptureMode.TEXT
                        text = kept
                        textNotice = if (event.noMatch) "没听清，先把听到的放在这里，可以改了再解析" else "${event.message}，已保留听到的内容"
                        textError = null
                        voiceState = VoiceUiState.Idle
                    }
                    else -> {
                        releaseRecognizer()
                        voiceError = event.message
                        voiceState = VoiceUiState.Failed(event.message)
                    }
                }
            }
        }
    }

    beginListening = {
        releaseRecognizer()
        partial = ""
        voiceError = null
        voiceState = VoiceUiState.Preparing
        val recognizer = VoiceRecognizer(context.applicationContext) { event -> handleVoiceEvent(event) }
        activeRecognizer = recognizer
        recognizer.start()
    }

    requestStop = {
        if (voiceState == VoiceUiState.Listening) {
            cancelTimer()
            voiceState = VoiceUiState.Processing
            try {
                activeRecognizer?.stop()
            } catch (_: Throwable) {
            }
            startProcessingFallback()
        }
    }

    fun switchToText(keepPartial: Boolean = true) {
        val kept = if (keepPartial) partial.trim() else ""
        releaseRecognizer()
        voiceState = VoiceUiState.Idle
        voiceError = null
        if (kept.isNotEmpty() && text.isBlank()) {
            text = kept
            textNotice = "已保留刚才听到的内容，可以改一改再解析"
        }
        mode = CaptureMode.TEXT
    }

    fun switchToVoice() {
        mode = CaptureMode.VOICE
        voiceState = VoiceUiState.Idle
        voiceError = null
        partial = ""
        if (hasAudioPermission) beginListening()
    }

    fun requestPermissionOrStart() {
        if (hasAudioPermission) {
            beginListening()
            return
        }
        val permanentlyDenied = permissionDenied && hasRequestedPermission &&
            (activity == null || !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO))
        if (permanentlyDenied) {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            try {
                context.startActivity(intent)
            } catch (_: Throwable) {
            }
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun submitText() {
        val input = text.trim()
        if (input.isEmpty() || parsing) return
        focusManager.clearFocus()
        textError = null
        parsing = true
        scope.launch {
            when (val result = vm.parseUtterance(input)) {
                is ParseResult.Success -> {
                    parsing = false
                    onParsed(result, EntrySource.TEXT)
                }
                is ParseResult.Failure -> {
                    parsing = false
                    textError = result.message
                }
            }
        }
    }

    LaunchedEffect(text, mode) {
        onDirtyChange(text.isNotBlank())
    }

    LaunchedEffect(Unit) {
        if (!autoStarted) {
            autoStarted = true
            if (mode == CaptureMode.VOICE && hasAudioPermission) {
                beginListening()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = hasRecordPermission(context)
                    hasAudioPermission = granted
                    if (granted) {
                        permissionDenied = false
                        if (voiceError?.contains("权限") == true) voiceError = null
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (voiceState == VoiceUiState.Preparing ||
                        voiceState == VoiceUiState.Listening ||
                        voiceState == VoiceUiState.Processing
                    ) {
                        val kept = partial.trim()
                        releaseRecognizer()
                        voiceState = VoiceUiState.Idle
                        if (kept.isNotEmpty()) {
                            mode = CaptureMode.TEXT
                            text = kept
                            textNotice = "已停止聆听，可以修改后解析"
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            try {
                activeRecognizer?.cancel()
            } catch (_: Throwable) {
            }
            activeRecognizer = null
            timerJob?.cancel()
            timerJob = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        SheetHeader(
            title = "记一笔",
            subtitle = "说一句，记一笔；不用报分类",
            onClose = onClose,
        )
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            LedgerSegmentedControl(
                options = listOf(CaptureMode.VOICE to "语音", CaptureMode.TEXT to "文字"),
                selected = mode,
                onSelect = { target ->
                    if (target == mode) return@LedgerSegmentedControl
                    if (target == CaptureMode.TEXT) switchToText() else switchToVoice()
                },
                modifier = Modifier.fillMaxWidth(),
                selectedContainer = colors.cinnabar,
                selectedContent = colors.onPrimary,
            )
            Spacer(Modifier.height(16.dp))

            if (mode == CaptureMode.TEXT) {
                if (textNotice.isNotBlank()) {
                    NoticeLine(textNotice)
                    Spacer(Modifier.height(10.dp))
                }
                LedgerTextField(
                    value = text,
                    onValueChange = {
                        text = it.take(200)
                        textError = null
                    },
                    placeholder = "比如：午饭 28，打车 15\n可以一次写多笔，不用写分类",
                    singleLine = false,
                    maxLines = 5,
                    minHeight = 108.dp,
                    textStyle = LedgerType.Body.copy(fontSize = 16.sp, lineHeight = 24.sp),
                    isError = textError != null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitText() }),
                    modifier = Modifier.semantics { contentDescription = "输入记账内容" },
                )
                if (textError != null) {
                    InlineError(text = textError.orEmpty())
                }
                Spacer(Modifier.height(12.dp))
                Text(text = "试试这样说", style = LedgerType.Label, color = colors.inkTertiary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (example in TEXT_EXAMPLES) {
                        LedgerChip(
                            text = example,
                            selected = false,
                            onClick = {
                                text = if (text.isBlank()) example else "${text.trimEnd('，', ',', ' ')}，$example"
                                textError = null
                            },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                PrimaryButton(
                    text = if (parsing) "正在整理…" else "整理成账单",
                    onClick = { submitText() },
                    enabled = text.isNotBlank() && !parsing,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButtonAction(text = "直接手动填写", onClick = onManual, color = colors.inkSecondary)
                }
                Spacer(Modifier.height(12.dp))
            } else {
                VoicePanel(
                    voiceState = voiceState,
                    partial = partial,
                    voiceError = voiceError,
                    hasAudioPermission = hasAudioPermission,
                    permissionDenied = permissionDenied,
                    permanentlyDenied = permissionDenied && hasRequestedPermission &&
                        (activity == null || !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)),
                    onStart = { requestPermissionOrStart() },
                    onStop = { requestStop() },
                    onRetry = {
                        voiceError = null
                        if (hasAudioPermission) beginListening() else requestPermissionOrStart()
                    },
                    onUsePartial = { switchToText(keepPartial = true) },
                    onSwitchToText = { switchToText() },
                    onManual = {
                        releaseRecognizer()
                        voiceState = VoiceUiState.Idle
                        onManual()
                    },
                )
            }
        }
    }
}

@Composable
private fun NoticeLine(text: String, modifier: Modifier = Modifier) {
    val colors = LedgerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(colors.ochreSoft)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(colors.ochre))
        Spacer(Modifier.width(8.dp))
        Text(text = text, style = LedgerType.Label, color = colors.ochre)
    }
}

@Composable
private fun VoicePanel(
    voiceState: VoiceUiState,
    partial: String,
    voiceError: String?,
    hasAudioPermission: Boolean,
    permissionDenied: Boolean,
    permanentlyDenied: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onUsePartial: () -> Unit,
    onSwitchToText: () -> Unit,
    onManual: () -> Unit,
) {
    val colors = LedgerTheme.colors
    when (voiceState) {
        VoiceUiState.Idle -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(colors.cinnabarSoft)
                        .border(1.5.dp, colors.cinnabar.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = colors.cinnabar,
                        modifier = Modifier.size(34.dp),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "用说的，记一笔",
                    style = LedgerType.H1.copy(fontSize = 22.sp),
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "不用报分类，说买了什么、花多少钱就行。",
                    style = LedgerType.Body,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.sunken)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (example in VOICE_EXAMPLES) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(4.dp).clip(CircleShape).background(colors.cinnabar))
                            Spacer(Modifier.width(8.dp))
                            Text(text = "“$example”", style = LedgerType.Body, color = colors.inkSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "离线识别在本机完成，不用联网，也不保存录音。",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                    textAlign = TextAlign.Center,
                )
                if (voiceError != null) {
                    Spacer(Modifier.height(8.dp))
                    InlineError(text = voiceError, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(14.dp))
                PrimaryButton(
                    text = when {
                        permanentlyDenied -> "去系统设置开启麦克风"
                        voiceError != null || permissionDenied -> "重新授权麦克风"
                        else -> "开始说话"
                    },
                    onClick = onStart,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButtonAction(text = "直接打字", onClick = onSwitchToText, color = colors.inkSecondary)
                    Text(text = "·", style = LedgerType.Label, color = colors.inkTertiary)
                    TextButtonAction(text = "手动填写", onClick = onManual, color = colors.inkSecondary)
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        VoiceUiState.Preparing -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsingDot(active = true)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "离线语音 · 正在准备…",
                        style = LedgerType.Eyebrow,
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                VoiceWaveform(active = false)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "第一次使用需要先解压内置的中文语音模型，稍等几秒就好。",
                    style = LedgerType.Body,
                    color = colors.inkSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "改用文字",
                    onClick = onSwitchToText,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                TextButtonAction(text = "手动填写", onClick = onManual, color = colors.inkSecondary)
                Spacer(Modifier.height(10.dp))
            }
        }
        VoiceUiState.Listening, VoiceUiState.Processing -> {
            val listening = voiceState == VoiceUiState.Listening
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulsingDot(active = listening)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (listening) "语音记账 · 正在听…" else "正在整理…",
                        style = LedgerType.Eyebrow,
                        color = colors.inkSecondary,
                    )
                }
                Spacer(Modifier.height(14.dp))
                VoiceWaveform(active = listening)
                Spacer(Modifier.height(16.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.sunken,
                    contentColor = colors.ink,
                    tonalElevation = 0.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = partial.ifBlank { "说吧，比如“午饭牛肉面 28”" },
                            style = LedgerType.H2.copy(fontSize = 20.sp, lineHeight = 30.sp),
                            color = if (partial.isBlank()) colors.inkTertiary else colors.ink,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (listening) "说完点「说完了」；最长录 30 秒" else "稍等，正在把听到的整理成账单",
                    style = LedgerType.Meta,
                    color = colors.inkTertiary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(14.dp))
                if (listening) {
                    PrimaryButton(
                        text = "说完了",
                        onClick = onStop,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButtonAction(text = "改用键盘", onClick = onSwitchToText, color = colors.inkSecondary)
                        Text(text = "·", style = LedgerType.Label, color = colors.inkTertiary)
                        TextButtonAction(text = "手动填写", onClick = onManual, color = colors.inkSecondary)
                    }
                } else {
                    SecondaryButton(
                        text = "改用文字",
                        onClick = onSwitchToText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
        is VoiceUiState.Failed -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(colors.ochreSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = colors.ochre,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = voiceState.message,
                    style = LedgerType.H2.copy(fontSize = 19.sp),
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                )
                if (partial.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.sunken,
                        contentColor = colors.ink,
                        tonalElevation = 0.dp,
                    ) {
                        Text(
                            text = "“$partial”",
                            style = LedgerType.Body,
                            color = colors.inkSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                if (partial.isNotBlank()) {
                    PrimaryButton(
                        text = "用这段文字继续",
                        onClick = onUsePartial,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(
                        text = "再说一次",
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    PrimaryButton(
                        text = "再说一次",
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    SecondaryButton(
                        text = "改用文字",
                        onClick = onSwitchToText,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(4.dp))
                TextButtonAction(text = "手动填写", onClick = onManual, color = colors.inkSecondary)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PulsingDot(active: Boolean) {
    val colors = LedgerTheme.colors
    val animators = remember { ValueAnimator.areAnimatorsEnabled() }
    val alpha = if (active && animators) {
        val transition = rememberInfiniteTransition(label = "listeningDot")
        val value by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(760, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "dotAlpha",
        )
        value
    } else {
        1f
    }
    Box(
        modifier = Modifier
            .size(7.dp)
            .clip(CircleShape)
            .background(colors.cinnabar.copy(alpha = alpha))
    )
}

@Composable
private fun VoiceWaveform(active: Boolean, modifier: Modifier = Modifier) {
    val colors = LedgerTheme.colors
    val animators = remember { ValueAnimator.areAnimatorsEnabled() }
    if (active && animators) {
        val transition = rememberInfiniteTransition(label = "waveform")
        val durations = listOf(560, 720, 860, 660, 520)
        val bars = durations.mapIndexed { i, duration ->
            transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = duration, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bar$i",
            )
        }
        Row(
            modifier = modifier.height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            bars.forEachIndexed { index, bar ->
                val height = (12f + 38f * bar.value + if (index == 2) 6f else 0f).dp
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(height)
                        .clip(RoundedCornerShape(3.dp))
                        .background(colors.cinnabar)
                )
            }
        }
    } else {
        val heights = if (active) listOf(16, 26, 38, 24, 14) else listOf(10, 16, 22, 16, 10)
        Row(
            modifier = modifier.height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (h in heights) {
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(h.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) colors.cinnabar else colors.inkTertiary)
                )
            }
        }
    }
}

@Composable
fun CategoryPickerStage(
    categories: List<Category>,
    type: EntryType,
    selectedId: String,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LedgerTheme.colors
    val options = remember(categories, type) {
        categories.filter { it.type == type }.sortedBy { it.sortOrder } + Category.uncategorized(type)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        SheetHeader(
            title = "选择分类",
            subtitle = "这笔是${type.label}，只在现有分类里选",
            onClose = onClose,
            leading = {
                TextButtonAction(text = "返回", onClick = onBack, color = colors.inkSecondary)
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            if (categories.none { it.type == type }) {
                Text(
                    text = "还没有${type.label}分类。可以先记到「未分类」，或到设置里的分类管理添加。",
                    style = LedgerType.Body,
                    color = colors.inkSecondary,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
            }
            for (category in options) {
                val selected = category.id == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.cinnabarSoft else Color.Transparent)
                        .clickable { onSelect(category.id) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SealBadge(category = category, size = 34.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.name,
                            style = LedgerType.H3.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                            color = colors.ink,
                        )
                        if (category.id.isEmpty()) {
                            Text(
                                text = "系统保留，可随时重新归类",
                                style = LedgerType.Meta,
                                color = colors.inkTertiary,
                            )
                        }
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "已选择",
                            tint = colors.cinnabar,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "自动记账只会在现有分类里归类，不会自己新建分类。需要新分类请到设置 → 分类管理。",
                style = LedgerType.Meta,
                color = colors.inkTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DatePickerStage(
    selectedDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LedgerTheme.colors
    val today = remember { DateTimes.today() }
    val yesterday = today.minusDays(1)
    var month by remember(selectedDate) { mutableStateOf(YearMonth.from(selectedDate)) }
    Column(modifier = Modifier.fillMaxSize()) {
        SheetHeader(
            title = "选择日期",
            subtitle = "今天或过去的某一天",
            onClose = onClose,
            leading = {
                TextButtonAction(text = "返回", onClick = onBack, color = colors.inkSecondary)
            },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LedgerChip(
                    text = "今天 · ${DateTimes.monthDay(today)}",
                    selected = selectedDate == today,
                    onClick = { onSelect(today) },
                )
                LedgerChip(
                    text = "昨天 · ${DateTimes.monthDay(yesterday)}",
                    selected = selectedDate == yesterday,
                    onClick = { onSelect(yesterday) },
                )
            }
            Spacer(Modifier.height(10.dp))
            MonthCalendar(
                month = month,
                onMonthChange = { month = it },
                today = today,
                maxDate = today,
                selectedStart = selectedDate,
                onDayClick = { onSelect(it) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
