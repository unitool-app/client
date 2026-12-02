@file:OptIn(ExperimentalLayoutApi::class)

package cx.m42.apps.fasting

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Bell
import com.composables.icons.lucide.BellOff
import com.composables.icons.lucide.ChartBar
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.NotebookPen
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Sun
import com.composables.icons.lucide.Utensils
import cx.m42.superizer.kit.AppSections
import cx.m42.superizer.kit.BarChart
import cx.m42.superizer.kit.Button
import cx.m42.superizer.kit.ButtonSize
import cx.m42.superizer.kit.ButtonVariant
import cx.m42.superizer.kit.Chip
import cx.m42.superizer.kit.Dialog
import cx.m42.superizer.kit.DialogActions
import cx.m42.superizer.kit.Field
import cx.m42.superizer.kit.Menu
import cx.m42.superizer.kit.MenuItem
import cx.m42.superizer.kit.EmptyState
import cx.m42.superizer.kit.FactRow
import cx.m42.superizer.kit.Grid
import cx.m42.superizer.kit.Icon
import cx.m42.superizer.kit.Item
import cx.m42.superizer.kit.ItemGroup
import cx.m42.superizer.kit.ItemSeparator
import cx.m42.superizer.kit.Kit
import cx.m42.superizer.kit.Page
import cx.m42.superizer.kit.PageHeader
import cx.m42.superizer.kit.PageWidth
import cx.m42.superizer.kit.Panel
import cx.m42.superizer.kit.Pill
import cx.m42.superizer.kit.QtyStepper
import cx.m42.superizer.kit.Ring
import cx.m42.superizer.kit.SectionItem
import cx.m42.superizer.kit.Stat
import cx.m42.superizer.kit.Text
import cx.m42.superizer.kit.TextVariant
import cx.m42.superizer.kit.Tone
import cx.m42.superizer.kit.kitClickable
import cx.m42.superizer.kit.palette
import cx.m42.superizer.push.PushPermission
import cx.m42.superizer.runtime.LocalAppRuntime
import kotlinx.coroutines.delay

private const val TAG = FastingApp.ID

/**
 * Two sections on Superizer's ui-kit: «Сегодня» — the eating window as it goes, «Поел» and the
 * fasting after it; «Статистика» — the week as a sleep-style chart and the logbook under it.
 */
@Composable
internal fun FastingScreen(instance: FastingInstance) {
    val runtime = LocalAppRuntime.current
    val langTag by runtime.locale.langTag.collectAsState()
    val strings = remember(langTag) { runtime.locale.pick(FastingStringTables, FastingStringsEn) }
    val loaded by instance.loaded.collectAsState()
    val section by instance.section.collectAsState()

    // While the page is on screen, as the 2FA codes tick: nothing runs once the app is closed.
    LaunchedEffect(instance) {
        while (true) {
            delay(FastingInstance.TICK)
            instance.tick()
        }
    }

    if (!loaded) {
        Box(Modifier.fillMaxSize())
        return
    }
    val items = remember(strings) {
        listOf(
            SectionItem(Section.Today.id, strings.today, Lucide.Sun),
            SectionItem(Section.Stats.id, strings.stats, Lucide.ChartBar),
        )
    }
    AppSections(items, section.id, { instance.open(Section.byId(it)) }) {
        Page(PageWidth.Narrow) {
            when (section) {
                Section.Today -> {
                    PageHeader(strings.today)
                    TodaySection(instance, strings)
                }
                Section.Stats -> {
                    PageHeader(strings.stats, description = strings.lastWeek)
                    StatsSection(instance, strings)
                }
            }
        }
    }
}

// -------------------------------------------------------------------- today

@Composable
private fun TodaySection(instance: FastingInstance, strings: FastingStrings) {
    // Read so that a tap or a tick recomposes what active() decides.
    instance.log.collectAsState().value
    instance.now.collectAsState().value
    val day = instance.active()
    if (day != null) {
        Window(instance, strings, day)
    } else {
        Fasting(instance, strings)
        Panel(title = strings.plan) {
            PlanPicker(instance, strings)
            TimedButton(
                strings.startEating,
                Lucide.Utensils,
                "$TAG:start",
                ButtonVariant.Default,
                instance,
                strings,
                strings.startedWhen,
                instance::startProblem,
            ) { at -> if (at == null) instance.startEating() else instance.startEating(at) }
            Text(strings.notStarted + " " + strings.holdHint + ".", variant = TextVariant.Muted)
        }
    }
    NotificationLine(instance, strings)
}

