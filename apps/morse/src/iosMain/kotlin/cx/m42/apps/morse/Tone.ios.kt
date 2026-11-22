@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package cx.m42.apps.morse

import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeBufferLoops
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive

internal actual fun platformTone(): ToneOutput = IosTone()

/**
 * An engine with one player looping the tone, heard by its volume alone — the same shape as on
 * Android, for the same reason.
 *
 * The session is `Playback`, mixed with others: a Morse trainer that the ring switch silences looks
 * broken, and one that stops the person's music is rude.
 */
private class IosTone : ToneOutput {
    private var engine: AVAudioEngine? = null
    private var player: AVAudioPlayerNode? = null

    private fun player(): AVAudioPlayerNode? {
        player?.let { return it }
        return runCatching {
            val session = AVAudioSession.sharedInstance()
            session.setCategory(AVAudioSessionCategoryPlayback, AVAudioSessionCategoryOptionMixWithOthers, null)
            session.setActive(true, null)

            val format = AVAudioFormat(standardFormatWithSampleRate = TONE_SAMPLE_RATE.toDouble(), channels = 1u)
            val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = TONE_FRAMES.toUInt())
            buffer.frameLength = TONE_FRAMES.toUInt()
            val channel = buffer.floatChannelData?.get(0) ?: return null
            for (frame in 0 until TONE_FRAMES) channel[frame] = toneSample(frame).toFloat()

            val newEngine = AVAudioEngine()
            val node = AVAudioPlayerNode()
            newEngine.attachNode(node)
            newEngine.connect(node, newEngine.mainMixerNode, format)
            if (!newEngine.startAndReturnError(null)) return null
            node.volume = 0f
            node.scheduleBuffer(buffer, null, AVAudioPlayerNodeBufferLoops, null)
            node.play()
            engine = newEngine
            player = node
            node
        }.getOrNull()
    }

    override fun on() {
        player()?.volume = 1f
    }

    override fun off() {
        player?.volume = 0f
    }

    override fun release() {
        runCatching {
            player?.stop()
            engine?.stop()
        }
        player = null
        engine = null
    }
}
