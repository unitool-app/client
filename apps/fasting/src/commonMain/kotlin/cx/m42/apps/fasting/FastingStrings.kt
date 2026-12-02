package cx.m42.apps.fasting

/** The app's own words (D11). */
internal interface FastingStrings {
    val today: String
    val stats: String
    val plan: String
    val custom: String
    val startEating: String
    val ate: String
    val changeStart: String
    val done: String
    val started: String
    val planUntil: String
    val actual: String
    val meals: String
    val windowOpen: String
    val windowClosed: String
    val fastingNow: String
    val notStarted: String
    val logbook: String
    val emptyLog: String
    val emptyLogHint: String
    val deleteDay: String
    val onPlan: String
    val avgWindow: String
    val avgFasting: String
    val daysOnPlan: String
    val windowsChart: String
    val windowsHint: String
    val fastingChart: String
    val lastWeek: String
    val notificationsOff: String
    val notificationsOn: String
    val now: String
    val pickTime: String
    val ateWhen: String
    val startedWhen: String
    val timeLabel: String
    val timeHint: String
    val save: String
    val cancel: String
    val holdHint: String
    val unreadable: String
    val h: String
    val min: String
    /** Monday first. */
    val weekdays: List<String>

    fun hours(n: Int): String
    /** «Plan for today»: [eat] hours of eating, [fast] of fasting; [range] is the window's clock span once it has started. */
    fun todaysPlan(eat: Int, fast: Int, range: String?): String
    fun left(duration: String): String
    fun ofPlan(hours: Int): String
    fun over(duration: String): String
    fun times(n: Int): String
    fun of(a: Int, b: Int): String
    fun overOnAverage(duration: String): String
    fun fastingOf(duration: String): String
    fun planOf(hours: Int): String
    fun beforeStart(time: String): String
    fun beforeLastDay(time: String): String
    fun willBe(at: String): String
    fun actualOf(duration: String): String
    fun ateTimes(n: Int): String

    /** "today 20:00", "yesterday 20:00", "14.11 20:00". */
    fun at(day: Long, today: Long, time: String): String

    /** "Mon 18.11". */
    fun dayTitle(day: Long): String = "${weekdays[weekday(day)]} ${dayMonth(day)}"

    // The reminders, set in the language the app is in at the moment they are set.
    fun beforeTitle(): String
    fun beforeBody(endTime: String): String
    fun endTitle(): String
    fun endBody(hours: Int): String
}

internal fun dayMonth(day: Long): String {
    val (d, m) = dayAndMonth(day)
    return "${d.toString().padStart(2, '0')}.${m.toString().padStart(2, '0')}"
}

internal object FastingStringsEn : FastingStrings {
    override val today = "Today"
    override val stats = "Statistics"
    override val plan = "Eating window"
    override val custom = "Custom"
    override val startEating = "Started eating"
    override val ate = "Ate"
    override val changeStart = "Change the start"
    override val done = "Done"
    override val started = "Started eating"
    override val planUntil = "Window until"
    override val actual = "Actual window"
    override val meals = "Ate"
    override val windowOpen = "Eating window"
    override val windowClosed = "Window closed"
    override val fastingNow = "Fasting"
    override val notStarted = "Tap «Started eating» with the first meal of the day."
    override val logbook = "Logbook"
    override val emptyLog = "No days yet"
    override val emptyLogHint = "Every «Started eating» makes a day here."
    override val deleteDay = "Delete"
    override val onPlan = "On plan"
    override val avgWindow = "Window on average"
    override val avgFasting = "Fasting a day"
    override val daysOnPlan = "Days on plan"
    override val windowsChart = "Eating windows"
    override val windowsHint = "The frame is the plan; red is eating past it."
    override val fastingChart = "Hours of fasting a day"
    override val lastWeek = "over the last 7 days"
    override val notificationsOff = "Notifications are off — turn on"
    override val notificationsOn = "A reminder an hour before the window closes, and when it does"
    override val now = "Now"
    override val pickTime = "Set the time…"
    override val ateWhen = "When did you eat?"
    override val startedWhen = "When did you start eating?"
    override val timeLabel = "Time"
    override val timeHint = "Today; if that time is still ahead — yesterday."
    override val save = "Save"
    override val cancel = "Cancel"
    override val holdHint = "Hold the button to set an earlier time"
    override val unreadable = "Type the time like 13:30"
    override fun beforeStart(time: String) = "Earlier than the window started ($time)"
    override fun beforeLastDay(time: String) = "Earlier than the last meal of the previous day ($time)"
    override fun willBe(at: String) = "Will be written as $at"
    override val h = "h"
    override val min = "min"
    override val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    override fun hours(n: Int) = "$n h"
    override fun todaysPlan(eat: Int, fast: Int, range: String?) =
        "Plan for today: eat for $eat h" + (range?.let { " ($it)" } ?: "") + ", then fast for $fast h"
    override fun left(duration: String) = "$duration left"
    override fun ofPlan(hours: Int) = "of $hours h"
    override fun over(duration: String) = "+$duration over the plan"
    override fun times(n: Int) = if (n == 1) "once" else "$n times"
    override fun of(a: Int, b: Int) = "$a of $b"
    override fun overOnAverage(duration: String) = "over by $duration on average"
    override fun fastingOf(duration: String) = "fasting $duration"
    override fun planOf(hours: Int) = "plan $hours h"
    override fun actualOf(duration: String) = "actual $duration"
    override fun ateTimes(n: Int) = "ate " + times(n)

