package cx.m42.apps.morse

import cx.m42.superizer.app.AppConfigSpec
import cx.m42.superizer.app.AppIcon
import cx.m42.superizer.app.AppId
import cx.m42.superizer.app.AppInstance
import cx.m42.superizer.app.AppManifest
import cx.m42.superizer.app.AppMetadata
import cx.m42.superizer.app.SuperizerApp
import cx.m42.superizer.app.localized
import cx.m42.superizer.runtime.InstanceRuntime
import kotlin.random.Random
import kotlinx.serialization.Serializable

/** Nothing to configure yet; the type exists so a field can be added without a new contract. */
@Serializable
public data class MorseConfig(val schemaVersion: Int = 1)

/**
 * Morse code: the chart of an alphabet, a text sent as beeps, a key to tap it out, and exercises
 * to learn it by ear and by hand. Latin, Russian and digits.
 *
 * Public and offline. What the code is and how long a mark lasts is in `Morse.kt`, the chart's
 * layout in `Tree.kt`, the order of learning in `Trainer.kt` — all pure, tested without a screen.
 * The beep is the one platform part (`Tone.kt`): the contract has no sound.
 */
public class MorseApp internal constructor(
    private val newTone: () -> ToneOutput,
    private val random: Random,
) : SuperizerApp<MorseConfig>() {

    public constructor() : this(::platformTone, Random.Default)

    override val manifest: AppManifest = AppManifest(
        id = AppId(ID),
        version = "1.0.0",
        metadata = AppMetadata(
            title = localized("ru" to "Морзянка", "en" to "Morse code"),
            description = localized(
                "ru" to "Азбука Морзе: схема, передача текста, ключ и тренировка",
                "en" to "Morse code: the chart, a text as beeps, a key and practice",
            ),
            // A dot and a dash, twice: · − on one line, − · under it.
            icon = AppIcon.Path(
                "M6 6a2 2 0 1 1 0 4a2 2 0 0 1 0-4z" +
                    "M11 7h8a1 1 0 0 1 0 2h-8a1 1 0 0 1 0-2z" +
                    "M5 15h8a1 1 0 0 1 0 2H5a1 1 0 0 1 0-2z" +
                    "M18 14a2 2 0 1 1 0 4a2 2 0 0 1 0-4z",
            ),
            category = "Tools",
        ),
    )

    override val configSpec: AppConfigSpec<MorseConfig> =
        AppConfigSpec(MorseConfig.serializer(), MorseConfig())

    override fun launch(runtime: InstanceRuntime, config: MorseConfig): AppInstance =
        MorseInstance(runtime, newTone(), random)

    public companion object {
        public const val ID: String = "morse"
    }
}
