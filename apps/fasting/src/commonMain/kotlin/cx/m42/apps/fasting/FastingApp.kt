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
 * Intermittent fasting as a logbook of eating windows (.ai-notes/fasting-log): «Начал есть», the
 * window wanted for the day, «Поел» — past the window it stretches the day — and a reminder an hour
 * before the window closes and when it does, through the host's `Reminders`. Public and offline.
 *
 * `Reminders` is not in `requires`: desktop and the web have none, and there the app is a timer.
 */
public class FastingApp : SuperizerApp<FastingConfig>() {

    override val manifest: AppManifest = AppManifest(
        id = AppId(ID),
        version = "2.0.0",
        metadata = AppMetadata(
            title = localized("ru" to "Интервальное голодание", "en" to "Intermittent fasting"),
            description = localized(
                "ru" to "Окно питания на день, перекусы сверх него и сколько вы голодаете — по неделе",
                "en" to "A daily eating window, the meals past it, and how long you fast — week by week",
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
