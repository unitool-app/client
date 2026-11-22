package cx.m42.apps.morse

import cx.m42.superizer.testing.AppContractTest

/** Everything the host assumes about this app, checked in one line (D21). */
class MorseContractTest : AppContractTest(MorseApp()) {

    override val configFixtures: List<String> = listOf(
        """{"schemaVersion":1}""",
        """{}""",
    )

    override val stateFixtures: List<String> = listOf(
        """{"section":"text","mode":"listen","text":"SOS 73"}""",
        """{"section":"learn","mode":"send"}""",
        """{"section":"key"}""",
        """{}""",
    )
}
