@file:OptIn(ExperimentalLayoutApi::class)

package cx.m42.apps.morse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Antenna
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Delete
import com.composables.icons.lucide.Ear
import com.composables.icons.lucide.Hand
import com.composables.icons.lucide.Lightbulb
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Network
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Type
import com.composables.icons.lucide.X
import cx.m42.superizer.kit.AppSections
import cx.m42.superizer.kit.Button
import cx.m42.superizer.kit.ButtonSize
import cx.m42.superizer.kit.ButtonVariant
import cx.m42.superizer.kit.ChoiceTile
import cx.m42.superizer.kit.CopyValue
import cx.m42.superizer.kit.Grid
import cx.m42.superizer.kit.Icon
import cx.m42.superizer.kit.IconButton
import cx.m42.superizer.kit.Input
import cx.m42.superizer.kit.Item
import cx.m42.superizer.kit.ItemGroup
import cx.m42.superizer.kit.ItemSeparator
import cx.m42.superizer.kit.Kit
import cx.m42.superizer.kit.Meter
import cx.m42.superizer.kit.Notice
import cx.m42.superizer.kit.Page
import cx.m42.superizer.kit.PageWidth
import cx.m42.superizer.kit.Panel
import cx.m42.superizer.kit.Pill
import cx.m42.superizer.kit.QtyStepper
import cx.m42.superizer.kit.SectionItem
import cx.m42.superizer.kit.SwitchItem
import cx.m42.superizer.kit.Tabs
import cx.m42.superizer.kit.Text
import cx.m42.superizer.kit.TextVariant
import cx.m42.superizer.kit.Tone
import cx.m42.superizer.kit.kitClickable
import cx.m42.superizer.kit.textStyles
import cx.m42.superizer.runtime.LocalAppRuntime

/**
 * The app's one screen: four sections under [AppSections], each a [Page] of kit components. The
 * chart and the key are the two things drawn here by hand — the kit has neither.
 */
@Composable
internal fun MorseScreen(app: MorseInstance) {
    val runtime = LocalAppRuntime.current
    val langTag by runtime.locale.langTag.collectAsState()
    val strings = remember(langTag) { runtime.locale.pick(MorseStringTables, MorseStringsEn) }
    val section by app.section.collectAsState()

    val items = remember(strings) {
        listOf(
            SectionItem(Section.Chart.id, strings.chart, Lucide.Network),
            SectionItem(Section.Text.id, strings.text, Lucide.Type),
            SectionItem(Section.Key.id, strings.key, Lucide.Hand),
            SectionItem(Section.Learn.id, strings.learn, Lucide.Lightbulb),
        )
    }
    AppSections(items, section.id, { app.open(Section.byId(it)) }) {
        Page(PageWidth.Narrow) {
            when (section) {
                Section.Chart -> ChartSection(app, strings)
                Section.Text -> TextSection(app, strings)
                Section.Key -> KeySection(app, strings)
                Section.Learn -> LearnSection(app, strings)
            }
            SettingsGroup(app, strings)
        }
    }
}

// -------------------------------------------------------------------- sections

@Composable
private fun ChartSection(app: MorseInstance, strings: MorseStrings) {
    AlphabetTabs(app)
    Panel { Chart(app) }
    Text(strings.chartHint, variant = TextVariant.Muted)
}

@Composable
private fun TextSection(app: MorseInstance, strings: MorseStrings) {
    val text by app.text.collectAsState()
    val tokens by app.tokens.collectAsState()
    val sendingAt by app.sendingAt.collectAsState()

    Input(
        value = text,
        onValueChange = app::setText,
        modifier = Modifier.fillMaxWidth().testTag("morse:text"),
        placeholder = strings.textPlaceholder,
        singleLine = false,
        minLines = 3,
    )
    if (tokens.isEmpty()) {
        Text(strings.textEmpty, variant = TextVariant.Muted, modifier = Modifier.testTag("morse:text-empty"))
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (sendingAt == null) {
            Button(strings.send, app::sendText, Modifier.testTag("morse:send"), size = ButtonSize.Lg, leadingIcon = Lucide.Play)
        } else {
            Button(
                strings.stop,
                app::stop,
                Modifier.testTag("morse:stop"),
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Lg,
                leadingIcon = Lucide.Square,
            )
        }
        Lamp(app)
    }
    Panel {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            tokens.forEachIndexed { index, token ->
                when (token) {
                    Token.Gap -> Spacer(Modifier.width(14.dp))
                    is Token.Sign -> SentSign(token, now = index == sendingAt)
                }
            }
        }
        CopyValue(
            value = tokens.written(),
            modifier = Modifier.testTag("morse:written"),
            mono = false,
            copyLabel = strings.copy,
            copiedLabel = strings.copied,
        )
    }
}

