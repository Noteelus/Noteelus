package com.melanoxy.noteelus.ui.components.fileTree

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSUserDefaults
import platform.Foundation.currentLocale
import platform.Foundation.dateWithTimeIntervalSince1970

actual fun formatLocalDate(epochMillis: Long, pattern: String): String {
    val formatter = NSDateFormatter()
    // The app's Langue is written into AppleLanguages, which currentLocale reads only at launch
    val language = NSUserDefaults.standardUserDefaults.stringArrayForKey("AppleLanguages")?.firstOrNull() as? String
    formatter.locale = language?.let { NSLocale(localeIdentifier = it) } ?: NSLocale.currentLocale
    formatter.dateFormat = pattern
    return formatter.stringFromDate(NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0))
}

actual fun localYearOf(epochMillis: Long): Int =
    NSCalendar.currentCalendar.component(NSCalendarUnitYear, NSDate.dateWithTimeIntervalSince1970(epochMillis / 1000.0)).toInt()
