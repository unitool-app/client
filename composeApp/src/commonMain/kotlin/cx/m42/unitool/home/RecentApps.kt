package cx.m42.unitool.home

import cx.m42.superizer.Superizer
import cx.m42.superizer.app.AppId
import cx.m42.superizer.event.SuperizerEvent
import cx.m42.superizer.host.storage.SafePrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The public apps opened last, newest first: the «Недавние» row at the top of Unitool's Home.
 *
 * Only what may be seen over a shoulder goes in — not a hidden app, not a secret one, not one behind
 * the lock (by its manifest or by the person's switch) — because the row is on screen before any lock
 * is asked. An app opened again moves to the front rather than appearing twice. Kept in the host's
 * preferences under [KEY], outside every app's prefix and outside the backup.
 */
internal class RecentApps(private val limit: Int = LIMIT) {

    private val _ids = MutableStateFlow(load())
    val ids: StateFlow<List<AppId>> get() = _ids.asStateFlow()

    /** Follows the host's `Launched` and `Reset` until cancelled — for as long as the shell is on screen. */
    suspend fun follow(superizer: Superizer) {
        superizer.events.collect { event ->
            when (event) {
                is SuperizerEvent.Launched -> if (isPublic(superizer, event.appId)) touch(event.appId)
                // Its data is gone: so is the trace that it was ever opened.
                is SuperizerEvent.Reset -> forget(event.appId)
                else -> Unit
            }
        }
    }

    fun touch(id: AppId) {
        if (_ids.value.firstOrNull() == id) return
        _ids.value = (listOf(id) + (_ids.value - id)).take(limit)
        persist()
    }

    fun forget(id: AppId) {
        if (id !in _ids.value) return
        _ids.value = _ids.value - id
        persist()
    }

    private fun load(): List<AppId> =
        SafePrefs.get(KEY).orEmpty().split(',').mapNotNull { AppId.parseOrNull(it.trim()) }.distinct().take(limit)

    private fun persist() {
        SafePrefs.put(KEY, _ids.value.joinToString(",") { it.value })
    }

    companion object {
        const val KEY: String = "unitool.home.recent"
        const val LIMIT: Int = 8

        /** Listed to anyone and not behind the lock. Asked again when the row is drawn. */
        fun isPublic(superizer: Superizer, id: AppId): Boolean {
            val app = superizer.registry.get(id) ?: return false
            return !app.metadata.hidden && !app.metadata.secret && !app.manifest.protection.sensitive &&
                id !in superizer.lock.state.value.guarded
        }
    }
}
