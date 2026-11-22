package cx.m42.apps.morse

/**
 * The beep. One steady tone that is either heard or not: [on] and [off] are called at the edges of
 * every mark, by the player and by the finger on the key alike, so they must be immediate.
 *
 * The contract has no sound, so each platform makes its own here. An implementation that cannot get
 * a sound device stays silent rather than fail: the lamp and the chart still show the marks.
 */
internal interface ToneOutput {
    fun on()
    fun off()

    /** Give the sound device back. The next [on] takes it again. */
    fun release()
}

/** The pitch of the beep, in hertz. 700 divides 44 100 evenly, so a looped buffer has no seam. */
internal const val TONE_HZ = 700

internal const val TONE_SAMPLE_RATE = 44_100

/** A tenth of a second of the tone: a whole number of periods, so it loops without a click. */
internal const val TONE_FRAMES = TONE_SAMPLE_RATE / TONE_HZ * 70

internal const val TONE_LEVEL = 0.5

/** One sample of the looped tone, -1…1. */
internal fun toneSample(frame: Int): Double =
    kotlin.math.sin(2.0 * kotlin.math.PI * frame * TONE_HZ / TONE_SAMPLE_RATE) * TONE_LEVEL

internal expect fun platformTone(): ToneOutput
