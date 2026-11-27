package cx.m42.apps.fasting

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FastsTest {
    @Test
    fun durationsAreHoursAndMinutes() {
        assertEquals("45 мин", formatDuration(45 * MINUTE + 59_000, "ч", "мин"))
        assertEquals("16 ч", formatDuration(16 * HOUR, "ч", "мин"))
        assertEquals("5 ч 12 мин", formatDuration(5 * HOUR + 12 * MINUTE, "ч", "мин"))
        assertEquals("0 мин", formatDuration(-5, "ч", "мин"))
    }

    @Test
    fun timesAndDaysAreOnTheDevicesClock() {
        // 2023-11-14T22:13:20Z, a Tuesday; Moscow is three hours ahead.
        val t = 1_700_000_000_000
        assertEquals("22:13", formatTime(t, 0))
        assertEquals("01:13", formatTime(t, 3 * HOUR))
        assertEquals(localDay(t, 0) + 1, localDay(t, 3 * HOUR))
        assertEquals(15 to 11, dayAndMonth(localDay(t, 3 * HOUR)))
        assertEquals(1, weekday(localDay(t, 0)))
        assertEquals("вт 14.11", FastingStringsRu.dayTitle(localDay(t, 0)))
    }

    @Test
    fun aMealPastThePlanStretchesTheWindowAndShortensTheFasting() {
        val day = Day("d", start = 12 * HOUR, planHours = 4, meals = listOf(13 * HOUR))
        assertEquals(4 * HOUR, day.window)
        assertEquals(20 * HOUR, day.fasting)
        assertEquals(false, day.overrun)

        val stretched = day.copy(meals = day.meals + (17 * HOUR + 30 * MINUTE))
        assertEquals(5 * HOUR + 30 * MINUTE, stretched.window)
        assertEquals(90 * MINUTE, stretched.over)
        assertEquals(18 * HOUR + 30 * MINUTE, stretched.fasting)
    }

    @Test
    fun theWeekIsSevenDaysByTheDayOfTheStart() {
        val today = 20_000L
        val now = today * DAY + 20 * HOUR
        val log = listOf(
            Day("a", start = today * DAY + 12 * HOUR, planHours = 4, meals = listOf(today * DAY + 18 * HOUR)),
            Day("b", start = (today - 2) * DAY + 10 * HOUR, planHours = 6),
            Day("c", start = (today - 9) * DAY + 10 * HOUR, planHours = 6),
        )
        val week = week(log, now) { 0 }
        assertEquals((today - 6..today).toList(), week.days)
        assertEquals(listOf(null, null, null, null, "b", null, "a"), week.entries.map { it?.id })
        assertEquals(2, week.logged)
        assertEquals(1, week.onPlan)
        assertEquals(6 * HOUR, week.averageWindow)
        assertEquals(18 * HOUR, week.averageFasting)
        assertEquals(2 * HOUR, week.averageOver)
    }

    @Test
    fun theChartSpansTheWindowsWithAnHourAround() {
        val empty = week(emptyList(), 0) { 0 }
        assertEquals(8f to 20f, hourRange(empty, { 0 }))
        val day = 6L
        val late = Day("x", start = day * DAY + 22 * HOUR, planHours = 4)
        val week = week(listOf(late), day * DAY + 23 * HOUR) { 0 }
        assertEquals(19f to 28f, hourRange(week, { 0 }))
        assertNull(week.entries.first())
    }

    @Test
    fun clockTimesAreReadInTheUsualWays() {
        assertEquals(13 * 60 + 30, parseClock("13:30"))
        assertEquals(9 * 60 + 5, parseClock(" 9:05 "))
        assertEquals(13 * 60 + 30, parseClock("1330"))
        assertEquals(9 * 60 + 5, parseClock("905"))
        assertEquals(13 * 60 + 30, parseClock("13.30"))
        assertEquals(13 * 60, parseClock("13"))
        assertNull(parseClock("24:00"))
        assertNull(parseClock("12:60"))
        assertNull(parseClock("abc"))
        assertNull(parseClock(""))
    }

    @Test
    fun theTimeFieldPutsTheColonInAndRefusesWhatIsNoTime() {
        assertEquals("1", maskClock("1", grew = true))
        assertEquals("13:", maskClock("13", grew = true))
        assertEquals("13", maskClock("13", grew = false), "a backspace takes the colon away")
        assertEquals("13:3", maskClock("13:3", grew = true))
        assertEquals("13:30", maskClock("13:30", grew = true))
        assertEquals("13:30", maskClock("1330", grew = true))
        assertEquals("09:", maskClock("9", grew = true), "3–9 can only be the hour")
        assertEquals("09:05", maskClock("905", grew = true))
        assertEquals("13:30", maskClock("13.30", grew = true))
        assertNull(maskClock("24", grew = true))
        assertNull(maskClock("12:6", grew = true))
        assertNull(maskClock("13:300", grew = true))
        assertEquals("", maskClock("", grew = false))
    }

    @Test
    fun russianCountsTimes() {
        assertEquals("1 раз", FastingStringsRu.times(1))
        assertEquals("3 раза", FastingStringsRu.times(3))
        assertEquals("5 раз", FastingStringsRu.times(5))
        assertEquals("12 раз", FastingStringsRu.times(12))
        assertEquals("22 раза", FastingStringsRu.times(22))
    }
}
