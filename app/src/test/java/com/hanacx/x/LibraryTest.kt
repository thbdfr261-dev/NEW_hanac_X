package com.hanacx.x

import org.junit.Assert.*
import org.junit.Test

class LibraryTest {
    @Test fun detectsAudio() {
        assertTrue(isAudioFile("a.FLAC", null))
        assertTrue(isAudioFile("noext", "audio/mpeg"))
        assertFalse(isAudioFile("cover.jpg", "image/jpeg"))
        assertFalse(isAudioFile("list.m3u", "audio/x-mpegurl"))
    }

    @Test fun formatsTime() {
        assertEquals("0:00", formatTime(-5))
        assertEquals("1:05", formatTime(65_000))
        assertEquals("1:00:01", formatTime(3_601_000))
    }
}
