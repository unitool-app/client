package cx.m42.unitool.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import cx.m42.superizer.Superizer
import cx.m42.superizer.app.AppId
import cx.m42.superizer.app.SuperizerApp
import cx.m42.superizer.kit.Grid
import cx.m42.superizer.kit.Icon
import cx.m42.superizer.kit.Kit
import cx.m42.superizer.kit.Page
import cx.m42.superizer.kit.PageWidth
import cx.m42.superizer.kit.Text
import cx.m42.superizer.kit.TextVariant
import cx.m42.superizer.kit.byWindow
import cx.m42.superizer.kit.kitClickable
import cx.m42.superizer.kit.textStyles
import cx.m42.superizer.registry.listed
import cx.m42.superizer.ui.components.AppIconGlyph
import cx.m42.superizer.ui.shell.ShellScope
import kotlinx.coroutines.launch

/**
 * Unitool's own Home (.ai-notes/home-recent, the mock-up `home-mockup.png`): a heading, the
 * «Недавние» row — the public apps opened last — and the person's apps as cards with a line of what
 * each is for, then «Добавить», the door to the catalog.
 *
 * Home is still a chosen set (D48): the cards are `superizer.home`, in the order they were added; a
 * long press takes a card off, the catalog brings it back. The recent row is not a choice, so it
 * only opens.
 */
@Composable
internal fun ShellScope.UnitoolHome(superizer: Superizer, recent: RecentApps) {
    val langTag by superizer.settings.langTag.collectAsState()
    val unlocked by superizer.unlocked.collectAsState()
    val home by superizer.home.collectAsState()
    val registered by superizer.registry.apps.collectAsState()
    val recentIds by recent.ids.collectAsState()
    // Read so that a switch in Settings takes an app out of the row at once.
    val lock by superizer.lock.state.collectAsState()
    val words = homeWords(langTag)
    val scope = rememberCoroutineScope()

    val visible = registered.filter { it.listed(unlocked) }
    val onHome = home.mapNotNull { id -> visible.firstOrNull { it.id == id } }
    val recentApps = recentIds
        .filter { it !in lock.guarded && RecentApps.isPublic(superizer, it) }
        .mapNotNull { id -> visible.firstOrNull { it.id == id } }
        .take(RECENT_ON_HOME)

    Page(PageWidth.Default, Modifier.testTag("home:root")) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(words.title, variant = byWindow(TextVariant.H2, TextVariant.H1, TextVariant.H1))
            Text(words.count(visible.size), variant = TextVariant.Muted)
        }

        if (recentApps.isNotEmpty()) {
            SectionHeading(words.recent)
            Row(
                Modifier.fillMaxWidth().testTag("home:recent"),
                horizontalArrangement = Arrangement.spacedBy(byWindow(10.dp, 12.dp, 14.dp)),
            ) {
                recentApps.forEach { app ->
                    RecentCard(app, langTag, onOpen = openApp, modifier = Modifier.weight(1f))
                }
                // A short row keeps its cards the size of a full one.
                repeat(RECENT_ON_HOME - recentApps.size) { Spacer(Modifier.weight(1f)) }
            }
        }

        SectionHeading(words.mine)
        if (onHome.isEmpty()) Text(words.empty, variant = TextVariant.Muted)
        Grid(columns = byWindow(2, 3, 4), gap = byWindow(12.dp, 14.dp, 16.dp)) {
            onHome.forEach { app ->
                AppCard(
                    app = app,
                    langTag = langTag,
                    removeLabel = words.remove,
                    onOpen = openApp,
                    onRemove = { id -> scope.launch { superizer.removeFromHome(id) } },
                )
            }
            AddCard(words.add, onClick = openCatalog)
        }
    }
}

private const val RECENT_ON_HOME = 4

@Composable
private fun SectionHeading(text: String) {
    Text(text, Modifier.padding(top = 8.dp), variant = TextVariant.H4)
}

