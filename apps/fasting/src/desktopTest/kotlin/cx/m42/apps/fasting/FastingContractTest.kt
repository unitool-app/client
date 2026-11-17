package cx.m42.apps.fasting

import cx.m42.superizer.testing.AppContractTest

/** Everything the host assumes about this app, checked in one line (D21). */
class FastingContractTest : AppContractTest(FastingApp()) {

    override val configFixtures: List<String> = listOf(
        """{"schemaVersion":1}""",
        """{}""",
    )

    override val stateFixtures: List<String> = listOf("""{}""")
}
