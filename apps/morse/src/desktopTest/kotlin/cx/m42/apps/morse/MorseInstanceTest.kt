@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package cx.m42.apps.morse

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import cx.m42.superizer.testing.AppTestScope
import cx.m42.superizer.testing.runAppTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The beep, written down: when it went on and off on the test's own time. */
private class RecordedTone : ToneOutput {
    var now: () -> Long = { 0 }
    val edges = mutableListOf<Pair<Long, Boolean>>()
    var isOn = false
    var released = 0

    override fun on() {
        if (!isOn) edges += now() to true
        isOn = true
    }

    override fun off() {
        if (isOn) edges += now() to false
        isOn = false
    }

    override fun release() {
        released++
    }

    /** How long each beep lasted, and each silence between two beeps. */
    val beeps get() = edges.zipWithNext().filter { it.first.second }.map { it.second.first - it.first.first }
    val gaps get() = edges.zipWithNext().filter { !it.first.second }.map { it.second.first - it.first.first }
}

class MorseInstanceTest {

    private val tone = RecordedTone()

    private fun morseTest(
        lang: String = "en",
        restore: JsonObject? = null,
        stored: Map<String, String> = emptyMap(),
        block: AppTestScope<*>.() -> Unit,
    ) = runAppTest(
        MorseApp({ tone }, Random(3)),
        restore = restore,
        prepare = { runtime ->
            runtime.locale.langTag.value = lang
            stored.forEach { (key, value) -> runtime.storage.entries[key] = value }
            tone.now = { (runtime.scope as TestScope).testScheduler.currentTime }
        },
    ) { block() }

    private val AppTestScope<*>.morse get() = instance as MorseInstance

    /** Lets the app's own time pass: marks, gaps, the pause that ends a sign. */
    private fun AppTestScope<*>.pass(millis: Long) {
        (runtime.scope as TestScope).testScheduler.apply {
            advanceTimeBy(millis)
            runCurrent()
        }
        idle()
    }

    private fun AppTestScope<*>.settle() {
        (runtime.scope as TestScope).testScheduler.advanceUntilIdle()
        idle()
    }

    /** One press of the key, held for [millis] of the clock the app reads. */
    private fun AppTestScope<*>.press(millis: Long) {
        morse.keyDown()
        runtime.clock.advance(millis = millis)
        morse.keyUp()
    }

    private fun AppTestScope<*>.key(code: String) {
        for (mark in code) {
            press(if (mark == '-') 300 else 60)
            pass(100)
        }
    }

    // ---------------------------------------------------------------- the chart

    @Test
    fun theChartOpensInTheLanguageOfThePhone() {
        morseTest(lang = "ru") {
            assertEquals(Alphabet.Cyrillic, morse.alphabet.value)
            assertShown("morse:sign:Я")
            assertAbsent("morse:sign:Q")
        }
        morseTest(lang = "en") {
            assertEquals(Alphabet.Latin, morse.alphabet.value)
            assertShown("morse:sign:Q")
            assertEquals(listOf("morse"), runtime.analytics.screens)
        }
    }

    @Test
    fun aSignOnTheChartSoundsAndLightsItsPath() = morseTest {
        click("morse:sign:E")
        assertEquals(".", morse.lit.value)
        assertTrue(morse.signal.value)
        assertTrue(tone.isOn)
        assertEquals(1, runtime.haptics.ticks)

        settle()
        assertEquals(listOf(100L), tone.beeps)
        assertEquals("", morse.lit.value)
        assertFalse(morse.signal.value)

        // N is dash, dot: the path grows mark by mark.
        morse.sound('N')
        assertEquals("-", morse.lit.value)
        pass(300 + 100)
        assertEquals("-.", morse.lit.value)
        settle()
        assertEquals(listOf(100L, 300L, 100L), tone.beeps)
    }

