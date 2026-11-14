package cx.m42.apps.dates

import androidx.compose.runtime.Composable

/**
 * The platform's own calendar for picking a date: Android's DatePickerDialog, iOS's UIDatePicker.
 *
 * On a phone a calendar beats a typed date — no separator to hunt for on the keypad, no question
 * of which number is the day. Desktop and the web have no such system dialog, and there a keyboard
 * is at hand, so they get `null` and keep the text field.
 */
internal fun interface SystemDatePicker {
    /** Opens the calendar on [initial]; [onPicked] is called only if a date was chosen. */
    fun show(initial: CalendarDate, onPicked: (CalendarDate) -> Unit)
}

@Composable
internal expect fun rememberSystemDatePicker(): SystemDatePicker?
