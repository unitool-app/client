package cx.m42.apps.dates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIApplication
import platform.UIKit.UIColor
import platform.UIKit.UIControlEventValueChanged
import platform.UIKit.UIDatePicker
import platform.UIKit.UIDatePickerMode
import platform.UIKit.UIDatePickerStyle
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UISheetPresentationControllerDetent
import platform.UIKit.UIViewController
import platform.UIKit.sheetPresentationController
import platform.UIKit.systemBackgroundColor
import kotlin.math.floor

/**
 * The inline UIDatePicker — the calendar grid of the Calendar app — in a half-height sheet.
 * Tapping a day picks it and closes the sheet; swiping the sheet down picks nothing.
 *
 * The picker works in UTC on both ends, so a day goes in as midnight UTC of that day and comes
 * back the same way: no zone can move it by one near midnight.
 *
 * Written, not run: there is no Mac here; TestFlight is what will say it works.
 */
@Composable
internal actual fun rememberSystemDatePicker(): SystemDatePicker? = remember { IosDatePicker }

@OptIn(ExperimentalForeignApi::class)
private object IosDatePicker : SystemDatePicker {
    private const val DAY_SECONDS = 86_400.0

    override fun show(initial: CalendarDate, onPicked: (CalendarDate) -> Unit) {
        val presenter = topViewController() ?: return
        val utc = NSTimeZone.timeZoneForSecondsFromGMT(0)

        val picker = UIDatePicker()
        picker.datePickerMode = UIDatePickerMode.UIDatePickerModeDate
        picker.preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleInline
        picker.timeZone = utc
        NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian).let { calendar ->
            calendar.timeZone = utc
            picker.calendar = calendar
        }
        picker.date = NSDate.dateWithTimeIntervalSince1970(initial.epochDay * DAY_SECONDS)

        val sheet = UIViewController(nibName = null, bundle = null)
        sheet.view.backgroundColor = UIColor.systemBackgroundColor
        sheet.view.addSubview(picker)
        picker.translatesAutoresizingMaskIntoConstraints = false
        val guide = sheet.view.safeAreaLayoutGuide
        NSLayoutConstraint.activateConstraints(
            listOf(
                picker.topAnchor.constraintEqualToAnchor(guide.topAnchor, constant = 16.0),
                picker.leadingAnchor.constraintEqualToAnchor(guide.leadingAnchor, constant = 16.0),
                picker.trailingAnchor.constraintEqualToAnchor(guide.trailingAnchor, constant = -16.0),
            ),
        )

        // In the inline style a value change is a tap on a day; paging months does not send one.
        picker.addAction(
            UIAction.actionWithHandler { _ ->
                val day = floor(picker.date.timeIntervalSince1970 / DAY_SECONDS).toLong()
                sheet.dismissViewControllerAnimated(true, completion = null)
                onPicked(CalendarDate.ofEpochDay(day))
            },
            forControlEvents = UIControlEventValueChanged,
        )

        sheet.modalPresentationStyle = UIModalPresentationPageSheet
        sheet.sheetPresentationController?.let { controller ->
            // Medium fits the grid on most phones; large is there for the smallest ones.
            controller.detents = listOf(
                UISheetPresentationControllerDetent.mediumDetent(),
                UISheetPresentationControllerDetent.largeDetent(),
            )
            controller.prefersGrabberVisible = true
        }
        presenter.presentViewController(sheet, animated = true, completion = null)
    }

    /** Whatever is on top: presenting from anything lower makes UIKit refuse with a warning. */
    private fun topViewController(): UIViewController? {
        @Suppress("DEPRECATION")
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        return top
    }
}