    @Test
    fun theChosenAlphabetIsKept() = morseTest {
        morse.choose(Alphabet.Digits)
        idle()
        assertShown("morse:sign:5")
        assertAbsent("morse:sign:E")
        assertTrue("\"alphabet\":\"123\"" in runtime.storage.entries.getValue(MorseInstance.KEY_SETTINGS))
    }

    // ---------------------------------------------------------------- text

    @Test
    fun aTextIsSentWithTheStandardTiming() = morseTest {
        click("sections:text")
        assertShown("morse:text-empty")
        type("morse:text", "so s")
        assertAbsent("morse:text-empty")

        click("morse:send")
        assertEquals(0, morse.sendingAt.value)
        assertShown("morse:stop")
        settle()

        assertEquals(listOf(100L, 100, 100, 300, 300, 300, 100, 100, 100), tone.beeps)
        // One dot inside a sign, three between signs, seven between words.
        assertEquals(listOf(100L, 100, 300, 100, 100, 700, 100, 100), tone.gaps)
        assertNull(morse.sendingAt.value)
        assertShown("morse:send")
    }

    @Test
    fun stopStopsAndASlowerSpeedIsSlower() = morseTest {
        morse.setText("ee")
        morse.setSpeed(6)
        morse.sendText()
        pass(150)
        assertTrue(tone.isOn)
        morse.stop()
        assertFalse(tone.isOn)
        assertFalse(morse.signal.value)
        assertNull(morse.sendingAt.value)
        settle()
        assertEquals(listOf(150L), tone.beeps)

        morse.setSpeed(1000)
        assertEquals(Timing.MAX_WPM, morse.settings.value.wpm)
    }

    @Test
    fun withoutSoundTheLampStillBlinks() = morseTest {
        morse.setSound(false)
        morse.sound('E')
        assertTrue(morse.signal.value)
        assertEquals(".", morse.lit.value)
        settle()
        assertEquals(emptyList(), tone.edges)
        assertTrue("\"sound\":false" in runtime.storage.entries.getValue(MorseInstance.KEY_SETTINGS))
    }

    // ---------------------------------------------------------------- the key

    @Test
    fun theKeySpellsWhatIsTapped() = morseTest {
        click("sections:key")
        assertShown("morse:keyed-empty")

        press(60)
        assertEquals(".", morse.lit.value)
        pass(100)
        press(300)
        assertEquals(".-", morse.lit.value)
        assertEquals("", morse.keyed.value)

        pass(Timing(12).signAfter)
        assertEquals("A", morse.keyed.value)
        assertEquals("", morse.lit.value)
        node("morse:keyed").assertTextEquals("A")

        // Not long enough for a word: the next sign joins it.
        pass(300)
        key("-...")
        pass(Timing(12).wordAfter)
        assertEquals("AB ", morse.keyed.value)

        key("...--")
        pass(Timing(12).signAfter)
        key("........")
        settle()
        assertEquals("AB 3?", morse.keyed.value.trimEnd())

        click("morse:backspace")
        assertEquals("AB 3", morse.keyed.value)
        click("morse:clear")
        assertEquals("", morse.keyed.value)
    }

    @Test
    fun theSameMarksAreAnotherLetterInRussian() = morseTest(lang = "ru") {
        morse.open(Section.Key)
        key("--.-")
        settle()
        assertEquals("Щ", morse.keyed.value.trimEnd())
    }

    @Test
    fun aFingerOnTheKeyIsTheSignal() = morseTest {
        click("sections:key")
        node("morse:key").performScrollTo().performTouchInput { down(center) }
        idle()
        assertTrue(morse.signal.value)
        assertTrue(tone.isOn)

        runtime.clock.advance(millis = 400)
        node("morse:key").performTouchInput { up() }
        idle()
        assertFalse(tone.isOn)
        assertEquals("-", morse.lit.value)
        node("morse:marks").assertContentDescriptionEquals("−")
    }

