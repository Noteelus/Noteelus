package com.melanoxy.noteelus.ui.components.fileTree

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsLocalYear(epochMillis: Double): Int = js("new Date(epochMillis).getFullYear()")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsFormatLocalDate(epochMillis: Double, withYear: Boolean): String = js(
    """
    (function() {
        var d = new Date(epochMillis);
        var opts = withYear
            ? { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false }
            : { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', hour12: false };
        try {
            return new Intl.DateTimeFormat(undefined, opts).format(d);
        } catch (e) {
            return d.toISOString().slice(0, 16).replace('T', ' ');
        }
    })()
    """
)

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsFormatCustomDate(epochMillis: Double, pattern: String): String = js(
    """
    (function() {
        var d = new Date(epochMillis);
        function pad2(n) { return n < 10 ? '0' + n : '' + n; }
        var year = d.getFullYear();
        var month = d.getMonth() + 1;
        var day = d.getDate();
        var hour = d.getHours();
        var min = d.getMinutes();
        var sec = d.getSeconds();
        var shortMonth = '';
        var longMonth = '';
        var shortWeekday = '';
        try {
            shortMonth = new Intl.DateTimeFormat(undefined, { month: 'short' }).format(d);
            longMonth = new Intl.DateTimeFormat(undefined, { month: 'long' }).format(d);
            shortWeekday = new Intl.DateTimeFormat(undefined, { weekday: 'short' }).format(d);
        } catch (e) {
            shortMonth = pad2(month);
            longMonth = pad2(month);
            shortWeekday = '';
        }
        return pattern
            .replace(/yyyy/g, '' + year)
            .replace(/MMMM/g, longMonth)
            .replace(/MMM/g, shortMonth)
            .replace(/MM/g, pad2(month))
            .replace(/EEE/g, shortWeekday)
            .replace(/dd/g, pad2(day))
            .replace(/d/g, '' + day)
            .replace(/HH/g, pad2(hour))
            .replace(/mm/g, pad2(min))
            .replace(/ss/g, pad2(sec));
    })()
    """
)

actual fun formatLocalDate(epochMillis: Long, pattern: String): String =
    when (pattern) {
        "d MMM yyyy HH:mm" -> jsFormatLocalDate(epochMillis.toDouble(), true)
        "d MMM HH:mm" -> jsFormatLocalDate(epochMillis.toDouble(), false)
        else -> jsFormatCustomDate(epochMillis.toDouble(), pattern)
    }

actual fun localYearOf(epochMillis: Long): Int = jsLocalYear(epochMillis.toDouble())
