package cx.m42.apps.morse

/**
 * The code itself: which marks make which sign, how long each lasts, and what a text becomes.
 *
 * A code is a string of `.` and `-`. Everything here is pure, so the tables and the timing are
 * tested without a screen or a sound.
 */
internal enum class Alphabet(val id: String, val label: String, val codes: Map<Char, String>, val order: String) {
    /** International Morse, ITU-R M.1677. */
    Latin(
        id = "en",
        label = "EN",
        codes = mapOf(
            'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.",
            'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..",
            'M' to "--", 'N' to "-.", 'O' to "---", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.",
            'S' to "...", 'T' to "-", 'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-",
            'Y' to "-.--", 'Z' to "--..",
        ),
        // Shortest codes first: the order they are learnt in.
        order = "ETIANMSURWDKGOHVFLPJBXCYZQ",
    ),

    /** The Russian alphabet as it is keyed; Ё is sent as Е. */
    Cyrillic(
        id = "ru",
        label = "RU",
        codes = mapOf(
            'А' to ".-", 'Б' to "-...", 'В' to ".--", 'Г' to "--.", 'Д' to "-..", 'Е' to ".",
            'Ж' to "...-", 'З' to "--..", 'И' to "..", 'Й' to ".---", 'К' to "-.-", 'Л' to ".-..",
            'М' to "--", 'Н' to "-.", 'О' to "---", 'П' to ".--.", 'Р' to ".-.", 'С' to "...",
            'Т' to "-", 'У' to "..-", 'Ф' to "..-.", 'Х' to "....", 'Ц' to "-.-.", 'Ч' to "---.",
            'Ш' to "----", 'Щ' to "--.-", 'Ъ' to "--.--", 'Ы' to "-.--", 'Ь' to "-..-",
            'Э' to "..-..", 'Ю' to "..--", 'Я' to ".-.-",
        ),
        order = "ЕТИАНМСУРВДКГОХЖФЛПЙБЬЦЫЗЩЧШЮЯЭЪ",
    ),

    Digits(
        id = "123",
        label = "123",
        codes = mapOf(
            '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....",
            '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.", '0' to "-----",
        ),
        order = "1234567890",
    ),
    ;

    /** The sign a code stands for in this alphabet. */
    val signs: Map<String, Char> = codes.entries.associate { (sign, code) -> code to sign }

    companion object {
        fun byId(id: String?): Alphabet = entries.firstOrNull { it.id == id } ?: Latin
    }
}

/** The code of one character, whichever alphabet it is from; null for what Morse here has no sign for. */
internal fun codeOf(char: Char): String? {
    val upper = if (char == 'ё' || char == 'Ё') 'Е' else char.uppercaseChar()
    return Alphabet.entries.firstNotNullOfOrNull { it.codes[upper] }
}

/**
 * The sign of a keyed [code]: a letter of [alphabet], or a digit — digits are keyed in any of them
 * and none of their codes is a letter's.
 */
internal fun signOf(code: String, alphabet: Alphabet): Char? = alphabet.signs[code] ?: Alphabet.Digits.signs[code]

/** One step of a message: a sign with its code, or the gap between words. */
internal sealed interface Token {
    data class Sign(val char: Char, val code: String) : Token
    data object Gap : Token
}

/**
 * A text as it is sent. Latin, Russian and digits may be mixed; anything else is left out, and any
 * run of it (spaces, punctuation, line ends) between two signs is one gap.
 */
internal fun encode(text: String): List<Token> {
    val tokens = mutableListOf<Token>()
    var gap = false
    for (char in text) {
        val code = codeOf(char)
        if (code == null) {
            gap = true
            continue
        }
        if (gap && tokens.isNotEmpty()) tokens += Token.Gap
        gap = false
        tokens += Token.Sign(if (char == 'ё' || char == 'Ё') 'Е' else char.uppercaseChar(), code)
    }
    return tokens
}

/** `.- / -...` — codes apart by a space, words by a slash, in the marks people read. */
internal fun List<Token>.written(): String = joinToString(" ") {
    when (it) {
        is Token.Sign -> it.code.pretty()
        Token.Gap -> "/"
    }
}

/** A code in typographic marks: a middle dot and a minus are the same width in most fonts. */
internal fun String.pretty(): String = replace('.', '·').replace('-', '−')

/**
 * How long things last at a speed in words per minute: the word PARIS is fifty dots, so a dot is
 * `1200 / wpm` milliseconds.
 *
 * Sending follows the standard — a dash is three dots, signs are three apart and words seven.
 * Reading a hand on the key is deliberately slacker: a beginner holds a dot too long and waits too
 * long between marks, and a key that splits every letter in two teaches nothing.
 */
internal class Timing(wpm: Int) {
    val dot: Long = 1200L / wpm.coerceIn(MIN_WPM, MAX_WPM)
    val dash: Long = dot * 3
    val betweenMarks: Long = dot
    val betweenSigns: Long = dot * 3
    val betweenWords: Long = dot * 7

    /** A press at least this long is a dash. */
    val dashFrom: Long = dot * 2

    /** This long after the key is let go, the marks so far are a sign. */
    val signAfter: Long = dot * 5

    /** And this long after, a word has ended. */
    val wordAfter: Long = dot * 14

    fun mark(pressedFor: Long): Char = if (pressedFor >= dashFrom) '-' else '.'

    companion object {
        const val MIN_WPM = 5
        const val MAX_WPM = 30
        const val DEFAULT_WPM = 12
    }
}

/** No sign is longer than this; a longer run of marks is a slip of the hand. */
internal const val MAX_MARKS = 6
