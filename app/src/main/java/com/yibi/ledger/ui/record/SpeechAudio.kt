package com.yibi.ledger.ui.record

import kotlin.math.abs
import kotlin.math.sqrt

/** Prepare a *finished* 16 kHz mono recording. Never use quiet frames to stop recording. */
internal object SpeechAudio {
    private const val FRAME = 320 // 20 ms
    private const val MARGIN = 12 * FRAME
    private const val MIN_LEVEL = 10.0 // PCM16 units, about -70 dBFS

    fun prepare(samples: ShortArray, count: Int): FloatArray {
        require(count in 0..samples.size)
        if (count < 3 * FRAME) return FloatArray(0)

        // AC RMS avoids treating a constant microphone offset as speech.
        val levels = DoubleArray((count + FRAME - 1) / FRAME) { frame ->
            val start = frame * FRAME
            val end = minOf(start + FRAME, count)
            var sum = 0.0
            var squares = 0.0
            for (i in start until end) {
                val v = samples[i].toDouble()
                sum += v
                squares += v * v
            }
            val n = end - start
            val mean = sum / n
            sqrt((squares / n - mean * mean).coerceAtLeast(0.0))
        }
        val floor = levels.sortedArray()[levels.size / 10]
        // Only trim quiet edges. Retain soft syllables in a loud room and every internal pause.
        val threshold = minOf(floor * 2.5, levels.max() / 4, 64.0).coerceAtLeast(MIN_LEVEL)
        if (levels.count { it >= threshold } < 3) return FloatArray(0)
        val first = levels.indexOfFirst { it >= threshold }
        val last = levels.indexOfLast { it >= threshold }
        val start = (first * FRAME - MARGIN).coerceAtLeast(0)
        val end = ((last + 1) * FRAME + MARGIN).coerceAtMost(count)

        var peak = 1
        for (i in start until end) peak = maxOf(peak, abs(samples[i].toInt()))
        val gain = (8192f / peak).coerceIn(1f, 12f)
        return FloatArray(end - start) { samples[start + it] * gain / 32768f }
    }
}
