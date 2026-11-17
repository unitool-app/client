package cx.m42.apps.fasting

import kotlin.test.Test
import kotlin.test.assertEquals

class FastsTest {
    @Test
    fun durationsAreHoursAndMinutes() {
        assertEquals("45 мин", formatDuration(45 * MINUTE + 59_000, "ч", "мин"))
        assertEquals("16 ч", formatDuration(16 * HOUR, "ч", "мин"))
        assertEquals("5 ч 12 мин", formatDuration(5 * HOUR + 12 * MINUTE, "ч", "мин"))
        assertEquals("0 мин", formatDuration(-5, "ч", "мин"))
    }

    @Test
    fun timesAreOnTheDevicesClock() {
        // 2023-11-14T22:13:20Z; Moscow is three hours ahead.
        val t = 1_700_000_000_000
        assertEquals("22:13", formatTime(t, 0))
        assertEquals("01:13", formatTime(t, 3 * HOUR))
        assertEquals(localDay(t, 0) + 1, localDay(t, 3 * HOUR))
        assertEquals(15 to 11, dayAndMonth(localDay(t, 3 * HOUR)))
    }

    @Test
    fun aRecordReachesItsGoalFromTheLastMeal() {
        val record = FastRecord("x", firstStart = 0, start = 2 * HOUR, end = 14 * HOUR, goalHours = 12, meals = 1)
        assertEquals(12 * HOUR, record.duration)
        assertEquals(true, record.reached)
        assertEquals(false, record.copy(end = 14 * HOUR - 1).reached)
    }

    @Test
    fun russianCountsMeals() {
        assertEquals("поел 1 раз", FastingStringsRu.meals(1))
        assertEquals("поел 3 раза", FastingStringsRu.meals(3))
        assertEquals("поел 5 раз", FastingStringsRu.meals(5))
        assertEquals("поел 12 раз", FastingStringsRu.meals(12))
        assertEquals("поел 22 раза", FastingStringsRu.meals(22))
    }
}
