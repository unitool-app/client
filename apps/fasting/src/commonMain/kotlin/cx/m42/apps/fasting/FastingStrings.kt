package cx.m42.apps.fasting

/** The app's own words (D11). */
internal interface FastingStrings {
    val goal: String
    val start: String
    val ate: String
    val finish: String
    val changeStart: String
    val done: String
    val history: String
    val noHistory: String
    val deleteRecord: String
    val notificationsOff: String
    val notificationsOn: String
    val h: String
    val min: String

    fun goalButton(hours: Int): String
    fun goingOn(duration: String): String
    fun reached(over: String): String
    fun left(duration: String): String
    fun startedAt(time: String): String
    fun endsAt(time: String): String
    fun meals(n: Int): String
    fun goalOf(hours: Int): String

    /** "today 20:00", "yesterday 20:00", "14.11 20:00". */
    fun at(day: Long, today: Long, time: String): String

    // The reminders, set in the language the app is in at the moment they are set.
    fun beforeTitle(): String
    fun beforeBody(hours: Int, endTime: String): String
    fun endTitle(hours: Int): String
    fun endBody(startTime: String): String
}

private fun dayMonth(day: Long): String {
    val (d, m) = dayAndMonth(day)
    return "${d.toString().padStart(2, '0')}.${m.toString().padStart(2, '0')}"
}

internal object FastingStringsEn : FastingStrings {
    override val goal = "Goal"
    override val start = "Started"
    override val ate = "Ate"
    override val finish = "Finished"
    override val changeStart = "Change the start"
    override val done = "Done"
    override val history = "History"
    override val noHistory = "Finished fasts will be here."
    override val deleteRecord = "Delete"
    override val notificationsOff = "Notifications are off — turn on"
    override val notificationsOn = "A reminder an hour before the end, and at the end"
    override val h = "h"
    override val min = "min"

    override fun goalButton(hours: Int) = "$hours h"
    override fun goingOn(duration: String) = "Fasting for $duration"
    override fun reached(over: String) = "Goal reached, +$over"
    override fun left(duration: String) = "$duration left"
    override fun startedAt(time: String) = "Started: $time"
    override fun endsAt(time: String) = "Ends: $time"
    override fun meals(n: Int) = if (n == 1) "ate once" else "ate $n times"
    override fun goalOf(hours: Int) = "goal $hours h"

    override fun at(day: Long, today: Long, time: String) = when (day) {
        today -> "today $time"
        today - 1 -> "yesterday $time"
        today + 1 -> "tomorrow $time"
        else -> "${dayMonth(day)} $time"
    }

    override fun beforeTitle() = "One hour left"
    override fun beforeBody(hours: Int, endTime: String) = "The $hours h fast ends at $endTime"
    override fun endTitle(hours: Int) = "Fasting: $hours h done"
    override fun endBody(startTime: String) = "You can eat. Started $startTime"
}

internal object FastingStringsRu : FastingStrings {
    override val goal = "Цель"
    override val start = "Начал"
    override val ate = "Поел"
    override val finish = "Закончил"
    override val changeStart = "Изменить начало"
    override val done = "Готово"
    override val history = "История"
    override val noHistory = "Здесь будут законченные голодания."
    override val deleteRecord = "Удалить"
    override val notificationsOff = "Уведомления выключены — включить"
    override val notificationsOn = "Напомним за час до конца и в конце"
    override val h = "ч"
    override val min = "мин"

    override fun goalButton(hours: Int) = "$hours ч"
    override fun goingOn(duration: String) = "Идёт $duration"
    override fun reached(over: String) = "Цель достигнута, +$over"
    override fun left(duration: String) = "Осталось $duration"
    override fun startedAt(time: String) = "Начало: $time"
    override fun endsAt(time: String) = "Конец: $time"
    override fun meals(n: Int): String {
        val word = if (n % 10 in 2..4 && n % 100 !in 12..14) "раза" else "раз"
        return "поел $n $word"
    }
    override fun goalOf(hours: Int) = "цель $hours ч"

    override fun at(day: Long, today: Long, time: String) = when (day) {
        today -> "сегодня $time"
        today - 1 -> "вчера $time"
        today + 1 -> "завтра $time"
        else -> "${dayMonth(day)} $time"
    }

    override fun beforeTitle() = "Остался 1 час"
    override fun beforeBody(hours: Int, endTime: String) = "Голодание $hours ч закончится в $endTime"
    override fun endTitle(hours: Int) = "Голодание: $hours ч прошло"
    override fun endBody(startTime: String) = "Можно есть. Начали $startTime"
}

internal val FastingStringTables: Map<String, FastingStrings> = mapOf(
    "ru" to FastingStringsRu,
    "en" to FastingStringsEn,
)