/** A quarter-width card: the icon in its tinted circle, one line of the name. */
@Composable
private fun RecentCard(app: SuperizerApp<*>, langTag: String, onOpen: (AppId) -> Unit, modifier: Modifier = Modifier) {
    val title = app.metadata.title.resolve(langTag)
    val hue = hueOf(app.id)
    Column(
        modifier
            .clip(CardShape)
            .background(Kit.colors.card)
            .border(1.dp, Kit.colors.border, CardShape)
            .kitClickable(CardShape, onClick = { onOpen(app.id) })
            .testTag("home:recent-${app.id.value}")
            .padding(horizontal = 6.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconBadge(app, title, hue, size = 48.dp, glyph = 22.dp, shape = CircleShape)
        Text(
            title,
            Modifier.fillMaxWidth(),
            style = Kit.textStyles.caption.copy(fontWeight = FontWeight.Medium),
            color = Kit.colors.onCard,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One of the person's apps: the icon in a tinted square, the name, a line of what it is for. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCard(
    app: SuperizerApp<*>,
    langTag: String,
    removeLabel: String,
    onOpen: (AppId) -> Unit,
    onRemove: (AppId) -> Unit,
) {
    val title = app.metadata.title.resolve(langTag)
    val description = app.metadata.description?.resolve(langTag)
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 132.dp)
            .clip(CardShape)
            .background(Kit.colors.card)
            .border(1.dp, Kit.colors.border, CardShape)
            .combinedClickable(
                role = Role.Button,
                onLongClickLabel = removeLabel,
                onLongClick = { onRemove(app.id) },
                onClick = { onOpen(app.id) },
            )
            .testTag("home:tile-${app.id.value}")
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconBadge(app, title, hueOf(app.id), size = 44.dp, glyph = 22.dp, shape = RoundedCornerShape(12.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            style = Kit.textStyles.label.copy(fontWeight = FontWeight.SemiBold),
            color = Kit.colors.onCard,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (description != null) {
            Text(description, variant = TextVariant.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The catalog's card: dashed where the app cards are drawn, so it reads as a door, not an app. */
@Composable
private fun AddCard(label: String, onClick: () -> Unit) {
    val line = Kit.colors.border
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 132.dp)
            .clip(CardShape)
            .drawBehind {
                val stroke = 1.5.dp.toPx()
                drawRoundRect(
                    color = line,
                    topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                    size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(CardRadius.toPx()),
                    style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            .kitClickable(CardShape, onClick = onClick)
            .testTag("home:add")
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Kit.colors.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Lucide.Plus, contentDescription = null, size = 22.dp, tint = Kit.colors.foreground)
        }
        Text(label, style = Kit.textStyles.label.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun IconBadge(app: SuperizerApp<*>, title: String, hue: Color, size: Dp, glyph: Dp, shape: androidx.compose.ui.graphics.Shape) {
    val dark = Kit.colors.isDark
    Box(
        Modifier.size(size).clip(shape).background(hue.copy(alpha = if (dark) 0.20f else 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        AppIconGlyph(
            icon = app.metadata.icon,
            tint = if (dark) lerp(hue, Color.White, 0.35f) else lerp(hue, Color.Black, 0.45f),
            size = glyph,
            fallbackLetter = title.firstOrNull() ?: '?',
        )
    }
}

private val CardRadius = 16.dp
private val CardShape = RoundedCornerShape(CardRadius)

/**
 * Each app keeps one hue wherever it is drawn: picked from its id, so it does not move when the
 * order on Home does. Soft enough for a tinted fill, dark enough for the glyph on it.
 */
private fun hueOf(id: AppId): Color {
    var h = 0
    for (c in id.value) h = h * 31 + c.code
    return Hues[(h and Int.MAX_VALUE) % Hues.size]
}

private val Hues = listOf(
    Color(0xFF3E8BF0), // blue
    Color(0xFF2FA36B), // green
    Color(0xFFE0A100), // amber
    Color(0xFF8B5CF6), // violet
    Color(0xFF12A594), // teal
    Color(0xFFE5578A), // rose
    Color(0xFFF07A3E), // orange
)

internal class HomeWords(
    val title: String,
    val recent: String,
    val mine: String,
    val add: String,
    val remove: String,
    val home: String,
    val settings: String,
    val allApps: String,
    val empty: String,
    val count: (Int) -> String,
)

internal fun homeWords(langTag: String): HomeWords = if (langTag.startsWith("ru")) {
    HomeWords(
        title = "Инструменты",
        recent = "Недавние",
        mine = "Мои приложения",
        add = "Добавить",
        remove = "Убрать с главной",
        home = "Главная",
        settings = "Настройки",
        allApps = "Все приложения",
        empty = "На главной пока пусто. Добавьте приложение из списка.",
        count = { n -> "$n ${ruPlural(n, "приложение", "приложения", "приложений")}" },
    )
} else {
    HomeWords(
        title = "Tools",
        recent = "Recent",
        mine = "My apps",
        add = "Add",
        remove = "Remove from Home",
        home = "Home",
        settings = "Settings",
        allApps = "All apps",
        empty = "Nothing on Home yet. Add an app from the list.",
        count = { n -> if (n == 1) "1 app" else "$n apps" },
    )
}

private fun ruPlural(n: Int, one: String, few: String, many: String): String {
    val mod100 = n % 100
    val mod10 = n % 10
    return when {
        mod100 in 11..14 -> many
        mod10 == 1 -> one
        mod10 in 2..4 -> few
        else -> many
    }
}
