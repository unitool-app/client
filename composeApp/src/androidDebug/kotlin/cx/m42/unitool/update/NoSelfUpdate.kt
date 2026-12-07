package cx.m42.unitool.update

import android.content.Context

/** No self-update in this build type — only `github` has one (see [SelfUpdate]). */
@Suppress("UNUSED_PARAMETER")
fun createSelfUpdate(context: Context): SelfUpdate? = null
