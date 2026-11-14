package cx.m42.apps.fasting

import cx.m42.superizer.app.AppConfigSpec
import cx.m42.superizer.app.AppIcon
import cx.m42.superizer.app.AppId
import cx.m42.superizer.app.AppInstance
import cx.m42.superizer.app.AppManifest
import cx.m42.superizer.app.AppMetadata
import cx.m42.superizer.app.SuperizerApp
import cx.m42.superizer.app.localized
import cx.m42.superizer.runtime.InstanceRuntime
import kotlinx.serialization.Serializable

/** Nothing to configure yet; the type exists so a field can be added without a new contract. */
@Serializable
public data class FastingConfig(val schemaVersion: Int = 1)

/**
 * Intermittent fasting (.ai-notes/done/fasting): «Начал», «Поел», «Закончил», a goal in hours, and a
 * reminder an hour before the end and at the end — shown by the phone itself, through the host's
 * `Reminders` (Superizer 0.9.0). Public and offline: nothing leaves the device.
 *
 * `Reminders` is not in `requires`: desktop and the web have none, and there the app is a timer.
 */
public class FastingApp : SuperizerApp<FastingConfig>() {

    override val manifest: AppManifest = AppManifest(
        id = AppId(ID),
        version = "1.0.0",
        metadata = AppMetadata(
            title = localized("ru" to "Интервальное голодание", "en" to "Intermittent fasting"),
            description = localized(
                "ru" to "Отметьте начало голодания — напомним, когда можно есть",
                "en" to "Mark when a fast starts — get a reminder when you can eat",
            ),
            // A clock face with its hands at a quarter past.
            icon = AppIcon.Path(
                "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z" +
                    "M12 4a8 8 0 1 1 0 16a8 8 0 1 1 0-16z" +
                    "M11 6h2v5h4v2h-6z",
            ),
            category = "Tools",
        ),
    )

    override val configSpec: AppConfigSpec<FastingConfig> =
        AppConfigSpec(FastingConfig.serializer(), FastingConfig())

    override fun launch(runtime: InstanceRuntime, config: FastingConfig): AppInstance =
        FastingInstance(runtime)

    public companion object {
        public const val ID: String = "fasting"
    }
}
