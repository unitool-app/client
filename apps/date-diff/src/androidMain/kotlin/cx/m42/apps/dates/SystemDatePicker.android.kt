package cx.m42.apps.dates

import android.app.DatePickerDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberSystemDatePicker(): SystemDatePicker? {
    // The activity's context, not the application's: the dialog needs a window and the theme.
    val context = LocalContext.current
    return remember(context) {
        SystemDatePicker { initial, onPicked ->
            // DatePickerDialog counts months from 0.
            DatePickerDialog(
                context,
                { _, year, month, day -> CalendarDate.of(year, month + 1, day)?.let(onPicked) },
                initial.year,
                initial.month - 1,
                initial.day,
            ).show()
        }
    }
}
