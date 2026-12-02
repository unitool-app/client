@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package cx.m42.apps.fasting

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import cx.m42.superizer.push.PushPermission
import cx.m42.superizer.runtime.Reminders
import cx.m42.superizer.testing.AppTestScope
import cx.m42.superizer.testing.FakeAppRuntime
import cx.m42.superizer.testing.FakeReminders
import cx.m42.superizer.testing.runAppTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FastingInstanceTest {

    private val AppTestScope<*>.fasting get() = instance as FastingInstance

    private fun AppTestScope<*>.tap(tag: String) {
        node(tag).performScrollTo()
        click(tag)
    }

    /** Moves the fake clock and the screen's "now" with it. */
    private fun AppTestScope<*>.wait(hours: Long = 0, minutes: Long = 0) {
        runtime.clock.advance(hours = hours, minutes = minutes)
        fasting.tick()
        idle()
    }

    /** To [hour]:00 on the device's clock, [days] local days after today — whatever zone the test runs in. */
    private fun AppTestScope<*>.at(hour: Int, days: Int = 1) {
        val now = runtime.clock.now()
        val off = localUtcOffsetMillis(now)
        val target = (localDay(now, off) + days) * DAY + hour * HOUR - off
        runtime.clock.advance(millis = target - now)
        fasting.tick()
        idle()
    }

    private fun phone(reminders: FakeReminders): (FakeAppRuntime) -> Unit = { it.provide(Reminders.Key, reminders) }

    @Test
    fun theDefaultWindowIsFourHoursAndTheLogIsEmpty() = runAppTest(FastingApp()) {
        assertShown("fasting:start")
        assertAbsent("fasting:ate")
        assertAbsent("fasting:fasting")
        assertEquals(4, fasting.plan.value)
        assertEquals(listOf("fasting"), runtime.analytics.screens)
        click("sections:stats")
        node("fasting:empty-log").performScrollTo()
        assertShown("fasting:empty-log")
    }

    @Test
    fun aMealInTheWindowIsWrittenDownAndOnePastItStretchesTheDay() = runAppTest(FastingApp()) {
        at(12)
        click("fasting:start")
        val start = runtime.clock.now()
        assertEquals(start, fasting.log.value.single().start)

        wait(hours = 1)
        node("fasting:left").assertTextEquals("3 ч")
        tap("fasting:ate")
        node("fasting:meals").assertTextContains("1 раз")
        assertFalse(fasting.log.value.single().overrun)

        // 16:00 the window closes; an hour later the fasting is an hour long.
        wait(hours = 4)
        node("fasting:fasting").assertTextEquals("1 ч")
        assertAbsent("fasting:over")

        // 17:00 ate again: the day is stretched to it.
        tap("fasting:ate")
        val day = fasting.log.value.single()
        assertTrue(day.overrun)
        assertEquals(HOUR, day.over)
        assertEquals(5 * HOUR, day.window)
        assertEquals(19 * HOUR, day.fasting)
        node("fasting:over").assertTextEquals("+1 ч сверх плана")
        node("fasting:fasting").assertTextEquals("0 мин")
        node("fasting:actual").assertTextContains("5 ч")

        click("sections:stats")
        node("fasting:stat:on-plan").assertTextContains("0 из 1")
        node("fasting:stat:fasting").assertTextContains("19 ч")
        node("fasting:day:0").assertTextContains("план 4 ч · факт 5 ч · голодание 19 ч · поел 2 раза")
        node("fasting:day:0").assertTextContains("+1 ч")
    }

    @Test
    fun theNextDayStartsWithStartedEatingAndShowsTheNightsFasting() = runAppTest(FastingApp()) {
        at(12)
        click("fasting:start")
        at(10)
        assertNull(fasting.active())
        assertShown("fasting:start")
        // The window closed at 16:00; 18 hours since.
        node("fasting:fasting").assertTextEquals("18 ч")
        click("fasting:start")
        assertEquals(2, fasting.log.value.size)
        assertAbsent("fasting:start")
    }

    @Test
    fun aWindowAcrossMidnightStaysOpenUntilItsPlanEnds() = runAppTest(FastingApp()) {
        at(22)
        click("fasting:start")
        at(1)
        assertNotNull(fasting.active())
        tap("fasting:ate")
        assertEquals(1, fasting.log.value.single().meals.size)
        wait(hours = 2)
        assertNull(fasting.active())
        assertShown("fasting:start")
    }

    @Test
    fun aCustomWindowAndTheStartMovedBack() = runAppTest(FastingApp()) {
        at(9)
        click("fasting:plan:custom")
        assertShown("fasting:plan:stepper")
        fasting.setPlan(3)
        idle()
        click("fasting:start")
        assertEquals(3, fasting.log.value.single().planHours)

        val began = runtime.clock.now()
        tap("fasting:change-start")
        tap("fasting:shift:-60")
        tap("fasting:shift:-15")
        assertEquals(began - 75 * MINUTE, fasting.log.value.single().start)
        tap("fasting:shift:60")
        tap("fasting:shift:60")
        assertEquals(began, fasting.log.value.single().start)

        // Today's window follows the plan.
        tap("fasting:plan:6")
        assertEquals(6, fasting.log.value.single().planHours)
    }

    /** Long press, «Указать время…», [time] typed. */
    private fun AppTestScope<*>.typeTime(tag: String, time: String) {
        node(tag).performScrollTo()
        node(tag).performSemanticsAction(SemanticsActions.OnLongClick)
        idle()
        ui.onNodeWithText("Указать время…").performClick()
        idle()
        node("fasting:time").performTextReplacement(time)
        idle()
    }

    @Test
    fun aTapIsNowAndALongPressAsksForAnEarlierTime() = runAppTest(FastingApp()) {
        at(14)
        // Forgot to press at noon: started eating at 12:00, typed.
        typeTime("fasting:start", "12:00")
        ui.onNodeWithText("Сохранить").performClick()
        idle()
        val day = fasting.log.value.single()
        assertEquals(runtime.clock.now() - 2 * HOUR, day.start)

        // A meal at 13:15, typed as digits only.
        typeTime("fasting:ate", "1315")
        ui.onNodeWithText("Сохранить").performClick()
        idle()
        assertEquals(listOf(runtime.clock.now() - 45 * MINUTE), fasting.log.value.single().meals)

        // A plain tap is now, and the meals stay in order.
        tap("fasting:ate")
        assertEquals(runtime.clock.now(), fasting.log.value.single().meals.last())

        // Before the window opened: refused, Save stays off.
        typeTime("fasting:ate", "11:00")
        ui.onNodeWithText("Раньше, чем открылось окно (сегодня 12:00)").assertExists()
        ui.onNodeWithText("Сохранить").assertIsNotEnabled()
        ui.onNodeWithText("Отмена").performClick()
        idle()
        assertEquals(2, fasting.log.value.single().meals.size)
    }

    @Test
    fun theTimeFieldEmptiesOnATapAndTheDimFirstPutsTheKeyboardAway() = runAppTest(FastingApp()) {
        at(14)
        node("fasting:start").performScrollTo()
        node("fasting:start").performSemanticsAction(SemanticsActions.OnLongClick)
        idle()
        ui.onNodeWithText("Указать время…").performClick()
        idle()
        val field = node("fasting:time")
        field.assertTextEquals("14:00")

        // A tap on the field gives it the focus and empties it (the old time stays as the placeholder).
        field.performClick()
        idle()
        field.assertIsFocused()
        field.assertTextEquals("")

        // Digits only: the colon comes by itself, and four digits put the keyboard away.
        field.performTextInput("1")
        idle()
        field.performTextInput("2")
        idle()
        field.assertTextEquals("12:")
        field.performTextInput("7")
        idle()
        field.assertTextEquals("12:") // no minutes past 59
        field.performTextInput("4")
        idle()
        field.performTextInput("5")
        idle()
        field.assertTextEquals("12:45")
        field.assertIsNotFocused()
        ui.onNodeWithText("Запишется как сегодня 12:45").assertExists()

        // Focused again — the field takes the tap — and a tap on empty space puts the keyboard away;
        // with nothing typed the time comes back.
        field.performClick()
        idle()
        field.assertIsFocused()
        field.assertTextEquals("")
        ui.onNodeWithText("Время").performClick()
        idle()
        field.assertIsNotFocused()
        field.assertTextEquals("12:45")
        ui.onNodeWithText("Сохранить").performClick()
        idle()
        assertEquals(runtime.clock.now() - 75 * MINUTE, fasting.log.value.single().start)
    }

    @Test
    fun theChosenIntervalIsSpelledOutAsTodaysPlan() = runAppTest(FastingApp()) {
        at(12)
        tap("fasting:plan:4")
        node("fasting:plan-line").assertTextEquals("План на сегодня: есть 4 ч, затем голодать 20 ч")
        click("fasting:start")
        node("fasting:plan-line").assertTextEquals("План на сегодня: есть 4 ч (12:00–16:00), затем голодать 20 ч")
        tap("fasting:plan:6")
        node("fasting:plan-line").assertTextEquals("План на сегодня: есть 6 ч (12:00–18:00), затем голодать 18 ч")
    }

    @Test
    fun aRealLongPressOpensTheMenuAndItsNowIsATap() = runAppTest(FastingApp()) {
        at(12)
        node("fasting:start").performTouchInput { longClick() }
        idle()
        assertTrue(fasting.log.value.isEmpty(), "the long press itself does not start the day")
        ui.onNodeWithText("Сейчас").performClick()
        idle()
        assertEquals(runtime.clock.now(), fasting.log.value.single().start)
    }

    @Test
    fun aTimeStillAheadTodayIsYesterdays() {
        val now = 10 * DAY + 9 * HOUR
        assertEquals(10 * DAY + 8 * HOUR, lastAt(8 * 60, now) { 0 })
        assertEquals(9 * DAY + 23 * HOUR, lastAt(23 * 60, now) { 0 })
    }

    @Test
    fun aDayCanBeDeleted() = runAppTest(FastingApp()) {
        at(12)
        click("fasting:start")
        at(12)
        click("fasting:start")
        click("sections:stats")
        tap("fasting:day:1")
        tap("fasting:day:1:delete")
        assertEquals(1, fasting.log.value.size)
    }

    @Test
    fun theLogAndThePlanSurviveARestartAndTheOldFastsAreGone() {
        lateinit var stored: Map<String, String>
        runAppTest(FastingApp()) {
            click("fasting:plan:8")
            click("fasting:start")
            stored = runtime.storage.entries.toMap()
        }
        val old = mapOf("current" to "{}", "history" to "[]", "goal" to "12")
        runAppTest(FastingApp(), prepare = { runtime -> (stored + old).forEach { (k, v) -> runtime.storage.entries[k] = v } }) {
            assertEquals(8, fasting.plan.value)
            assertEquals(8, fasting.log.value.single().planHours)
            assertShown("fasting:ate")
            for (key in old.keys) assertNull(runtime.storage.entries[key])
        }
    }

    // ------------------------------------------------------------------ reminders

    @Test
    fun anHourBeforeTheWindowClosesAndWhenItDoes() {
        val reminders = FakeReminders()
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            at(12)
            click("fasting:start")
            val end = runtime.clock.now() + 4 * HOUR
            assertEquals(end - HOUR, reminders.waiting.getValue("before").atEpochMillis)
            assertEquals(end, reminders.waiting.getValue("end").atEpochMillis)
            assertEquals("Окно питания закрыто", reminders.waiting.getValue("end").title)
            assertShown("fasting:notifications-on")

            // A meal inside the window moves nothing.
            wait(hours = 1)
            tap("fasting:ate")
            assertEquals(end, reminders.waiting.getValue("end").atEpochMillis)

            // A longer window: both move.
            tap("fasting:plan:6")
            assertEquals(end + 2 * HOUR, reminders.waiting.getValue("end").atEpochMillis)

            // Closed: nothing waits, a meal past it sets nothing.
            wait(hours = 6)
            tap("fasting:ate")
            assertTrue(reminders.waiting.isEmpty())
        }
    }

    @Test
    fun thePermissionIsAskedAtTheFirstStartAndARefusalStillTimes() {
        val reminders = FakeReminders(permission = PushPermission.Off, grantOnAsk = false)
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            click("fasting:start")
            assertEquals(1, reminders.asked)
            assertTrue(reminders.waiting.isEmpty())
            assertShown("fasting:notifications-off")
            assertNotNull(fasting.active())
        }
    }

    @Test
    fun allowedAfterwardsTheRemindersAreSet() {
        val reminders = FakeReminders(permission = PushPermission.Off)
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            at(12)
            click("fasting:start")
            assertEquals(setOf("before", "end"), reminders.waiting.keys)
        }
    }

    @Test
    fun withoutRemindersThereIsNoLineAboutThem() = runAppTest(FastingApp()) {
        click("fasting:start")
        assertAbsent("fasting:notifications-off")
        assertAbsent("fasting:notifications-on")
    }

    @Test
    fun theRemindersSpeakTheAppsLanguage() {
        val reminders = FakeReminders()
        runAppTest(FastingApp(), prepare = { phone(reminders)(it); it.locale.langTag.value = "en" }) {
            at(12)
            click("fasting:start")
            assertEquals("Eating window closed", reminders.waiting.getValue("end").title)
            assertEquals("One hour left to eat", reminders.waiting.getValue("before").title)
        }
    }
}
