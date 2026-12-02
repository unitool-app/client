package cx.m42.unitool.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Settings
import cx.m42.superizer.HostScreen
import cx.m42.superizer.Superizer
import cx.m42.superizer.activation.ActivationResult
import cx.m42.superizer.app.AppIcon
import cx.m42.superizer.kit.Icon
import cx.m42.superizer.kit.IconButton
import cx.m42.superizer.kit.Kit
import cx.m42.superizer.kit.Panel
import cx.m42.superizer.kit.Text
import cx.m42.superizer.kit.kitClickable
import cx.m42.superizer.kit.textStyles
import cx.m42.superizer.ui.components.AppIconGlyph
import cx.m42.superizer.ui.screens.ActivateScreen
import cx.m42.superizer.ui.shell.ShellChrome
import cx.m42.superizer.ui.shell.ShellScope

/**
 * Unitool's chrome over Superizer's adaptive shell: its own Home ([UnitoolHome]); on a phone a bottom
 * bar instead of the drawer, and at the end of the top bar Activate (Premium in a debug build) and
 * Settings — the two doors the drawer's footer had. «Ещё» lists them again under the apps that did
 * not fit, with the catalog. A tablet's rail and a desktop's sidebar keep the shell's own footer.
 */
internal fun unitoolChrome(superizer: Superizer, recent: RecentApps): ShellChrome = ShellChrome(
    barItems = 4,
    home = { UnitoolHome(superizer, recent) },
    homeTitle = { homeWords(it).home },
    barTrailing = { root ->
        if (root) {
            val shell = this
            val langTag by superizer.settings.langTag.collectAsState()
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    contentDescription = activateTitle(superizer, langTag),
                    onClick = { openScreen(ActivateHostScreen(shell, superizer)) },
                    modifier = Modifier.testTag("home:activate"),
                ) {
                    AppIconGlyph(activateIcon(superizer), Kit.colors.foreground, size = 20.dp)
                }
                IconButton(
                    icon = Lucide.Settings,
                    contentDescription = homeWords(langTag).settings,
                    onClick = openSettings,
                    modifier = Modifier.testTag("home:settings"),
                )
            }
        }
    },
    more = {
        val shell = this
        val langTag by superizer.settings.langTag.collectAsState()
        val words = homeWords(langTag)
        Panel(flush = true) {
            MoreRow(AppIcon.Named("apps"), words.allApps, "more:catalog", openCatalog)
            MoreLine()
            MoreRow(activateIcon(superizer), activateTitle(superizer, langTag), "more:activate") {
                openScreen(ActivateHostScreen(shell, superizer))
            }
            MoreLine()
            MoreRow(AppIcon.Named("settings"), words.settings, "more:settings", openSettings)
        }
    },
)

private fun activateTitle(superizer: Superizer, langTag: String): String =
    superizer.activateEntry?.title(langTag) ?: if (langTag.startsWith("ru")) "Активировать" else "Activate"

private fun activateIcon(superizer: Superizer): AppIcon = superizer.activateEntry?.icon ?: AppIcon.Named("qr")

@Composable
private fun MoreRow(icon: AppIcon, label: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().kitClickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Kit.colors.secondary), contentAlignment = Alignment.Center) {
            AppIconGlyph(icon, Kit.colors.foreground, size = 17.dp)
        }
        Text(label, Modifier.weight(1f), style = Kit.textStyles.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(Lucide.ChevronRight, contentDescription = null, size = 16.dp, tint = Kit.colors.mutedForeground)
    }
}

@Composable
private fun MoreLine() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Kit.colors.border))
}

/**
 * The library's Activate, as a host screen: under a chrome the shell's own Activate has no door on a
 * phone, and a promo code — the reviewers' included — has to have one. What a code opens goes
 * through [scope] as it would from the shell's page. The Service Menu's code lands in Settings,
 * whose build line is the Service Menu's other door.
 */
internal class ActivateHostScreen(private val scope: ShellScope, private val host: Superizer) : HostScreen {
    override val id: String = "activate"

    override fun title(langTag: String): String = activateTitle(host, langTag)

    @Composable
    override fun Content(superizer: Superizer, back: () -> Unit, open: (HostScreen) -> Unit) {
        ActivateScreen(
            superizer = superizer,
            onActivated = scope.openApp,
            onHostCommand = { command ->
                when (command) {
                    ActivationResult.Command.OpenServiceMenu -> scope.openSettings()
                }
            },
            onHostScreen = open,
            onBannerScreen = open,
        )
    }
}