/** One sign of the text: the letter over its marks, lit while it is in the air. */
@Composable
private fun SentSign(sign: Token.Sign, now: Boolean) {
    val color = if (now) Kit.colors.success else Kit.colors.foreground
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(sign.char.toString(), variant = TextVariant.Large, color = color)
        MarkRow(sign.code, if (now) color else Kit.colors.mutedForeground, unit = 5.dp)
    }
}

@Composable
private fun KeySection(app: MorseInstance, strings: MorseStrings) {
    val keyed by app.keyed.collectAsState()

    AlphabetTabs(app)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (keyed.isEmpty()) {
                Text(strings.keyedEmpty, Modifier.weight(1f).testTag("morse:keyed-empty"), variant = TextVariant.Muted)
            } else {
                Text(keyed, Modifier.weight(1f).testTag("morse:keyed"), variant = TextVariant.H4)
                IconButton(Lucide.Delete, strings.backspace, app::backspace, Modifier.testTag("morse:backspace"))
                IconButton(Lucide.X, strings.clear, app::clearKeyed, Modifier.testTag("morse:clear"))
            }
        }
        Marks(app)
    }
    Key(app, strings.keyButton)
    Text(strings.keyHint, variant = TextVariant.Muted)
    Panel { Chart(app) }
}

@Composable
private fun LearnSection(app: MorseInstance, strings: MorseStrings) {
    val alphabet by app.alphabet.collectAsState()
    val mode by app.learnMode.collectAsState()
    val question by app.question.collectAsState()
    val verdict by app.verdict.collectAsState()
    val progress by app.progress.collectAsState()

    AlphabetTabs(app)
    Tabs(
        items = listOf(strings.listenMode, strings.sendMode),
        selectedIndex = mode.ordinal,
        onSelect = { app.setLearnMode(LearnMode.entries[it]) },
        modifier = Modifier.fillMaxWidth().testTag("morse:mode"),
    )

    val asked = question ?: return
    when (mode) {
        LearnMode.Listen -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(strings.listen, app::listen, Modifier.testTag("morse:listen"), size = ButtonSize.Lg, leadingIcon = Lucide.Ear)
                Lamp(app)
                Text(strings.listenHint, variant = TextVariant.Muted)
            }
            Grid(columns = 2, gap = 12.dp) {
                asked.options.forEachIndexed { index, sign ->
                    ChoiceTile(selected = false, onClick = { app.answer(sign) }, modifier = Modifier.testTag("morse:option:$index")) {
                        Text(sign.toString(), Modifier.fillMaxWidth(), variant = TextVariant.H2, textAlign = TextAlign.Center)
                    }
                }
            }
        }

        LearnMode.Send -> {
            var hint by remember(asked) { mutableStateOf(false) }
            Panel {
                Text(strings.sendHint, variant = TextVariant.Muted)
                Text(
                    asked.sign.toString(),
                    Modifier.fillMaxWidth().testTag("morse:ask"),
                    variant = TextVariant.H1,
                    textAlign = TextAlign.Center,
                )
                if (hint) {
                    Box(Modifier.fillMaxWidth().height(MarksHeight), contentAlignment = Alignment.Center) {
                        MarkRow(asked.code, Kit.colors.mutedForeground, Modifier.testTag("morse:hint"))
                    }
                } else {
                    Marks(app)
                }
            }
            Key(app, strings.keyButton)
            if (!hint) {
                Button(strings.showCode, { hint = true }, Modifier.testTag("morse:show-code"), variant = ButtonVariant.Ghost)
            }
        }
    }

    verdict?.let {
        Notice(
            tone = if (it.correct) Tone.Success else Tone.Danger,
            icon = if (it.correct) Lucide.Check else Lucide.X,
            title = if (it.correct) strings.right else strings.wrong,
            text = if (it.correct) strings.itWas(it.sign, it.code) else strings.itWas(it.sign, it.code) + "\n" + strings.youAnswered(it.given),
            modifier = Modifier.testTag(if (it.correct) "morse:right" else "morse:wrong"),
        )
    }

    Panel(title = strings.learnt(progress.learnt(alphabet), alphabet.order.length), description = strings.streak(progress.streak, progress.best)) {
        Meter(progress.learnt(alphabet).toFloat() / alphabet.order.length, color = Kit.colors.success)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (sign in progress.known(alphabet)) {
                Pill(sign.toString(), if (progress.score(sign) >= Progress.MASTERED) Tone.Success else Tone.Neutral)
            }
        }
    }
}