    override fun at(day: Long, today: Long, time: String) = when (day) {
        today -> "today $time"
        today - 1 -> "yesterday $time"
        today + 1 -> "tomorrow $time"
        else -> "${dayMonth(day)} $time"
    }

    override fun beforeTitle() = "One hour left to eat"
    override fun beforeBody(endTime: String) = "The eating window closes at $endTime"
    override fun endTitle() = "Eating window closed"
    override fun endBody(hours: Int) = "$hours h are over — fasting starts"
}

internal object FastingStringsRu : FastingStrings {
    override val today = "Сегодня"
    override val stats = "Статистика"
    override val plan = "Окно питания"
    override val custom = "Своё"
    override val startEating = "Начал есть"
    override val ate = "Поел"
    override val changeStart = "Изменить начало"
    override val done = "Готово"
    override val started = "Начал есть"
    override val planUntil = "Окно до"
    override val actual = "Фактическое окно"
    override val meals = "Поел"
    override val windowOpen = "Окно питания"
    override val windowClosed = "Окно закрыто"
    override val fastingNow = "Голодание"
    override val notStarted = "Нажмите «Начал есть» с первой едой за день."
    override val logbook = "Дневник"
    override val emptyLog = "Дней пока нет"
    override val emptyLogHint = "Каждое «Начал есть» — новый день в дневнике."
    override val deleteDay = "Удалить"
    override val onPlan = "В плане"
    override val avgWindow = "Окно в среднем"
    override val avgFasting = "Голодание в сутки"
    override val daysOnPlan = "Дней в плане"
    override val windowsChart = "Окна питания"
    override val windowsHint = "Рамка — план, красным — еда сверх него."
    override val fastingChart = "Часов голодания в сутки"
    override val lastWeek = "за последние 7 дней"
    override val notificationsOff = "Уведомления выключены — включить"
    override val notificationsOn = "Напомним за час до закрытия окна и в момент закрытия"
    override val now = "Сейчас"
    override val pickTime = "Указать время…"
    override val ateWhen = "Во сколько поел?"
    override val startedWhen = "Во сколько начал есть?"
    override val timeLabel = "Время"
    override val timeHint = "Сегодня; если это время ещё не наступило — вчера."
    override val save = "Сохранить"
    override val cancel = "Отмена"
    override val holdHint = "Удерживайте кнопку, чтобы указать время раньше"
    override val unreadable = "Введите время, например 13:30"
    override fun beforeStart(time: String) = "Раньше, чем открылось окно ($time)"
    override fun beforeLastDay(time: String) = "Раньше последней еды прошлого дня ($time)"
    override fun willBe(at: String) = "Запишется как $at"
    override val h = "ч"
    override val min = "мин"
    override val weekdays = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")

    override fun hours(n: Int) = "$n ч"
    override fun todaysPlan(eat: Int, fast: Int, range: String?) =
        "План на сегодня: есть $eat ч" + (range?.let { " ($it)" } ?: "") + ", затем голодать $fast ч"
    override fun left(duration: String) = "осталось $duration"
    override fun ofPlan(hours: Int) = "из $hours ч"
    override fun over(duration: String) = "+$duration сверх плана"
    override fun times(n: Int): String {
        val word = if (n % 10 in 2..4 && n % 100 !in 12..14) "раза" else "раз"
        return "$n $word"
    }
    override fun of(a: Int, b: Int) = "$a из $b"
    override fun overOnAverage(duration: String) = "сверх плана в среднем на $duration"
    override fun fastingOf(duration: String) = "голодание $duration"
    override fun planOf(hours: Int) = "план $hours ч"
    override fun actualOf(duration: String) = "факт $duration"
    override fun ateTimes(n: Int) = "поел " + times(n)

    override fun at(day: Long, today: Long, time: String) = when (day) {
        today -> "сегодня $time"
        today - 1 -> "вчера $time"
        today + 1 -> "завтра $time"
        else -> "${dayMonth(day)} $time"
    }

    override fun beforeTitle() = "Остался час, чтобы поесть"
    override fun beforeBody(endTime: String) = "Окно питания закроется в $endTime"
    override fun endTitle() = "Окно питания закрыто"
    override fun endBody(hours: Int) = "$hours ч прошли — начинается голодание"
}

internal val FastingStringTables: Map<String, FastingStrings> = mapOf(
    "ru" to FastingStringsRu,
    "en" to FastingStringsEn,
)
