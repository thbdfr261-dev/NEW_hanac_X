package com.hanacx.x

import android.content.ComponentName
import android.net.Uri
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/** Real service on an emulator: a track must start and KEEP playing (the old app stopped a split second after Play). */
@RunWith(AndroidJUnit4::class)
class PlaybackTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    private fun silentWav(seconds: Int): File {
        val rate = 8000
        val data = rate * 2 * seconds
        val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVEfmt ".toByteArray())
        b.putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(data)
        return File(context.cacheDir, "test.wav").apply { writeBytes(b.array()) }
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    @Test fun playsKeepsPlayingAndPauses() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val controller = onMain { MediaController.Builder(context, token).buildAsync() }.get(15, TimeUnit.SECONDS)
        try {
            val track = Track(Uri.fromFile(silentWav(20)).toString(), "test", "test")
            onMain { controller.setMediaItem(track.toMediaItem()); controller.prepare(); controller.play() }
            Thread.sleep(5000)
            onMain {
                assertNull(controller.playerError)
                assertTrue("still playing after 5 s", controller.isPlaying)
                assertTrue("position advanced: ${controller.currentPosition}", controller.currentPosition > 2500)
                controller.pause()
            }
            Thread.sleep(1000)
            onMain { assertFalse(controller.isPlaying) }
        } finally {
            onMain { controller.release() }
        }
    }
}
