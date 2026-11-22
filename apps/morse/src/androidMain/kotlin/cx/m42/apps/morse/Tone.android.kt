package cx.m42.apps.morse

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

internal actual fun platformTone(): ToneOutput = AndroidTone()

/**
 * A static track that loops the tone for as long as the app is in use, heard by its volume alone:
 * starting and stopping a track for every dot is tens of milliseconds late and clicks, a volume
 * change is neither.
 */
private class AndroidTone : ToneOutput {
    private var track: AudioTrack? = null

    private fun track(): AudioTrack? {
        track?.let { return it }
        track = runCatching {
            val samples = ShortArray(TONE_FRAMES) { (toneSample(it) * Short.MAX_VALUE).toInt().toShort() }
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(TONE_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
                .apply {
                    write(samples, 0, samples.size)
                    setLoopPoints(0, samples.size, -1)
                    setVolume(0f)
                    play()
                }
        }.getOrNull()
        return track
    }

    @Synchronized
    override fun on() {
        runCatching { track()?.setVolume(1f) }
    }

    @Synchronized
    override fun off() {
        runCatching { track?.setVolume(0f) }
    }

    @Synchronized
    override fun release() {
        val old = track ?: return
        track = null
        runCatching {
            old.pause()
            old.release()
        }
    }
}
