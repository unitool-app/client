package cx.m42.apps.fasting

import kotlinx.serialization.Serializable

/** The goals a fast can have, in hours (Q294). */
internal val GoalHours: List<Int> = listOf(4, 6, 8, 10, 12, 24, 36)

internal const val DEFAULT_GOAL_HOURS: Int = 12

internal const val MINUTE: Long = 60_000L
internal const val HOUR: Long = 60 * MINUTE

/**
 * The fast going on now.
 *
 * [start] is where the count runs from: «Начал», moved to the moment of every «Поел» (D691).
 * [firstStart] is when the fast began at all, which is what the history shows.
 */
@Serializable
internal data class Fast(
    val firstStart: Long,
    val start: Long,
    val goalHours: Int,
    val meals: Int = 0,
) {
    val end: Long get() = start + goalHours * HOUR
}

/** A finished fast. Its length is from the last «Поел» (or the start) to «Закончил». */
@Serializable
internal data class FastRecord(
    val id: String,
    val firstStart: Long,
    val start: Long,
    val end: Long,
    val goalHours: Int,
    val meals: Int = 0,
) {
    val duration: Long get() = end - start
    val reached: Boolean get() = duration >= goalHours * HOUR
}

/** A reminder an hour before the end (Q296), unless the end is nearer than that already. */
internal const val BEFORE: Long = HOUR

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
    val minuteOfDay = (epochMillis + offsetMillis).mod(86_400_000L) / MINUTE
    val h = minuteOfDay / 60
    val m = minuteOfDay % 60
    return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
}

/** Days since 1970-01-01 on this device's clock. */
internal fun localDay(epochMillis: Long, offsetMillis: Long): Long = (epochMillis + offsetMillis).floorDiv(86_400_000L)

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
