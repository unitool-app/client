package cx.m42.apps.morse

import androidx.compose.runtime.Composable
import cx.m42.superizer.app.AppInstance
import cx.m42.superizer.runtime.InstanceRuntime
import cx.m42.superizer.runtime.getJson
import cx.m42.superizer.runtime.setJson
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The four things the app does; the tabs at its top. */
internal enum class Section(val id: String) {
    Chart("chart"),
    Text("text"),
    Key("key"),
    Learn("learn"),
    ;

    companion object {
        fun byId(id: String?): Section = entries.firstOrNull { it.id == id } ?: Chart
    }
}

/** The two exercises: hear a sign and name it, or see a sign and key it. */
internal enum class LearnMode(val id: String) {
    Listen("listen"),
    Send("send"),
    ;

    companion object {
        fun byId(id: String?): LearnMode = entries.firstOrNull { it.id == id } ?: Listen
    }
}

/** What stays between visits. [alphabet] is null until chosen: then the language decides. */
@Serializable
internal data class Settings(
    val alphabet: String? = null,
    val wpm: Int = Timing.DEFAULT_WPM,
    val sound: Boolean = true,
)

/** The sign being asked, and what "by ear" offers to choose from. */
internal data class Question(val sign: Char, val code: String, val options: List<Char>)

/** How the last answer went: what the sign was, and what was given for it. */
internal data class Verdict(val sign: Char, val code: String, val correct: Boolean, val given: String)

/**
 * One run of the app: what is being sent, what the hand has keyed, and the exercise in progress.
 *
 * Everything that takes time — a mark, a gap, the pause that ends a sign — is a `delay` in
 * `runtime.scope`, and the screen only draws the flows below. So the same code beeps on a phone and
 * runs on virtual time in a test.
 */
