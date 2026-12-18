package com.yibi.ledger.ui.record

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSenseVoiceModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlin.math.max

sealed interface VoiceEvent {
    data object Preparing : VoiceEvent
    data object Ready : VoiceEvent
    data class Final(val text: String) : VoiceEvent
    data class Error(
        val message: String,
        val noMatch: Boolean = false,
        val permission: Boolean = false,
    ) : VoiceEvent
}

/**
 * The app ships a compact offline Chinese speech model (SenseVoice int8 via sherpa-onnx), so
 * voice input only needs the microphone permission on every phone — no system recognition
 * service, no Google services, no network.
 */
object VoiceSupport {
    const val AVAILABILITY_LABEL = "离线中文语音可用（内置，无需联网）"
}

/** Cleans raw recognizer output before handing it to the ledger parser. */
object VoiceTranscript {
    private val modelTags = Regex("<\\|[^|<>]{1,32}\\|>")
    private val decimalGap = Regex("(?<=\\d)\\s*[.．]\\s*(?=\\d)")
    private val riding = Regex("(^|[，,。；]|今天|昨天|早上|晚上)其(?=共享单车|共享电单车)")
    private val cjkSpaces = Regex("(?<=[\\u3400-\\u9fff])\\s+(?=[\\u3400-\\u9fff])")
    private val cjkDigitBefore = Regex("(?<=[\\u3400-\\u9fff])\\s+(?=[0-9¥])")
    private val cjkDigitAfter = Regex("(?<=[0-9%¥])\\s+(?=[\\u3400-\\u9fff])")
    private val spaces = Regex("\\s+")

    fun normalize(raw: String): String {
        var s = modelTags.replace(raw, "").replace('\u00A0', ' ').replace("\uFEFF", "").trim()
        s = decimalGap.replace(s, ".")
        s = cjkSpaces.replace(s, "")
        s = cjkDigitBefore.replace(s, "")
        s = cjkDigitAfter.replace(s, "")
        s = spaces.replace(s, " ")
        s = riding.replace(s.trim()) { it.groupValues[1] + "骑" }
        // SenseVoice can emit only punctuation for silence or pure noise; treat that as empty.
        if (s.none { it.isLetterOrDigit() }) return ""
        return s
    }
}

internal class OfflineModelException(message: String) : IOException(message)

object OfflineSpeechEngine {
    private const val MODEL_ASSET = "offline_asr/sensevoice-zh.zip"
    private const val MODEL_VERSION = "sensevoice-int8-2024-07-17-itn-v1"
    private const val MODEL_FILE_NAME = "model.int8.onnx"
    private const val TOKENS_FILE_NAME = "tokens.txt"
    private const val EXPECTED_MODEL_BYTES = 239_233_841L
    private const val EXPECTED_TOKENS_BYTES = 315894L
    private const val SAMPLE_RATE = 16_000

    private val loadMutex = Mutex()
    private val decodeMutex = Mutex()

    @Volatile
    private var recognizer: OfflineRecognizer? = null

