package com.melanoxy.noteelus.ui.components.fileTree

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970

actual fun formatLocalDate(epochMillis: Long, pattern: String): String {
    val formatter = NSDateFormatter()
    formatter.locale = NSLocale.currentLocale
    formatter.dateFormat = pattern
    return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0))
}

actual fun localYearOf(epochMillis: Long): Int =
    NSCalendar.currentCalendar.component(NSCalendarUnitYear, NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)).toInt()
