package cx.m42.apps.morse

internal actual fun platformTone(): ToneOutput = WebTone()

// An oscillator that never stops, behind a gain that is 0 or 1. The few milliseconds of ramp are
// what keeps the edges of a mark from clicking.
private fun createTone(hz: Int): JsAny? = js(
    """(() => {
        try {
            const Ctx = window.AudioContext || window.webkitAudioContext;
            const ctx = new Ctx();
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.value = hz;
            gain.gain.value = 0;
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start();
            return { ctx: ctx, osc: osc, gain: gain };
        } catch (e) {
            return null;
        }
    })()""",
)

private fun setLevel(tone: JsAny, level: Double): Unit = js(
    """{
        try {
            if (tone.ctx.state === 'suspended') tone.ctx.resume();
            tone.gain.gain.cancelScheduledValues(tone.ctx.currentTime);
            tone.gain.gain.setTargetAtTime(level, tone.ctx.currentTime, 0.003);
        } catch (e) {}
    }""",
)

private fun closeTone(tone: JsAny): Unit = js(
    """{
        try {
            tone.osc.stop();
            tone.ctx.close();
        } catch (e) {}
    }""",
)

/**
 * Web Audio. A browser lets a page make a sound only after the person has pressed something, which
 * here is always true: the first beep follows a press on a sign, on "Send" or on the key.
 */
private class WebTone : ToneOutput {
    private var tone: JsAny? = null

    override fun on() {
        val current = tone ?: createTone(TONE_HZ).also { tone = it } ?: return
        setLevel(current, TONE_LEVEL)
    }

    override fun off() {
        tone?.let { setLevel(it, 0.0) }
    }

    override fun release() {
        tone?.let(::closeTone)
        tone = null
    }
}
