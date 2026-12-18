package com.yibi.ledger

import android.Manifest
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yibi.ledger.ui.record.VoiceEvent
import com.yibi.ledger.ui.record.VoiceRecognizer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VoiceRecognizerDeviceTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test
    fun microphoneCaptureStartsAndStopsCleanly() {
        instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName,
            Manifest.permission.RECORD_AUDIO,
        )
        val events = LinkedBlockingQueue<VoiceEvent>()
        val recognizer = VoiceRecognizer(context) { events.add(it) }
        try {
            recognizer.start()
            var ready = false
            var terminal: VoiceEvent? = null
            val deadline = System.currentTimeMillis() + 20_000
            while (System.currentTimeMillis() < deadline) {
                val event = events.poll(200, TimeUnit.MILLISECONDS) ?: continue
                if (event is VoiceEvent.Ready) {
                    ready = true
                    recognizer.stop()
                } else if (event is VoiceEvent.Final || event is VoiceEvent.Error) {
                    terminal = event
                    break
                }
            }
            assertTrue("Expected VoiceEvent.Ready; collected=$events", ready)
            assertNotNull("Expected Final or Error after stop(); collected=$events", terminal)
            if (terminal is VoiceEvent.Error) {
                assertFalse("Should not fail with a permission error", terminal.permission)
            }
        } finally {
            recognizer.cancel()
        }
    }
}