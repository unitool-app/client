package cx.m42.apps.dates

import androidx.compose.runtime.Composable

/** No system calendar on the desktop; the text field stays. */
@Composable
internal actual fun rememberSystemDatePicker(): SystemDatePicker? = null
