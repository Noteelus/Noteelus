package com.melanoxy.noteelus.core.common

// The system property that takes Drive out of this process: "off" for the self-test and the tests
const val DRIVE_SWITCH = "noteelus.drive"

// The system property that disables LAN discovery sockets for headless/isolated tests
const val LAN_SWITCH = "noteelus.lan"

// The system property that disables update checks for tests, self-test, demo, and perf runs
const val UPDATE_SWITCH = "noteelus.update"

// The system property that disables anonymous crash event uploads for tests, self-test, demo, and perf runs
const val CRASH_REPORT_SWITCH = "noteelus.crashReporting"

// The system property that disables native desktop notifications for tests, self-test, demo, and perf runs
const val NOTIFICATIONS_SWITCH = "noteelus.notifications"

// The system property that keeps every key of this process in memory: "memory" for the self-test,
// the tests and every app a test starts in a JVM of its own. Without it the api keys, the Drive
// sign-in and the lock would be read from the owner's keychain, which asks him for them when the
// process is not the app he installed
const val KEY_STORE_SWITCH = "noteelus.keystore"