/** With no window open: how long the fasting has gone on since the last one closed. */
@Composable
private fun Fasting(instance: FastingInstance, strings: FastingStrings) {
    val now by instance.now.collectAsState()
    val last = instance.lastClosed() ?: return
    val since = last.actualEnd
    Panel {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(strings.fastingNow, variant = TextVariant.Muted)
            Text(formatDuration(now - since, strings.h, strings.min), Modifier.testTag("$TAG:fasting"), variant = TextVariant.H2)
            Text(strings.windowClosed + " " + at(instance, strings, since, now), variant = TextVariant.Muted)
        }
    }
}

@Composable
private fun Window(instance: FastingInstance, strings: FastingStrings, day: Day) {
    val now by instance.now.collectAsState()
    var editing by remember { mutableStateOf(false) }
    fun duration(millis: Long) = formatDuration(millis, strings.h, strings.min)
    val open = now < day.plannedEnd
    val planMillis = day.planHours * HOUR

    Panel {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Ring(
                if (open) ((now - day.start).toFloat() / planMillis).coerceIn(0f, 1f) else 1f,
                size = 200.dp,
                stroke = 12.dp,
                color = when {
                    day.overrun -> Kit.colors.destructive
                    open -> Kit.palette.brand
                    else -> Kit.colors.success
                },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (open) {
                        Text(strings.windowOpen, variant = TextVariant.Muted)
                        Text(duration(day.plannedEnd - now), Modifier.testTag("$TAG:left"), variant = TextVariant.H3, textAlign = TextAlign.Center)
                        Text(strings.ofPlan(day.planHours), variant = TextVariant.Muted)
                    } else {
                        Text(strings.fastingNow, variant = TextVariant.Muted)
                        Text(duration(now - day.actualEnd), Modifier.testTag("$TAG:fasting"), variant = TextVariant.H3, textAlign = TextAlign.Center)
                        Text(strings.windowClosed, variant = TextVariant.Muted)
                    }
                }
            }
            if (day.overrun) {
                Text(strings.over(duration(day.over)), Modifier.testTag("$TAG:over"), color = Kit.colors.destructive)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FactRow(strings.started, at(instance, strings, day.start, now), Modifier.read("$TAG:started"))
            FactRow(strings.planUntil, at(instance, strings, day.plannedEnd, now), Modifier.read("$TAG:plan-until"))
            FactRow(
                strings.actual,
                duration(day.window),
                Modifier.read("$TAG:actual"),
                trailing = if (day.overrun) {
                    { Text(duration(day.window), color = Kit.colors.destructive) }
                } else {
                    null
                },
            )
            if (day.meals.isNotEmpty()) {
                FactRow(strings.meals, strings.times(day.meals.size), Modifier.read("$TAG:meals"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (meal in day.meals) {
                        Pill(formatTime(meal, instance.offsetAt(meal)), if (meal > day.plannedEnd) Tone.Danger else Tone.Neutral, icon = Lucide.Utensils)
                    }
                }
            }
        }
        TimedButton(
            strings.ate,
            Lucide.Plus,
            "$TAG:ate",
            if (open) ButtonVariant.Secondary else ButtonVariant.Default,
            instance,
            strings,
            strings.ateWhen,
            instance::mealProblem,
        ) { at -> if (at == null) instance.ate() else instance.ate(at) }
        Text(strings.holdHint, Modifier.fillMaxWidth(), variant = TextVariant.Muted, textAlign = TextAlign.Center)
        if (!editing) {
            Button(strings.changeStart, { editing = true }, Modifier.fillMaxWidth().testTag("$TAG:change-start"), variant = ButtonVariant.Ghost, size = ButtonSize.Sm)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                for ((label, minutes) in listOf("−1 ${strings.h}" to -60, "−15 ${strings.min}" to -15, "+15 ${strings.min}" to 15, "+1 ${strings.h}" to 60)) {
                    Button(label, { instance.shiftStart(minutes) }, Modifier.weight(1f).testTag("$TAG:shift:$minutes"), variant = ButtonVariant.Outline, size = ButtonSize.Sm)
                }
            }
            Button(strings.done, { editing = false }, Modifier.fillMaxWidth().testTag("$TAG:change-done"), variant = ButtonVariant.Ghost, size = ButtonSize.Sm)
        }
    }
    Panel(title = strings.plan) { PlanPicker(instance, strings) }
}