internal class MorseInstance(
    private val runtime: InstanceRuntime,
    private val tone: ToneOutput,
    private val random: Random,
) : AppInstance() {

    private val _section = MutableStateFlow(Section.Chart)
    val section: StateFlow<Section> get() = _section.asStateFlow()

    private val _settings = MutableStateFlow(Settings())
    val settings: StateFlow<Settings> get() = _settings.asStateFlow()

    private val _alphabet = MutableStateFlow(Alphabet.Latin)
    val alphabet: StateFlow<Alphabet> get() = _alphabet.asStateFlow()

    /** True while a mark sounds: the lamp. */
    private val _signal = MutableStateFlow(false)
    val signal: StateFlow<Boolean> get() = _signal.asStateFlow()

    /** The marks of the sign in the air, sent or keyed: the path lit on the chart. */
    private val _lit = MutableStateFlow("")
    val lit: StateFlow<String> get() = _lit.asStateFlow()

    private val _text = MutableStateFlow("")
    val text: StateFlow<String> get() = _text.asStateFlow()

    private val _tokens = MutableStateFlow<List<Token>>(emptyList())
    val tokens: StateFlow<List<Token>> get() = _tokens.asStateFlow()

    /** Which of [tokens] is being sent; null when nothing is. */
    private val _sendingAt = MutableStateFlow<Int?>(null)
    val sendingAt: StateFlow<Int?> get() = _sendingAt.asStateFlow()

    /** What the key has spelt so far. */
    private val _keyed = MutableStateFlow("")
    val keyed: StateFlow<String> get() = _keyed.asStateFlow()

    private val _learnMode = MutableStateFlow(LearnMode.Listen)
    val learnMode: StateFlow<LearnMode> get() = _learnMode.asStateFlow()

    private val _question = MutableStateFlow<Question?>(null)
    val question: StateFlow<Question?> get() = _question.asStateFlow()

    private val _verdict = MutableStateFlow<Verdict?>(null)
    val verdict: StateFlow<Verdict?> get() = _verdict.asStateFlow()

    private val _progress = MutableStateFlow<Map<String, Progress>>(emptyMap())

    /** Progress in the alphabet chosen now. */
    private val _current = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> get() = _current.asStateFlow()

    private val timing get() = Timing(_settings.value.wpm)

    private var sending: Job? = null
    private var pause: Job? = null
    private var pressedAt: Long? = null
    private val writing = Mutex()

    override suspend fun onLaunch() {
        val stored = runtime.storage.getJson<Settings>(KEY_SETTINGS) ?: Settings()
        _settings.value = stored.copy(wpm = stored.wpm.coerceIn(Timing.MIN_WPM, Timing.MAX_WPM))
        _alphabet.value = when {
            stored.alphabet != null -> Alphabet.byId(stored.alphabet)
            runtime.locale.langTag.value.startsWith("ru", ignoreCase = true) -> Alphabet.Cyrillic
            else -> Alphabet.Latin
        }
        _progress.value = runtime.storage.getJson<Map<String, Progress>>(KEY_PROGRESS).orEmpty()
        _current.value = progressOf(_alphabet.value)
        if (_section.value == Section.Learn) ask(play = false)
        runtime.analytics.screen(MorseApp.ID)
    }

    override fun saveState(): JsonObject = buildJsonObject {
        put("section", JsonPrimitive(_section.value.id))
        put("mode", JsonPrimitive(_learnMode.value.id))
        if (_text.value.isNotEmpty()) put("text", JsonPrimitive(_text.value))
    }

    override fun restore(state: JsonObject) {
        fun string(key: String) = runCatching { state[key]?.jsonPrimitive?.content }.getOrNull()
        _learnMode.value = LearnMode.byId(string("mode"))
        setText(string("text").orEmpty())
        open(Section.byId(string("section")))
    }

    override fun onBackground() = quiet(release = true)

    override fun onClose() = quiet(release = true)

    override fun dispose() = quiet(release = true)

    // ---------------------------------------------------------------- where and how

    fun open(section: Section) {
        quiet()
        _section.value = section
        _verdict.value = null
        if (section == Section.Learn) ask(play = false)
    }

    fun choose(alphabet: Alphabet) {
        if (alphabet == _alphabet.value) return
        quiet()
        _alphabet.value = alphabet
        _current.value = progressOf(alphabet)
        _verdict.value = null
        changeSettings { it.copy(alphabet = alphabet.id) }
        if (_section.value == Section.Learn) ask(play = false)
    }

    fun setSpeed(wpm: Int) = changeSettings { it.copy(wpm = wpm.coerceIn(Timing.MIN_WPM, Timing.MAX_WPM)) }

    fun setSound(on: Boolean) {
        if (!on) tone.off()
        changeSettings { it.copy(sound = on) }
    }

    private fun changeSettings(transform: (Settings) -> Settings) {
        _settings.value = transform(_settings.value)
        runtime.scope.launch { writing.withLock { runtime.storage.setJson(KEY_SETTINGS, _settings.value) } }
    }

    // ---------------------------------------------------------------- sending

    /** One sign, from the chart. */
    fun sound(sign: Char) {
        val code = codeOf(sign) ?: return
        send(listOf(Token.Sign(sign, code)), track = false)
    }

    fun setText(text: String) {
        if (_sendingAt.value != null) quiet()
        _text.value = text.take(MAX_TEXT)
        _tokens.value = encode(_text.value)
    }

    fun sendText() {
        if (_tokens.value.isNotEmpty()) send(_tokens.value, track = true)
    }

    /** Stop whatever is being sent and let go of the key. */
    fun stop() = quiet()

    /**
     * Plays [tokens] mark by mark. With [track] the place in the text is published as it goes. A new
     * send replaces the one before it.
     */
    private fun send(tokens: List<Token>, track: Boolean, after: Long = 0) {
        quiet()
        val timing = timing
        sending = runtime.scope.launch {
            delay(after)
            for ((index, token) in tokens.withIndex()) {
                if (track) _sendingAt.value = index
                when (token) {
                    // The three dots after the sign before it have passed already.
                    Token.Gap -> delay(timing.betweenWords - timing.betweenSigns)
                    is Token.Sign -> {
                        for ((at, mark) in token.code.withIndex()) {
                            _lit.value = token.code.take(at + 1)
                            beep(true)
                            delay(if (mark == '-') timing.dash else timing.dot)
                            beep(false)
                            if (at < token.code.lastIndex) delay(timing.betweenMarks)
                        }
                        delay(timing.betweenSigns)
                        _lit.value = ""
                    }
                }
            }
            _sendingAt.value = null
            sending = null
        }
    }

    private fun beep(on: Boolean) {
        _signal.value = on
        if (on) {
            if (_settings.value.sound) tone.on()
            runtime.haptics.tick()
        } else {
            tone.off()
        }
    }

    /**
     * Silence, and nothing half done: the send is dropped, the key is up, the marks in the air are
     * forgotten. Done here and not in the jobs' own `finally`, so a send that starts right after
     * cannot have its first mark wiped by the end of the one it replaced.
     */
    private fun quiet(release: Boolean = false) {
        sending?.cancel()
        sending = null
        pause?.cancel()
        pause = null
        pressedAt = null
        marks = ""
        _sendingAt.value = null
        _lit.value = ""
        _signal.value = false
        tone.off()
        if (release) tone.release()
    }

    // ---------------------------------------------------------------- the key

    fun keyDown() {
        if (pressedAt != null) return
        sending?.cancel()
        sending = null
        _sendingAt.value = null
        pause?.cancel()
        pause = null
        pressedAt = runtime.clock.now()
        // A send cut short leaves its marks lit; the key starts from what the hand has made.
        _lit.value = marks
        beep(true)
    }

    fun keyUp() {
        val since = pressedAt ?: return
        pressedAt = null
        beep(false)
        val timing = timing
        marks += timing.mark(runtime.clock.now() - since)
        _lit.value = marks
        pause = runtime.scope.launch {
            delay(timing.signAfter)
            endSign()
            delay(timing.wordAfter - timing.signAfter)
            endWord()
        }
    }

    /** The marks keyed since the last sign ended. */
    private var marks = ""

    private fun endSign() {
        val code = marks
        marks = ""
        _lit.value = ""
        if (code.isEmpty()) return
        when (_section.value) {
            Section.Learn -> if (_learnMode.value == LearnMode.Send) judge(code == _question.value?.code, code.pretty())
            else -> _keyed.value += signOf(code.takeIf { it.length <= MAX_MARKS }.orEmpty(), _alphabet.value) ?: UNKNOWN
        }
    }

    private fun endWord() {
        val keyed = _keyed.value
        if (_section.value != Section.Learn && keyed.isNotEmpty() && !keyed.endsWith(' ')) _keyed.value = "$keyed "
    }

    fun backspace() {
        _keyed.value = _keyed.value.trimEnd().dropLast(1)
    }

    fun clearKeyed() {
        _keyed.value = ""
    }

    // ---------------------------------------------------------------- learning

    fun setLearnMode(mode: LearnMode) {
        if (mode == _learnMode.value) return
        quiet()
        _learnMode.value = mode
        _verdict.value = null
        ask(play = false)
    }

    /** The sign of the question once more. */
    fun listen() {
        val question = _question.value ?: return
        send(listOf(Token.Sign(question.sign, question.code)), track = false)
    }

    /** "By ear": the person chose [sign]. */
    fun answer(sign: Char) {
        val question = _question.value ?: return
        judge(sign == question.sign, sign.toString())
    }

    private fun judge(correct: Boolean, given: String) {
        val question = _question.value ?: return
        val alphabet = _alphabet.value
        _verdict.value = Verdict(question.sign, question.code.pretty(), correct, given)
        _current.value = _current.value.answered(alphabet, question.sign, correct)
        _progress.value += alphabet.id to _current.value
        runtime.scope.launch { writing.withLock { runtime.storage.setJson(KEY_PROGRESS, _progress.value) } }
        ask(play = true)
    }

    /**
     * The next question. The first one of a visit waits for "Listen" — a tab that beeps the moment
     * it opens is a surprise; the ones after an answer play by themselves, a moment later.
     */
    private fun ask(play: Boolean) {
        val alphabet = _alphabet.value
        val sign = nextSign(alphabet, _current.value, _question.value?.sign, random)
        val question = Question(sign, alphabet.codes.getValue(sign), optionsFor(alphabet, _current.value, sign, random))
        _question.value = question
        if (play && _learnMode.value == LearnMode.Listen) {
            send(listOf(Token.Sign(question.sign, question.code)), track = false, after = BEFORE_NEXT)
        }
    }

    private fun progressOf(alphabet: Alphabet): Progress = _progress.value[alphabet.id] ?: Progress()

    @Composable
    override fun Content() {
        MorseScreen(this)
    }

    companion object {
        const val KEY_SETTINGS = "settings"
        const val KEY_PROGRESS = "progress"

        /** A text longer than this is minutes of beeping. */
        const val MAX_TEXT = 300

        /** Time to read the verdict before the next sign sounds. */
        const val BEFORE_NEXT = 700L

        /** Marks that make no sign. */
        const val UNKNOWN = '?'
    }
}