// -------------------------------------------------------------------- shared pieces

@Composable
private fun AlphabetTabs(app: MorseInstance) {
    val alphabet by app.alphabet.collectAsState()
    Tabs(
        items = Alphabet.entries.map { it.label },
        selectedIndex = alphabet.ordinal,
        onSelect = { app.choose(Alphabet.entries[it]) },
        modifier = Modifier.fillMaxWidth().testTag("morse:alphabet"),
    )
}

@Composable
private fun SettingsGroup(app: MorseInstance, strings: MorseStrings) {
    val settings by app.settings.collectAsState()
    ItemGroup(title = strings.settings) {
        Item(strings.speed, description = strings.speedHint) {
            QtyStepper(settings.wpm, app::setSpeed, Modifier.testTag("morse:speed"), min = Timing.MIN_WPM, max = Timing.MAX_WPM)
        }
        ItemSeparator()
        SwitchItem(strings.sound, settings.sound, app::setSound, Modifier.testTag("morse:sound"), description = strings.soundHint)
    }
}

/** The light that is on while a mark sounds. */
@Composable
private fun Lamp(app: MorseInstance) {
    val signal by app.signal.collectAsState()
    Box(
        Modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(if (signal) Kit.colors.success else Kit.colors.muted)
            .border(1.dp, if (signal) Kit.colors.success else Kit.colors.border, CircleShape)
            .testTag("morse:lamp"),
    )
}

/** The marks of the sign being keyed; one line high even when there are none. */
@Composable
private fun Marks(app: MorseInstance) {
    val lit by app.lit.collectAsState()
    Box(Modifier.fillMaxWidth().height(MarksHeight), contentAlignment = Alignment.Center) {
        MarkRow(lit, Kit.colors.foreground, Modifier.testTag("morse:marks"))
    }
}

private val MarksHeight = 28.dp

/**
 * A code drawn, not typed: a dot is a circle one [unit] across, a dash a bar three long. A font's
 * own middle dot and minus are whatever the font makes of them, and on the web there may be none.
 */
@Composable
private fun MarkRow(code: String, color: Color, modifier: Modifier = Modifier, unit: Dp = 8.dp) {
    Row(
        modifier.height(unit).semantics { contentDescription = code.pretty() },
        horizontalArrangement = Arrangement.spacedBy(unit * 0.75f),
    ) {
        for (mark in code) {
            Box(Modifier.size(if (mark == '-') unit * 3 else unit, unit).clip(CircleShape).background(color))
        }
    }
}

/**
 * The key: down is a mark starting, up is it ending. It takes the whole gesture for itself, so a
 * thumb that slides while holding a dash does not scroll the page from under it.
 */
@Composable
private fun Key(app: MorseInstance, label: String) {
    val signal by app.signal.collectAsState()
    val down by rememberUpdatedState(app::keyDown)
    val up by rememberUpdatedState(app::keyUp)
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(shape)
            .background(if (signal) Kit.colors.success else Kit.colors.primary)
            .semantics {
                role = Role.Button
                contentDescription = label
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down()
                    try {
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        up()
                    }
                }
            }
            .testTag("morse:key"),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, variant = TextVariant.Large, color = if (signal) Kit.colors.onSuccess else Kit.colors.onPrimary)
    }
}

