package com.yibi.ledger

import android.content.res.AssetManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yibi.ledger.domain.DefaultCategories
import com.yibi.ledger.domain.EntrySource
import com.yibi.ledger.domain.LedgerParser
import com.yibi.ledger.domain.ParseContext
import com.yibi.ledger.domain.ParseResult
import com.yibi.ledger.ui.record.OfflineSpeechEngine
import com.yibi.ledger.ui.record.VoiceTranscript
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class OfflineSpeechEngineTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testAssets get() = InstrumentationRegistry.getInstrumentation().context.assets

    private data class Pcm(val samples: ShortArray, val sampleRate: Int)

    private fun readWav(assets: AssetManager, name: String): Pcm {
        val bytes = assets.open(name).use { it.readBytes() }
        var pos = 12 // skip RIFF header
        var sampleRate = 16000
        var channels = 1
        var bits = 16
        var dataOffset = -1
        var dataSize = 0
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = (bytes[pos + 4].toInt() and 0xFF) or
                ((bytes[pos + 5].toInt() and 0xFF) shl 8) or
                ((bytes[pos + 6].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 7].toInt() and 0xFF) shl 24)
            val body = pos + 8
            if (id == "fmt ") {
                channels = (bytes[body + 2].toInt() and 0xFF) or ((bytes[body + 3].toInt() and 0xFF) shl 8)
                sampleRate = (bytes[body + 4].toInt() and 0xFF) or
                    ((bytes[body + 5].toInt() and 0xFF) shl 8) or
                    ((bytes[body + 6].toInt() and 0xFF) shl 16) or
                    ((bytes[body + 7].toInt() and 0xFF) shl 24)
                bits = (bytes[body + 14].toInt() and 0xFF) or ((bytes[body + 15].toInt() and 0xFF) shl 8)
            } else if (id == "data") {
                dataOffset = body
                dataSize = size.coerceAtMost(bytes.size - body)
                break
            }
            pos = body + size + (size and 1)
        }
        require(dataOffset >= 0 && channels == 1 && bits == 16) { "Unsupported WAV" }
        val count = dataSize / 2
        val samples = ShortArray(count)
        for (i in 0 until count) {
            val lo = bytes[dataOffset + i * 2].toInt() and 0xFF
            val hi = bytes[dataOffset + i * 2 + 1].toInt()
            samples[i] = ((hi shl 8) or lo).toShort()
        }
        return Pcm(samples, sampleRate)
    }

    private fun transcribe(asset: String): String = runBlocking {
        val pcm = readWav(testAssets, "voice/$asset")
        assertEquals(16000, pcm.sampleRate)
        OfflineSpeechEngine.transcribe(context, pcm.samples, pcm.samples.size)
    }

    private fun parse(text: String): ParseResult {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = LocalDate.of(2026, 12, 15).atTime(10, 30).atZone(zone).toInstant().toEpochMilli()
        return LedgerParser.parse(
            text,
            ParseContext(categories = DefaultCategories.DEFAULT_CATEGORIES, now = now, zone = zone),
            EntrySource.VOICE,
        )
    }

    @Test
    fun quietRecordingWithLongPausesAtBothEndsStillParses() = runBlocking {
        val (samples, rate) = readWav(testAssets, "voice/lunch.wav")
        val quiet = ShortArray(samples.size + rate * 10)
        for (i in samples.indices) quiet[rate * 4 + i] = (samples[i] / 12).toShort()
        val text = VoiceTranscript.normalize(OfflineSpeechEngine.transcribe(context, quiet, quiet.size))
        val draft = (parse(text) as ParseResult.Success).drafts.single()
        assertEquals(text, 2500L, draft.amountCents)
        assertEquals(text, DefaultCategories.EXPENSE_FOOD, draft.categoryId)
        assertEquals("", OfflineSpeechEngine.transcribe(context, ShortArray(rate), rate))
    }

    @Test
    fun bundledModelTranscribesRecordedAudioOnDevice() {
        val lunch = VoiceTranscript.normalize(transcribe("lunch.wav"))
        assertTrue("lunch transcript was <$lunch>", lunch.contains("午饭") && lunch.contains("25"))
        val lunchResult = parse(lunch) as ParseResult.Success
        assertEquals(2500L, lunchResult.drafts.single().amountCents)
        assertEquals(DefaultCategories.EXPENSE_FOOD, lunchResult.drafts.single().categoryId)

        val taxi = VoiceTranscript.normalize(transcribe("taxi.wav"))
        assertTrue("taxi transcript was <$taxi>", taxi.contains("18.5") || taxi.contains("十八块五"))
        val taxiResult = parse(taxi) as ParseResult.Success
        assertEquals(1850L, taxiResult.drafts.single().amountCents)
        assertEquals(DefaultCategories.EXPENSE_TRANSPORT, taxiResult.drafts.single().categoryId)

        val salary = VoiceTranscript.normalize(transcribe("salary.wav"))
        assertTrue("salary transcript was <$salary>", salary.contains("8200") || salary.contains("八千二"))
        val salaryResult = parse(salary) as ParseResult.Success
        assertEquals(820000L, salaryResult.drafts.single().amountCents)
        assertEquals(DefaultCategories.INCOME_SALARY, salaryResult.drafts.single().categoryId)
    }
}
