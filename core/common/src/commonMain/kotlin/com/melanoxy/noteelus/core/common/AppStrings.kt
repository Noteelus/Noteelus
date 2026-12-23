package com.melanoxy.noteelus.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString as libraryPluralString
import org.jetbrains.compose.resources.getString as libraryString

// The app's words asked outside the composition. Everything but the composition asks them here, never
// the library's own functions of the same names.
//
// The library keeps its words behind one lock, and that lock is handed straight to whoever waited for
// it first. A coroutine of the window's thread that waited would be given the lock while the window's
// thread, drawing a frame, sits blocked asking for that same lock (stringResource blocks): the lock is
// then owed to a thread that never comes back, and the app is frozen for good. Asked unconfined, the
// one who waited goes on in the thread that gives the lock back, never owed to the window's thread, and
// words already read still come at once. Seen once, in the suite, on 14 November
suspend fun getString(resource: StringResource): String =
    withContext(Dispatchers.Unconfined) { libraryString(resource) }

suspend fun getString(resource: StringResource, vararg formatArgs: Any): String =
    withContext(Dispatchers.Unconfined) { libraryString(resource, *formatArgs) }

suspend fun getPluralString(resource: PluralStringResource, quantity: Int): String =
    withContext(Dispatchers.Unconfined) { libraryPluralString(resource, quantity) }

suspend fun getPluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    withContext(Dispatchers.Unconfined) { libraryPluralString(resource, quantity, *formatArgs) }