/**
 * «Начал есть» and «Поел» (D709): a tap is now; a long press opens «Сейчас» and «Указать время…»,
 * and the second asks for a time in the past — today's, or yesterday's if today's is still ahead.
 * [onAt] gets null for now.
 */
@Composable
private fun TimedButton(
    text: String,
    icon: ImageVector,
    tag: String,
    variant: ButtonVariant,
    instance: FastingInstance,
    strings: FastingStrings,
    question: String,
    problem: (Long) -> TimeProblem?,
    onAt: (Long?) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Button(
            text,
            { onAt(null) },
            Modifier.fillMaxWidth().longPress(strings.pickTime) { menu = true }.testTag(tag),
            variant = variant,
            size = ButtonSize.Lg,
            leadingIcon = icon,
        )
        Menu(menu, { menu = false }, alignEnd = false, width = 240.dp) {
            MenuItem(strings.now, {
                menu = false
                onAt(null)
            }, icon = Lucide.Clock)
            MenuItem(strings.pickTime, {
                menu = false
                typing = true
            }, icon = Lucide.History)
        }
    }
    if (typing) {
        TimeDialog(instance, strings, question, problem, onSave = {
            typing = false
            onAt(it)
        }, onDismiss = { typing = false })
    }
}

@Composable
private fun TimeDialog(
    instance: FastingInstance,
    strings: FastingStrings,
    title: String,
    problem: (Long) -> TimeProblem?,
    onSave: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val now = remember { instance.now.value }
    val today = localDay(now, instance.offsetAt(now))
    fun clock(t: Long) = formatTime(t, instance.offsetAt(t))
    fun at(t: Long) = strings.at(localDay(t, instance.offsetAt(t)), today, clock(t))
    var text by remember { mutableStateOf(clock(now)) }
    var focused by remember { mutableStateOf(false) }
    // The sheet is a popup with a focus of its own: its manager is the one read inside it, not here.
    val sheetFocus = remember { arrayOfNulls<FocusManager>(1) }
    val putAway: () -> Unit = { sheetFocus[0]?.clearFocus() }
    val minute = parseClock(text)
    val chosen = minute?.let { lastAt(it, now, instance::offsetAt) }
    val error = when (val issue = if (chosen == null) TimeProblem.Unreadable else problem(chosen)) {
        null -> null
        // Half typed is not an error yet; Save stays off all the same.
        TimeProblem.Unreadable -> if (focused) null else strings.unreadable
        is TimeProblem.BeforeStart -> strings.beforeStart(at(issue.start))
        is TimeProblem.BeforeLastDay -> strings.beforeLastDay(at(issue.end))
        is TimeProblem.AfterFirstMeal -> strings.beforeStart(at(issue.meal))
    }
    // The number pad of an iPhone has no key that closes it, so the dim and back first put the
    // keyboard away and only then close the sheet (D710); «Отмена» closes it at once.
    Dialog(
        { if (focused) putAway() else onDismiss() },
        title,
        icon = Lucide.Clock,
        footer = {
            DialogActions(strings.save, { chosen?.let(onSave) }, strings.cancel, onDismiss, enabled = chosen != null && error == null)
        },
    ) {
        sheetFocus[0] = LocalFocusManager.current
        Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures { putAway() } }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Field(strings.timeLabel, description = chosen?.let { strings.willBe(at(it)) } ?: strings.timeHint, error = error) {
                TimeInput(
                    text,
                    { text = it },
                    onFocus = { focused = it },
                    onClose = putAway,
                    Modifier.fillMaxWidth().testTag("$TAG:time"),
                    isInvalid = error != null,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((label, minutes) in listOf("−15 ${strings.min}" to 15, "−30 ${strings.min}" to 30, "−1 ${strings.h}" to 60, "−2 ${strings.h}" to 120)) {
                    Chip(label, selected = false, onClick = {
                        putAway()
                        text = clock((chosen ?: now) - minutes * MINUTE)
                    }, modifier = Modifier.testTag("$TAG:time:-$minutes"))
                }
            }
        }
    }
}

/**
 * A time as «HH:MM» (D710): digits only, the colon put in by itself ([maskClock]), the cursor always
 * at the end. A tap empties it for a new time — the old one stays as the placeholder and comes back if
 * nothing readable was typed. Four digits typed close the keyboard; Done on the keyboard does too.
 * Drawn like the kit's [Input], which takes neither a cursor nor a mask.
 */