// -------------------------------------------------------------------- the chart

private val MaxCell = 44.dp
private val MinCell = 26.dp

/**
 * The chart of the chosen alphabet ([treeOf]): a dot is a circle, a dash a bar, lines join a sign
 * to the one a mark shorter. The path of the sign in the air is lit, and the antenna with it while
 * a mark sounds. A sign is a button that sounds it.
 *
 * It takes the width it is given; an alphabet too wide for a phone at a readable size scrolls sideways.
 */
@Composable
private fun Chart(app: MorseInstance) {
    val alphabet by app.alphabet.collectAsState()
    val lit by app.lit.collectAsState()
    val signal by app.signal.collectAsState()
    val tree = remember(alphabet) { treeOf(alphabet) }

    val line = Kit.colors.border
    val on = Kit.colors.success

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        val cell = (maxWidth / tree.cols).coerceIn(MinCell, MaxCell)
        fun x(col: Int): Dp = cell * (col - tree.minCol)
        fun y(row: Int): Dp = cell * row

        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Box(
                Modifier
                    .size(cell * tree.cols, cell * tree.rows)
                    .drawBehind {
                        fun centre(col: Int, row: Int) = Offset((x(col) + cell / 2).toPx(), (y(row) + cell / 2).toPx())
                        // Unlit first, so a lit line is never under a grey one that shares its end.
                        for (pass in listOf(false, true)) {
                            for (node in tree.nodes) {
                                val isLit = lit.startsWith(node.code)
                                if (isLit != pass) continue
                                val parent = tree.parent(node)
                                drawLine(
                                    color = if (isLit) on else line,
                                    start = centre(parent?.col ?: 0, parent?.row ?: 0),
                                    end = centre(node.col, node.row),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                    .testTag("morse:chart"),
            ) {
                Box(Modifier.offset(x(0), y(0)).size(cell), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(cell * 0.7f).clip(CircleShape).background(Kit.colors.card), contentAlignment = Alignment.Center) {
                        Icon(Lucide.Antenna, null, Modifier.testTag("morse:antenna"), size = cell * 0.5f, tint = if (signal) on else Kit.colors.mutedForeground)
                    }
                }
                for (node in tree.nodes) {
                    Box(Modifier.offset(x(node.col), y(node.row)).size(cell), contentAlignment = Alignment.Center) {
                        ChartNode(node, cell, isLit = lit.startsWith(node.code), onClick = app::sound)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartNode(node: TreeNode, cell: Dp, isLit: Boolean, onClick: (Char) -> Unit) {
    val dot = node.code.last() == '.'
    val shape = if (dot) CircleShape else RoundedCornerShape(5.dp)
    val fill = if (isLit) Kit.colors.success else Kit.colors.card
    val edge = if (isLit) Kit.colors.success else Kit.colors.mutedForeground
    val sign = node.sign
    if (sign == null) {
        // On the way to a sign, no sign itself: the same shape, small and mute.
        val small = Modifier.clip(shape).background(if (isLit) fill else Kit.colors.muted).border(1.dp, if (isLit) edge else Kit.colors.mutedForeground.copy(alpha = 0.5f), shape)
        Box(if (dot) small.size(cell * 0.26f) else if (node.sideways) small.size(cell * 0.44f, cell * 0.22f) else small.size(cell * 0.22f, cell * 0.44f))
        return
    }
    val size = when {
        dot -> Modifier.size(cell * 0.72f)
        node.sideways -> Modifier.size(cell * 0.84f, cell * 0.58f)
        else -> Modifier.size(cell * 0.58f, cell * 0.84f)
    }
    Box(
        size
            .clip(shape)
            .background(fill)
            .border(1.5.dp, edge, shape)
            .kitClickable(shape = shape) { onClick(sign) }
            .semantics { contentDescription = "$sign ${node.code.pretty()}" }
            .testTag("morse:sign:$sign"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            sign.toString(),
            style = Kit.textStyles.label.copy(fontWeight = FontWeight.SemiBold),
            color = if (isLit) Kit.colors.onSuccess else Kit.colors.foreground,
            maxLines = 1,
        )
    }
}