    @Test
    fun leavingTheSectionDropsHalfASign() = morseTest {
        morse.open(Section.Key)
        press(60)
        morse.open(Section.Chart)
        settle()
        assertEquals("", morse.keyed.value)
        assertEquals("", morse.lit.value)
    }

    // ---------------------------------------------------------------- learning

    @Test
    fun byEarARightAnswerCountsAndTheNextSignPlays() = morseTest {
        click("sections:learn")
        val first = assertNotNull(morse.question.value)
        assertEquals(4, first.options.size)
        // Nothing beeps until asked to.
        settle()
        assertEquals(emptyList(), tone.edges)

        click("morse:listen")
        settle()
        assertEquals(first.code.length, tone.beeps.size)

        click("morse:option:${first.options.indexOf(first.sign)}")
        assertShown("morse:right")
        assertEquals(1, morse.progress.value.streak)
        assertEquals(1, morse.progress.value.score(first.sign))
        val second = assertNotNull(morse.question.value)
        assertTrue(second.sign != first.sign)
        assertTrue("\"streak\":1" in runtime.storage.entries.getValue(MorseInstance.KEY_PROGRESS))

        // The next one sounds by itself, after a moment to read the verdict.
        assertFalse(tone.isOn)
        pass(MorseInstance.BEFORE_NEXT)
        assertTrue(tone.isOn)
        settle()

        val wrong = second.options.first { it != second.sign }
        click("morse:option:${second.options.indexOf(wrong)}")
        assertShown("morse:wrong")
        assertEquals(0, morse.progress.value.streak)
        assertEquals(1, morse.progress.value.best)
    }

    @Test
    fun byHandTheKeyedSignIsTheAnswer() = morseTest {
        morse.open(Section.Learn)
        morse.setLearnMode(LearnMode.Send)
        idle()
        val first = assertNotNull(morse.question.value)
        node("morse:ask").assertTextEquals(first.sign.toString())

        key(first.code)
        settle()
        assertShown("morse:right")
        assertEquals(1, morse.progress.value.score(first.sign))

        val second = assertNotNull(morse.question.value)
        key(if (second.code == ".") "-" else ".")
        settle()
        assertShown("morse:wrong")
        assertEquals(0, morse.progress.value.streak)
        // Nothing keyed in an exercise leaks into the Key section.
        assertEquals("", morse.keyed.value)
    }

    @Test
    fun progressIsPerAlphabetAndComesBack() = morseTest(
        stored = mapOf(
            MorseInstance.KEY_PROGRESS to """{"en":{"unlocked":6,"scores":{"E":3,"T":3},"streak":2,"best":9}}""",
            MorseInstance.KEY_SETTINGS to """{"alphabet":"en","wpm":20,"sound":true}""",
        ),
    ) {
        assertEquals(20, morse.settings.value.wpm)
        assertEquals("ETIANM", morse.progress.value.known(Alphabet.Latin))
        assertEquals(9, morse.progress.value.best)
        morse.choose(Alphabet.Cyrillic)
        assertEquals(Progress(), morse.progress.value)
    }

    // ---------------------------------------------------------------- coming back

    @Test
    fun theSectionAndTheTextComeBack() = morseTest(
        restore = JsonObject(mapOf("section" to JsonPrimitive("text"), "text" to JsonPrimitive("CQ"))),
    ) {
        assertEquals(Section.Text, morse.section.value)
        assertEquals("CQ", morse.text.value)
        assertShown("morse:send")
        assertEquals("text", (morse.saveState()["section"] as JsonPrimitive).content)
    }

    @Test
    fun goingToTheBackgroundIsSilence() = morseTest {
        morse.setText("sos")
        morse.sendText()
        pass(50)
        assertTrue(tone.isOn)
        morse.onBackground()
        assertFalse(tone.isOn)
        assertEquals(1, tone.released)
        settle()
        assertEquals(1, tone.beeps.size)
    }
}
