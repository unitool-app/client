package cx.m42.apps.morse

/** The app's own words (D11). */
internal interface MorseStrings {
    val chart: String
    val text: String
    val key: String
    val learn: String

    val chartHint: String
    val textPlaceholder: String
    val textEmpty: String
    val send: String
    val stop: String
    val copy: String
    val copied: String

    val keyHint: String
    val keyedEmpty: String
    val keyButton: String
    val backspace: String
    val clear: String

    val listenMode: String
    val sendMode: String
    val listen: String
    val listenHint: String
    val sendHint: String
    val showCode: String
    val right: String
    val wrong: String
    val settings: String
    val speed: String
    val speedHint: String
    val sound: String
    val soundHint: String

    fun learnt(known: Int, of: Int): String
    fun streak(now: Int, best: Int): String
    fun itWas(sign: Char, code: String): String
    fun youAnswered(given: String): String
}

internal object MorseStringsEn : MorseStrings {
    override val chart = "Chart"
    override val text = "Text"
    override val key = "Key"
    override val learn = "Learn"

    override val chartHint = "From the antenna: dots to the right, dashes to the left. Tap a sign to hear it."
    override val textPlaceholder = "Text to send"
    override val textEmpty = "Type a text — letters and digits — and it turns into dots and dashes."
    override val send = "Send"
    override val stop = "Stop"
    override val copy = "Copy"
    override val copied = "Copied"

    override val keyHint = "A short press is a dot, a long one a dash. Pause, and the sign is done; pause longer for a space."
    override val keyedEmpty = "What you key appears here"
    override val keyButton = "Key"
    override val backspace = "Delete the last sign"
    override val clear = "Clear"

    override val listenMode = "By ear"
    override val sendMode = "By hand"
    override val listen = "Listen"
    override val listenHint = "Listen to the sign and choose it."
    override val sendHint = "Key this sign."
    override val showCode = "Show the code"
    override val right = "Right"
    override val wrong = "Wrong"
    override val settings = "Settings"
    override val speed = "Speed"
    override val speedHint = "Words per minute"
    override val sound = "Sound"
    override val soundHint = "Without it there is the lamp and the chart"

    override fun learnt(known: Int, of: Int) = "Learnt $known of $of"
    override fun streak(now: Int, best: Int) = "In a row: $now · best: $best"
    override fun itWas(sign: Char, code: String) = "$sign  $code"
    override fun youAnswered(given: String) = "Your answer: $given"
}

internal object MorseStringsRu : MorseStrings {
    override val chart = "Схема"
    override val text = "Текст"
    override val key = "Ключ"
    override val learn = "Учить"

    override val chartHint = "От антенны: точки вправо, тире влево. Нажмите на знак, чтобы его услышать."
    override val textPlaceholder = "Текст для передачи"
    override val textEmpty = "Введите текст — буквы и цифры, — и он станет точками и тире."
    override val send = "Передать"
    override val stop = "Стоп"
    override val copy = "Скопировать"
    override val copied = "Скопировано"

    override val keyHint = "Короткое нажатие — точка, длинное — тире. Пауза заканчивает знак, пауза подлиннее ставит пробел."
    override val keyedEmpty = "Здесь появится то, что вы набьёте"
    override val keyButton = "Ключ"
    override val backspace = "Стереть последний знак"
    override val clear = "Очистить"

    override val listenMode = "На слух"
    override val sendMode = "Ключом"
    override val listen = "Слушать"
    override val listenHint = "Послушайте знак и выберите его."
    override val sendHint = "Набейте этот знак."
    override val showCode = "Показать код"
    override val right = "Верно"
    override val wrong = "Неверно"
    override val settings = "Настройки"
    override val speed = "Скорость"
    override val speedHint = "Слов в минуту"
    override val sound = "Звук"
    override val soundHint = "Без него остаются лампочка и схема"

    override fun learnt(known: Int, of: Int) = "Выучено $known из $of"
    override fun streak(now: Int, best: Int) = "Подряд: $now · рекорд: $best"
    override fun itWas(sign: Char, code: String) = "$sign  $code"
    override fun youAnswered(given: String) = "Ваш ответ: $given"
}

internal val MorseStringTables: Map<String, MorseStrings> = mapOf("ru" to MorseStringsRu, "en" to MorseStringsEn)