    /** Loads (and on first run extracts) the bundled model. Safe to call from any coroutine. */
    suspend fun getRecognizer(context: Context): OfflineRecognizer {
        recognizer?.let { return it }
        return loadMutex.withLock {
            recognizer?.let { return@withLock it }
            val app = context.applicationContext
            val created = withContext(Dispatchers.IO + NonCancellable) {
                val dir = ensureModelDir(app)
                val config = OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        senseVoice = OfflineSenseVoiceModelConfig(
                            model = File(dir, MODEL_FILE_NAME).absolutePath,
                            language = "zh",
                            useInverseTextNormalization = true,
                        ),
                        tokens = File(dir, TOKENS_FILE_NAME).absolutePath,
                        numThreads = 2,
                        debug = false,
                        provider = "cpu",
                    ),
                    decodingMethod = "greedy_search",
                )
                // A null AssetManager makes sherpa-onnx load model paths from the filesystem; the
                // non-null overload treats every path as an asset-relative path instead.
                val instance = OfflineRecognizer(null, config)
                recognizer = instance
                instance
            }
            created
        }
    }

    /** Runs offline SenseVoice decoding for captured 16 kHz mono PCM samples. */
    suspend fun transcribe(context: Context, samples: ShortArray, count: Int): String {
        val floats = withContext(Dispatchers.Default) { SpeechAudio.prepare(samples, count) }
        if (floats.isEmpty()) return ""
        val engine = getRecognizer(context)
        return decodeMutex.withLock {
            withContext(Dispatchers.Default) {
                val stream = engine.createStream()
                try {
                    stream.acceptWaveform(floats, SAMPLE_RATE)
                    engine.decode(stream)
                    engine.getResult(stream).text.orEmpty()
                } finally {
                    stream.release()
                }
            }
        }
    }

    /** Exposed for instrumentation tests: model directory location/readiness. */
    internal fun ensureModelDir(context: Context): File {
        val dir = File(File(context.applicationContext.filesDir, "offline_asr"), MODEL_VERSION)
        if (isReady(dir)) return dir
        synchronized(this) {
            if (isReady(dir)) return dir
            if (dir.exists()) dir.deleteRecursively()
            val parent = dir.parentFile ?: throw OfflineModelException("离线语音目录不可用")
            if (!parent.exists() && !parent.mkdirs()) {
                throw OfflineModelException("无法创建离线语音目录，请检查存储空间")
            }
            val needed = EXPECTED_MODEL_BYTES + EXPECTED_TOKENS_BYTES + 32L * 1024 * 1024
            val usable = parent.usableSpace
            if (usable in 1 until needed) {
                throw OfflineModelException("手机存储空间不足，无法解压离线语音模型")
            }
            if (!dir.mkdirs() && !dir.exists()) {
                throw OfflineModelException("无法创建离线语音目录，请检查存储空间")
            }
            try {
                extractModel(context.applicationContext, dir)
                val model = File(dir, MODEL_FILE_NAME)
                val tokens = File(dir, TOKENS_FILE_NAME)
                if (model.length() != EXPECTED_MODEL_BYTES || tokens.length() != EXPECTED_TOKENS_BYTES) {
                    throw OfflineModelException("离线语音模型不完整，请重新安装应用")
                }
                File(dir, ".ready").writeText(MODEL_VERSION)
                return dir
            } catch (e: OfflineModelException) {
                dir.deleteRecursively()
                throw e
            } catch (e: IOException) {
                dir.deleteRecursively()
                val text = e.message.orEmpty()
                if (text.contains("ENOSPC", ignoreCase = true) || text.contains("space", ignoreCase = true)) {
                    throw OfflineModelException("手机存储空间不足，无法解压离线语音模型")
                }
                throw OfflineModelException("离线语音模型准备失败，请再试一次")
            } catch (e: Throwable) {
                dir.deleteRecursively()
                throw OfflineModelException("离线语音模型准备失败，请再试一次")
            }
        }
    }

    private fun isReady(dir: File): Boolean {
        return try {
            val marker = File(dir, ".ready")
            val model = File(dir, MODEL_FILE_NAME)
            val tokens = File(dir, TOKENS_FILE_NAME)
            marker.isFile && marker.readText().trim() == MODEL_VERSION &&
                model.isFile && model.length() == EXPECTED_MODEL_BYTES &&
                tokens.isFile && tokens.length() == EXPECTED_TOKENS_BYTES
        } catch (_: Throwable) {
            false
        }
    }

    private fun extractModel(context: Context, dir: File) {
        val canonicalDir = dir.canonicalPath + File.separator
        var foundModel = false
        var foundTokens = false
        context.assets.open(MODEL_ASSET).use { raw ->
            ZipInputStream(BufferedInputStream(raw, 128 * 1024)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val name = entry.name.substringAfterLast('/')
                        if (name == MODEL_FILE_NAME || name == TOKENS_FILE_NAME) {
                            val target = File(dir, name)
                            if (!target.canonicalPath.startsWith(canonicalDir)) {
                                throw OfflineModelException("离线语音模型文件异常")
                            }
                            FileOutputStream(target).use { out ->
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read < 0) break
                                    if (read > 0) out.write(buffer, 0, read)
                                }
                                out.flush()
                            }
                            if (name == MODEL_FILE_NAME) foundModel = true else foundTokens = true
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        if (!foundModel || !foundTokens) {
            throw OfflineModelException("离线语音模型资源缺失，请重新安装应用")
        }
    }
}

internal class AudioCaptureThread(
    private val onStarted: () -> Unit,
    private val onCompleted: (ShortArray, Int) -> Unit,
    private val onFailed: (Throwable) -> Unit,
) : Thread("yibi-voice-capture") {
    @Volatile
    private var stopRequested = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var recorder: AudioRecord? = null

    fun requestStop() {
        stopRequested = true
    }

    fun cancelCapture() {
        cancelled = true
        stopRequested = true
        try {
            recorder?.stop()
        } catch (_: Throwable) {
        }
        interrupt()
    }

    override fun run() {
        var record: AudioRecord? = null
        try {
            record = createRecorder()
            recorder = record
            if (cancelled) return
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                throw IOException("无法开始录音")
            }
            onStarted()

            val buffer = ShortArray(MAX_SAMPLES)
            val chunk = ShortArray(CHUNK_SAMPLES)
            var total = 0

            // Recording ends ONLY when the user taps “说完了” (stopRequested) or the 30s safety
            // cap is reached. There is deliberately no silence-based auto-stop: pauses while
            // thinking mid-utterance must not cut the user off.
            while (!cancelled) {
                if (stopRequested) break
                val read = record.read(chunk, 0, chunk.size)
                if (read < 0) throw IOException("读取录音失败")
                if (read == 0) continue
                val take = minOf(read, MAX_SAMPLES - total)
                if (take > 0) {
                    System.arraycopy(chunk, 0, buffer, total, take)
                    total += take
                }
                if (total >= MAX_SAMPLES) break
            }
            if (!cancelled) {
                onCompleted(buffer.copyOf(total), total)
            }
        } catch (t: Throwable) {
            if (!cancelled) onFailed(t)
        } finally {
            try {
                record?.stop()
            } catch (_: Throwable) {
            }
            try {
                record?.release()
            } catch (_: Throwable) {
            }
            recorder = null
        }
    }

    private fun createRecorder(): AudioRecord {
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer <= 0) throw IOException("麦克风不支持录音")
        val bufferBytes = max(minBuffer * 2, CHUNK_SAMPLES * 2 * 4)
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        var lastError: Throwable? = null
        for (source in sources) {
            try {
                val candidate = AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
                if (candidate.state == AudioRecord.STATE_INITIALIZED) return candidate
                candidate.release()
            } catch (denied: SecurityException) {
                // Permission can change between the main-thread check and opening the mic.
                // Let onFailed report the denial instead of retrying another audio source.
                throw denied
            } catch (t: Exception) {
                lastError = t
            }
        }
        throw lastError ?: IOException("麦克风初始化失败")
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        private const val CHUNK_SAMPLES = 1600
        private const val MAX_SAMPLES = SAMPLE_RATE * 30
    }
}

