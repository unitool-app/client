package cx.m42.apps.dates

import androidx.compose.runtime.Composable

/** No system calendar a canvas can call up; the text field stays. */
@Composable
internal actual fun rememberSystemDatePicker(): SystemDatePicker? = null
