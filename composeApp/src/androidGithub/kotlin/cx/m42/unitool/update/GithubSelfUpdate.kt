package cx.m42.unitool.update

import android.content.Context
import androidx.compose.runtime.Composable
import cx.m42.superizer.HostSection
import cx.m42.superizer.updates.AndroidAppUpdates
import cx.m42.superizer.updates.GithubReleases
import cx.m42.superizer.updates.UpdateOverlay
import cx.m42.superizer.updates.UpdatesSection
import cx.m42.unitool.BuildInfo

/**
 * The `github` build updates itself from this repository's releases, tagged `android-<versionCode>`
 * by `.github/workflows/android-play.yml` — the same versionCode that run builds for Play. The
 * repository is public, so the releases are read without a token.
 */
fun createSelfUpdate(context: Context): SelfUpdate? = GithubSelfUpdate(AndroidAppUpdates.get(context, RELEASES))

private val RELEASES = GithubReleases("unitool-app/client", tagPrefix = "android-")

private class GithubSelfUpdate(private val updates: AndroidAppUpdates) : SelfUpdate {
    override val section: HostSection = UpdatesSection(updates, versionLabel = BuildInfo.label)

    @Composable
    override fun Overlay(langTag: String) = UpdateOverlay(updates, langTag)

    override fun onForeground() = updates.onForeground()
}
