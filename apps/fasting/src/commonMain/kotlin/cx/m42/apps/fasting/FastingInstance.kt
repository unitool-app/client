package cx.m42.apps.fasting

import androidx.compose.runtime.Composable
import cx.m42.superizer.app.AppInstance
import cx.m42.superizer.push.PushPermission
import cx.m42.superizer.runtime.InstanceRuntime
import cx.m42.superizer.runtime.Reminders
import cx.m42.superizer.runtime.getJson
import cx.m42.superizer.runtime.setJson
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The logbook of eating windows (.ai-notes/fasting-log): one [Day] per «Начал есть», newest first,
 * and the window picked for the next one.
 *
 * Everything lives in `runtime.storage` and is written after every tap. The reminders follow the
 * newest day: every change cancels both and sets them again from what is stored.
 */
internal class FastingInstance(
    private val runtime: InstanceRuntime,
    private val offset: (Long) -> Long = ::localUtcOffsetMillis,
) : AppInstance() {

    private val strings get() = runtime.locale.pick(FastingStringTables, FastingStringsEn)

    /** Null on desktop and the web: there the app is a timer and says nothing about notifications. */
    private val reminders: Reminders? = runtime.service(Reminders.Key)

    private val _log = MutableStateFlow<List<Day>>(emptyList())
    val log: StateFlow<List<Day>> get() = _log.asStateFlow()

    private val _plan = MutableStateFlow(DEFAULT_PLAN_HOURS)
    val plan: StateFlow<Int> get() = _plan.asStateFlow()

    private val _now = MutableStateFlow(runtime.clock.now())
    val now: StateFlow<Long> get() = _now.asStateFlow()

    /** Null where there are no reminders at all. */
    private val _permission = MutableStateFlow<PushPermission?>(null)
    val permission: StateFlow<PushPermission?> get() = _permission.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> get() = _loaded.asStateFlow()

    private val _section = MutableStateFlow(Section.Today)
    val section: StateFlow<Section> get() = _section.asStateFlow()

    private val writing = Mutex()

    override suspend fun onLaunch() {
        // The fasts of 1.0 and 1.1 are not carried over (Q305).
        for (key in OLD_KEYS) runtime.storage.remove(key)
        _log.value = runtime.storage.getJson<List<Day>>(KEY_DAYS).orEmpty()
        _plan.value = runtime.storage.getJson<Int>(KEY_PLAN)?.takeIf { it in CustomHours } ?: DEFAULT_PLAN_HOURS
        _permission.value = reminders?.permission()
        _loaded.value = true
        runtime.analytics.screen(FastingApp.ID)
    }

    /** What "now" the screen shows; the screen's ticker calls it, and a test after moving the clock. */
    fun tick() {
        _now.value = runtime.clock.now()
    }

    fun offsetAt(epochMillis: Long): Long = offset(epochMillis)

    fun open(section: Section) {
        _section.value = section
    }

    /**
     * The day «Поел» goes to: the newest, while it is still its local day or its planned window has
     * not closed yet (a window across midnight, D705).
     */
    fun active(): Day? {
        val last = _log.value.firstOrNull() ?: return null
        val now = _now.value
        val sameDay = localDay(last.start, offset(last.start)) == localDay(now, offset(now))
        return last.takeIf { sameDay || now < it.plannedEnd }
    }

    /** The day before the active one or, with none active, the newest: what the fasting runs from. */
    fun lastClosed(): Day? = _log.value.firstOrNull()?.takeIf { active() == null }

    // ---------------------------------------------------------------- actions

    /** The window for the next «Начал есть» and, while one is open, for today too. */
    fun setPlan(hours: Int) {
        if (hours !in CustomHours) return
        _plan.value = hours
        val today = active()
        if (today != null) replace(today.copy(planHours = hours)) else write()
    }

    /** What is wrong with starting the day at [at], or null if nothing. */
    fun startProblem(at: Long): TimeProblem? {
        val previous = _log.value.firstOrNull() ?: return null
        return if (at <= previous.lastMeal) TimeProblem.BeforeLastDay(previous.lastMeal) else null
    }

    /** What is wrong with a meal at [at] for the open day, or null if nothing. */
    fun mealProblem(at: Long): TimeProblem? {
        val day = active() ?: return null
        return if (at < day.start) TimeProblem.BeforeStart(day.start) else null
    }

    /**
     * «Начал есть», now or — from the long press — at a time typed in the past (D709). The first
     * time it also asks whether notifications may be shown (D684).
     */
    fun startEating(at: Long = runtime.clock.now()) {
        if (active() != null) return
        val now = runtime.clock.now()
        val start = at.coerceAtMost(now)
        if (startProblem(start) != null) return
        val day = Day(id = Random.nextLong().toULong().toString(36), start = start, planHours = _plan.value)
        _log.value = listOf(day) + _log.value
        changed()
        runtime.analytics.event("fasting_start", mapOf("plan" to _plan.value.toString()))
        val service = reminders ?: return
        runtime.scope.launch {
            if (service.permission() == PushPermission.Off) {
                _permission.value = service.enable()
                rearm()
            }
        }
    }

    /**
     * «Поел», now or at a time typed in the past (D709): written down; after the window it stretches
     * the day to this meal (Q302, Q303).
     */
    fun ate(at: Long = runtime.clock.now()) {
        val day = active() ?: return
        val meal = at.coerceAtMost(runtime.clock.now())
        if (mealProblem(meal) != null) return
        replace(day.copy(meals = (day.meals + meal).sorted()))
        runtime.analytics.event("fasting_ate", mapOf("over" to (meal > day.plannedEnd).toString(), "typed" to (at != runtime.clock.now()).toString()))
    }

    /** "Change the start" by [minutes] (D681), never into the future nor past a meal. */
    fun shiftStart(minutes: Int) {
        val day = active() ?: return
        val limit = day.meals.minOrNull() ?: runtime.clock.now()
        replace(day.copy(start = (day.start + minutes * MINUTE).coerceAtMost(minOf(limit, runtime.clock.now()))))
    }

    fun deleteDay(id: String) {
        _log.value = _log.value.filterNot { it.id == id }
        changed()
    }

    /** The line under the timer: the system's question while it can be asked, its settings after. */
    fun enableNotifications() {
        val service = reminders ?: return
        runtime.scope.launch {
            _permission.value = service.enable()
            rearm()
        }
    }

    // ---------------------------------------------------------------- storage and reminders

    private fun replace(day: Day) {
        _log.value = _log.value.map { if (it.id == day.id) day else it }
        changed()
    }

    private fun changed() {
        tick()
        write()
        runtime.scope.launch { rearm() }
    }

    private fun write() {
        val log = _log.value
        val plan = _plan.value
        runtime.scope.launch {
            writing.withLock {
                runtime.storage.setJson(KEY_DAYS, log)
                runtime.storage.setJson(KEY_PLAN, plan)
            }
        }
    }

    /** Both reminders from the open window: cancelled, then set again if it has not closed yet. */
    private suspend fun rearm() {
        val service = reminders ?: return
        _permission.value = service.permission()
        service.cancel(REMINDER_BEFORE)
        service.cancel(REMINDER_END)
        val day = _log.value.firstOrNull() ?: return
        val now = runtime.clock.now()
        if (day.plannedEnd <= now) return
        val words = strings
        val endText = formatTime(day.plannedEnd, offset(day.plannedEnd))
        val before = day.plannedEnd - BEFORE
        if (before > now) {
            service.schedule(REMINDER_BEFORE, before, words.beforeTitle(), words.beforeBody(endText))
        }
        service.schedule(REMINDER_END, day.plannedEnd, words.endTitle(), words.endBody(day.planHours))
    }

    @Composable
    override fun Content() {
        FastingScreen(this)
    }

    companion object {
        const val KEY_DAYS = "days"
        const val KEY_PLAN = "plan"
        val OLD_KEYS = listOf("current", "history", "goal")
        const val REMINDER_BEFORE = "before"
        const val REMINDER_END = "end"
        const val TICK = 20_000L
    }
}