/**
 * Records one short utterance from the microphone and transcribes it fully offline with the
 * bundled model. Recording lives only in memory for the duration of the request; nothing is
 * written to disk or uploaded.
 */
class VoiceRecognizer(
    context: Context,
    private val onEvent: (VoiceEvent) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var session = 0
    private var active = false
    private var scope: CoroutineScope? = null
    private var worker: AudioCaptureThread? = null

    fun start() {
        cancelInternal()
        val token = ++session
        active = true
        val runScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = runScope
        onEvent(VoiceEvent.Preparing)
        runScope.launch {
            try {
                OfflineSpeechEngine.getRecognizer(appContext)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                if (token == session) {
                    active = false
                    onEvent(VoiceEvent.Error(modelErrorMessage(t)))
                }
                return@launch
            }
            if (token != session || !active) return@launch
            if (!hasRecordPermission()) {
                active = false
                onEvent(VoiceEvent.Error("没有麦克风权限，请先允许使用麦克风", permission = true))
                return@launch
            }
            val capture = AudioCaptureThread(
                onStarted = {
                    mainHandler.post {
                        if (token == session && active) {
                            onEvent(VoiceEvent.Ready)
                        }
                    }
                },
                onCompleted = { samples, count ->
                    mainHandler.post {
                        if (token != session || !active) return@post
                        active = false
                        worker = null
                        if (count <= 0) {
                            onEvent(VoiceEvent.Error(NO_MATCH_MESSAGE, noMatch = true))
                        } else {
                            val decodeScope = scope
                            if (decodeScope != null) {
                                decodeScope.launch {
                                    val text = try {
                                        OfflineSpeechEngine.transcribe(appContext, samples, count)
                                    } catch (c: CancellationException) {
                                        throw c
                                    } catch (_: Throwable) {
                                        if (token == session) {
                                            onEvent(VoiceEvent.Error("语音识别没有成功，请再试一次"))
                                        }
                                        return@launch
                                    }
                                    if (token != session) return@launch
                                    val cleaned = VoiceTranscript.normalize(text)
                                    if (cleaned.isBlank()) {
                                        onEvent(VoiceEvent.Error(NO_MATCH_MESSAGE, noMatch = true))
                                    } else {
                                        onEvent(VoiceEvent.Final(cleaned))
                                    }
                                }
                            }
                        }
                    }
                },
                onFailed = { error ->
                    mainHandler.post {
                        if (token != session) return@post
                        active = false
                        worker = null
                        if (error is SecurityException) {
                            onEvent(VoiceEvent.Error("没有麦克风权限，请先允许使用麦克风", permission = true))
                        } else {
                            onEvent(VoiceEvent.Error(captureErrorMessage(error)))
                        }
                    }
                },
            )
            worker = capture
            capture.start()
        }
    }

    /** Called when the user taps “说完了”: finish decoding the audio captured so far. */
    fun stop() {
        if (!active) return
        worker?.requestStop()
    }

    /** Discards the current session and releases the microphone immediately. */
    fun cancel() {
        cancelInternal()
    }

    private fun cancelInternal() {
        session++
        active = false
        scope?.cancel()
        scope = null
        worker?.cancelCapture()
        worker = null
    }

    private fun hasRecordPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun modelErrorMessage(error: Throwable): String = when (error) {
        is OfflineModelException -> error.message ?: "离线语音模型准备失败，请再试一次"
        is OutOfMemoryError -> "手机内存不足，可以关掉一些应用后再试"
        is UnsatisfiedLinkError, is NoClassDefFoundError -> "这台手机暂时无法使用离线语音，请改用文字记账"
        else -> "离线语音准备失败，请再试一次，或改用文字记账"
    }

    private fun captureErrorMessage(error: Throwable): String = when (error) {
        is SecurityException -> "没有麦克风权限，请先允许使用麦克风"
        is IllegalStateException, is IllegalArgumentException -> "麦克风暂时不可用，请关掉其他录音应用后再试"
        else -> "录音没有成功，请再试一次"
    }

    companion object {
        private const val NO_MATCH_MESSAGE = "没听清，再说一次"
    }
}