@Composable
private fun TimeInput(
    value: String,
    onValueChange: (String) -> Unit,
    onFocus: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    isInvalid: Boolean = false,
) {
    val c = Kit.colors
    val shape = Kit.shapes.md
    var focused by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf(value) }
    // The focus is lost from inside onValueChange, before a new value is composed: read the latest.
    val latest = remember { arrayOf(value) }
    latest[0] = value
    val style = Kit.typography.p.copy(color = c.foreground)
    BasicTextField(
        value = TextFieldValue(value, TextRange(value.length)),
        onValueChange = { typed ->
            // Only typing counts: a tap moving the cursor sends the text unchanged, and the tap that
            // focused the field sends the time it showed before it was emptied — taken as four digits,
            // that would put the keyboard straight away again.
            if (typed.text == latest[0] || (latest[0].isEmpty() && typed.text == before)) return@BasicTextField
            val masked = maskClock(typed.text, grew = typed.text.length > value.length) ?: return@BasicTextField
            latest[0] = masked
            onValueChange(masked)
            if (masked.length == 5) onClose()
        },
        modifier = modifier
            .onFocusChanged { state ->
                if (state.isFocused == focused) return@onFocusChanged
                focused = state.isFocused
                if (focused) {
                    before = latest[0]
                    latest[0] = ""
                    onValueChange("")
                } else {
                    val minute = parseClock(latest[0])
                    onValueChange(if (minute == null) before else formatMinute(minute))
                }
                onFocus(focused)
            },
        textStyle = style,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onClose() }),
        cursorBrush = SolidColor(c.foreground),
        decorationBox = { field ->
            Box(
                Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(shape)
                    .background(c.background)
                    .border(if (focused) 2.dp else 1.dp, if (isInvalid) c.destructive else if (focused) c.ring else c.input, shape)
                    .padding(horizontal = Kit.spacing.md, vertical = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(before.ifEmpty { "13:30" }, Modifier.clearAndSetSemantics {}, variant = TextVariant.Muted)
                }
                field()
            }
        },
    )
}

private fun formatMinute(minute: Int): String =
    "${(minute / 60).toString().padStart(2, '0')}:${(minute % 60).toString().padStart(2, '0')}"

/**
 * A long press on a kit [Button], which has none of its own: watched before the button sees the
 * touch, and once it fires the rest of the touch is taken so the button does not click as well.
 * Said to a screen reader as the button's long-click action, [label].
 */
private fun Modifier.longPress(label: String, action: () -> Unit): Modifier =
    semantics {
        onLongClick(label) {
            action()
            true
        }
    }.pointerInput(action) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                waitForUpOrCancellation(PointerEventPass.Initial)
                true
            }
            if (released == null) {
                action()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }

/** 2 · 4 · 6 · 8 · 10 h, or «Своё» with a stepper from 1 to 23 h (Q301). */
@Composable
private fun PlanPicker(instance: FastingInstance, strings: FastingStrings) {
    val plan by instance.plan.collectAsState()
    var custom by remember { mutableStateOf(plan !in PlanHours) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (hours in PlanHours) {
            Chip(
                strings.hours(hours),
                selected = !custom && hours == plan,
                onClick = {
                    custom = false
                    instance.setPlan(hours)
                },
                modifier = Modifier.testTag("$TAG:plan:$hours"),
            )
        }
        Chip(strings.custom, selected = custom, onClick = { custom = true }, modifier = Modifier.testTag("$TAG:plan:custom"))
    }
    if (custom) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QtyStepper(plan, instance::setPlan, Modifier.testTag("$TAG:plan:stepper"), min = CustomHours.first, max = CustomHours.last)
            Text(strings.h)
        }
    }
    // What the chosen interval means for today (D711): eating plan and the fasting that follows.
    instance.log.collectAsState().value
    val day = instance.active()
    val range = day?.let { formatTime(it.start, instance.offsetAt(it.start)) + "–" + formatTime(it.plannedEnd, instance.offsetAt(it.plannedEnd)) }
    Text(strings.todaysPlan(plan, 24 - plan, range), Modifier.testTag("$TAG:plan-line"), variant = TextVariant.Muted)
}

/** Nothing on desktop and the web; a quiet line on a phone (D684). */
@Composable
private fun NotificationLine(instance: FastingInstance, strings: FastingStrings) {
    val permission by instance.permission.collectAsState()
    val (icon, text, tag) = when (permission) {
        PushPermission.Blocked, PushPermission.Off -> Triple(Lucide.BellOff, strings.notificationsOff, "$TAG:notifications-off")
        PushPermission.Granted -> Triple(Lucide.Bell, strings.notificationsOn, "$TAG:notifications-on")
        else -> return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (permission == PushPermission.Granted) Modifier else Modifier.kitClickable(onClick = instance::enableNotifications))
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Icon(icon, null, size = 14.dp, tint = Kit.colors.mutedForeground)
        Text(text, variant = TextVariant.Muted)
    }
}

