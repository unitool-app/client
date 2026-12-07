package cx.m42.unitool.update

import androidx.compose.runtime.Composable
import cx.m42.superizer.HostSection

/**
 * What the activity needs of a self-update, and nothing of how it is done.
 *
 * The update itself is Superizer's (`cx.m42.superizer:updates`), a dependency of the `github` build
 * type **only** — the APK published to this repository's GitHub Releases. Google Play forbids an
 * app it distributes to update itself by another route, so `release` (the Play bundle) and `debug`
 * carry neither the library nor its permission: they answer `createSelfUpdate` with null from their
 * own source sets, and this interface is the only thing `androidMain` may name.
 */
interface SelfUpdate {
    /** «Обновления» in Settings. */
    val section: HostSection

    /** The offer and the progress, above every screen. */
    @Composable
    fun Overlay(langTag: String)

    /** The activity came to the front: the periodic check, and the return from the install permission. */
    fun onForeground()
}
