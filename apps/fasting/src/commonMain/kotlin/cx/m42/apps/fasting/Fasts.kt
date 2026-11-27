package cx.m42.apps.fasting

import kotlinx.serialization.Serializable

/** The eating windows to pick from, in hours (Q301); any other is «Своё», 1 to 23 h. */
internal val PlanHours: List<Int> = listOf(2, 4, 6, 8, 10)
internal val CustomHours: IntRange = 1..23

internal const val DEFAULT_PLAN_HOURS: Int = 4

internal const val MINUTE: Long = 60_000L
internal const val HOUR: Long = 60 * MINUTE
internal const val DAY: Long = 24 * HOUR

/**
 * One day of the logbook (.ai-notes/fasting-log): «Начал есть» at [start], the window wanted for the
 * day ([planHours], Q301), and every «Поел» after it ([meals]).
 *
 * The window is what was wanted; a meal after it stretches the day's actual window to that meal
 * (Q302, Q303). The rest of the 24 hours is the day's fasting.
 */
@Serializable
internal data class Day(
    val id: String,
    val start: Long,
    val planHours: Int,
    val meals: List<Long> = emptyList(),
) {
    val plannedEnd: Long get() = start + planHours * HOUR
    val lastMeal: Long get() = maxOf(start, meals.maxOrNull() ?: start)

    /** The end of the actual window: the plan's end, or the last meal if it came later. */
    val actualEnd: Long get() = maxOf(plannedEnd, lastMeal)
    val window: Long get() = actualEnd - start
    val over: Long get() = (lastMeal - plannedEnd).coerceAtLeast(0)
    val overrun: Boolean get() = over > 0

    /** How long the day fasted: what of the 24 hours the window left. */
    val fasting: Long get() = (DAY - window).coerceAtLeast(0)
}

/** A reminder an hour before the window closes, unless it closes sooner than that. */
internal const val BEFORE: Long = HOUR

/** The last [WEEK] days, today included (Q304). */
internal const val WEEK: Int = 7

internal data class Week(
    /** Local days, oldest first, today last. */
    val days: List<Long>,
    /** The logbook's day for each of [days], if there is one. */
    val entries: List<Day?>,
    val logged: Int,
    val onPlan: Int,
    val averageWindow: Long,
    val averageFasting: Long,
    val averageOver: Long,
)

/** The week before [now]; a day belongs to the local day of its «Начал есть» (D705). */
internal fun week(log: List<Day>, now: Long, offset: (Long) -> Long): Week {
    val today = localDay(now, offset(now))
    val days = (WEEK - 1 downTo 0).map { today - it }
    // Two starts on one day: the later one is that day's.
    val byDay = log.sortedBy { it.start }.associateBy { localDay(it.start, offset(it.start)) }
    val entries = days.map { byDay[it] }
    val logged = entries.filterNotNull()
    val over = logged.filter { it.overrun }
    return Week(
        days = days,
        entries = entries,
        logged = logged.size,
        onPlan = logged.count { !it.overrun },
        averageWindow = if (logged.isEmpty()) 0 else logged.sumOf { it.window } / logged.size,
        averageFasting = if (logged.isEmpty()) 0 else logged.sumOf { it.fasting } / logged.size,
        averageOver = if (over.isEmpty()) 0 else over.sumOf { it.over } / over.size,
    )
}

/** "5 h 12 min", "45 min", "16 h" — in [hours] and [minutes] the language's own letters. */
internal fun formatDuration(millis: Long, hours: String, minutes: String): String {
    val total = (millis.coerceAtLeast(0) / MINUTE)
    val h = total / 60
    val m = total % 60
    return when {
        h == 0L -> "$m $minutes"
        m == 0L -> "$h $hours"
        else -> "$h $hours $m $minutes"
    }
}

/** "20:05" on this device's clock. */
internal fun formatTime(epochMillis: Long, offsetMillis: Long): String {
    val minuteOfDay = (epochMillis + offsetMillis).mod(DAY) / MINUTE
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
}

/** Days since 1970-01-01 on this device's clock. */
internal fun localDay(epochMillis: Long, offsetMillis: Long): Long = (epochMillis + offsetMillis).floorDiv(DAY)

/** Hours since the local midnight of [day]; past 24 for a window that crossed midnight. */
internal fun hourOf(epochMillis: Long, offsetMillis: Long, day: Long): Float =
    ((epochMillis + offsetMillis) - day * DAY).toFloat() / HOUR

/** 0 = Monday … 6 = Sunday. 1970-01-01 was a Thursday. */
internal fun weekday(day: Long): Int = (day + 3).mod(7L).toInt()

/** Day and month of a local day, 1-based. */
internal fun dayAndMonth(day: Long): Pair<Int, Int> {
    // H. Hinnant's civil_from_days, as in date-diff's CalendarDate.
    val z = day + 719_468
    val era = (if (z >= 0) z else z - 146_096) / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    return d to m
}

internal enum class Section(val id: String) {
    Today("today"),
    Stats("stats");

    companion object {
        fun byId(id: String): Section = entries.firstOrNull { it.id == id } ?: Today
    }
}

/** "13:30", "9:05", "1330", "13.30", "13" — minutes since midnight, or null. */
internal fun parseClock(text: String): Int? {
    val t = text.trim()
    val (h, m) = when {
        t.contains(':') || t.contains('.') || t.contains(' ') -> {
            val parts = t.split(':', '.', ' ').filter { it.isNotEmpty() }
            if (parts.size != 2) return null
            parts[0] to parts[1]
        }
        t.length <= 2 -> t to "0"
        t.length in 3..4 -> t.dropLast(2) to t.takeLast(2)
        else -> return null
    }
    val hours = h.toIntOrNull() ?: return null
    val minutes = m.toIntOrNull() ?: return null
    if (hours !in 0..23 || minutes !in 0..59) return null
    return hours * 60 + minutes
}

/** The last moment at [minuteOfDay] on the device's clock: today, or yesterday if today's is still ahead. */
internal fun lastAt(minuteOfDay: Int, now: Long, offset: (Long) -> Long): Long {
    val today = localDay(now, offset(now))
    val candidate = today * DAY + minuteOfDay * MINUTE - offset(now)
    return if (candidate > now) candidate - DAY else candidate
}

/** Why a time typed for «Начал есть» or «Поел» cannot be taken. */
internal sealed interface TimeProblem {
    data object Unreadable : TimeProblem
    data class BeforeStart(val start: Long) : TimeProblem
    data class AfterFirstMeal(val meal: Long) : TimeProblem
    data class BeforeLastDay(val end: Long) : TimeProblem
}

/**
 * The time field's mask (D710): only digits are kept, at most four, shown as «HH:MM» with the colon
 * put in by itself — after the second digit when [grew], so a backspace can take it away again. A
 * first digit 3–9 is the hour itself («9» → «09:»). Null when [typed] cannot become a time (hour past
 * 23, minutes past 59, a fifth digit): the field keeps what it had.
 */
internal fun maskClock(typed: String, grew: Boolean): String? {
    var digits = typed.filter { it in '0'..'9' }
    if (digits.isNotEmpty() && digits[0] in '3'..'9') digits = "0$digits"
    if (digits.length > 4) return null
    if (digits.length >= 2 && digits.take(2).toInt() > 23) return null
    if (digits.length >= 3 && digits[2] > '5') return null
    return when {
        digits.length > 2 -> digits.take(2) + ":" + digits.drop(2)
        digits.length == 2 && grew -> "$digits:"
        else -> digits
    }
}
