package cx.m42.apps.morse

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip

internal actual fun platformTone(): ToneOutput = DesktopTone()

/** A looping clip. A machine without a sound device (a build server) gets silence. */
private class DesktopTone : ToneOutput {
    private var clip: Clip? = null
    private var failed = false

    private fun clip(): Clip? {
        clip?.let { return it }
        if (failed) return null
        clip = runCatching {
            val bytes = ByteArray(TONE_FRAMES * 2)
            for (frame in 0 until TONE_FRAMES) {
                val sample = (toneSample(frame) * Short.MAX_VALUE).toInt()
                bytes[frame * 2] = sample.toByte()
                bytes[frame * 2 + 1] = (sample shr 8).toByte()
            }
            val format = AudioFormat(TONE_SAMPLE_RATE.toFloat(), 16, 1, true, false)
            AudioSystem.getClip().apply { open(format, bytes, 0, bytes.size) }
        }.getOrNull()
        failed = clip == null
        return clip
    }

    @Synchronized
    override fun on() {
        runCatching {
            clip()?.apply {
                framePosition = 0
                loop(Clip.LOOP_CONTINUOUSLY)
            }
        }
    }

    @Synchronized
    override fun off() {
        runCatching { clip?.stop() }
    }

    @Synchronized
    override fun release() {
        val old = clip ?: return
        clip = null
        runCatching {
            old.stop()
            old.close()
        }
    }
}
