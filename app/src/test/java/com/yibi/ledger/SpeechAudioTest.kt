package com.yibi.ledger

import com.yibi.ledger.ui.record.SpeechAudio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SpeechAudioTest {
    private val second = 16_000

    @Test
    fun rejectsSilenceOffsetAndAnIsolatedClick() {
        val silent = ShortArray(second)
        assertTrue(SpeechAudio.prepare(silent, 0).isEmpty())
        assertTrue(SpeechAudio.prepare(silent, silent.size).isEmpty())
        silent.fill(100)
        silent[100] = Short.MAX_VALUE
        assertTrue(SpeechAudio.prepare(silent, silent.size).isEmpty())
    }

    @Test
    fun trimsOnlyQuietEdgesAndPreservesTheMiddlePause() {
        val samples = ShortArray(6 * second)
        for (start in listOf(second, 4 * second)) {
            for (i in start until start + second / 2) samples[i] = if (i % 2 == 0) 100 else -100
        }
        // Stale microphone buffer content beyond count must not affect trimming or gain.
        samples[5 * second] = Short.MIN_VALUE
        val audio = SpeechAudio.prepare(samples, 5 * second)
        val first = audio.indexOfFirst { it != 0f }
        val last = audio.indexOfLast { it != 0f }
        assertTrue(first in 1 until second)
        assertTrue(audio.size - last in 2 until second / 2)
        assertEquals(3 * second + second / 2, last - first + 1)
        assertTrue(audio[first] > 100f / 32768)
        assertTrue(audio.all { abs(it) <= 1f })
    }

    @Test
    fun loudSamplesAndPartialFramesArePreserved() {
        val samples = ShortArray(1601) { if (it % 2 == 0) Short.MIN_VALUE else Short.MAX_VALUE }
        val audio = SpeechAudio.prepare(samples, samples.size)
        assertEquals(samples.size, audio.size)
        assertEquals(-1f, audio.last(), 0f)
        assertEquals(32767f / 32768, audio[1], 0f)
    }
}
