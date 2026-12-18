package com.yibi.ledger

import com.yibi.ledger.domain.AppVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {
    @Test
    fun normalizesReleaseTags() {
        assertEquals("1.4.0", AppVersion.normalize("v1.4.0"))
        assertEquals("1.4.0", AppVersion.normalize("V1.4.0"))
        assertEquals("1.4.0", AppVersion.normalize(" 1.4.0 "))
        assertEquals("1.4.0", AppVersion.normalize("v1.4.0-beta"))
    }

    @Test
    fun comparesSemanticVersions() {
        assertTrue(AppVersion.isNewer("1.5.0", "1.4.0"))
        assertTrue(AppVersion.isNewer("1.4.1", "1.4.0"))
        assertTrue(AppVersion.isNewer("1.10.0", "1.9.9"))
        assertTrue(AppVersion.isNewer("2", "1.9.9"))
        assertFalse(AppVersion.isNewer("1.4.0", "1.4.0"))
        assertFalse(AppVersion.isNewer("1.3.9", "1.4.0"))
        assertFalse(AppVersion.isNewer("1.4", "1.4.0"))
    }
}
