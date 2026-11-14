package cx.m42.apps.fasting

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.composeunstyled.Text
import cx.m42.superizer.push.PushPermission
import cx.m42.superizer.runtime.LocalAppRuntime
import cx.m42.superizer.theme.AppTheme
import cx.m42.superizer.ui.components.AppButton
import cx.m42.superizer.ui.components.ButtonSize
import cx.m42.superizer.ui.components.ButtonVariant
import cx.m42.superizer.ui.components.RowDivider
import kotlinx.coroutines.delay

private const val TAG = FastingApp.ID

/**
 * One page (D680): the goal and «Начал» when not fasting; the timer, «Поел» and «Закончил» while
 * fasting; the history under both.
 */
@Composable
internal fun FastingScreen(instance: FastingInstance) {
    val runtime = LocalAppRuntime.current
    val langTag by runtime.locale.langTag.collectAsState()
    val strings = remember(langTag) { runtime.locale.pick(FastingStringTables, FastingStringsEn) }
    val loaded by instance.loaded.collectAsState()
    val current by instance.current.collectAsState()

    // While the page is on screen, as the 2FA codes tick: nothing runs once the app is closed.
    LaunchedEffect(instance) {
        while (true) {
            delay(FastingInstance.TICK)
            instance.tick()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(AppTheme.pageBackground)) {
        if (!loaded) return@Box
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            Card {
                GoalPicker(instance, strings)
                Spacer(Modifier.height(16.dp))
                val fast = current
                if (fast == null) {
                    AppButton(
                        text = strings.start,
                        onClick = instance::start,
                        modifier = Modifier.fillMaxWidth().testTag("$TAG:start"),
                    )
                } else {
                    Timer(instance, strings, fast)
                }
                NotificationLine(instance, strings)
            }
            History(instance, strings)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalPicker(instance: FastingInstance, strings: FastingStrings) {
    val tokens = AppTheme
    val goal by instance.goal.collectAsState()
    Text(text = strings.goal, style = tokens.label, color = tokens.muted, modifier = Modifier.padding(bottom = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (hours in GoalHours) {
            AppButton(
                text = strings.goalButton(hours),
                onClick = { instance.setGoal(hours) },
                variant = if (hours == goal) ButtonVariant.Default else ButtonVariant.Outline,
                size = ButtonSize.Sm,
                modifier = Modifier.testTag("$TAG:goal:$hours"),
            )
        }
    }
}

@Composable
private fun Timer(instance: FastingInstance, strings: FastingStrings, fast: Fast) {
    val tokens = AppTheme
    val now by instance.now.collectAsState()
    var editing by remember { mutableStateOf(false) }
    val elapsed = (now - fast.start).coerceAtLeast(0)
    val goalMillis = fast.goalHours * HOUR
    val today = localDay(now, instance.offsetAt(now))
    fun at(epoch: Long) = strings.at(localDay(epoch, instance.offsetAt(epoch)), today, formatTime(epoch, instance.offsetAt(epoch)))
    fun duration(millis: Long) = formatDuration(millis, strings.h, strings.min)

    Text(
        text = strings.goingOn(duration(elapsed)),
        style = tokens.title,
        color = tokens.foreground,
        modifier = Modifier.testTag("$TAG:elapsed"),
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = if (elapsed >= goalMillis) strings.reached(duration(elapsed - goalMillis)) else strings.left(duration(goalMillis - elapsed)),
        style = tokens.body,
        color = if (elapsed >= goalMillis) tokens.success else tokens.foreground,
        modifier = Modifier.testTag("$TAG:left"),
    )
    Text(
        text = strings.startedAt(at(fast.start)) + " · " + strings.endsAt(at(fast.end)),
        style = tokens.label,
        color = tokens.muted,
        modifier = Modifier.padding(top = 2.dp).testTag("$TAG:times"),
    )
    if (fast.meals > 0) {
        Text(text = strings.meals(fast.meals), style = tokens.label, color = tokens.muted, modifier = Modifier.testTag("$TAG:meals"))
    }
    Spacer(Modifier.height(10.dp))
    Progress((elapsed.toFloat() / goalMillis).coerceIn(0f, 1f))
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppButton(
            text = strings.ate,
            onClick = instance::ate,
            variant = ButtonVariant.Secondary,
            modifier = Modifier.weight(1f).testTag("$TAG:ate"),
        )
        AppButton(
            text = strings.finish,
            onClick = instance::finish,
            modifier = Modifier.weight(1f).testTag("$TAG:finish"),
        )
    }
    if (!editing) {
        AppButton(
            text = strings.changeStart,
            onClick = { editing = true },
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Sm,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("$TAG:change-start"),
        )
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            for ((label, minutes) in listOf("−1 ${strings.h}" to -60, "−15 ${strings.min}" to -15, "+15 ${strings.min}" to 15, "+1 ${strings.h}" to 60)) {
                AppButton(
                    text = label,
                    onClick = { instance.shiftStart(minutes) },
                    variant = ButtonVariant.Outline,
                    size = ButtonSize.Sm,
                    modifier = Modifier.weight(1f).testTag("$TAG:shift:$minutes"),
                )
            }
        }
        AppButton(
            text = strings.done,
            onClick = { editing = false },
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Sm,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("$TAG:change-done"),
        )
    }
}

@Composable
private fun Progress(fraction: Float) {
    val tokens = AppTheme
    Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(tokens.surface)) {
        Box(modifier = Modifier.fillMaxWidth(fraction).height(8.dp).clip(RoundedCornerShape(4.dp)).background(tokens.primary))
    }
}

/** Nothing on desktop and the web; a quiet line on a phone (D684). */
@Composable
private fun NotificationLine(instance: FastingInstance, strings: FastingStrings) {
    val tokens = AppTheme
    val permission by instance.permission.collectAsState()
    val current by instance.current.collectAsState()
    when (permission) {
        PushPermission.Blocked, PushPermission.Off -> if (current != null) {
            Text(
                text = strings.notificationsOff,
                style = tokens.label,
                color = tokens.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clickable(role = Role.Button, onClick = instance::enableNotifications)
                    .testTag("$TAG:notifications-off"),
            )
        }
        PushPermission.Granted -> if (current != null) {
            Text(
                text = strings.notificationsOn,
                style = tokens.label,
                color = tokens.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("$TAG:notifications-on"),
            )
        }
        else -> Unit
    }
}

@Composable
private fun History(instance: FastingInstance, strings: FastingStrings) {
    val tokens = AppTheme
    val history by instance.history.collectAsState()
    var selected by remember { mutableStateOf<String?>(null) }
    val now by instance.now.collectAsState()
    val today = localDay(now, instance.offsetAt(now))

    Text(
        text = strings.history,
        style = tokens.label,
        color = tokens.muted,
        modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
    )
    if (history.isEmpty()) {
        Text(
            text = strings.noHistory,
            style = tokens.body,
            color = tokens.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(20.dp).testTag("$TAG:no-history"),
        )
        return
    }
    Card {
        history.forEachIndexed { index, record ->
            if (index > 0) RowDivider()
            fun at(epoch: Long) = strings.at(localDay(epoch, instance.offsetAt(epoch)), today, formatTime(epoch, instance.offsetAt(epoch)))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { selected = if (selected == record.id) null else record.id }
                    .padding(vertical = 8.dp)
                    .testTag("$TAG:record:$index"),
            ) {
                Text(text = "${at(record.firstStart)} → ${at(record.end)}", style = tokens.body, color = tokens.foreground)
                val parts = buildList {
                    add(formatDuration(record.duration, strings.h, strings.min) + if (record.reached) " ✓" else "")
                    add(strings.goalOf(record.goalHours))
                    if (record.meals > 0) add(strings.meals(record.meals))
                }
                Text(
                    text = parts.joinToString(" · "),
                    style = tokens.label,
                    color = if (record.reached) tokens.success else tokens.muted,
                    modifier = Modifier.testTag("$TAG:record:$index:summary"),
                )
                if (selected == record.id) {
                    Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        AppButton(
                            text = strings.deleteRecord,
                            onClick = {
                                selected = null
                                instance.deleteRecord(record.id)
                            },
                            variant = ButtonVariant.Destructive,
                            size = ButtonSize.Sm,
                            modifier = Modifier.testTag("$TAG:record:$index:delete"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    val tokens = AppTheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(tokens.radius))
            .background(tokens.background)
            .padding(16.dp),
    ) {
        content()
    }
}
