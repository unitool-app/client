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
 * The fast going on, the finished ones, and the goal picked for the next one.
 *
 * Everything lives in `runtime.storage` and is written after every tap; nothing is a session
 * snapshot (D686). The reminders follow the fast: every change cancels both and sets them again
 * from what is stored, so there is one place that decides when they go off.
 */
internal class FastingInstance(
    private val runtime: InstanceRuntime,
    private val offset: (Long) -> Long = ::localUtcOffsetMillis,
) : AppInstance() {

    private val strings get() = runtime.locale.pick(FastingStringTables, FastingStringsEn)

    /** Null on desktop and the web: there the app is a timer and says nothing about notifications. */
    private val reminders: Reminders? = runtime.service(Reminders.Key)

    private val _current = MutableStateFlow<Fast?>(null)
    val current: StateFlow<Fast?> get() = _current.asStateFlow()

    private val _history = MutableStateFlow<List<FastRecord>>(emptyList())
    val history: StateFlow<List<FastRecord>> get() = _history.asStateFlow()

    private val _goal = MutableStateFlow(DEFAULT_GOAL_HOURS)
    val goal: StateFlow<Int> get() = _goal.asStateFlow()

    private val _now = MutableStateFlow(runtime.clock.now())
    val now: StateFlow<Long> get() = _now.asStateFlow()

    /** Null where there are no reminders at all. */
    private val _permission = MutableStateFlow<PushPermission?>(null)
    val permission: StateFlow<PushPermission?> get() = _permission.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> get() = _loaded.asStateFlow()

    private val writing = Mutex()

    override suspend fun onLaunch() {
        _current.value = runtime.storage.getJson<Fast>(KEY_CURRENT)
        _history.value = runtime.storage.getJson<List<FastRecord>>(KEY_HISTORY).orEmpty()
        _goal.value = runtime.storage.getJson<Int>(KEY_GOAL)?.takeIf { it in GoalHours } ?: DEFAULT_GOAL_HOURS
        _permission.value = reminders?.permission()
        _loaded.value = true
        runtime.analytics.screen(FastingApp.ID)
    }

    /** What "now" the screen shows; the screen's ticker calls it, and a test after moving the clock. */
    fun tick() {
        _now.value = runtime.clock.now()
    }

    fun offsetAt(epochMillis: Long): Long = offset(epochMillis)

    // ---------------------------------------------------------------- actions

    fun setGoal(hours: Int) {
        if (hours !in GoalHours) return
        _goal.value = hours
        val fast = _current.value
        save(fast?.copy(goalHours = hours))
    }

    /** «Начал». The first time it also asks whether notifications may be shown (D684). */
    fun start() {
        if (_current.value != null) return
        val now = runtime.clock.now()
        save(Fast(firstStart = now, start = now, goalHours = _goal.value))
        runtime.analytics.event("fasting_start", mapOf("goal" to _goal.value.toString()))
        val service = reminders ?: return
        runtime.scope.launch {
            if (service.permission() == PushPermission.Off) {
                _permission.value = service.enable()
                rearm()
            }
        }
    }

    /** «Поел»: the count starts again from now, with the same goal (D691). */
    fun ate() {
        val fast = _current.value ?: return
        save(fast.copy(start = runtime.clock.now(), meals = fast.meals + 1))
    }

    /** «Закончил»: into the history, newest on top. */
    fun finish() {
        val fast = _current.value ?: return
        val record = FastRecord(
            id = Random.nextLong().toULong().toString(36),
            firstStart = fast.firstStart,
            start = fast.start,
            end = maxOf(runtime.clock.now(), fast.start),
            goalHours = fast.goalHours,
            meals = fast.meals,
        )
        _history.value = listOf(record) + _history.value
        save(null)
        runtime.analytics.event("fasting_finish", mapOf("reached" to record.reached.toString()))
    }

    /** "Change the start" by [minutes] (D681), never into the future. Before any «Поел» the fast's first start moves with it. */
    fun shiftStart(minutes: Int) {
        val fast = _current.value ?: return
        val now = runtime.clock.now()
        val moved = (fast.start + minutes * MINUTE).coerceAtMost(now)
        val first = if (fast.meals == 0) moved else minOf(fast.firstStart, moved)
        save(fast.copy(start = moved, firstStart = first))
    }

    fun deleteRecord(id: String) {
        _history.value = _history.value.filterNot { it.id == id }
        write()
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

    private fun save(fast: Fast?) {
        _current.value = fast
        tick()
        write()
        runtime.scope.launch { rearm() }
    }

    private fun write() {
        val fast = _current.value
        val history = _history.value
        val goal = _goal.value
        runtime.scope.launch {
            writing.withLock {
                if (fast == null) runtime.storage.remove(KEY_CURRENT) else runtime.storage.setJson(KEY_CURRENT, fast)
                runtime.storage.setJson(KEY_HISTORY, history)
                runtime.storage.setJson(KEY_GOAL, goal)
            }
        }
    }

    /** Both reminders from the fast as it is now: cancelled, then set again if there is still time. */
    private suspend fun rearm() {
        val service = reminders ?: return
        _permission.value = service.permission()
        service.cancel(REMINDER_BEFORE)
        service.cancel(REMINDER_END)
        val fast = _current.value ?: return
        val now = runtime.clock.now()
        if (fast.end <= now) return
        val words = strings
        val endText = formatTime(fast.end, offset(fast.end))
        // "today" as it will be when the reminder is read, not when it is set.
        val startText = words.at(
            localDay(fast.start, offset(fast.start)),
            localDay(fast.end, offset(fast.end)),
            formatTime(fast.start, offset(fast.start)),
        )
        val before = fast.end - BEFORE
        if (before > now) {
            service.schedule(REMINDER_BEFORE, before, words.beforeTitle(), words.beforeBody(fast.goalHours, endText))
        }
        service.schedule(REMINDER_END, fast.end, words.endTitle(fast.goalHours), words.endBody(startText))
    }

    @Composable
    override fun Content() {
        FastingScreen(this)
    }

    companion object {
        const val KEY_CURRENT = "current"
        const val KEY_HISTORY = "history"
        const val KEY_GOAL = "goal"
        const val REMINDER_BEFORE = "before"
        const val REMINDER_END = "end"
        const val TICK = 20_000L
    }
}
