@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package cx.m42.apps.fasting

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollTo
import cx.m42.superizer.push.PushPermission
import cx.m42.superizer.runtime.Reminders
import cx.m42.superizer.testing.AppTestScope
import cx.m42.superizer.testing.FakeAppRuntime
import cx.m42.superizer.testing.FakeReminders
import cx.m42.superizer.testing.runAppTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

    private fun phone(reminders: FakeReminders): (FakeAppRuntime) -> Unit = { it.provide(Reminders.Key, reminders) }

    @Test
    fun theDefaultGoalIsTwelveHoursAndNothingIsGoingOn() = runAppTest(FastingApp()) {
        assertShown("fasting:start")
        assertShown("fasting:no-history")
        assertAbsent("fasting:finish")
        assertEquals(12, fasting.goal.value)
        assertEquals(listOf("fasting"), runtime.analytics.screens)
    }

    @Test
    fun startedAteFinishedEndUpInTheHistory() = runAppTest(FastingApp()) {
        click("fasting:goal:4")
        click("fasting:start")
        val began = runtime.clock.now()
        assertEquals(began, fasting.current.value?.start)
        assertNotNull(runtime.storage.entries[FastingInstance.KEY_CURRENT])

        wait(hours = 2)
        node("fasting:elapsed").assertTextEquals("Идёт 2 ч")
        node("fasting:left").assertTextEquals("Осталось 2 ч")

        // Ate two hours in: the count starts again, the first start stays.
        click("fasting:ate")
        assertEquals(began, fasting.current.value?.firstStart)
        assertEquals(runtime.clock.now(), fasting.current.value?.start)
        node("fasting:elapsed").assertTextEquals("Идёт 0 мин")
        node("fasting:meals").assertTextEquals("поел 1 раз")

        wait(hours = 4, minutes = 30)
        node("fasting:left").assertTextEquals("Цель достигнута, +30 мин")
        tap("fasting:finish")

        assertNull(fasting.current.value)
        assertNull(runtime.storage.entries[FastingInstance.KEY_CURRENT])
        val record = fasting.history.value.single()
        assertEquals(began, record.firstStart)
        assertEquals(4 * HOUR + 30 * MINUTE, record.duration)
        assertTrue(record.reached)
        node("fasting:record:0").assertTextContains("4 ч 30 мин ✓ · цель 4 ч · поел 1 раз")
        assertShown("fasting:start")
    }

    @Test
    fun theNewestFastIsOnTopAndOneCanBeDeleted() = runAppTest(FastingApp()) {
        click("fasting:start")
        wait(hours = 1)
        tap("fasting:finish")
        click("fasting:goal:24")
        click("fasting:start")
        wait(hours = 25)
        tap("fasting:finish")
        assertEquals(listOf(24, 12), fasting.history.value.map { it.goalHours })

        tap("fasting:record:1")
        tap("fasting:record:1:delete")
        assertEquals(listOf(24), fasting.history.value.map { it.goalHours })
        assertTrue("\"goalHours\":12" !in runtime.storage.entries.getValue(FastingInstance.KEY_HISTORY))
    }

    @Test
    fun theStartMovesBackButNotIntoTheFuture() = runAppTest(FastingApp()) {
        click("fasting:start")
        val began = runtime.clock.now()
        tap("fasting:change-start")
        tap("fasting:shift:-60")
        tap("fasting:shift:-15")
        assertEquals(began - 75 * MINUTE, fasting.current.value?.start)
        assertEquals(began - 75 * MINUTE, fasting.current.value?.firstStart)
        node("fasting:elapsed").assertTextEquals("Идёт 1 ч 15 мин")

        tap("fasting:shift:60")
        tap("fasting:shift:60")
        assertEquals(began, fasting.current.value?.start)
    }

    @Test
    fun theGoalAndTheFastSurviveARestart() {
        lateinit var stored: Map<String, String>
        runAppTest(FastingApp()) {
            click("fasting:goal:8")
            click("fasting:start")
            stored = runtime.storage.entries.toMap()
        }
        runAppTest(FastingApp(), prepare = { runtime -> stored.forEach { (k, v) -> runtime.storage.entries[k] = v } }) {
            assertEquals(8, fasting.goal.value)
            assertEquals(8, fasting.current.value?.goalHours)
            assertShown("fasting:finish")
        }
    }

    // ------------------------------------------------------------------ reminders

    @Test
    fun aFastSetsAReminderAnHourBeforeAndOneAtTheEnd() {
        val reminders = FakeReminders()
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            click("fasting:start")
            val end = runtime.clock.now() + 12 * HOUR
            assertEquals(end - HOUR, reminders.waiting.getValue("before").atEpochMillis)
            assertEquals(end, reminders.waiting.getValue("end").atEpochMillis)
            assertEquals("Голодание: 12 ч прошло", reminders.waiting.getValue("end").title)
            assertShown("fasting:notifications-on")

            // Ate: both move with the count.
            wait(hours = 3)
            click("fasting:ate")
            assertEquals(runtime.clock.now() + 12 * HOUR, reminders.waiting.getValue("end").atEpochMillis)

            // A shorter goal with less than an hour left: only the one at the end.
            wait(hours = 3, minutes = 30)
            click("fasting:goal:4")
            assertEquals(setOf("end"), reminders.waiting.keys)

            tap("fasting:finish")
            assertTrue(reminders.waiting.isEmpty())
        }
    }

    @Test
    fun thePermissionIsAskedAtTheFirstStartAndARefusalStillTimes() {
        val reminders = FakeReminders(permission = PushPermission.Off, grantOnAsk = false)
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            assertAbsent("fasting:notifications-off")
            click("fasting:start")
            assertEquals(1, reminders.asked)
            assertTrue(reminders.waiting.isEmpty())
            assertShown("fasting:notifications-off")
            assertNotNull(fasting.current.value)
        }
    }

    @Test
    fun allowedAfterwardsTheRemindersAreSet() {
        val reminders = FakeReminders(permission = PushPermission.Off)
        runAppTest(FastingApp(), prepare = phone(reminders)) {
            click("fasting:start")
            assertEquals(setOf("before", "end"), reminders.waiting.keys)
            assertShown("fasting:notifications-on")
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
            click("fasting:start")
            assertEquals("Fasting: 12 h done", reminders.waiting.getValue("end").title)
            assertEquals("One hour left", reminders.waiting.getValue("before").title)
            assertTrue(reminders.waiting.getValue("end").body.startsWith("You can eat. Started "))
        }
    }
}