// -------------------------------------------------------------------- statistics

@Composable
private fun StatsSection(instance: FastingInstance, strings: FastingStrings) {
    val log by instance.log.collectAsState()
    val now by instance.now.collectAsState()
    val week = remember(log, now) { week(log, now, instance::offsetAt) }
    fun duration(millis: Long) = formatDuration(millis, strings.h, strings.min)

    Grid(columns = 2, gap = 12.dp, spans = listOf(1, 1, 2)) {
        Stat(
            strings.avgWindow,
            duration(week.averageWindow),
            Modifier.read("$TAG:stat:window"),
            hint = if (week.averageOver > 0) strings.overOnAverage(duration(week.averageOver)) else null,
            tone = if (week.averageOver > 0) Tone.Danger else Tone.Neutral,
        )
        Stat(strings.avgFasting, duration(week.averageFasting), Modifier.read("$TAG:stat:fasting"))
        Stat(
            strings.daysOnPlan,
            strings.of(week.onPlan, week.logged),
            Modifier.read("$TAG:stat:on-plan"),
            tone = if (week.logged > 0 && week.onPlan == week.logged) Tone.Success else Tone.Neutral,
        )
    }
    Panel(title = strings.windowsChart, description = strings.windowsHint) {
        WindowsChart(week, now, instance::offsetAt, strings, Modifier.testTag("$TAG:windows"))
    }
    Panel(title = strings.fastingChart) {
        BarChart(
            week.entries.map { (it?.fasting ?: 0L).toFloat() / HOUR },
            week.days.map { strings.weekdays[weekday(it)] },
            Modifier.testTag("$TAG:fasting-chart"),
            height = 140.dp,
            color = Kit.colors.success,
            unit = " " + strings.h,
        )
    }
    Logbook(instance, strings)
}

@Composable
private fun Logbook(instance: FastingInstance, strings: FastingStrings) {
    val log by instance.log.collectAsState()
    val now by instance.now.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    fun duration(millis: Long) = formatDuration(millis, strings.h, strings.min)

    if (log.isEmpty()) {
        EmptyState(Lucide.NotebookPen, strings.emptyLog, strings.emptyLogHint, Modifier.testTag("$TAG:empty-log"))
        return
    }
    ItemGroup(title = strings.logbook) {
        log.forEachIndexed { index, day ->
            if (index > 0) ItemSeparator()
            val o = instance::offsetAt
            val parts = buildList {
                add(strings.planOf(day.planHours))
                add(strings.actualOf(duration(day.window)))
                add(strings.fastingOf(duration(day.fasting)))
                if (day.meals.isNotEmpty()) add(strings.ateTimes(day.meals.size))
            }
            Item(
                strings.dayTitle(localDay(day.start, o(day.start))) + " · " +
                    formatTime(day.start, o(day.start)) + "–" + formatTime(day.actualEnd, o(day.actualEnd)),
                Modifier.testTag("$TAG:day:$index"),
                description = parts.joinToString(" · "),
                onClick = { selected = if (selected == day.id) null else day.id },
                trailing = when {
                    selected == day.id -> {
                        {
                            Button(
                                strings.deleteDay,
                                {
                                    selected = null
                                    instance.deleteDay(day.id)
                                },
                                Modifier.testTag("$TAG:day:$index:delete"),
                                variant = ButtonVariant.Destructive,
                                size = ButtonSize.Sm,
                            )
                        }
                    }
                    day.overrun -> { { Pill("+" + duration(day.over), Tone.Danger) } }
                    day.plannedEnd <= now -> { { Pill(strings.onPlan, Tone.Success) } }
                    else -> null
                },
            )
        }
    }
}

private fun at(instance: FastingInstance, strings: FastingStrings, epoch: Long, now: Long): String =
    strings.at(localDay(epoch, instance.offsetAt(epoch)), localDay(now, instance.offsetAt(now)), formatTime(epoch, instance.offsetAt(epoch)))

/** A tag on a row that is read as one: its texts merged, as a screen reader says them. */
private fun Modifier.read(tag: String): Modifier = semantics(mergeDescendants = true) {}.testTag(tag)
